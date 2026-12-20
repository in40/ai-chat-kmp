package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.db.createDriver
import com.in40.aichat.kmp.shared.net.ChatEvent
import com.in40.aichat.kmp.shared.net.ChatMessage
import com.in40.aichat.kmp.shared.net.ChatRequest
import com.in40.aichat.kmp.shared.net.OpenAiClient
import com.in40.aichat.kmp.shared.net.Role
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
            val request = ChatRequest(
                baseUrl = s.baseUrl,
                apiKey = s.apiKey,
                model = s.model,
                messages = chatRepo.history().map { ChatMessage(it.first, it.second) },
            )
            client.streamChat(request).collect { event ->
                when (event) {
                    is ChatEvent.Content -> _streamingText.update { it + event.text }
                    is ChatEvent.Reasoning -> Unit
                    ChatEvent.Done -> Unit
                    is ChatEvent.Failed -> _error.value = event.message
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
