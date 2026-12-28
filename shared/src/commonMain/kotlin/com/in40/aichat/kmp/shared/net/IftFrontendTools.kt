package com.in40.aichat.kmp.shared.net

import com.in40.aichat.kmp.shared.tools.ToolDispatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

/**
 * Frontend Tools поверх ИФТ-флоу — порт боевого IftFrontendTools:
 * шаг 1: `input_value` = JSON `{"q": вопрос, "tools": [схемы OpenAI]}`; флоу
 * отвечает текстом либо `{"type":"tool_call","calls":[...]}`. Шаг 2: инструменты
 * исполняются здесь, результат уходит как `{"tool_results":[...]}`. Цикл ≤5 раундов.
 */
class IftFrontendTools(
    private val langflow: LangflowClient,
    private val dispatcher: ToolDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Возвращает финальный текст ответа флоу. onStatus — показывать в статус-строке. */
    suspend fun run(
        url: String, apiKey: String, flowId: String, session: String,
        question: String, toolDefs: List<ToolDef>, onStatus: (String) -> Unit,
        files: List<ChatFile> = emptyList(),
        tunnel: io.ktor.client.HttpClient? = null,
        /**
         * Системный промпт. Для ноды Frontend Tools LLM маркер SYS: не действует —
         * system передаётся сообщением role=system внутри messages (контракт, п. «messages»);
         * при пустом — прежний упрощённый формат {q}/{tool_results}.
         */
        system: String = "",
    ): String {
        val toolsJson = buildJsonArray {
            toolDefs.forEach { t ->
                add(buildJsonObject {
                    put("type", "function")
                    put("function", buildJsonObject {
                        put("name", t.name)
                        put("description", t.description)
                        put("parameters", json.parseToJsonElement(t.parametersJson))
                    })
                })
            }
        }
        val userQ = nowLine() + "\n\n" + question
        // Полная цепочка сообщений (OpenAI-формат) — только когда нужен system.
        val chain = buildJsonArray {
            if (system.isNotBlank()) add(buildJsonObject {
                put("role", "system"); put("content", system)
            })
            add(buildJsonObject { put("role", "user"); put("content", userQ) })
        }.toMutableList()
        var inputValue = (if (system.isNotBlank())
            buildJsonObject { put("messages", JsonArray(chain)); put("tools", toolsJson) }
        else buildJsonObject { put("q", userQ); put("tools", toolsJson) }
        ).toString()
        repeat(MAX_ROUNDS) {
            var text = langflow.run(url, apiKey, flowId, inputValue, session, files, tunnel)
            // Контракт v1, п.3: пустой text при «thinking» — один повтор запроса.
            if (text.isBlank()) {
                com.in40.aichat.kmp.shared.util.AppLog.add("ИФТ: пустой text (reasoning?), повтор")
                text = langflow.run(url, apiKey, flowId, inputValue, session, files, tunnel)
            }
            com.in40.aichat.kmp.shared.util.AppLog.add("ИФТ ответ ← ${text.take(300)}")
            val calls = parseToolCalls(text) ?: return text
            val outputs = calls.map { c ->
                onStatus("Инструмент: ${c.name}…")
                c to runCatching { dispatcher.execute(c.name, c.arguments) }
                    .getOrElse { e -> "Ошибка инструмента ${c.name}: ${e.message}" }
            }
            val results = buildJsonArray {
                outputs.forEach { (c, output) ->
                    add(buildJsonObject {
                        put("call_id", c.callId)
                        put("name", c.name)
                        put("arguments", c.arguments)
                        put("output", output)
                    })
                }
            }
            // Контракт v1: tools передаются в КАЖДОМ запросе цикла, иначе флоу
            // «забывает» инструменты и отвечает текстом «я не могу».
            inputValue = if (system.isNotBlank()) {
                chain.add(buildJsonObject {
                    put("role", "assistant"); put("content", kotlinx.serialization.json.JsonNull)
                    put("tool_calls", buildJsonArray {
                        calls.forEach { c -> add(buildJsonObject {
                            put("id", c.callId); put("type", "function")
                            put("function", buildJsonObject {
                                put("name", c.name); put("arguments", c.arguments)
                            })
                        }) }
                    })
                })
                outputs.forEach { (c, output) ->
                    chain.add(buildJsonObject {
                        put("role", "tool"); put("tool_call_id", c.callId); put("content", output)
                    })
                }
                buildJsonObject { put("messages", JsonArray(chain)); put("tools", toolsJson) }
            } else {
                buildJsonObject { put("tool_results", results); put("tools", toolsJson) }
            }.toString()
            onStatus("Флоу думает…")
        }
        return "Слишком много вызовов инструментов (>$MAX_ROUNDS)"
    }

    /**
     * Ответ флоу — вызов инструментов? Null, если это обычный текст.
     * Формы: markdown-обёртка, `"…"`-двойной JSON, `<tool_call>{…}</tool_call>`,
     * обёртка `{function:{…}}`, массив `calls`/`tool_calls`, одиночный
     * `{name|tools, arguments}` и битая форма `{"имя"}\n{"арг":"…"}`.
     */
    private fun parseToolCalls(text: String): List<FlowToolCall>? = runCatching {
        var t = text.trim()
            .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        Regex("<tool_call>(.*?)</tool_call>", RegexOption.DOT_MATCHES_ALL)
            .find(t)?.let { t = it.groupValues[1].trim() }
        if (t.startsWith("\"")) t = json.parseToJsonElement(t).jsonPrimitive.content.trim()
        // Битая форма флоу: {"имя"}\n{"арг":"…"} — два фрагмента вместо одного JSON.
        Regex("""\{\s*"([A-Za-z_][A-Za-z0-9_]*)"\s*\}\s*(\{.*\})""", RegexOption.DOT_MATCHES_ALL)
            .find(t)?.let { m ->
                return listOf(FlowToolCall(randomId(), m.groupValues[1], m.groupValues[2]))
            }
        val start = t.indexOf('{')
        val stop = t.lastIndexOf('}')
        if (start < 0 || stop <= start) return null
        var o = json.parseToJsonElement(t.substring(start, stop + 1)).jsonObject
        (o["function"] as? JsonObject)?.let { o = it }
        val arr = (o["calls"] ?: o["tool_calls"]) as? JsonArray
        if (arr != null) {
            arr.mapNotNull { e ->
                val c = e as? JsonObject ?: return@mapNotNull null
                // OpenAI-форма вложенная: {"id","type","function":{"name","arguments"}} —
                // без разворота массив не распознавался и уезжал в ответ голым JSON.
                val c0 = (c["function"] as? JsonObject) ?: c
                val n = (c0["name"] ?: c0["tool"])?.jsonPrimitive?.contentOrNull.orEmpty()
                if (n.isBlank()) return@mapNotNull null
                FlowToolCall(idOf(c), n, argsOf(c0))
            }.takeIf { it.isNotEmpty() }
        } else {
            val n = (o["name"] ?: o["tools"] ?: o["tool"])?.jsonPrimitive?.contentOrNull
            if (n.isNullOrBlank()) return null
            listOf(FlowToolCall(idOf(o), n, argsOf(o)))
        }
    }.getOrNull()

    private fun argsOf(o: JsonObject): String =
        (o["arguments"] ?: o["args"])?.let { a -> if (a is JsonPrimitive && a.isString) a.content else a.toString() } ?: "{}"

    private fun idOf(o: JsonObject): String =
        (o["call_id"] ?: o["id"])?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: randomId()

    private fun randomId(): String =
        kotlinx.datetime.Clock.System.now().toEpochMilliseconds().toString(16) +
            (kotlin.random.Random.nextInt(0xFFFF)).toString(16)

    private data class FlowToolCall(val callId: String, val name: String, val arguments: String)

    private companion object { const val MAX_ROUNDS = 5 }
}

/** «Сегодня: пятница, 21 ноября 2025, 14:30» — как боевой DateTool.nowLine (ru). */
fun nowLine(): String {
    val days = listOf("понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье")
    val months = listOf("января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря")
    val now = kotlinx.datetime.Clock.System.now()
        .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
    val dow = days[now.dayOfWeek.ordinal]
    return "Сегодня: $dow, ${now.dayOfMonth} ${months[now.monthNumber - 1]}, ${now.year}, " +
        "%02d:%02d".format(now.hour, now.minute)
}
