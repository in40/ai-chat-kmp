package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.db.createDriver
import com.in40.aichat.kmp.shared.epa.MamBridge
import com.in40.aichat.kmp.shared.epa.createMamBridge
import com.in40.aichat.kmp.shared.net.ChatEvent
import com.in40.aichat.kmp.shared.net.LangflowClient
import com.in40.aichat.kmp.shared.net.ChatMessage
import com.in40.aichat.kmp.shared.net.ChatRequest
import com.in40.aichat.kmp.shared.net.OpenAiClient
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.net.ToolCall
import com.in40.aichat.kmp.shared.epa.EpaClient
import com.in40.aichat.kmp.shared.tools.McpToolClient
import com.in40.aichat.kmp.shared.tools.ToolDispatcher
import com.in40.aichat.kmp.shared.tools.ToolRegistry
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Общее состояние чата: история из БД + стриминг ответа модели.
 * Один и тот же контроллер используют Android и iOS.
 */
class ChatController(
    private val settingsRepo: SettingsRepository,
    private val chatRepo: ChatRepository = ChatRepository(ChatDatabase(createDriver())),
    private val client: OpenAiClient = OpenAiClient(),
    private val mam: MamBridge = createMamBridge(),
) {
    data class UiMessage(val role: Role, val content: String)

    /** Идентификатор сессии Langflow (постоянный на запуск приложения). */
    private val session: String = "kmp-" + kotlinx.datetime.Clock.System.now().toEpochMilliseconds()

    private val _messages = MutableStateFlow(chatRepo.history().map { UiMessage(it.first, it.second) })
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    /** Текст ответа, прилетающий стримом (ещё не сохранён). */
    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _streaming = MutableStateFlow(false)
    val streaming: StateFlow<Boolean> = _streaming.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun send(text: String, scope: CoroutineScope) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _streaming.value) return
        _error.value = null
        chatRepo.insert(Role.USER, trimmed)
        _messages.update { it + UiMessage(Role.USER, trimmed) }
        scope.launch {
            _streaming.value = true
            _streamingText.value = ""
            val s = settingsRepo.settings.value
            var msgs = chatRepo.history().map { ChatMessage(it.first, it.second) }
            if (s.llmMode == "flow") {
                // ИФТ: один запрос в Langflow flow, без tool-цикла и стрима.
                val question = msgs.lastOrNull { it.role == Role.USER }?.content ?: ""
                runCatching {
                    LangflowClient().run(s.langflowUrl, s.langflowKey, s.langflowFlowId, question, session)
                }.onSuccess { _streamingText.value = it }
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
                        is ChatEvent.Content -> _streamingText.update { it + event.text }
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
            if (answer.isNotEmpty()) {
                chatRepo.insert(Role.ASSISTANT, answer)
                _messages.update { it + UiMessage(Role.ASSISTANT, answer) }
            }
            _streamingText.value = ""
            _streaming.value = false
        }
    }

    fun clear() {
        chatRepo.clear()
        _messages.value = emptyList()
        _error.value = null
    }
}
