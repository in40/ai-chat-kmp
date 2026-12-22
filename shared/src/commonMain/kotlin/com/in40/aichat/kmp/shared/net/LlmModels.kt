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
    /** base64 `data:` URL картинок — части `image_url` (vision), как в бою. */
    val images: List<String> = emptyList(),
    /** Офис/PDF для ИФТ-флоу: base64-части `files`. */
    val files: List<ChatFile> = emptyList(),
)

/** Файл для поля `files` ИФТ-флоу (порт боевого ChatFile): data — base64 без префикса. */
data class ChatFile(val name: String, val mime: String, val data: String)

/** Описание инструмента для поля `tools` запроса. */
data class ToolDef(val name: String, val description: String, val parametersJson: String)

/** Параметры запроса к OpenAI-совместимому эндпоинту (внешняя модель). */
data class ChatRequest(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.7,
    val maxTokens: Int = 65536,
    val tools: List<ToolDef> = emptyList(),
    /** Qwen3: отключить reasoning (chat_template_kwargs.enable_thinking=false). */
    val noThinking: Boolean = false,
)

/** События стрима ответа — тот же контракт, что в Android-приложении. */
sealed interface ChatEvent {
    data class Content(val text: String) : ChatEvent
    data class Reasoning(val text: String) : ChatEvent
    data class ToolCallReady(val call: ToolCall) : ChatEvent
    data object Done : ChatEvent
    data class Failed(val message: String) : ChatEvent
}
