package com.in40.aichat.kmp.shared.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Пользовательская автоматизация: детерминированная цепочка шагов поверх
 * существующих инструментов (идея — Anthropic «Building effective agents»:
 * workflow с явными шагами вместо «свободного агента»; LLM только там, где
 * нужен — извлечение смысла и сборка итога).
 *
 * Шаги выполняются по порядку; результат каждого кладётся в именованную
 * переменную {id}, аргументы подставляются шаблонами {param} / {step} /
 * {step.ключ} (рекурсивный поиск ключа в JSON ответа).
 */
data class AutomationPlan(
    val title: String,
    val params: List<AutoParam>,
    val steps: List<AutoStep>,
    /** Чем выполнять llm/dashboard-шаги: "flow" — ИФТ, "model" — внешняя, "active" — цель диалога. */
    val executor: String = "flow",
)

data class AutoParam(val name: String, val label: String, val default: String = "")

sealed interface AutoStep {
    val id: String
    /** Вызов инструмента ToolDispatcher (search_companies / get_client_data / internet_search…). */
    data class Tool(override val id: String, val tool: String, val args: Map<String, String>) : AutoStep
    /** Промежуточный LLM-шаг: текст в контекст (например, выделение slxId из ответа). */
    data class Llm(override val id: String, val prompt: String) : AutoStep
    /** Финальный шаг: модель возвращает JSON дашборда, приложение рендерит HTML. */
    data class Dashboard(override val id: String, val prompt: String) : AutoStep
}

object AutomationCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(plan: AutomationPlan): String = buildString {
        append("""{"title":"""); append(quote(plan.title))
        append(""","executor":"""); append(quote(plan.executor))
        append(""","params":[""")
        append(plan.params.joinToString(",") { """{"name":${quote(it.name)},"label":${quote(it.label)},"default":${quote(it.default)}}""" })
        append("""],"steps":[""")
        append(plan.steps.joinToString(",") { s ->
            when (s) {
                is AutoStep.Tool -> """{"id":${quote(s.id)},"tool":${quote(s.tool)},"args":{""" +
                    s.args.entries.joinToString(",") { (k, v) -> "${quote(k)}:${quote(v)}" } + "}}"
                is AutoStep.Llm -> """{"id":${quote(s.id)},"llm":${quote(s.prompt)}}"""
                is AutoStep.Dashboard -> """{"id":${quote(s.id)},"dashboard":${quote(s.prompt)}}"""
            }
        })
        append("]}")
    }

    fun decode(raw: String): AutomationPlan? = runCatching {
        val o = json.parseToJsonElement(raw).jsonObject
        val title = (o["title"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val params = (o["params"] as? JsonArray ?: JsonArray(emptyList())).map {
            val p = it.jsonObject
            AutoParam(
                name = (p["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                label = (p["label"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                default = (p["default"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            )
        }
        val steps = (o["steps"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull {
            val s = it.jsonObject
            val id = (s["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            when {
                s.containsKey("tool") -> AutoStep.Tool(
                    id,
                    (s["tool"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    (s["args"] as? JsonObject ?: JsonObject(emptyMap()))
                        .mapValues { (_, v) -> (v as? JsonPrimitive)?.contentOrNull.orEmpty() },
                )
                s.containsKey("llm") -> AutoStep.Llm(id, (s["llm"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                s.containsKey("dashboard") -> AutoStep.Dashboard(id, (s["dashboard"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                else -> null
            }
        }
        val executor = (o["executor"] as? JsonPrimitive)?.contentOrNull.orEmpty().ifBlank { "flow" }
        if (title.isBlank() || steps.isEmpty()) null else AutomationPlan(title, params, steps, executor)
    }.getOrNull()

    private fun quote(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}

/**
 * Подстановка шаблонов {name} / {step.key} и извлечение значений из JSON-ответов.
 * {step} — весь ответ целиком; {step.ключ} — первое вхождение ключа где угодно в
 * дереве JSON (API отдают разложенные по-разному обёртки — устойчивый поиск
 * надёжнее жёсткого JSONPath).
 */
object TemplateResolver {
    private val token = Regex("""\{([A-Za-z_][A-Za-z0-9_.]*)\}""")

    /**
     * {name} — из vars; {step.key} — рекурсивное извлечение ключа из JSON-ответа
     * шага ([extract]). Многослойная подстановка (до 3 проходов), чтобы {news}
     * мог содержать {card}.
     */
    fun resolve(template: String, vars: Map<String, String>, extract: (stepJson: String, key: String) -> String?): String {
        var s = template
        repeat(3) {
            val sb = StringBuilder()
            var last = 0
            var changed = false
            for (m in token.findAll(s)) {
                val name = m.groupValues[1]
                val value = vars[name]
                    ?: name.substringBefore('.', "").takeIf { it in vars }?.let { base ->
                        extract(vars.getValue(base), name.substringAfter('.'))
                    }
                if (value != null) {
                    sb.append(s, last, m.range.first).append(value)
                    last = m.range.last + 1
                    changed = true
                }
            }
            s = if (!changed) return s else sb.append(s, last, s.length).toString()
        }
        return s
    }

    fun extract(jsonText: String, key: String): String? = runCatching {
        val root = Json.parseToJsonElement(jsonText)
        findKey(root, key)?.let { el ->
            when (el) {
                is JsonPrimitive -> el.contentOrNull ?: el.content
                else -> el.toString()
            }
        }
    }.getOrNull()

    private fun findKey(el: kotlinx.serialization.json.JsonElement, key: String): kotlinx.serialization.json.JsonElement? {
        when (el) {
            is JsonObject -> {
                el[key]?.let { return it }
                el.values.forEach { findKey(it, key)?.let { f -> return f } }
            }
            is JsonArray -> el.forEach { findKey(it, key)?.let { f -> return f } }
            else -> Unit
        }
        return null
    }
}

/**
 * Дашборд: HTML-шаблон фиксированный (модель не генерирует разметку — только
 * данные по схеме), JS не нужен вовсе: таблица собирается в Kotlin.
 * Схема данных: {"title","kpis":[{"label","value"}],"table":{"headers":[],"rows":[[]]},
 *  "news":[{"title","date","url","snippet"}],"summary"}.
 */
object DashboardHtml {
    fun render(dataJson: String): String? = runCatching {
        val o = Json { ignoreUnknownKeys = true }.parseToJsonElement(dataJson).jsonObject
        val title = o.str("title").orEmpty().ifBlank { "Дашборд" }
        val kpis = (o["kpis"] as? JsonArray)?.map {
            val k = it.jsonObject; (k.str("label") to k.str("value"))
        }.orEmpty()
        val table = o["table"]?.jsonObject
        val headers = (table?.get("headers") as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
        val rows = (table?.get("rows") as? JsonArray)?.map { r ->
            (r.jsonArray).map { it.jsonPrimitive.contentOrNull.orEmpty() }
        }.orEmpty()
        val news = (o["news"] as? JsonArray)?.map {
            val n = it.jsonObject
            Triple(n.str("title").orEmpty(), (n.str("date") ?: "") + (n.str("url")?.let { u -> " — $u" } ?: ""), n.str("snippet").orEmpty())
        }.orEmpty()
        val summary = o.str("summary").orEmpty()

        buildString {
            append("<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>")
            append("<style>")
            append("body{font-family:system-ui,sans-serif;margin:0;background:#f4f6fa;color:#1a1a2e}")
            append(".wrap{max-width:760px;margin:0 auto;padding:16px}")
            append("h1{font-size:22px;color:#003d7a}.card{background:#fff;border-radius:12px;padding:14px;margin:10px 0;box-shadow:0 1px 4px rgba(0,0,0,.08)}")
            append(".kpis{display:flex;flex-wrap:wrap;gap:10px}.kpi{flex:1 1 30%;min-width:120px;background:#fff;border-left:4px solid #1e88e5;border-radius:8px;padding:10px}")
            append(".kpi b{display:block;font-size:18px;color:#003d7a}.kpi span{font-size:12px;color:#666}")
            append("table{border-collapse:collapse;width:100%;font-size:13px}th,td{border:1px solid #dde3ec;padding:6px 8px;text-align:left}th{background:#eef3fa}")
            append(".news .n{border-bottom:1px solid #eee;padding:8px 0}.news .n:last-child{border:none}")
            append(".news .t{font-weight:600}.news .d{font-size:12px;color:#666}.news .s{font-size:13px;color:#333}")
            append(".sum{white-space:pre-wrap;font-size:14px}</style></head><body><div class='wrap'>")
            append("<h1>").append(esc(title)).append("</h1>")
            if (kpis.isNotEmpty()) {
                append("<div class='kpis'>")
                kpis.forEach { (l, v) -> append("<div class='kpi'><b>").append(esc(v ?: "")).append("</b><span>").append(esc(l ?: "")).append("</span></div>") }
                append("</div>")
            }
            if (headers.isNotEmpty() && rows.isNotEmpty()) {
                append("<div class='card'><table><tr>")
                headers.forEach { append("<th>").append(esc(it)).append("</th>") }
                append("</tr>")
                rows.forEach { r -> append("<tr>"); r.forEach { append("<td>").append(esc(it)).append("</td>") }; append("</tr>") }
                append("</table></div>")
            }
            if (news.isNotEmpty()) {
                append("<div class='card news'>")
                news.forEach { (t, d, s) ->
                    append("<div class='n'><div class='t'>").append(esc(t)).append("</div>")
                    append("<div class='d'>").append(esc(d)).append("</div>")
                    if (s.isNotBlank()) append("<div class='s'>").append(esc(s)).append("</div>")
                    append("</div>")
                }
                append("</div>")
            }
            if (summary.isNotBlank()) append("<div class='card sum'>").append(esc(summary)).append("</div>")
            append("</div></body></html>")
        }
    }.getOrNull()

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun esc(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
