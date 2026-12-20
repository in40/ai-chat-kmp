package com.in40.aichat.kmp.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.preparePost
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * OpenAI-совместимый клиент на Ktor (CIO — работает и на Android, и на iOS).
 * Отдаёт стрим событий; контракт совпадает с Android-приложением (Content/Reasoning/Done/Failed).
 */
class OpenAiClient(private val http: HttpClient = defaultClient()) {

    fun streamChat(request: ChatRequest): Flow<ChatEvent> = flow {
        val url = request.baseUrl.trimEnd('/') + "/chat/completions"
        val body = buildJsonObject {
            put("model", request.model)
            put("temperature", request.temperature)
            put("max_tokens", request.maxTokens)
            put("stream", true)
            putJsonArray("messages") {
                request.messages.forEach { m ->
                    addJsonObject {
                        put("role", m.role.wire)
                        put("content", m.content)
                    }
                }
            }
        }
        try {
            http.preparePost(url) {
                contentType(ContentType.Application.Json)
                header("Authorization", "Bearer ${request.apiKey}")
                header("Accept", "text/event-stream")
                setBody(body.toString())
            }.execute { resp: HttpResponse ->
                if (!resp.status.isSuccess()) {
                    emit(ChatEvent.Failed("HTTP ${resp.status.value}")); return@execute
                }
                val channel = resp.bodyAsChannel()
                while (true) {
                    val line = channel.readUTF8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty()) continue
                    if (payload == "[DONE]") { emit(ChatEvent.Done); break }
                    val delta = runCatching {
                        Json.parseToJsonElement(payload).jsonObject
                            .optJsonObject("choices")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.optJsonObject("delta")
                    }.getOrNull() ?: continue
                    delta.optJsonString("content")?.let { emit(ChatEvent.Content(it)) }
                    delta.optJsonString("reasoning_content")?.let { emit(ChatEvent.Reasoning(it)) }
                }
            }
        } catch (e: Exception) {
            emit(ChatEvent.Failed(e.message ?: "network error"))
        }
    }

    companion object {
        fun defaultClient(): HttpClient = HttpClient(CIO) {
            install(HttpTimeout) {
                requestTimeoutMillis = 120_000
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 120_000
            }
        }

        private fun JsonObject.optJsonObject(key: String): JsonObject? = this[key] as? JsonObject
        private fun JsonObject.optJsonString(key: String): String? =
            (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    }
}
