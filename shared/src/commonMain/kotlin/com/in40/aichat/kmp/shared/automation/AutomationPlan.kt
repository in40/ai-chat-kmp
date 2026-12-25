package com.in40.aichat.kmp.shared.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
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

data class AutoSection(val title: String, val from: String)

sealed interface AutoStep {
    val id: String
    /** Вызов инструмента ToolDispatcher (search_companies / get_client_data / internet_search…). */
    data class Tool(override val id: String, val tool: String, val args: Map<String, String>) : AutoStep
    /** Промежуточный LLM-шаг: текст в контекст (например, выделение slxId из ответа). */
    data class Llm(override val id: String, val prompt: String) : AutoStep
    /**
     * Финальный шаг — дашборд. Данные в секции раскладывает ПРИЛОЖЕНИЕ
     * (детерминированно, по явным ссылкам {step}/{step.ключ}); модель опционально
     * пишет только краткий вывод (summary). Модель не решает, что куда класть.
     */
    data class Dashboard(
        override val id: String,
        val sections: List<AutoSection>,
        val summary: String = "",
    ) : AutoStep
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
                is AutoStep.Dashboard -> """{"id":${quote(s.id)},"dashboard":{"sections":[""" +
                    s.sections.joinToString(",") { """{"title":${quote(it.title)},"from":${quote(it.from)}}""" } +
                    """],"summary":${quote(s.summary)}}}"""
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
                s.containsKey("dashboard") -> {
                    val d = s["dashboard"]
                    if (d is JsonObject) {
                        val sections = (d["sections"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { e ->
                            val so = e as? JsonObject ?: return@mapNotNull null
                            AutoSection(
                                (so["title"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                                (so["from"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            )
                        }
                        AutoStep.Dashboard(id, sections, (d["summary"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                    } else {
                        // старая строковая форма → одна секция со всем шагом целиком
                        AutoStep.Dashboard(id, listOf(AutoSection("Данные", "{id}".replace("id", id))))
                    }
                }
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
    private val token = Regex("""\{([A-Za-z_][A-Za-z0-9_.|]*)\}""")

    /**
     * {name} — из vars; {step.key} — рекурсивное извлечение ключа из JSON-ответа
     * шага ([extract]). Многослойная подстановка (до 3 проходов), чтобы {news}
     * мог содержать {card}.
     */
    private fun resolveOne(ref: String, vars: Map<String, String>, extract: (String, String) -> String?): String? =
        vars[ref]
            ?: ref.substringBefore('.', "").takeIf { it in vars }?.let { base -> extract(vars.getValue(base), ref.substringAfter('.')) }

    fun resolve(template: String, vars: Map<String, String>, extract: (stepJson: String, key: String) -> String?): String {
        var s = template
        repeat(3) {
            val sb = StringBuilder()
            var last = 0
            var changed = false
            for (m in token.findAll(s)) {
                val expr = m.groupValues[1]
                val primary = expr.substringBefore('|')
                val fallback = expr.substringAfter('|', "").takeIf { '|' in expr }
                val value = resolveOne(primary, vars, extract)
                    ?: fallback?.let { resolveOne(it, vars, extract) ?: it }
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
        val root = unwrapJsonText(jsonStrict.parseToJsonElement(jsonText))
        findKey(root, key)?.let { el ->
            val v = unwrapJsonText(el)
            when (v) {
                is JsonPrimitive -> v.contentOrNull ?: v.content
                else -> v.toString()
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
private val jsonStrict = Json { isLenient = true; ignoreUnknownKeys = true }

/**
 * Разворачивает двойное кодирование: MCP/флоу иногда отдают JSON строкой внутри JSON
 * («{…}» как JsonPrimitive). Возвращает элемент не глубже 3 проходов.
 */
internal fun unwrapJsonText(el: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement {
    var cur = el
    repeat(3) {
        val t = (cur as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (t.isEmpty() || (t[0] != '{' && t[0] != '[')) return cur
        cur = runCatching { jsonStrict.parseToJsonElement(t) }.getOrNull() ?: return cur
    }
    return cur
}

object DashboardHtml {
    /** Секция: заголовок + значение (JSON-массив/объект/произвольный текст). */
    fun render(title: String, sections: List<Pair<String, String>>, summary: String): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>")
        append("<style>")
        append("body{font-family:system-ui,sans-serif;margin:0;background:#f4f6fa;color:#1a1a2e}")
        append(".wrap{max-width:760px;margin:0 auto;padding:16px}")
        append("h1{font-size:22px;color:#003d7a}h2{font-size:15px;color:#003d7a;margin:0 0 8px}")
        append(".card{background:#fff;border-radius:12px;padding:14px;margin:10px 0;box-shadow:0 1px 4px rgba(0,0,0,.08)}")
        append("table{border-collapse:collapse;width:100%;font-size:13px}th,td{border:1px solid #dde3ec;padding:6px 8px;text-align:left;vertical-align:top}th{background:#eef3fa}")
        append("pre{white-space:pre-wrap;word-break:break-word;font-size:12px;margin:0}")
        append(".sum{border-left:4px solid #1e88e5}")
        append("a{color:#1565c0}")
        append("</style></head><body><div class='wrap'>")
        append("<h1>").append(esc(title)).append("</h1>")
        for ((secTitle, raw) in sections) {
            append("<div class='card'><h2>").append(esc(secTitle)).append("</h2>")
            append(renderValue(raw))
            append("</div>")
        }
        if (summary.isNotBlank()) append("<div class='card sum'><h2>Вывод</h2><pre>").append(linkify(summary)).append("</pre></div>")
        append("</div></body></html>")
    }

    /** Markdown-версия дашборда для вставки в чат: списки, ссылки, ключ:значение. */
    fun renderMarkdown(title: String, sections: List<Pair<String, String>>, summary: String): String = buildString {
        append("**").append(title).append("**\n")
        for ((t, raw) in sections) {
            append("\n## ").append(t).append("\n")
            val el = runCatching { jsonStrict.parseToJsonElement(raw.trim()) }.getOrNull()?.let { unwrapJsonText(it) }
            when (el) {
                is JsonArray -> el.take(50).forEach { e ->
                    val o = e as? JsonObject
                    val ti = o?.let { (it["title"] as? JsonPrimitive)?.contentOrNull }
                    val u = o?.let { (it["url"] as? JsonPrimitive)?.contentOrNull }
                    when {
                        ti != null && u != null -> append("- [").append(ti).append("](").append(u).append(")\n")
                        o != null -> append("- ").append(
                            o.entries.joinToString("; ") { (k, v) -> "$k: ${plain(v)}" }.take(300)
                        ).append("\n")
                        else -> append("- ").append(plain(e)).append("\n")
                    }
                }
                is JsonObject -> el.forEach { (k, v) ->
                    append("- **").append(k).append("**: ").append(cut(plain(v))).append("\n")
                }
                // Markdown-сводка модели (заголовки/жирный) — целиком; cut режет только сырые дампы.
                else -> append(if (raw.contains("###") || raw.contains("**") || raw.contains("](")) raw else cut(raw)).append("\n")
            }
        }
        if (summary.isNotBlank()) append("\n## Вывод\n").append(summary).append("\n")
    }

    private fun renderValue(raw: String): String {
        val el = runCatching {
            jsonStrict.parseToJsonElement(raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        }.getOrNull()?.let { unwrapJsonText(it) } ?: return "<pre>" + linkify(cut(raw)) + "</pre>"
        return cell(el)
    }

    /** Рекурсивный рендер: вложенные объекты/массивы — вложенными таблицами, не сырым JSON. */
    private fun cell(v: kotlinx.serialization.json.JsonElement): String = when (v) {
        is JsonObject -> {
            if (v.isEmpty()) "<span style='color:#888'>—</span>" else {
                // Новости {title,url} → кликабельный заголовок, остальное — подписями.
                val title = (v["title"] as? JsonPrimitive)?.contentOrNull
                val url = (v["url"] as? JsonPrimitive)?.contentOrNull
                if (title != null && url != null && url.startsWith("http")) {
                    buildString {
                        append("<a href='").append(esc(url)).append("' style='font-weight:600'>")
                            .append(esc(cut(title))).append("</a>")
                        v.forEach { (k, e) ->
                            if (k != "title" && k != "url")
                                append("<div style='font-size:12px;margin-top:2px'>")
                                    .append(linkify(cut(plain(e)))).append("</div>")
                        }
                    }
                } else {
                    buildString {
                        append("<table>")
                        v.forEach { (k, e) ->
                            append("<tr><th>").append(esc(k)).append("</th><td>").append(cell(e)).append("</td></tr>")
                        }
                        append("</table>")
                    }
                }
            }
        }
        is JsonArray -> {
            if (v.isEmpty()) "<span style='color:#888'>—</span>" else {
                val objs = v.mapNotNull { it as? JsonObject }
                if (objs.isNotEmpty() && objs.size == v.size &&
                    objs.all { (it["title"] as? JsonPrimitive)?.contentOrNull != null &&
                        (it["url"] as? JsonPrimitive)?.contentOrNull?.startsWith("http") == true }
                ) {
                    // Новости: список «заголовок-ссылка + описание», без технической колонки url.
                    objs.take(50).joinToString("<hr style='border:none;border-top:1px solid #e3e8f0;margin:8px 0'>") { o ->
                        cell(o)
                    }
                } else if (objs.size == v.size) {
                    val headers = objs.flatMap { it.keys }.distinct().take(8)
                    buildString {
                        append("<table><tr>")
                        headers.forEach { append("<th>").append(esc(it)).append("</th>") }
                        append("</tr>")
                        objs.take(50).forEach { o ->
                            append("<tr>")
                            headers.forEach { h -> append("<td>").append(cell(o[h] ?: JsonNull)).append("</td>") }
                            append("</tr>")
                        }
                        append("</table>")
                    }
                } else {
                    buildString {
                        append("<table>")
                        v.take(50).forEach { append("<tr><td>").append(cell(it)).append("</td></tr>") }
                        append("</table>")
                    }
                }
            }
        }
        else -> linkify(cut(plain(v)))
    }

    private val urlRe = Regex("""https?://[^\s"'<>()]+""")

    /** Любой http(s)-URL внутри текста → кликабельная ссылка. */
    private fun linkify(text: String): String {
        if (!text.contains("http")) return "<span style='word-break:break-word'>" + esc(text) + "</span>"
        return buildString {
            append("<span style='word-break:break-word'>")
            var last = 0
            for (m in urlRe.findAll(text)) {
                append(esc(text.substring(last, m.range.first)))
                append("<a href='").append(esc(m.value)).append("'>")
                    .append(esc(m.value.take(70))).append(if (m.value.length > 70) "…" else "").append("</a>")
                last = m.range.last + 1
            }
            append(esc(text.substring(last)))
            append("</span>")
        }
    }

    private fun plain(v: kotlinx.serialization.json.JsonElement?): String = when (v) {
        null, JsonNull -> ""
        is JsonPrimitive -> v.contentOrNull ?: v.content
        else -> v.toString()
    }

    private fun cut(s: String): String = if (s.length > 400) s.take(400) + "…" else s

    private fun esc(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
