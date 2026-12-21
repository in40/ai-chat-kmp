package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.db.createDriver
import com.in40.aichat.kmp.shared.epa.EpaClient
import com.in40.aichat.kmp.shared.epa.MamBridge
import com.in40.aichat.kmp.shared.epa.createMamBridge
import com.in40.aichat.kmp.shared.net.ChatEvent
import com.in40.aichat.kmp.shared.net.ChatMessage
import com.in40.aichat.kmp.shared.net.ChatRequest
import com.in40.aichat.kmp.shared.net.LangflowClient
import com.in40.aichat.kmp.shared.net.OpenAiClient
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.net.ToolCall
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.SettingsDefaults
import com.in40.aichat.kmp.shared.tools.McpToolClient
import com.in40.aichat.kmp.shared.tools.ToolDispatcher
import com.in40.aichat.kmp.shared.tools.ToolRegistry
import com.in40.aichat.kmp.shared.util.ContextExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Общее состояние чата: несколько диалогов-сессий, история из БД, system-промпт,
 * tool-цикл, оценка ответов. Один контроллер используют Android и iOS.
 */
class ChatController(
    private val settingsRepo: SettingsRepository,
    private val chatRepo: ChatRepository = ChatRepository(ChatDatabase(createDriver())),
    private val client: OpenAiClient = OpenAiClient(),
    mamProvider: () -> MamBridge = { createMamBridge() },
) {
    // MAM SDK ленивый: getInstance/authenticate могут блокировать сеть ИФТ —
    // не должны тормозить первый кадр приложения.
    private val mam: MamBridge by lazy(mamProvider)
    data class UiMessage(
        val id: Long?,
        val role: Role,
        val content: String,
        val rating: Long? = null,
    )

    /** Идентификатор сессии Langflow (постоянный на запуск приложения). */
    private val session: String = "kmp-" + kotlinx.datetime.Clock.System.now().toEpochMilliseconds()

    // --- диалоги (сессии) -------------------------------------------------------

    private val _dialog: MutableStateFlow<String> = MutableStateFlow(initDialog())
    val dialog: StateFlow<String> = _dialog.asStateFlow()

    private fun initDialog(): String {
        val saved = settingsRepo.settings.value.currentSession
        if (saved.isNotEmpty() && chatRepo.sessions().any { it.id == saved }) return saved
        val id = chatRepo.createSession()
        settingsRepo.update { it.copy(currentSession = id) }
        return id
    }

    fun dialogs(): List<ChatRepository.SessionRow> = chatRepo.sessionRows()

    fun dialogTitle(): String = chatRepo.sessionTitle(_dialog.value) ?: "Диалог"

    fun switchDialog(id: String) {
        if (id == _dialog.value) return
        settingsRepo.update { it.copy(currentSession = id) }
        _dialog.value = id
        _messages.value = chatRepo.history(id).map { UiMessage(it.id, it.role, it.content, it.rating) }
        slotCacheKey = ""
    }

    fun newDialog() {
        val id = chatRepo.createSession()
        settingsRepo.update { it.copy(currentSession = id) }
        _dialog.value = id
        _messages.value = emptyList()
        slotCacheKey = ""
    }

    fun deleteDialog(id: String) {
        chatRepo.deleteSession(id)
        if (id == _dialog.value) newDialog()
    }

    // --- сообщения ---------------------------------------------------------------

    private val _messages = MutableStateFlow(
        chatRepo.history(_dialog.value).map { UiMessage(it.id, it.role, it.content, it.rating) }
    )
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    /** Текст ответа, прилетающий стримом (ещё не сохранён). */
    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _streaming = MutableStateFlow(false)
    val streaming: StateFlow<Boolean> = _streaming.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Крюки для потоковой озвучки: старт/дельты/конец генерации ответа. */
    interface TtsHooks {
        fun onStreamStart()
        fun onDelta(text: String)
        fun onStreamEnd()
    }

    var ttsHooks: TtsHooks? = null

    /** slxId для подстановки в шаблоны: из настроек (в бою — из MDM). */
    fun slx(): String = settingsRepo.settings.value.epaSlx

    fun ratingStats(): Pair<Int, Int> = chatRepo.ratingStats()

    // --- слоты сценариев -------------------------------------------------------

    private var slotCacheKey = ""
    private var slotCache: Map<String, String> = emptyMap()

    init {
        // Боевые сценарии по умолчанию, если библиотека пуста.
        if (chatRepo.templates().isEmpty()) {
            SettingsDefaults.DEFAULT_PROMPT_TEMPLATES.forEach { chatRepo.addTemplate(it.take(48), it) }
        }
    }

    /** Слой A: regex-извлечение из истории (кэш по числу сообщений). */
    fun slots(): Map<String, String> {
        val s = settingsRepo.settings.value
        if (s.contextExtractionMode == 0 || s.contextExtractionMode == 2) return emptyMap()
        val key = _messages.value.size.toString()
        if (key != slotCacheKey) {
            slotCache = ContextExtractor.extract(_messages.value.map { it.content })
            slotCacheKey = key
        }
        return slotCache
    }

    /** Слой B: дозаполнить слоты одним запросом к модели (цель — по настройке). */
    suspend fun slotsLlm(): Map<String, String> {
        val base = slots()
        val s = settingsRepo.settings.value
        if (s.contextExtractionMode < 2) return base
        val dialogText = _messages.value.takeLast(20).joinToString("\n") {
            (if (it.role == Role.USER) "Клиент: " else "Модель: ") + it.content.take(500)
        }
        val prompt = "Извлеки из диалога сущности и верни ТОЛЬКО JSON вида " +
            "{\"client\":\"...\",\"company\":\"...\",\"inn\":\"...\",\"date\":\"...\",\"slx\":\"...\"}. " +
            "Если сущности нет — пропусти ключ. Диалог:\n$dialogText"
        val sb = StringBuilder()
        val useFlow = s.extractionTarget == 1 || (s.extractionTarget == 2 && s.llmMode == "flow")
        runCatching {
            kotlinx.coroutines.withTimeout(s.extractionTimeoutSec * 1000L) {
                if (useFlow) {
                    sb.append(LangflowClient().run(s.langflowUrl, s.langflowKey, s.langflowFlowId, prompt, session))
                } else {
                    client.streamChat(
                        ChatRequest(s.baseUrl, s.apiKey, s.model, listOf(ChatMessage(Role.USER, prompt)), maxTokens = 200)
                    ).collect { ev -> if (ev is ChatEvent.Content) sb.append(ev.text) }
                }
            }
        }
        val llm = ContextExtractor.parseSlotsJson(sb.toString())
        return base + llm.filterKeys { it !in base }
    }

    /** Подстановка слотов в шаблон с учётом слоя D (contextFallback). */
    fun fillTemplate(body: String): String {
        val s = settingsRepo.settings.value
        val base = slots()
        val sl = if ("slx" in base) base else base + ("slx" to s.epaSlx)
        return if (s.contextFallback) ContextExtractor.fillWithFallback(body, sl)
        else ContextExtractor.fill(body, sl)
    }

    private var job: kotlinx.coroutines.Job? = null

    fun send(text: String, scope: CoroutineScope, target: String? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _streaming.value) return
        _error.value = null
        val sid = _dialog.value
        val userId = chatRepo.insertAndId(sid, Role.USER, trimmed)
        // Заголовок диалога — первый вопрос (как в бою).
        if (_messages.value.none { it.role == Role.USER }) {
            chatRepo.renameSession(sid, trimmed.take(48))
        }
        _messages.update { it + UiMessage(userId, Role.USER, trimmed) }
        job = scope.launch {
            _streaming.value = true
            _streamingText.value = ""
            ttsHooks?.onStreamStart()
            val s = settingsRepo.settings.value
            val mode = target ?: s.llmMode
            var msgs = buildList {
                add(ChatMessage(Role.SYSTEM, s.systemPrompt))
                chatRepo.history(sid).forEach { add(ChatMessage(it.role, it.content)) }
            }
            if (mode == "flow") {
                // ИФТ: один запрос в Langflow flow, без tool-цикла и стрима.
                runCatching {
                    LangflowClient().run(s.langflowUrl, s.langflowKey, s.langflowFlowId, trimmed, session)
                }.onSuccess { _streamingText.value = it; ttsHooks?.onDelta(it) }
                    .onFailure { _error.value = it.message }
            } else {
                val mcp = McpToolClient(s.mcpUrl, s.mcpKey)
                val epa = EpaClient(
                    mam,
                    EpaClient.EpaSettings(baseUrl = s.epaBase, tokenBase = s.epaTokenBase),
                )
                val dispatcher = ToolDispatcher(mcp, epa, s.epaApi, s.epaSearch, s.epaSlx)
                val toolDefs = ToolRegistry.forSettings(s.searchEnabled, mam.available)
                var round = 0
                while (round < 4) {
                    round++
                    val calls = mutableListOf<ToolCall>()
                    client.streamChat(
                        ChatRequest(
                            baseUrl = s.baseUrl,
                            apiKey = s.apiKey,
                            model = s.model,
                            messages = msgs,
                            temperature = s.temperature,
                            maxTokens = s.maxTokens,
                            tools = toolDefs,
                        )
                    ).collect { event ->
                        when (event) {
                            is ChatEvent.Content -> {
                                _streamingText.update { it + event.text }
                                ttsHooks?.onDelta(event.text)
                            }
                            is ChatEvent.Reasoning -> Unit
                            is ChatEvent.ToolCallReady -> calls.add(event.call)
                            ChatEvent.Done -> Unit
                            is ChatEvent.Failed -> _error.value = event.message
                        }
                    }
                    if (calls.isEmpty() || _error.value != null) break
                    // Модель вызвала инструменты: отдаём ей результаты и спрашиваем снова.
                    msgs += ChatMessage(Role.ASSISTANT, _streamingText.value, toolCalls = calls)
                    for (call in calls) {
                        val result = runCatching { dispatcher.execute(call.name, call.arguments) }
                            .getOrElse { e -> "Ошибка инструмента ${call.name}: ${e.message}" }
                        msgs += ChatMessage(Role.TOOL, result, toolCallId = call.id)
                    }
                }
            }
            val answer = _streamingText.value
            ttsHooks?.onStreamEnd()
            if (answer.isNotEmpty()) {
                val assistantId = chatRepo.insertAndId(sid, Role.ASSISTANT, answer)
                _messages.update { it + UiMessage(assistantId, Role.ASSISTANT, answer) }
            }
            _streamingText.value = ""
            _streaming.value = false
        }
    }

    /** ⏹: прервать генерацию; уже набранный текст ответа сохраняется. */
    fun stopStreaming() {
        job?.cancel()
        job = null
        if (!_streaming.value) return
        val partial = _streamingText.value
        if (partial.isNotEmpty()) {
            val id = chatRepo.insertAndId(_dialog.value, Role.ASSISTANT, partial)
            _messages.update { it + UiMessage(id, Role.ASSISTANT, partial) }
        }
        _streamingText.value = ""
        _streaming.value = false
        ttsHooks?.onStreamEnd()
    }

    /** 👍=1 / 👎=-1; повторное нажатие на ту же оценку снимает её. */
    fun rate(message: UiMessage, value: Long) {
        val id = message.id ?: return
        val newValue = if (message.rating == value) null else value
        chatRepo.rate(id, newValue)
        _messages.update { list -> list.map { if (it.id == id) it.copy(rating = newValue) else it } }
    }

    fun search(query: String): List<ChatRepository.Hit> =
        if (query.isBlank()) emptyList() else chatRepo.search(query.trim())

    fun templates(): List<Triple<Long, String, String>> =
        chatRepo.templates().map { Triple(it.first, it.second.first, it.second.second) }

    fun addTemplate(title: String, body: String) = chatRepo.addTemplate(title, body)

    fun deleteTemplate(id: Long) = chatRepo.deleteTemplate(id)

    fun transcript(): String =
        _messages.value.joinToString("\n\n") { (if (it.role == Role.USER) "Я: " else "Модель: ") + it.content }

    fun clear() {
        chatRepo.clear(_dialog.value)
        _messages.value = emptyList()
        _error.value = null
    }
}
