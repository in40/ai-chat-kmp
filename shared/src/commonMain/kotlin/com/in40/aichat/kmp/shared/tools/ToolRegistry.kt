package com.in40.aichat.kmp.shared.tools

import com.in40.aichat.kmp.shared.net.ToolDef

/** Объявления инструментов для поля `tools` запроса к модели. */
object ToolRegistry {
    val ALL: List<ToolDef> = listOf(
        ToolDef(
            name = McpToolClient.TOOL_SEARCH,
            description = "Поиск в интернете по короткому вопросу. Возвращает заголовки, описания и ссылки страниц. Используй для актуальных фактов, цен, новостей.",
            parametersJson = """{"type":"object","properties":{"query":{"type":"string","description":"поисковый запрос"},"count":{"type":"integer","description":"число результатов, 3-6"}},"required":["query"]}""",
        ),
        ToolDef(
            name = McpToolClient.TOOL_DATE,
            description = "Текущие дата и время на устройстве.",
            parametersJson = """{"type":"object","properties":{}}""",
        ),
    )
}
