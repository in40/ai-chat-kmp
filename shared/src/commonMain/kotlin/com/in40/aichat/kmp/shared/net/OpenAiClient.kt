package com.in40.aichat.kmp.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * OpenAI-совместимый клиент на Ktor (CIO — Android и iOS).
 * Стримит SSE: content/reasoning-дельты и tool_calls (накапливаются по index
 * и отдаются одним событием перед Done) — контракт как в Android-приложении.
 */
class OpenAiClient(private val http: HttpClient = defaultClient()) {

    fun streamChat(request: ChatRequest): Flow<ChatEvent> = flow {
        val url = request.baseUrl.trimEnd('/') + "/chat/completions"
        val body = buildJsonObject {
            put("model", request.model)
            put("temperature", request.temperature)
            put("max_tokens", request.maxTokens)
            put("stream", true)
            // 35B (qwen3.5-122b) всегда без reasoning: у неё длинный thinking съедает лимит и время.
            if (request.noThinking || request.model.contains("122b", true)) putJsonObject("chat_template_kwargs") {
                put("enable_thinking", false)
            }
            putJsonArray("messages") {
                request.messages.forEach { m ->
                    addJsonObject {
                        put("role", m.role.wire)
                        if (m.images.isEmpty()) put("content", m.content) else putJsonArray("content") {
                            addJsonObject {
                                put("type", "text")
                                put("text", m.content)
                            }
                            m.images.forEach { url ->
                                addJsonObject {
                                    put("type", "image_url")
                                    putJsonObject("image_url") { put("url", url) }
                                }
                            }
                        }
                        m.toolCallId?.let { put("tool_call_id", it) }
                        if (m.toolCalls.isNotEmpty()) putJsonArray("tool_calls") {
                            m.toolCalls.forEach { c ->
                                addJsonObject {
                                    put("id", c.id)
                                    put("type", "function")
                                    putJsonObject("function") {
                                        put("name", c.name)
                                        put("arguments", c.arguments)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (request.tools.isNotEmpty()) putJsonArray("tools") {
                request.tools.forEach { t ->
                    addJsonObject {
                        put("type", "function")
                        putJsonObject("function") {
                            put("name", t.name)
                            put("description", t.description)
                            put("parameters", Json.parseToJsonElement(t.parametersJson).jsonObject)
                        }
                    }
                }
            }
        }
        // tool_calls приходят дельтами: id/имя в первом чанке, arguments копятся.
        val acc = sortedMapOf<Int, ToolAcc>()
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
                val raw = StringBuilder()
                val tail = StringBuilder()
                var rawTotal = 0
                var endedBy = "EOF (соединение закрыто)"
                var gotContent = false
                var nData = 0
                var nParsed = 0
                var nContent = 0
                val reasoning = StringBuilder()
                while (true) {
                    val line = channel.readUTF8Line() ?: break
                    rawTotal += line.length + 1
                    if (raw.length < 3000) raw.append(line).append('\n')
                    tail.append(line).append('\n')
                    if (tail.length > 4000) tail.deleteRange(0, tail.length - 2000)
                    if (!line.startsWith("data:")) continue
                    nData++
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty()) continue
                    if (payload == "[DONE]") { endedBy = "[DONE] (поток завершён сервером)"; break }
                    val delta = runCatching {
                        Json.parseToJsonElement(payload).jsonObject
                            .optJsonArray("choices")?.firstOrNull()?.jsonObject
                            ?.optJsonObject("delta")
                    }.getOrNull() ?: continue
                    nParsed++
                    delta.optJsonString("content")?.let { nContent++; gotContent = true; emit(ChatEvent.Content(it)) }
                    delta.optJsonString("reasoning_content")?.let { reasoning.append(it) }
                    delta.optJsonString("reasoning")?.let { reasoning.append(it) }
                    delta.optJsonArray("tool_calls")?.forEach { el ->
                        val obj = el.jsonObject
                        val index = (obj["index"] as? kotlinx.serialization.json.JsonPrimitive)
                            ?.content?.toIntOrNull() ?: 0
                        val fn = obj.optJsonObject("function")
                        val a = acc.getOrPut(index) { ToolAcc() }
                        obj.optJsonString("id")?.let { a.id = it }
                        fn?.optJsonString("name")?.let { a.name = it }
                        fn?.optJsonString("arguments")?.let { a.args.append(it) }
                    }
                }
                acc.values.forEach { a ->
                    if (a.name.isNotEmpty()) {
                        emit(ChatEvent.ToolCallReady(ToolCall(a.id.ifEmpty { "call_${a.hashCode()}" }, a.name, a.args.toString())))
                    }
                }
                if (!gotContent && acc.values.none { it.name.isNotEmpty() }) {
                    if (reasoning.isNotBlank()) {
                        // Модель выдала только размышления (без финального content) —
                        // показываем их как ответ, это лучше пустоты.
                        emit(ChatEvent.Content(reasoning.toString().trim()))
                    } else {
                        com.in40.aichat.kmp.shared.util.AppLog.add(
                            "stream RAW ($rawTotal байт, $endedBy, data=$nData, parsed=$nParsed): " +
                                raw.take(500),
                        )
                        emit(ChatEvent.Failed(
                            "Модель вернула пустой ответ ($endedBy, data-строк=$nData). " +
                                "Нажми «Повторить» — детали в логах.",
                        ))
                    }
                }
                emit(ChatEvent.Done)
            }
        } catch (e: Exception) {
            emit(ChatEvent.Failed(e.message ?: "network error"))
        }
    }

    /**
     * streamChat + резервная модель: если основная упала ДО первого контента
     * (502/reset — модель стоит, сеть цела), молча повторяем запрос на fallback.
     */
    /** После успешного резерва следующие запросы стартуют сразу с него (пока основной не оживет). */
    var preferFallback = false

    private suspend fun kotlinx.coroutines.flow.FlowCollector<ChatEvent>.runFallback(
        fallback: ChatRequest, primary: ChatRequest,
    ): Boolean {
        var attempt = 0
        while (true) {
            attempt++
            if (attempt > 1) {
                com.in40.aichat.kmp.shared.util.AppLog.add("резерв: повтор $attempt")
                kotlinx.coroutines.delay(1200)
            }
            val buf = mutableListOf<ChatEvent>()
            var fail: ChatEvent.Failed? = null
            var content = false
            streamChat(fallback).collect { f ->
                if (f is ChatEvent.Failed) fail = f else { buf.add(f); if (f is ChatEvent.Content) content = true }
            }
            if (fail == null || content || attempt >= 2) {
                buf.forEach { emit(it) }
                if (fail != null) emit(fail)
                preferFallback = fail == null || content
                return fail == null
            }
        }
    }

    fun streamChatFallback(request: ChatRequest, fallback: ChatRequest?): Flow<ChatEvent> = flow {
        if (fallback != null && preferFallback) {
            com.in40.aichat.kmp.shared.util.AppLog.add("send: сразу резерв (preferFallback)")
            if (runFallback(fallback, request)) return@flow
            // резерв умер — пробуем основной, потом снова резерв
        }
        var gotContent = false
        var switched = false
        streamChat(request).collect { ev ->
            if (ev is ChatEvent.Failed && fallback != null && !gotContent && !switched) {
                switched = true
                com.in40.aichat.kmp.shared.util.AppLog.add("send: основной упал (${ev.message?.take(60)}) → резерв")
                runFallback(fallback, request)
            } else {
                if (ev is ChatEvent.Content) { gotContent = true; preferFallback = false }
                emit(ev)
            }
        }
    }

    private class ToolAcc {
        var id: String = ""
        var name: String = ""
        val args = StringBuilder()
    }

    companion object {
        fun defaultClient(): HttpClient = HttpClient(CIO) {
            install(io.ktor.client.plugins.compression.ContentEncoding) { gzip(); deflate() }
            install(HttpTimeout) {
                requestTimeoutMillis = 120_000
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 120_000
            }
        }

        /** Клиент для пиннуемых тест-хостов ВТБ (самоподписанный K8s-сертификат). */
        fun pinnedClient(): HttpClient = pinnedHttpClient()

        private fun JsonObject.optJsonObject(key: String): JsonObject? = this[key] as? JsonObject
        private fun JsonObject.optJsonArray(key: String): kotlinx.serialization.json.JsonArray? =
            this[key] as? kotlinx.serialization.json.JsonArray
        private fun JsonObject.optJsonString(key: String): String? =
            (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    }
}
