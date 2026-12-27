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
    /** Переводчик для photos_search: всегда внешняя модель (ИФТ без тоннеля недоступен). */
    private val llmModel: (suspend (sys: String, prompt: String) -> String)? = null,
) {

    /** Прямые ссылки на картинки, найденные photos_search — показываются блоком [[ФОТО]]. */
    val photos = mutableListOf<String>()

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
            TOOL_PHOTOS -> photosSearch(argumentsJson)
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

    /** «Найди фото X»: веб-поиск → страницы → og:image обложек → прямые ссылки на картинки. */
    private suspend fun photosSearch(argumentsJson: String): String {
        val q = arg(argumentsJson, "query") ?: return "photos_search: не указан query"
        val n = arg(argumentsJson, "count")?.toIntOrNull()?.coerceIn(1, 6) ?: 4
        // Openverse ищет по точным словам: «фото хорька» (падеж + паразит) — 0,
        // «хорёк» — 10, «ferret» — 240. Чистим запрос и пробуем варианты,
        // включая перевод на английский через внутреннюю LLM.
        val clean = q.replace(
            Regex("(?i)\\b(фото|фотографии|фотография|картинки|картинку|картинка|изображения|изображение|найди|найти|покажи|погоди|погугли|пожалуйста|красивые|красивое)\\b"), " ",
        ).replace(Regex("\\s+"), " ").trim().ifEmpty { q }
        val variants = ArrayList<String>()
        variants.add(clean)
        variants.add(q)
        // 1) Openverse — CC-банк изображений с нормальным поиском по слову
        // (Bing по «хорёк фото» выдаёт мусор: голубь, блюдо, свинки).
        var found = ArrayList<String>()
        val tried = ArrayList<String>()
        for (v in variants) {
            if (found.size >= n) break
            tried += v
            found.addAll(openversePhotos(v, n).filterNot { it in found })
        }
        // Русские падежные формы Openverse не понимает («жабы» → 0), но LLM-перевод
        // дорог — зовём его только когда простыми запросами не набрали.
        if (found.size < n) {
            val en = (llmModel ?: llmCall)?.let { call ->
                runCatching {
                    call(
                        "Переведи на английский только объект съёмки, одной строкой из 1-3 слов, " +
                            "без пояснений. Примеры: фото хорька -> ferret; фото жабы -> toad; " +
                            "лапки котёнка -> kitten paws.",
                        clean,
                    ).orEmpty()
                }.getOrNull()?.let { parseTranslation(it) }
            }
            if (en != null && en !in tried) {
                tried += en
                found.addAll(openversePhotos(en, n).filterNot { it in found })
                if (found.size < n) {
                    found.addAll(bingPhotos(en, n).filterNot { it in found }.take(n - found.size))
                }
            }
        }
        com.in40.aichat.kmp.shared.util.AppLog.add(
            "photos_search: openverse=${found.size} (запросы: ${tried.joinToString()})",
        )
        // 2) Bing Images: murl из HTML выдачи.
        if (found.size < n) {
            found.addAll(bingPhotos(q, n).filterNot { it in found }.take(n - found.size))
            com.in40.aichat.kmp.shared.util.AppLog.add("photos_search: bing=${found.size}")
        }
        // 3) запасной путь: og:image прочитанных страниц текстового поиска
        // (сток-сайты отдают ботам 403, поэтому он и был вторым).
        if (found.size < n) {
            val search = runCatching { mcp.search("$q фото", n + 4) }.getOrNull().orEmpty()
            val pages = digestUrlRe.findAll(search).map { it.value }.distinct().take(n + 4).toList()
            for (u in pages) {
                if (found.size >= n) break
                val html = runCatching {
                    http.get(u) { header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64)") }
                        .bodyAsText().take(150_000)
                }.getOrNull() ?: continue
                ogImage(html, u)?.let { if (it !in found) found += it }
            }
        }
        com.in40.aichat.kmp.shared.util.AppLog.add("photos_search: итого ${found.size}")
        if (found.isEmpty()) return "photos_search: по запросу «$q» картинок не нашлось"
        photos += found
        return "Найдены фото — прямые ссылки на изображения (приложение покажет их картинками):\n" +
            found.joinToString("\n") { "- $it" }
    }

    /**
     * Разбор ответа переводчика: модели (особенно с reasoning) возвращают «thinking
     * process: …», «Answer: toads» и т.п. Берём последнюю строку после «:», оставляем
     * только латиницу; мусор («thinking process») отсекаем.
     */
    internal fun parseTranslation(raw: String): String? {
        var t = raw.trim().lines().lastOrNull().orEmpty().trim()
        if (":" in t) t = t.substringAfterLast(":")
        t = t.lowercase().trim().trim('.', ',', '!', '?', '"', '\'', '`', '*', '#').trim()
        val words = t.split(Regex("\\s+")).filter { it.matches(Regex("[a-z\\-]{2,15}")) }
            .filterNot { it in setOf("thinking", "process", "answer", "translation", "translate", "english", "words", "word", "input", "output", "subject", "object", "term", "photo", "photos", "image", "images", "picture", "pictures", "the", "this", "that", "query", "request") }
        return words.take(3).joinToString(" ").takeIf { it.length in 2..40 }
    }

    /** Openverse API: прямые URL картинок по слову, без ключа. */
    private suspend fun openversePhotos(q: String, n: Int): List<String> {
        val json = runCatching {
            http.get(
                "https://api.openverse.org/v1/images/?q=" + q.encodeURLParameter() +
                    "&page_size=" + (n + 2),
            ) { header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64)") }.bodyAsText().take(600_000)
        }.getOrNull() ?: return emptyList()
        val re = Regex("\"url\":\"(https?://[^\"]+\\.(?:jpg|jpeg|png|webp)[^\"]*)\"", RegexOption.IGNORE_CASE)
        return re.findAll(json).map { it.groupValues[1].replace("\\/", "/") }
            .distinct().take(n).toList()
    }

    /** Bing Images: murl («media url») из встроенного JSON выдачи. */
    private suspend fun bingPhotos(q: String, n: Int): List<String> {
        val url = "https://www.bing.com/images/search?q=" +
            (q + " фото").encodeURLParameter() + "&count=" + (n + 2)
        val html = runCatching {
            http.get(url) { header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64)") }
                .bodyAsText().take(600_000)
        }.getOrNull() ?: return emptyList()
        val re = Regex("""murl(?:&quot;|\")\s*:\s*(?:&quot;|\")(https?://.+?)(?:&quot;|\")""")
        return re.findAll(html).map { it.groupValues[1] }
            .filter { it.endsWith(".jpg", true) || it.endsWith(".jpeg", true) ||
                it.endsWith(".png", true) || it.endsWith(".webp", true) || it.contains("jpg") }
            .distinct().take(n).toList()
    }

    /** og:image / twitter:image из HTML, приведённый к абсолютному http-URL. */
    private fun ogImage(html: String, base: String): String? {
        val tag = Regex("""(?is)<meta[^>]+(?:property|name)\s*=\s*["'](?:og:image|twitter:image)["'][^>]*>""")
            .find(html)?.value ?: return null
        val c = Regex("""(?i)content\s*=\s*["']([^"']+)["']""").find(tag)?.groupValues?.get(1) ?: return null
        val url = when {
            c.startsWith("http://") || c.startsWith("https://") -> c
            c.startsWith("//") -> "https:" + c
            c.startsWith("/") ->
                Regex("^(https?://[^/]+)").find(base)?.groupValues?.get(1)?.plus(c) ?: return null
            else -> return null
        }
        return if (url.startsWith("http")) url else null
    }

    /** Блок картинок для ответа — как [[ИСТОЧНИКИ]], своим маркером. */
    fun photosMd(): String =
        if (photos.isEmpty()) "" else "\n\n[[ФОТО]]\n" + photos.distinct().take(6).joinToString("\n")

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
        // Дополняем свежими RSS-заголовками (8 лент, вкл. RT): поиск их не всегда отдаёт.
        val generic = setOf("новости", "новостей", "главные", "сегодня", "последние", "россии", "россия", "за", "сутки", "часы", "интернета")
        val words = q.lowercase().split(" ").map { it.trim('.', ',', '«', '»', '"') }
            .filter { it.length > 4 && it !in generic }
        val rss = runCatching { newsFeed() }.getOrNull().orEmpty().lines().filter { it.isNotBlank() }
        val rssLines = if (words.isEmpty()) rss.take(25)
            else rss.filter { l -> words.any { l.contains(it, true) } }.take(15)
        val rssBlock = if (rssLines.isEmpty()) "" else
            "\n\n## RSS-ленты СМИ (заголовки)\n" + rssLines.joinToString("\n") { "- $it" }
        return parts.joinToString("\n\n") + rssBlock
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
    /**
     * TOP-N «кто на слуху» — детерминированно: лента = RSS-заголовки; кандидаты = LLM-NER;
     * ранжирование = сколько раз название встречается в заголовках; контекст = сами
     * заголовки (это и есть новости), никаких хрупких поисков/скачиваний страниц на компанию.
     */
    private suspend fun topClients(argumentsJson: String): String {
        val n = arg(argumentsJson, "count")?.toIntOrNull()?.coerceIn(1, 10) ?: 5
        val warns = mutableListOf<String>()
        val feed = newsFeed()
        if (feed.isBlank()) {
            warns += "Ленты новостей недоступны"
            return "[{\"warnings\":" + jsonStr(warns.joinToString("; ")) + "}]"
        }
        val candidates = extractCompanies(feed, n * 3)
        if (candidates.isEmpty()) return "[{\"warnings\":" +
            jsonStr("Коммерческих компаний в сегодняшних заголовках не найдено (или LLM недоступна) — TOP пуст") + "]}"
        val lines = feed.lines().filter { it.isNotBlank() }
        val scored = candidates
            .map { c -> c to lines.count { l -> l.contains(c, ignoreCase = true) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(n)
        if (scored.isEmpty()) return "[{\"warnings\":" +
            jsonStr("Кандидаты не подтвердились упоминаниями в заголовках") + "]}"
        val out = StringBuilder("[")
        for ((name, cnt) in scored) {
            val clean = name.replace(Regex("^(ПАО|ОАО|АО)\\s*"), "").trim().trim('«', '»')
            val headlines = lines.filter { it.contains(clean, ignoreCase = true) }.take(5)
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
                .append(",\"mentions\":").append(cnt)
                .append(",\"slxId\":").append(jsonStr(slx))
                .append(",\"card\":").append(card.ifBlank { "\"\"" })
                .append(",\"headlines\":").append(jsonStr(headlines.joinToString("\n"))).append("}")
        }
        if (warns.isNotEmpty()) {
            val w = warns.joinToString(",") { jsonStr(it) }
            if (out.isNotEmpty()) out.append(",")
            out.append("{\"warnings\":[").append(w).append("]}")
        }
        out.append("]")
        recordSource(TOOL_TOP_CLIENTS, argumentsJson, "RSS-ленты 8 СМИ · упоминания TOP-$n")
        return out.toString()
    }

    private fun jsonStr(v: String) = kotlinx.serialization.json.Json.encodeToString(
        kotlinx.serialization.json.JsonPrimitive.serializer(), kotlinx.serialization.json.JsonPrimitive(v),
    )

    /** Свежие заголовки из RSS деловых/общих СМИ; при отказе — поисковый фид. */
    private suspend fun newsFeed(): String {
        // Проверены живым запросом 26.12: деловые — РБК, Коммерсантъ, Ведомости, Интерфакс;
        // общие — РИА, ТАСС, Lenta, RT. (MK/iz/gazeta/Forbes отдают HTML/Cloudflare вместо RSS.)
        val feeds = listOf(
            "https://rssexport.rbc.ru/rbcnews/news/30/full.rss",
            "https://www.kommersant.ru/RSS/news.xml",
            "https://www.vedomosti.ru/rss/news",
            "https://www.interfax.ru/rss.asp",
            "https://ria.ru/export/rss2/archive/index.xml",
            "https://tass.ru/rss/v2.xml",
            "https://lenta.ru/rss/news",
            "https://russian.rt.com/rss",
        )
        val titles = feeds.flatMap { u ->
            runCatching {
                val xml = http.get(u) { header("User-Agent", "Mozilla/5.0") }.bodyAsText()
                Regex("(?s)<title>(.*?)</title>").findAll(xml).drop(1).map { m ->
                    m.groupValues[1].replace("<![CDATA[", "").replace("]]>", "").trim()
                }.filter { it.isNotBlank() }.take(25).toList()
            }.getOrNull().orEmpty()
        }
        if (titles.size >= 10) return titles.joinToString("\n")
        return runCatching { mcp.search("новости компаний России за последние 24 часа", 10) }.getOrNull().orEmpty()
    }

    /**
     * Извлечение компаний по канону медиа-мониторинга (брендовый словарь + NER):
     * LLM работает распознавателем сущностей по чистым заголовкам, а её ответ
     * валидируется — в список попадают только названия, дословно присутствующие
     * в ленте и не входящие в стоп-лист (СМИ/география/ведомства/абстракции).
     * Эвристических «слов с большой буквы» больше нет: она рождала «Ракетную».
     */
    private suspend fun extractCompanies(news: String, n: Int): List<String> {
        val stop = setOf(
            "Новости", "Россия", "России", "Москва", "Москвы", "США", "Китай", "Украина",
            "Германия", "Франция", "Беларусь", "Турции", "Турция", "РФ", "ЦБ", "Путин",
            "Трамп", "РБК", "ТАСС", "РИА", "Интерфакс", "Коммерсантъ", "Ведомости", "Финам",
            "Forbes", "Lenta", "RT", "Минобороны", "Правительство", "Госдума", "Кремль",
            "Ракетная", "Опасность", "Угроза", "БПЛА", "Атака", "Воздушная", "Специалисты",
            "Эксперты", "Представители", "Источник", "Сообщает", "Известия", "Газета",
        )
        val sys = "Ты — распознаватель сущностей. Извлекаешь только названия коммерческих компаний и брендов."
        val prompt = "Заголовки свежих новостей:\n" + news.take(9000) +
            "\n\nВыпиши до $n названий КОММЕРЧЕСКИХ компаний/брендов, упомянутых в этих заголовках. " +
            "Строго исключи: города, страны, регионы, ведомства и госорганы, СМИ, фамилии людей, " +
            "абстрактные слова («раккетная», «угроза», «новости»). Каждое название должно встречаться " +
            "в заголовках дословно. Ответь только JSON-массивом строк."
        val raw = runCatching { llmCall?.invoke(sys, prompt) }.getOrNull() ?: return emptyList()
        val parsed = runCatching {
            val arr = kotlinx.serialization.json.Json.parseToJsonElement(
                raw.substring(raw.indexOf('['), raw.lastIndexOf(']') + 1),
            ) as? kotlinx.serialization.json.JsonArray
            arr?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
        }.getOrNull().orEmpty()
        return parsed
            .map { it.trim().trim('«', '»', '.') }
            .filter { it.length >= 3 && it !in stop && news.contains(it, ignoreCase = true) }
            .distinct().take(n)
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
        const val TOOL_PHOTOS = "photos_search"
    }
}
