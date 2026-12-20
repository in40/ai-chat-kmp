package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.db.createDriver
import com.in40.aichat.kmp.shared.net.ChatEvent
import com.in40.aichat.kmp.shared.net.ChatMessage
import com.in40.aichat.kmp.shared.net.ChatRequest
import com.in40.aichat.kmp.shared.net.OpenAiClient
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.net.ToolCall
import com.in40.aichat.kmp.shared.tools.McpToolClient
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
) {
    data class UiMessage(val role: Role, val content: String)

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
            val mcp = McpToolClient(s.mcpUrl, s.mcpKey)
            var msgs = chatRepo.history().map { ChatMessage(it.first, it.second) }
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
                        tools = ToolRegistry.ALL,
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
                    val result = runCatching { mcp.execute(call.name, call.arguments) }
                        .getOrElse { e -> "Ошибка инструмента ${call.name}: ${e.message}" }
                    msgs += ChatMessage(Role.TOOL, result, toolCallId = call.id)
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
