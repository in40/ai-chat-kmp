package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.db.createDriver
import com.in40.aichat.kmp.shared.epa.EpaClient
import com.in40.aichat.kmp.shared.epa.MamBridge
import com.in40.aichat.kmp.shared.epa.createMamBridge
import com.in40.aichat.kmp.shared.net.ChatEvent
import com.in40.aichat.kmp.shared.net.IftFrontendTools
import com.in40.aichat.kmp.shared.net.ChatMessage
import com.in40.aichat.kmp.shared.net.ChatRequest
import com.in40.aichat.kmp.shared.net.LangflowClient
import com.in40.aichat.kmp.shared.net.OpenAiClient
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.net.ToolCall
import com.in40.aichat.kmp.shared.settings.AppSettings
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

    private val _slotInfo = MutableStateFlow<Map<String, String>>(emptyMap())
    val slotInfo: StateFlow<Map<String, String>> = _slotInfo.asStateFlow()
    private val _slotsBusy = MutableStateFlow(false)
    val slotsBusy: StateFlow<Boolean> = _slotsBusy.asStateFlow()
    private val _slotsNote = MutableStateFlow<String?>(null)
    val slotsNote: StateFlow<String?> = _slotsNote.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private var slotCacheKey = ""
    private var slotCache: Map<String, String> = emptyMap()

    init {
        // Боевые сценарии по умолчанию, если библиотека пуста.
        if (chatRepo.templates().isEmpty()) {
            SettingsDefaults.DEFAULT_PROMPT_TEMPLATES.forEach { chatRepo.addTemplate(it.take(48), it) }
        }
    }

    /**
     * Пересчитать слоты для окна «Сценарии» (порт боевого refreshSlots):
     * режим 1 — только regex, 2 — только модель, 3 — regex + дозаполнение моделью.
     */
    fun refreshSlots(scope: CoroutineScope) {
        val s = settingsRepo.settings.value
        if (s.contextExtractionMode == 0) {
            _slotInfo.value = emptyMap(); _slotsBusy.value = false; return
        }
        val key = _dialog.value + ":" + _messages.value.size
        if (key == slotCacheKey) {
            _slotInfo.value = slotCache; _slotsBusy.value = false; return
        }
        scope.launch {
            val msgs = _messages.value
            val regex = if (s.contextExtractionMode == 2) emptyMap()
            else ContextExtractor.extract(msgs.map { it.content })
            _slotInfo.value = regex
            if (s.contextExtractionMode < 2) {
                slotCacheKey = key; slotCache = regex
                _slotsBusy.value = false
                return@launch
            }
            _slotsBusy.value = true
            val (llm, note) = extractWithModel(s, msgs)
            val merged = regex + llm.filterKeys { it !in regex }
            slotCacheKey = key; slotCache = merged
            _slotInfo.value = merged; _slotsBusy.value = false; _slotsNote.value = note
        }
    }

    /** Слой B: один запрос «верни JSON с сущностями»; цель — по настройке extractionTarget. */
    private suspend fun extractWithModel(
        s: AppSettings, msgs: List<UiMessage>,
    ): Pair<Map<String, String>, String> {
        val dialogText = msgs.takeLast(20).joinToString("\n") {
            (if (it.role == Role.USER) "Клиент: " else "Модель: ") + it.content.take(500)
        }
        val prompt = "Извлеки из диалога сущности и верни ТОЛЬКО JSON вида " +
            "{\"client\":\"...\",\"company\":\"...\",\"inn\":\"...\",\"date\":\"...\",\"slx\":\"...\"}. " +
            "Если сущности нет — пропусти ключ. Диалог:\n$dialogText"
        val useFlow = when (s.extractionTarget) { 0 -> false; 1 -> true; else -> s.llmMode == "flow" }
        val sb = StringBuilder()
        val outcome = runCatching {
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
        val note = outcome.fold(
            onSuccess = { "модель (${if (useFlow) "ИФТ" else "внешняя"})" },
            onFailure = { "сбой: ${it.message?.take(60) ?: it.javaClass.simpleName}" },
        )
        return ContextExtractor.parseSlotsJson(sb.toString()) to note
    }

    /** Подстановка слотов из контекста диалога (не из настроек) с учётом слоя D. */
    fun fillTemplate(body: String): String {
        val s = settingsRepo.settings.value
        return if (s.contextFallback) ContextExtractor.fillWithFallback(body, _slotInfo.value)
        else ContextExtractor.fill(body, _slotInfo.value)
    }

    private var job: kotlinx.coroutines.Job? = null

    fun send(text: String, scope: CoroutineScope, target: String? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _streaming.value) return
        _error.value = null
        _status.value = null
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
            try {
            val s = settingsRepo.settings.value
            val mode = target ?: s.llmMode
            var msgs = buildList {
                add(ChatMessage(Role.SYSTEM, s.systemPrompt))
                chatRepo.history(sid).forEach { add(ChatMessage(it.role, it.content)) }
            }
            val mcp = McpToolClient(s.mcpUrl, s.mcpKey)
            val epa = EpaClient(
                mam,
                EpaClient.EpaSettings(baseUrl = s.epaBase, tokenBase = s.epaTokenBase),
            )
            val dispatcher = ToolDispatcher(mcp, epa, s.epaApi, s.epaSearch, s.epaSlx)
            // Боевой критерий EPA-доступности: заполненные поля настроек, а не факт авторизации MAM.
            val epaReady = s.epaBase.isNotBlank() && s.epaApi.isNotBlank() &&
                s.mamLogin.isNotBlank() && s.mamPassword.isNotBlank()
            val toolDefs = ToolRegistry.forSettings(s.searchEnabled, epaReady || mam.available)
            if (mode == "flow") {
                // ИФТ: Frontend Tools поверх Langflow-флоу (tool-цикл ≤5 раундов).
                runCatching {
                    IftFrontendTools(LangflowClient(), dispatcher).run(
                        s.langflowUrl, s.langflowKey, s.langflowFlowId, session,
                        trimmed, toolDefs, { status -> _status.value = status },
                    )
                }.onSuccess { _streamingText.value = it; ttsHooks?.onDelta(it) }
                    .onFailure { _error.value = it.message }
            } else {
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
                        _status.value = "Инструмент: ${call.name}…"
                        val result = runCatching {
                            kotlinx.coroutines.withTimeout(60_000) {
                                dispatcher.execute(call.name, call.arguments)
                            }
                        }.getOrElse { e -> "Ошибка инструмента ${call.name}: ${e.message}" }
                        msgs += ChatMessage(Role.TOOL, result, toolCallId = call.id)
                    }
                    _status.value = null
                }
            }
            val answer = _streamingText.value
            if (answer.isBlank() && _error.value == null) {
                _error.value = if (mode == "flow") "Флоу вернул пустой ответ"
                else "Модель вернула пустой ответ (HTTP 200, 0 символов)"
            }
            ttsHooks?.onStreamEnd()
            if (answer.isNotEmpty()) {
                val assistantId = chatRepo.insertAndId(sid, Role.ASSISTANT, answer)
                _messages.update { it + UiMessage(assistantId, Role.ASSISTANT, answer) }
            }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: e.javaClass.simpleName
            } finally {
                _streamingText.value = ""
                _status.value = null
                _streaming.value = false
            }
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

    /** Удалить сообщение (как боевой Delete в пиктограммах). */
    fun deleteMessage(message: UiMessage) {
        val id = message.id ?: return
        chatRepo.deleteMessage(id)
        _messages.update { list -> list.filterNot { it.id == id } }
    }

    /** ✎ Переслать: удалить свой вопрос и вернуть текст в поле (редактирование). */
    fun editResendText(message: UiMessage): String? {
        val id = message.id ?: return null
        chatRepo.deleteMessage(id)
        _messages.update { list -> list.filterNot { it.id == id } }
        return message.content
    }

    /** ⟳ Перегенерировать ответ: стереть всё от предыдущего вопроса и отправить его снова. */
    fun retryFrom(message: UiMessage, scope: CoroutineScope) {
        val id = message.id ?: return
        val idx = _messages.value.indexOfFirst { it.id == id }
        if (idx < 0) return
        val qIdx = _messages.value.take(idx).lastIndexOfFirst { it.role == Role.USER }
        if (qIdx < 0) return
        val q = _messages.value[qIdx]
        val qid = q.id ?: return
        chatRepo.deleteFrom(_dialog.value, qid)
        _messages.update { it.subList(0, qIdx) }
        send(q.content, scope)
    }

    /** ⑂ Форк: новый диалог с историей до этого сообщения включительно. */
    fun forkFrom(message: UiMessage) {
        val id = message.id ?: return
        val idx = _messages.value.indexOfFirst { it.id == id }
        if (idx < 0) return
        val sid = chatRepo.createSession()
        chatRepo.renameSession(sid, _messages.value.firstOrNull { it.role == Role.USER }?.content?.take(48) ?: "Форк")
        _messages.value.take(idx + 1).forEach {
            chatRepo.insertAndId(sid, it.role, it.content)
        }
        switchDialog(sid)
    }

    private fun <T> List<T>.lastIndexOfFirst(predicate: (T) -> Boolean): Int {
        for (i in indices.reversed()) if (predicate(this[i])) return i
        return -1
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
