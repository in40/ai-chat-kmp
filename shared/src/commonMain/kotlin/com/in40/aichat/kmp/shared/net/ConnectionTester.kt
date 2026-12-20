package com.in40.aichat.kmp.shared.net

import com.in40.aichat.kmp.shared.settings.AppSettings
import kotlinx.coroutines.flow.collect

/**
 * Проверка соединения: короткий стрим-запрос к модели, отдаёт дельты в [onDelta].
 * Возвращает итоговый текст или ошибку.
 */
class ConnectionTester(private val client: OpenAiClient = OpenAiClient()) {

    suspend fun test(settings: AppSettings, onDelta: (String) -> Unit): Result<String> {
        val request = ChatRequest(
            baseUrl = settings.baseUrl,
            apiKey = settings.apiKey,
            model = settings.model,
            messages = listOf(ChatMessage(Role.USER, "Скажи коротко: соединение работает")),
            maxTokens = 64,
        )
        val sb = StringBuilder()
        var error: String? = null
        client.streamChat(request).collect { event ->
            when (event) {
                is ChatEvent.Content -> { sb.append(event.text); onDelta(event.text) }
                is ChatEvent.Reasoning -> Unit
                is ChatEvent.ToolCallReady -> Unit
                ChatEvent.Done -> Unit
                is ChatEvent.Failed -> error = event.message
            }
        }
        return if (error != null) Result.failure(NetworkException(error))
        else Result.success(sb.toString())
    }

    class NetworkException(message: String) : Exception(message)
}
