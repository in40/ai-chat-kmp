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
        name = McpToolClient.TOOL_DATE,
        description = "Текущие дата и время на устройстве.",
        parametersJson = """{"type":"object","properties":{}}""",
    )
    private val EPA_CLIENT = ToolDef(
        name = ToolDispatcher.TOOL_EPA_CLIENT,
        description = "Карточка клиента из EPA (ИФТ) по slxId: ФИО, статус, продукты. Доступно только внутри контейнера WorksPad.",
        parametersJson = """{"type":"object","properties":{"slxId":{"type":"string","description":"SLX идентификатор клиента"}},"required":["slxId"]}""",
    )
    private val EPA_SEARCH = ToolDef(
        name = ToolDispatcher.TOOL_EPA_SEARCH,
        description = "Поиск клиента в EPA (ИФТ) по тексту (ФИО/компания). Доступно только внутри контейнера WorksPad.",
        parametersJson = """{"type":"object","properties":{"searchText":{"type":"string"}},"required":["searchText"]}""",
    )

    /** Наружный режим (без MAM-контейнера): только интернет-инструменты. */
    val WEB_ONLY: List<ToolDef> = listOf(SEARCH, DATE)

    /** Набор инструментов по настройкам: поиск опционален, EPA — по боевому критерию: заполненные поля (не факт авторизации MAM). */
    fun forSettings(searchEnabled: Boolean, epaAvailable: Boolean): List<ToolDef> = buildList {
        if (searchEnabled) add(SEARCH)
        add(DATE)
        if (epaAvailable) { add(EPA_CLIENT); add(EPA_SEARCH) }
    }
}
