package com.in40.aichat.kmp.shared.util

/**
 * Извлечение сущностей из контекста сессии для подстановки в шаблоны («Сценарии»).
 * Порт боевого ContextExtractor: детерминированные паттерны (слой A), офлайн.
 *
 * Слоты/плейсхолдеры (регистр не важен): slx → {slx}; client → {client}/{клиент};
 * company → {company}/{компания}; inn → {inn}/{ИНН}; date → {date}/{дата}.
 */
object ContextExtractor {

    // slxId: 12 символов A–Z/0–9, обязательно и буква, и цифра — меньше ложных срабатываний.
    private val SLX = Regex("""\b(?=[A-Z0-9]{12}\b)(?=[A-Z]*\d)(?=\d*[A-Z])[A-Z0-9]{12}\b""")
    private val INN = Regex("""\b\d{12}\b|\b\d{10}\b""")
    private val DATE = Regex("""\b\d{1,2}\.\d{1,2}\.\d{2,4}\b""")
    private const val W = "A-Za-zА-Яа-яЁё0-9_\\-"
    // «клиент: Ромашка» / «клиент Ромашка» — имя с большой буквы.
    private val CLIENT = Regex("(?i)клиент[$W]*\\s*[:\\-]?\\s*([A-ZА-ЯЁ][$W]{1,40})")
    // «компания Газпром, ...» — с большой буквы, до запятой/точки.
    private val COMPANY = Regex("(?i)компания[$W]*\\s*[:\\-]?\\s*([A-ZА-ЯЁ][$W]{1,60})")

    private val ALIASES: Map<String, List<String>> = linkedMapOf(
        "slx" to listOf("slx"),
        "client" to listOf("client", "клиент"),
        "company" to listOf("company", "компания"),
        "inn" to listOf("inn", "ИНН", "инн"),
        "date" to listOf("date", "дата"),
    )

    /** Карта слотов по тексту сообщений; последнее вхождение выигрывает. */
    fun extract(texts: List<String>): Map<String, String> {
        val joined = texts.joinToString("\n")
        fun last(re: Regex, group: Int): String? =
            re.findAll(joined).lastOrNull()?.groupValues?.get(group)?.trim()

        val out = LinkedHashMap<String, String>()
        last(SLX, 0)?.let { out["slx"] = it }
        last(INN, 0)?.let { out["inn"] = it }
        last(DATE, 0)?.let { out["date"] = it }
        last(CLIENT, 1)?.takeIf { validName(it) }?.let { out["client"] = it }
        last(COMPANY, 1)?.takeIf { validName(it) }?.let { out["company"] = it }
        return out
    }

    private val STOPWORDS = setOf(
        "или", "и", "а", "но", "да", "не", "это", "этот", "эта", "эти", "как", "что",
        "кто", "для", "от", "до", "из", "на", "клиент", "компания", "заказчик",
        "встреча", "письмо", "номер", "дата", "который", "которая", "которые",
    )

    private fun validName(v: String): Boolean =
        v.first().isUpperCase() && v.lowercase() !in STOPWORDS

    /** Подставляет известные слоты; неразрешённые `{...}` оставляет как есть. */
    fun fill(template: String, slots: Map<String, String>): String {
        var r = template
        for ((slot, names) in ALIASES) {
            val value = slots[slot] ?: continue
            for (n in names) r = r.replace("{$n}", value, ignoreCase = true)
        }
        return r
    }

    /** Неразрешённые плейсхолдеры шаблона после подстановки. */
    fun unresolvedNames(template: String, slots: Map<String, String>): List<String> {
        val filled = fill(template, slots)
        return Regex("""\{([^}]+)\}""").findAll(filled).map { it.groupValues[1] }.toList()
    }

    fun hasUnresolved(template: String, slots: Map<String, String>): Boolean =
        Regex("""\{[^}]+\}""").containsMatchIn(fill(template, slots))

    /**
     * Слой D: неразрешённые плейсхолдеры помечаем фразой «определи из контекста»,
     * чтобы модель не угадывала молча.
     */
    fun fillWithFallback(template: String, slots: Map<String, String>): String {
        var r = fill(template, slots)
        r = Regex("""\{([^}]+)\}""").replace(r) { m -> "определи из контекста: ${m.groupValues[1]}" }
        return r
    }

    /**
     * Ответ модели на экстракционный промпт: вытаскиваем `{...}` и известные ключи.
     * Устойчиво к markdown-обёрткам и пояснениям вокруг JSON.
     */
    fun parseSlotsJson(raw: String): Map<String, String> {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return emptyMap()
        val body = raw.substring(start, end + 1)
        val out = LinkedHashMap<String, String>()
        for (k in listOf("slx", "client", "company", "inn", "date")) {
            val v = Regex("\"$k\"\\s*:\\s*\"([^\"]*)\"").find(body)?.groupValues?.get(1)?.trim()
            if (!v.isNullOrEmpty() && v != "null") out[k] = v
        }
        return out
    }
}
