package com.in40.aichat.kmp.shared.net

/** Роль сообщения в диалоге (wire — как в OpenAI-совместимом API). */
enum class Role(val wire: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant"),
    TOOL("tool"),
}

/** Вызов инструмента: накопленный из стрима (вход модели) или исходящий (в запросе). */
data class ToolCall(val id: String, val name: String, val arguments: String)

data class ChatMessage(
    val role: Role,
    val content: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
)

/** Описание инструмента для поля `tools` запроса. */
data class ToolDef(val name: String, val description: String, val parametersJson: String)

/** Параметры запроса к OpenAI-совместимому эндпоинту (внешняя модель). */
data class ChatRequest(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.7,
    val maxTokens: Int = 1024,
    val tools: List<ToolDef> = emptyList(),
)

/** События стрима ответа — тот же контракт, что в Android-приложении. */
sealed interface ChatEvent {
    data class Content(val text: String) : ChatEvent
    data class Reasoning(val text: String) : ChatEvent
    data class ToolCallReady(val call: ToolCall) : ChatEvent
    data object Done : ChatEvent
    data class Failed(val message: String) : ChatEvent
}
