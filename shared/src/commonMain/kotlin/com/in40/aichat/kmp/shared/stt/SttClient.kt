package com.in40.aichat.kmp.shared.stt

import com.in40.aichat.kmp.shared.net.OpenAiClient
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HeadersBuilder
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * OpenAI-совместимый STT (`POST {base}/v1/audio/transcriptions`), WAV 16 кГц моно PCM16.
 * 503 = занятый воркер — ретраи с бэкоффом, как в боевом SttClient.
 */
class SttClient(private val http: HttpClient = OpenAiClient.defaultClient()) {

    /**
     * Распознавание через Langflow STT-flow (langflow2, flow «STT API»):
     * wav грузится в /files/upload/{flowId}, путь передаётся tweak'ом audio_path
     * ноды STTWhisper (у connected-полей твики не работают — поэтому приоритет
     * audio_path зашит в код ноды).
     */
    suspend fun transcribeFlow(langflowUrl: String, apiKey: String, flowId: String, wav: ByteArray,
        tunnel: io.ktor.client.HttpClient? = null,
    ): String {
        val base = langflowUrl.trimEnd('/')
        val client = tunnel ?: http
        val resp = client.post("$base/api/v1/files/upload/$flowId") {
            header("x-api-key", apiKey)
            setBody(io.ktor.client.request.forms.MultiPartFormDataContent(
                io.ktor.client.request.forms.formData {
                    append("file", wav, HeadersBuilder().apply {
                        append(io.ktor.http.HttpHeaders.ContentDisposition, "form-data; filename=\"speech.wav\"")
                        append(io.ktor.http.HttpHeaders.ContentType, "audio/wav")
                    }.build())
                },
            ))
        }
        com.in40.aichat.kmp.shared.util.AppLog.add("STT flow: upload HTTP ${resp.status.value}")
        val up = resp.bodyAsText()
        if (resp.status.value !in 200..299) error("STT upload HTTP ${resp.status.value}: ${up.take(150)}")
        val filePath = kotlinx.serialization.json.Json.parseToJsonElement(up)
            .let { (it as kotlinx.serialization.json.JsonObject)["file_path"]?.toString()?.trim('"') }
            ?: error("STT upload: нет file_path")
        val tweaks = """{"STTWhisper-rY0al":{"audio_path":"$filePath"}}"""
        com.in40.aichat.kmp.shared.util.AppLog.add("STT flow: run $flowId path=$filePath")
        return com.in40.aichat.kmp.shared.net.LangflowClient(http)
            .run(base, apiKey, flowId, "Распознай аудио", "stt", tweaks = tweaks, tunnel = tunnel)
            .trim()
    }

    suspend fun transcribe(sttUrl: String, apiKey: String, wav: ByteArray): String {
        val url = sttUrl.trimEnd('/') + "/v1/audio/transcriptions"
        var attempt = 0
        while (true) {
            attempt++
            val resp = http.post(url) {
                header("Authorization", "Bearer $apiKey")
                setBody(MultiPartFormDataContent(
                    formData {
                        append(
                            "file", wav,
                            Headers.build {
                                append(HttpHeaders.ContentType, "audio/wav")
                                append(HttpHeaders.ContentDisposition,
                                    "form-data; name=\"file\"; filename=\"audio.wav\"")
                            },
                        )
                        append("model", "small")
                        append("language", "ru")
                        append("response_format", "json")
                        append("beam_size", "5")
                        append("vad_filter", "true")
                    }
                ))
            }
            val text = resp.bodyAsText()
            if (resp.status.value == 503 && attempt < 3) {
                delay(500L * attempt)
                continue
            }
            if (resp.status.value >= 400) error("STT HTTP ${resp.status.value}: ${text.take(200)}")
            val obj = runCatching { Json.parseToJsonElement(text).jsonObject }
                .getOrElse { error("STT: ответ не JSON: ${text.take(120)}") }
            return (obj["text"] as? JsonPrimitive)?.contentOrNull
                ?: error("STT: в ответе нет поля text")
        }
    }
}
