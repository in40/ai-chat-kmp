package com.in40.aichat.kmp.shared.tools

import com.in40.aichat.kmp.shared.net.OpenAiClient
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.random.Random

/**
 * Инструменты модели: вызовы через MCP-эндпоинт (JSON-RPC `tools/call`).
 * Тот же контракт, что в боевом McpToolClient (X-API-Key, SSE-обёртка ответа).
 */
class McpToolClient(
    private val url: String,
    private val apiKey: String,
    private val http: HttpClient = OpenAiClient.defaultClient(),
) {

    suspend fun execute(name: String, argumentsJson: String): String = when (name) {
        TOOL_SEARCH -> {
            val args = runCatching { Json.parseToJsonElement(argumentsJson).jsonObject }
                .getOrNull() ?: JsonObject(emptyMap())
            val query = args.optStr("query") ?: error("search: нет query")
            val count = args["count"]?.jsonPrimitive?.intOrNull ?: 5
            search(query, count)
        }
        TOOL_DATE -> "Сейчас: ${Clock.System.now()}"
        else -> error("Неизвестный инструмент: $name")
    }

    suspend fun search(query: String, count: Int): String {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", Random.nextInt(1_000_000))
            put("method", "tools/call")
            putJsonObject("params") {
                put("name", TOOL_SEARCH)
                putJsonObject("arguments") {
                    put("query", query)
                    put("count", count)
                }
            }
        }
        val resp = http.post(url) {
            contentType(ContentType.Application.Json)
            header("X-API-Key", apiKey)
            header("Accept", "application/json, text/event-stream")
            setBody(body.toString())
        }
        val raw = resp.bodyAsText()
        val jsonText = if (raw.lineSequence().any { it.startsWith("data:") }) {
            raw.lineSequence().filter { it.startsWith("data:") }
                .joinToString("\n") { it.removePrefix("data:").trim() }
        } else raw
        val content = Json.parseToJsonElement(jsonText).jsonObject
            .optObj("result")?.optArr("content")
            ?.mapNotNull { it.jsonObject.optStr("text") }
            ?.joinToString("\n")
            ?: error("MCP: пустой ответ")
        return formatResults(content)
    }

    /** content[].text — JSON-массив {title,url,description}; сворачиваем в компактный список. */
    private fun formatResults(content: String): String {
        val items = runCatching { Json.parseToJsonElement(content).jsonArray }.getOrNull()
            ?: return content
        return items.joinToString("\n") { el ->
            val o = el.jsonObject
            val title = o.optStr("title") ?: "?"
            val url = o.optStr("url") ?: o.optStr("link") ?: ""
            val desc = o.optStr("description") ?: ""
            "- $title — $desc $url".trim()
        }
    }

    private fun JsonObject.optObj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.optArr(key: String): kotlinx.serialization.json.JsonArray? =
        this[key] as? kotlinx.serialization.json.JsonArray
    private fun JsonObject.optStr(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

    companion object {
        const val TOOL_SEARCH = "internet_search"
        const val TOOL_DATE = "current_date"
    }
}
