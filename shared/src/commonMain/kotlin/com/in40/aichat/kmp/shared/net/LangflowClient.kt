package com.in40.aichat.kmp.shared.net

import com.in40.aichat.kmp.shared.util.AppLog
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * ИФТ-режим: чат через Langflow flow (тот же контракт, что в боевом приложении):
 * `POST {base}/api/v1/run/{flowId}`, текст в outputs[0].outputs[0].results.message.text.
 * Стриминга нет — ответ отдаётся одним блоком.
 */
class LangflowClient(private val http: HttpClient = OpenAiClient.defaultClient()) {

    suspend fun run(baseUrl: String, apiKey: String, flowId: String, input: String, session: String,
                    files: List<com.in40.aichat.kmp.shared.net.ChatFile> = emptyList(),
                    proxy: Pair<String, Int>? = null): String {
        val url = "${baseUrl.trimEnd('/')}/api/v1/run/$flowId"
        val body = buildJsonObject {
            put("input_value", input)
            put("output_type", "text")
            put("stream", false)
            if (session.isNotBlank()) put("session", session)
            // Офис/PDF: base64-части, флоу распаковывает и парсит на сервере (как в бою).
            if (files.isNotEmpty()) put("files", JsonArray(files.map { f ->
                buildJsonObject {
                    put("name", f.name)
                    put("mime", f.mime)
                    put("data", f.data)
                }
            }))
        }
        // Бой: внутренние хосты ИФТ идут через тоннель WorksPad (proxy), наружу — напрямую.
        com.in40.aichat.kmp.shared.util.AppLog.add(
            "Langflow POST $url (session=$session, files=${files.size}, tunnel=${proxy != null})",
        )
        val client = when {
            proxy != null -> tunnelHttpClient(proxy, withCookies = false, pin = isPinHost(url))
            isPinHost(url) -> OpenAiClient.pinnedClient()
            else -> http
        }
        val resp = client.post(url) {
            contentType(ContentType.Application.Json)
            header("x-api-key", apiKey)
            header("Authorization", "Bearer $apiKey")
            setBody(body.toString())
        }
        val text = resp.bodyAsText()
        AppLog.add("Langflow ← HTTP ${resp.status.value}, ${text.length} символов")
        if (resp.status.value !in 200..299) error("Langflow HTTP ${resp.status.value}: ${text.take(200)}")
        val root = (Json.parseToJsonElement(text).jsonObject["outputs"] as? JsonArray)
            ?: error("Langflow: нет outputs: ${text.take(200)}")
        val direct = runCatching {
            ((root[0] as JsonObject)["outputs"] as JsonArray)[0]
                .let { (it as JsonObject)["results"] }
                .let { (it as JsonObject)["message"] }
                .let { ((it as JsonObject)["text"] as JsonPrimitive).content }
        }.getOrNull()
        return direct?.takeIf { it.isNotBlank() }
            ?: collectStrings(root).filterNot { it.contains(".wav") || it.contains(".json") }
                .maxByOrNull { it.length }
            ?: error("Langflow: пустой ответ")
    }

    private fun collectStrings(e: kotlinx.serialization.json.JsonElement): List<String> = when (e) {
        is JsonObject -> e.values.flatMap { collectStrings(it) }
        is JsonArray -> e.flatMap { collectStrings(it) }
        is JsonPrimitive -> listOfNotNull(e.contentOrNull)
        else -> emptyList()
    }
}
