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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Общее состояние чата: история из БД, system-промпт, tool-цикл, оценка ответов.
 * Один и тот же контроллер используют Android и iOS.
 */
class ChatController(
    private val settingsRepo: SettingsRepository,
    private val chatRepo: ChatRepository = ChatRepository(ChatDatabase(createDriver())),
    private val client: OpenAiClient = OpenAiClient(),
    private val mam: MamBridge = createMamBridge(),
) {
    data class UiMessage(
        val id: Long?,
        val role: Role,
        val content: String,
        val rating: Long? = null,
    )

    /** Идентификатор сессии Langflow (постоянный на запуск приложения). */
    private val session: String = "kmp-" + kotlinx.datetime.Clock.System.now().toEpochMilliseconds()

    private val _messages = MutableStateFlow(
        chatRepo.history().map { UiMessage(it.id, it.role, it.content, it.rating) }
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

    /** slxId для подстановки в шаблоны: из MDM (когда MAM поднят), иначе демо-дефолт. */
    fun slx(): String = SettingsDefaults.EPA_SLX

    fun ratingStats(): Pair<Int, Int> = chatRepo.ratingStats()

    private var job: kotlinx.coroutines.Job? = null

    fun send(text: String, scope: CoroutineScope) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _streaming.value) return
        _error.value = null
        val userId = chatRepo.insertAndId(Role.USER, trimmed)
        _messages.update { it + UiMessage(userId, Role.USER, trimmed) }
        job = scope.launch {
            _streaming.value = true
            _streamingText.value = ""
            ttsHooks?.onStreamStart()
            val s = settingsRepo.settings.value
            var msgs = buildList {
                add(ChatMessage(Role.SYSTEM, s.systemPrompt))
                chatRepo.history().forEach { add(ChatMessage(it.role, it.content)) }
            }
            if (s.llmMode == "flow") {
                // ИФТ: один запрос в Langflow flow, без tool-цикла и стрима.
                runCatching {
                    LangflowClient().run(s.langflowUrl, s.langflowKey, s.langflowFlowId, trimmed, session)
                }.onSuccess { _streamingText.value = it; ttsHooks?.onDelta(it) }
                    .onFailure { _error.value = it.message }
            } else {
                val mcp = McpToolClient(s.mcpUrl, s.mcpKey)
                val dispatcher = ToolDispatcher(mcp, EpaClient(mam))
                val toolDefs = if (mam.available) ToolRegistry.ALL else ToolRegistry.WEB_ONLY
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
                val assistantId = chatRepo.insertAndId(Role.ASSISTANT, answer)
                _messages.update { it + UiMessage(assistantId, Role.ASSISTANT, answer) }
            }
            _streamingText.value = ""
            _streaming.value = false
        }
    }

    /** 👍=1 / 👎=-1; повторное нажатие на ту же оценку снимает её. */
    fun rate(message: UiMessage, value: Long) {
        val id = message.id ?: return
        val newValue = if (message.rating == value) null else value
        chatRepo.rate(id, newValue)
        _messages.update { list -> list.map { if (it.id == id) it.copy(rating = newValue) else it } }
    }

    /** ⏹: прервать генерацию; уже набранный текст ответа сохраняется. */
    fun stopStreaming() {
        job?.cancel()
        job = null
        if (!_streaming.value) return
        val partial = _streamingText.value
        if (partial.isNotEmpty()) {
            val id = chatRepo.insertAndId(Role.ASSISTANT, partial)
            _messages.update { it + UiMessage(id, Role.ASSISTANT, partial) }
        }
        _streamingText.value = ""
        _streaming.value = false
        ttsHooks?.onStreamEnd()
    }

    fun search(query: String): List<UiMessage> =
        if (query.isBlank()) emptyList()
        else chatRepo.search(query.trim()).map { UiMessage(it.id, it.role, it.content, it.rating) }

    fun templates(): List<Triple<Long, String, String>> =
        chatRepo.templates().map { Triple(it.first, it.second.first, it.second.second) }

    fun addTemplate(title: String, body: String) = chatRepo.addTemplate(title, body)

    fun deleteTemplate(id: Long) = chatRepo.deleteTemplate(id)

    fun transcript(): String =
        _messages.value.joinToString("\n\n") { (if (it.role == Role.USER) "Я: " else "Модель: ") + it.content }

    fun clear() {
        chatRepo.clear()
        _messages.value = emptyList()
        _error.value = null
    }
}
