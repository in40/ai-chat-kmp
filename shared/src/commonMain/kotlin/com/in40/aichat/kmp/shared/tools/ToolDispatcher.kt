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
    /** LLM для внутренних нужд инструментов (извлечение компаний из новостей). */
    private val llmCall: (suspend (sys: String, prompt: String) -> String)? = null,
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
            TOOL_TOP_CLIENTS -> topClients(argumentsJson)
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
    private val NEWS_HOSTS = listOf(
        "rbc.ru", "ria.ru", "tass.ru", "vedomosti.ru", "kommersant.ru", "interfax.ru",
        "iz.ru", "gazeta.ru", "1prime.ru", "banki.ru", "forbes.ru", "ved", "expert.ru",
        "aif.ru", "mk.ru", "lenta.ru", "rspp.ru", "government.ru",
        "finam.ru", "tbank.ru", "vedomosti.ru", "rbc.ru",
    ) + listOf()

    private val digestUrlRe = Regex("""https?://[^\s"'<>)\]]+""")

    /**
     * Дайджест-сырьё: поиск + текст самих найденных страниц (readability-лайт:
     * режем служебные теги, берём первые ~2500 симв.). Нечитаемые страницы
     * помечаются, а не валят весь шаг.
     */
    private suspend fun newsDigest(argumentsJson: String): String {
        val q = arg(argumentsJson, "query") ?: return "news_digest: не указан query"
        val count = arg(argumentsJson, "count")?.toIntOrNull()?.coerceIn(1, 6) ?: 4
        return digestText(q, count)
    }

    /** Поиск + чтение страниц: «## url\nтекст» на каждую; ошибки помечены, не валят шаг. */
    private suspend fun digestText(q: String, count: Int): String {
        val search = runCatching { mcp.search(q, count + 2) }
            .getOrElse { return "поиск недоступен: ${it.message?.take(80)}" }
        val urls = digestUrlRe.findAll(search).map { it.value }
            .filter { !it.contains("google.") && !it.contains("yandex.") }.distinct().take(count).toList()
        if (urls.isEmpty()) return "news_digest: по запросу «$q» ничего не найдено"
        val parts = urls.map { url ->
            val text = runCatching { fetchText(url) }.getOrNull().orEmpty()
            "## $url\n" + if (text.isBlank()) "(страницу не удалось прочитать)" else text
        }
        return parts.joinToString("\n\n")
    }

    /** Статья vs лента: без тег-страниц и разделов «все новости», с длинным слагом/датой в URL. */
    private fun isArticleUrl(u: String): Boolean {
        val bad = listOf("tag", "companynews", "sberpress", "investor-relations", "/all", "/news$", "press-center")
        if (bad.any { u.contains(it, true) }) return false
        val last = u.substringAfterLast('/').substringBefore('?')
        return last.length > 12 || Regex("/\\d{6,8}/").containsMatchIn(u)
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

    /**
     * TOP-N «кто на слуху»: новости за сутки → модель выделяет компании →
     * EPA-поиск каждой → карточка клиента. Возвращает JSON-массив со всеми данными.
     */
    private suspend fun topClients(argumentsJson: String): String {
        val n = arg(argumentsJson, "count")?.toIntOrNull()?.coerceIn(1, 10) ?: 5
        val warns = mutableListOf<String>()
        val feed = runCatching { mcp.search("новости компаний России за последние 24 часа", 10) }
            .getOrElse { ew -> warns += "Поиск новостей недоступен: ${ew.message?.take(60)}"; "" }
        if (feed.isBlank()) return "[{\"warnings\":" + jsonStr(warns.joinToString("; ")) + "}]"
        val candidates = extractCompanies(feed, n * 2)
        if (candidates.isEmpty()) return "[{\"warnings\":" + jsonStr("Компании в новостях не найдены") + "}]"
        val out = StringBuilder("[")
        var kept = 0
        for (name in candidates) {
            if (kept >= n) break
            val clean = name.replace(Regex("^(ПАО|ОАО|АО|ПАО)\\s*"), "").trim().trim('«', '»')
            // Персональный контекст: сниппеты поисковой выдачи, но только деловые/новостные
            // домены — иначе топ выигрывают корпоративные сайты с рекламой (ЭвоКарго-кейс).
            val raw = runCatching { mcp.search("\"$clean\" новости", 6) }.getOrNull().orEmpty()
            // только статьи: тег-страницы/ленты («последние новости Сбербанк») — мусор,
            // на них модель честно пишет «упоминаний нет», и компания зря ест место в TOP.
            val urls = digestUrlRe.findAll(raw).map { it.value }
                .filter { u -> NEWS_HOSTS.any { h -> u.contains(h) } && isArticleUrl(u) }
                .distinct().take(2).toList()
            if (urls.isEmpty()) {
                warns += "«$name»: статей в новостных СМИ нет — не включена"
                continue
            }
            val pages = urls.mapNotNull { u ->
                runCatching { fetchText(u) }.getOrNull()
                    ?.takeIf { it.isNotBlank() && it.length > 200 && it.contains(clean, true) }
                    ?.let { "## $u\n$it" }
            }
            if (pages.isEmpty()) {
                warns += "«$name»: статьи не читаются или без упоминания компании — не включена"
                continue
            }
            val cnews = pages.joinToString("\n").take(2500)
            val search = runCatching { epaSearch("""{"query":"${clean.replace("\"", "")}"}""") }
                .getOrElse { ew -> "EPA недоступен: ${ew.message?.take(60)}" }
            if (search.startsWith("EPA HTTP") || search.startsWith("search_companies: по"))
                warns += "EPA недоступен для «$clean» (${search.take(60)})"
            val slx = Regex("\"slxId\"\\s*:\\s*\"([^\"]+)\"").find(search)?.groupValues?.get(1).orEmpty()
            if (slx.isEmpty() && !search.startsWith("EPA HTTP")) warns += "Компания «$clean» не найдена в EPA"
            val card = if (slx.isNotEmpty()) runCatching { epaClientInfo("""{"slxId":"$slx"}""") }
                .getOrElse { ew -> warns += "Карточка «$clean» недоступна: ${ew.message?.take(60)}"; "\"\"" } else "\"\""
            if (out.length > 1) out.append(",")
            out.append("{\"company\":").append(jsonStr(clean))
                .append(",\"slxId\":").append(jsonStr(slx))
                .append(",\"card\":").append(card.ifBlank { "\"\"" })
                .append(",\"news\":").append(jsonStr(cnews.take(2000))).append("}")
            kept++
        }
        if (warns.isNotEmpty()) {
            val w = warns.joinToString(",") { jsonStr(it) }
            if (out.isNotEmpty()) out.append(",")
            out.append("{\"warnings\":[").append(w).append("]}")
        }
        out.append("]")
        recordSource(TOOL_TOP_CLIENTS, argumentsJson, "EPA API · поиск компаний TOP-$n")
        return out.toString()
    }

    private fun jsonStr(v: String) = kotlinx.serialization.json.Json.encodeToString(
        kotlinx.serialization.json.JsonPrimitive.serializer(), kotlinx.serialization.json.JsonPrimitive(v),
    )

    private suspend fun extractCompanies(news: String, n: Int): List<String> {
        val prompt = "Из текста новостей выбери $n компаний-брендов с наибольшим числом упоминаний. " +
            "Верни ТОЛЬКО JSON-массив названий без кавычек в элементах. Текст:\n" + news.take(4000)
        val llm = runCatching { llmCall?.invoke("Ты извлекаешь названия компаний. Отвечай только JSON-массивом.", prompt) }.getOrNull()
        val fromLlm = llm?.let { raw ->
            runCatching {
                val arr = kotlinx.serialization.json.Json.parseToJsonElement(
                    raw.substring(raw.indexOf('['), raw.lastIndexOf(']') + 1),
                ) as? kotlinx.serialization.json.JsonArray
                arr?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                    ?.filter { it.isNotBlank() }?.take(n)
            }.getOrNull()
        }.orEmpty()
        if (fromLlm.isNotEmpty()) return fromLlm
        // без модели: слова с большой буквы из заголовков
        return Regex("[А-ЯЁ][а-яёa-zA-Z0-9-]{3,}").findAll(news).map { it.value }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            .take(n).map { it.key }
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
        const val TOOL_TOP_CLIENTS = "top_clients"
    }
}
