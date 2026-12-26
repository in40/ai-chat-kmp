package com.in40.aichat.kmp.shared.tools

import com.in40.aichat.kmp.shared.net.ToolDef

/** Объявления инструментов для поля `tools` запроса к модели. */
object ToolRegistry {
    private val SEARCH = ToolDef(
        name = McpToolClient.TOOL_SEARCH,
        description = "Поиск в интернете по короткому вопросу. Возвращает заголовки, описания и ссылки страниц. Используй для актуальных фактов, цен, новостей.",
        parametersJson = """{"type":"object","properties":{"query":{"type":"string","description":"поисковый запрос"},"count":{"type":"integer","description":"число результатов, 3-6"}},"required":["query"]}""",
    )
    private val DATE = ToolDef(
        name = ToolDispatcher.TOOL_DATE,
        description = "Возвращает текущие дату, время и часовой пояс устройства. " +
            "Вызывать, когда точная текущая дата/время нужны, а в диалоге они " +
            "неизвестны, устарели или вызывают сомнение.",
        parametersJson = """{"type":"object","properties":{}}""",
    )
    private val EPA_CLIENT = ToolDef(
        name = ToolDispatcher.TOOL_EPA_CLIENT,
        description = "Возвращает карточку клиента ИФТ по slxId (client-info из " +
            "внутреннего EPA API через шлюз TYK, под учёткой текущего пользователя). " +
            "Вызывать, когда в ответе нужны реальные данные конкретного клиента, " +
            "а в диалоге указан его slxId.",
        parametersJson = """{"type":"object","properties":{"slxId":{"type":"string","description":"Идентификатор клиента (slxId), например Q6UJ9A5JOJOQ"}},"required":["slxId"]}""",
    )
    private val EPA_SEARCH = ToolDef(
        name = ToolDispatcher.TOOL_EPA_SEARCH,
        description = "Ищет компании по названию во внутреннем каталоге ИФТ (CBP, " +
            "поиск match-all). Вызывать, когда нужно найти контрагента/компанию по " +
            "названию или проверить точное написание.",
        parametersJson = """{"type":"object","properties":{"query":{"type":"string","description":"Название или фрагмент названия компании, например «газпром»"}},"required":["query"]}""",
    )

    private val NEWS_DIGEST = ToolDef(
        name = ToolDispatcher.TOOL_NEWS_DIGEST,
        description = "Ищет в интернете И скачивает текст найденных страниц — возвращает " +
            "ссылку и основной текст каждой страницы. Используй для дайджестов и сводок " +
            "новостей, когда одних сниппетов поиска не хватает.",
        parametersJson = """{"type":"object","properties":{"query":{"type":"string","description":"тема дайджеста"},"count":{"type":"integer","description":"сколько страниц прочитать, 1-6"}},"required":["query"]}""",
    )

    private val PHOTOS = ToolDef(
        name = ToolDispatcher.TOOL_PHOTOS,
        description = "Ищет в интернете фотографии по запросу и возвращает прямые ссылки на " +
            "картинки (обложки найденных страниц). Вызывай на просьбы «найди фото/картинки/" +
            "изображения …» — приложение покажет эти ссылки пользователю картинками. " +
            "В финальном ответе перечисли найденные ссылки списком.",
        parametersJson = """{"type":"object","properties":{"query":{"type":"string","description":"объект съёмки, например «хорёк»"},"count":{"type":"integer","description":"сколько картинок, 1-6"}},"required":["query"]}""",
    )

    private val TOP_CLIENTS = ToolDef(
        name = ToolDispatcher.TOOL_TOP_CLIENTS,
        description = "Кто на слуху: ищет новости за последние 24 часа, выделяет N самых упоминаемых " +
            "компаний, для каждой находит slxId и карточку клиента в EPA. Возвращает JSON-массив " +
            "«company, slxId, card, news». Используй для обзоров «TOP-N клиентов в новостях».",
        parametersJson = """{"type":"object","properties":{"count":{"type":"integer","description":"сколько компаний, 1-10"}}}""",
    )

    /** Наружный режим (без MAM-контейнера): только интернет-инструменты. */
    val WEB_ONLY: List<ToolDef> = listOf(SEARCH, NEWS_DIGEST, TOP_CLIENTS, PHOTOS, DATE)

    /** Набор инструментов по настройкам: поиск опционален, EPA — по боевому критерию: заполненные поля (не факт авторизации MAM). */
    fun forSettings(searchEnabled: Boolean, epaAvailable: Boolean): List<ToolDef> = buildList {
        if (searchEnabled) { add(SEARCH); add(NEWS_DIGEST); add(TOP_CLIENTS) }
        add(DATE)
        if (epaAvailable) { add(EPA_CLIENT); add(EPA_SEARCH) }
    }
}
