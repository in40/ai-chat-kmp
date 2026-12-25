package com.in40.aichat.kmp.shared.tools

import com.in40.aichat.kmp.shared.epa.EpaClient
import com.in40.aichat.kmp.shared.settings.SettingsDefaults
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Маршрутизация вызовов инструментов: epa_* — локально через EpaClient (тоннель MAM),
 * остальные — MCP.
 */
class ToolDispatcher(
    private val mcp: McpToolClient,
    private val epa: EpaClient,
    private val epaApi: String = SettingsDefaults.EPA_API,
    private val epaSearchUrl: String = SettingsDefaults.EPA_SEARCH,
    private val defaultSlx: String = SettingsDefaults.EPA_SLX,
    /** Автоматизации как инструменты: имя → результат; null — не наша. */
    private val automationCall: (suspend (name: String, argumentsJson: String) -> String?)? = null,
) {

    /** Источники текущего запроса (API/инструменты/интернет) — показываются под ответом. */
    val sources = mutableListOf<String>()

    suspend fun execute(name: String, argumentsJson: String): String = when {
        name.startsWith(AUTO_PREFIX) ->
            automationCall?.invoke(name, argumentsJson) ?: "Автоматизация $name недоступна"
        else -> executeKnown(name, argumentsJson)
    }

    private suspend fun executeKnown(name: String, argumentsJson: String): String {
        val out = when (name) {
            TOOL_EPA_CLIENT -> epaClientInfo(argumentsJson)
            TOOL_EPA_SEARCH -> epaSearch(argumentsJson)
            TOOL_DATE -> com.in40.aichat.kmp.shared.net.nowLine() // боевой DateTool — локально, не MCP
            TOOL_NEWS_DIGEST -> newsDigest(argumentsJson)
            else -> mcp.execute(name, argumentsJson)
        }
        recordSource(name, argumentsJson, out)
        return out
    }

    private val urlRe = Regex("""https?://[^\s"'<>)\]]+""")

    /** Одна строка на вызов; для поиска — URL результатов отдельными строками. */
    private fun recordSource(name: String, argumentsJson: String, out: String) {
        if (name == TOOL_DATE) return
        val q = arg(argumentsJson, "query") ?: arg(argumentsJson, "slxId") ?: ""
        val line = when (name) {
            TOOL_EPA_CLIENT -> "EPA API · карточка клиента $q"
            TOOL_EPA_SEARCH -> if (out.startsWith("search_companies: по"))
                "EPA API · поиск «$q» — ничего не найдено" else "EPA API · поиск компаний «$q»"
            else -> {
                val urls = urlRe.findAll(out).map { it.value }.distinct().take(6).toList()
                if (urls.isNotEmpty())
                    ("Интернет · «$q»".ifBlank { "Интернет-поиск" }) + "\n" + urls.joinToString("\n")
                else "Инструмент · $name" + (if (q.isNotBlank()) " «$q»" else "")
            }
        }
        if (line !in sources) sources += line
    }

    fun sourcesMd(): String =
        if (sources.isEmpty()) "" else "\n\n[[ИСТОЧНИКИ]]\n" + sources.joinToString("\n") { "- $it" }

    private val http by lazy { com.in40.aichat.kmp.shared.net.OpenAiClient.defaultClient() }
    private val digestUrlRe = Regex("""https?://[^\s"'<>)\]]+""")

    /**
     * Дайджест-сырьё: поиск + текст самих найденных страниц (readability-лайт:
     * режем служебные теги, берём первые ~2500 симв.). Нечитаемые страницы
     * помечаются, а не валят весь шаг.
     */
    private suspend fun newsDigest(argumentsJson: String): String {
        val q = arg(argumentsJson, "query") ?: return "news_digest: не указан query"
        val count = arg(argumentsJson, "count")?.toIntOrNull()?.coerceIn(1, 6) ?: 4
        val search = mcp.search(q, count + 2)
        val urls = digestUrlRe.findAll(search).map { it.value }
            .filter { !it.contains("google.") && !it.contains("yandex.") }.distinct().take(count).toList()
        if (urls.isEmpty()) return "news_digest: по запросу «$q» ничего не найдено"
        val parts = urls.map { url ->
            val text = runCatching { fetchText(url) }.getOrNull().orEmpty()
            "## $url\n" + if (text.isBlank()) "(страницу не удалось прочитать)" else text
        }
        return parts.joinToString("\n\n")
    }

    private suspend fun fetchText(url: String): String {
        val html = http.get(url) { header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64)") }.bodyAsText()
        return html
            .replace(Regex("(?is)<(script|style|noscript|svg|nav|header|footer|form)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?is)<(br|/p|/div|/li|/h[1-6])[^>]*>"), "\n")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&amp;", "&")
            .replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("[ \t]+"), " ").replace(Regex("\n{2,}"), "\n")
            .trim().take(2500)
    }

    private suspend fun epaClientInfo(argumentsJson: String): String {
        val slx = arg(argumentsJson, "slxId") ?: defaultSlx
        val (code, text) = epa.callApi(cardUrl(epaApi, slx))
        return if (code in 200..299) text else "EPA HTTP $code: ${text.take(200)}"
    }

    private suspend fun epaSearch(argumentsJson: String): String {
        val q = arg(argumentsJson, "query") ?: arg(argumentsJson, "searchText")
        if (q.isNullOrBlank()) return "search_companies: не указан query"
        // Боевой контракт: шаблон {q} + Bearer Jwt (греем карточкой клиента).
        val (code, text) = epa.companySearch(epaSearchUrl, q, warmUrl = cardUrl(epaApi, defaultSlx))
        if (code !in 200..299) return "EPA HTTP $code: ${text.take(200)}"
        // match-all отдаёт страницу Spring {content:[…],totalElements,…} — оставляем только content.
        val page = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(text) }
            .getOrNull() as? kotlinx.serialization.json.JsonObject
        val content = page?.get("content") as? kotlinx.serialization.json.JsonArray
        return when {
            content == null -> text
            content.isEmpty() -> "search_companies: по запросу «$q» ничего не найдено"
            else -> content.toString()
        }
    }

    /** Боевая подстановка: шаблон {id} в приоритете, иначе значение параметра slxid=. */
    private fun cardUrl(template: String, slx: String): String = when {
        template.contains("{id}") -> template.replace("{id}", slx)
        Regex("([?&]slxid=)[^&]*").containsMatchIn(template) ->
            Regex("([?&]slxid=)[^&]*").replace(template) { it.groupValues[1] + slx }
        else -> "$template?slxid=$slx&vtb_orgid=0"
    }

    private fun arg(jsonStr: String, key: String): String? =
        runCatching {
            val obj: JsonObject = Json.parseToJsonElement(jsonStr).jsonObject
            (obj[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
        }.getOrNull()

    companion object {
        const val AUTO_PREFIX = "run_automation_"
        const val TOOL_DATE = "get_current_datetime"
        const val TOOL_EPA_CLIENT = "get_client_data"
        const val TOOL_EPA_SEARCH = "search_companies"
        const val TOOL_NEWS_DIGEST = "news_digest"
    }
}
