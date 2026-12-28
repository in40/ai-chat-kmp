package com.in40.aichat.kmp.shared.tools

import com.in40.aichat.kmp.shared.net.ToolCall
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Единый «починитель» вызовов инструментов: и внешние модели (особенно резервная
 * 122b), и ИФТ-флоу печатают вызовы десятком форм — OpenAI-вложенная
 * {id,type,function:{name,arguments}}, одиночная {name,arguments}, массивы
 * calls/tool_calls, markdown-ограждение ```json, двойной JSON-в-строке,
 * теги <tool_call> и битая форма флоу {"имя"}\n{"арг":…}.
 * [parse] приводит всё к [ToolCall]; [strip] вырезает блок вызова из
 * текста ответа, чтобы пользователь никогда не видел голый JSON.
 */
object ToolCallRepair {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(text: String): List<ToolCall> = runCatching { parseInner(text) }.getOrDefault(emptyList())

    private fun parseInner(text: String): List<ToolCall> {
        var t = text.trim()
            .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        Regex("<tool_call>(.*?)</tool_call>", RegexOption.DOT_MATCHES_ALL)
            .find(t)?.let { t = it.groupValues[1].trim() }
        if (t.startsWith("\"")) t = json.parseToJsonElement(t).jsonPrimitive.content.trim()
        // Битая форма флоу: {"имя"}\n{"арг":"…"} — два фрагмента вместо одного JSON.
        Regex("""\{\s*"([A-Za-z_][A-Za-z0-9_]*)"\s*\}\s*(\{.*\})""", RegexOption.DOT_MATCHES_ALL)
            .find(t)?.let { m ->
                return listOf(ToolCall(randomId(), m.groupValues[1], m.groupValues[2]))
            }
        val start = t.indexOf('{')
        val stop = t.lastIndexOf('}')
        if (start < 0 || stop <= start) return emptyList()
        var o = json.parseToJsonElement(t.substring(start, stop + 1)).jsonObject
        (o["function"] as? JsonObject)?.let { o = it }
        val arr = (o["calls"] ?: o["tool_calls"]) as? JsonArray
        return if (arr != null) {
            arr.mapNotNull { e ->
                val c = e as? JsonObject ?: return@mapNotNull null
                // OpenAI-форма вложенная: {"id","type","function":{…}}
                val c0 = (c["function"] as? JsonObject) ?: c
                val n = (c0["name"] ?: c0["tool"])?.jsonPrimitive?.contentOrNull.orEmpty()
                if (n.isBlank()) return@mapNotNull null
                ToolCall(idOf(c), n, argsOf(c0))
            }
        } else {
            val n = (o["name"] ?: o["tools"] ?: o["tool"])?.jsonPrimitive?.contentOrNull
            if (n.isNullOrBlank()) emptyList() else listOf(ToolCall(idOf(o), n, argsOf(o)))
        }
    }

    /** Если ответ — (или содержит) блок вызова, вырезать его из показываемого текста. */
    fun strip(text: String): String = runCatching {
        if (parse(text).isEmpty()) return text
        val key = text.indexOf("\"tool_calls\"").takeIf { it >= 0 }
            ?: text.indexOf("\"name\"").takeIf { it >= 0 } ?: return text
        val a = text.lastIndexOf('{', key).coerceAtLeast(0)
        val b = text.lastIndexOf('}')
        if (b <= a) return text
        text.removeRange(a, b + 1)
            .replace("```json", "").replace("```", "").trim()
    }.getOrDefault(text)

    private fun argsOf(o: JsonObject): String =
        (o["arguments"] ?: o["args"])?.let { a ->
            if (a is JsonPrimitive && a.isString) a.content else a.toString()
        } ?: "{}"

    private fun idOf(o: JsonObject): String =
        (o["call_id"] ?: o["id"])?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: randomId()

    private fun randomId(): String =
        kotlinx.datetime.Clock.System.now().toEpochMilliseconds().toString(16) +
            (kotlin.random.Random.nextInt(0xFFFF)).toString(16)
}
