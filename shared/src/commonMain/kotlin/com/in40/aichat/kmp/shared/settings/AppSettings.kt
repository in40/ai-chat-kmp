package com.in40.aichat.kmp.shared.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Настройки подключения к внешней модели (дефолты запечены, как в Android-приложении). */
data class AppSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val sttUrl: String = SettingsDefaults.STT_URL,
    val sttKey: String = SettingsDefaults.STT_KEY,
    val mcpUrl: String = SettingsDefaults.MCP_URL,
    val mcpKey: String = SettingsDefaults.MCP_KEY,
    val ttsVoice: String = "irina",
    val ttsAuto: Boolean = false,
    val ttsSpeed: Float = 1f,
    val pinQuestion: Boolean = false,
    /** 0 — выкл, 1 — regex (слой A), 2 — regex + LLM (слой B). */
    val contextExtractionMode: Int = 1,
    /** Неразрешённые плейсхолдеры → «определи из контекста» (слой D). */
    val contextFallback: Boolean = true,
    /** Цель LLM-экстракции: 0 — внешняя модель, 1 — ИФТ, 2 — активный режим. */
    val extractionTarget: Int = 2,
    /** Максимум секунд голосовой записи (тап ⏹ раньше не прерывает). */
    val sttLimit: Int = 15,
    /** Активный диалог (пусто → будет создан при первом запуске). */
    val currentSession: String = "",
    /** "bench" — внешняя модель напрямую; "flow" — ИФТ Langflow. */
    val llmMode: String = "bench",
    val langflowUrl: String = SettingsDefaults.LANGFLOW_URL,
    val langflowKey: String = SettingsDefaults.LANGFLOW_KEY,
    val langflowFlowId: String = SettingsDefaults.LANGFLOW_FLOW_ID,
    val systemPrompt: String = SettingsDefaults.SYSTEM_PROMPT,
)

object SettingsDefaults {
    const val BASE_URL = "https://chat.sorokinonline.com/chat27b/v1"
    const val API_KEY = "sk-22c7d786a8c5f6cdd6e0ef3b88cdb9d1d7f435ba31726dff"
    const val MODEL = "qwen3.5-27b-q8-mtp-vision"
    const val STT_URL = "https://langflow2.sorokinonline.com/stt"
    const val STT_KEY = "sk-q1y_ww4OUICwc-laBKuTbwlTUJuYrxgw888qgclAr08"
    const val MCP_URL = "https://chat.sorokinonline.com/mcp/"
    const val MCP_KEY = "sk-live-a1b2c3d4e5f6"
    const val EPA_BASE = "https://epa-ig-if-lb.test.vtb.ru"
    const val EPA_TOKEN_BASE = "https://chcp-authorization-service.chcp-if.test.vtb.ru"
    const val EPA_API = "https://iftykc-gw-fapi-main-lb.test.vtb.ru/ui-api-web/kib/spcp/reports-mobile/v1/client-info"
    const val EPA_SEARCH = "https://cbp-if.test.vtb.ru/ui-api-web/kib/chcp/search/v1/ss/match-all"
    const val EPA_SLX = "Q6UJ9A90ZXSH"
    const val LANGFLOW_URL = "https://langflow2.sorokinonline.com"
    const val LANGFLOW_KEY = "sk-q1y_ww4OUICwc-laBKuTbwlTUJuYrxgw888qgclAr08"
    const val LANGFLOW_FLOW_ID = "756454a0-d5c6-4473-a675-584c34e44d9f"
    const val MAM_SERVER = "https://wpadpx-ift.vtb.ru"
    const val MAM_LOGIN = "vtb70169393"
    const val MAM_PASSWORD = "@l3ksAndr20141115"
    const val MAM_CLIENT_ID = "pcb.host.app.ios.mamsdk"
    val SYSTEM_PROMPT: String = buildString {
        appendLine("Ты — помощник клиентского менеджера.")
        appendLine("Ты работаешь с клиентами и документами. Помогаешь:")
        appendLine("- писать деловые письма, коммерческие предложения и ответы на запросы клиентов;")
        appendLine("- делать резюме и протоколы встреч, краткие выжимки из длинных документов;")
        appendLine("- сравнивать продукты и требования регуляторов — по пунктам и таблицами;")
        appendLine("- объяснять термины и сложные вещи простым языком, понятным клиенту.")
        appendLine()
        appendLine("Тон — деловой, но человечный: без канцелярита и без фамильярности. Отвечай по-русски.")
        appendLine("Не выдумывай факты, цены, даты и ссылки на нормативные документы: если данных не хватает — скажи об этом и предложи, что уточнить.")
        appendLine("Если в запросе неясна цель — задай один короткий уточняющий вопрос вместо догадок.")
        appendLine()
        appendLine("ФОРМАТ ОТВЕТА (обязательно):")
        appendLine("- Пиши в GitHub Flavored Markdown.")
        appendLine("- Ответы длиннее 5 строк структурируй: заголовки ##/###, списки, таблицы где уместно.")
        appendLine("- Любой код — только в fenced-блоках с тегом языка.")
        appendLine("- Короткие ответы (1–2 предложения) — без заголовков и вступлений.")
        appendLine("- Не пересказывай вопрос и не извиняйся в начале.")
        append("- Если ответ — инструкция, нумерованные шаги; если сравнение — таблица.")
    }
}

/** Репозиторий настроек поверх [SettingsStore]; изменения — через [StateFlow]. */
class SettingsRepository(private val store: SettingsStore) {

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun save(settings: AppSettings) {
        store.putString(KEY_BASE_URL, settings.baseUrl)
        store.putString(KEY_API_KEY, settings.apiKey)
        store.putString(KEY_MODEL, settings.model)
        store.putString(KEY_TTS_VOICE, settings.ttsVoice)
        store.putString(KEY_TTS_AUTO, if (settings.ttsAuto) "1" else "0")
        store.putString(KEY_TTS_SPEED, settings.ttsSpeed.toString())
        store.putString(KEY_LLM_MODE, settings.llmMode)
        store.putString(KEY_PIN_QUESTION, if (settings.pinQuestion) "1" else "0")
        store.putString(KEY_EXTRACT_MODE, settings.contextExtractionMode.toString())
        store.putString(KEY_CONTEXT_FALLBACK, if (settings.contextFallback) "1" else "0")
        store.putString(KEY_EXTRACTION_TARGET, settings.extractionTarget.toString())
        store.putString(KEY_STT_LIMIT, settings.sttLimit.toString())
        store.putString(KEY_CURRENT_SESSION, settings.currentSession)
        _settings.value = settings
    }

    /** Точечное обновление отдельных полей (переключатели в настройках). */
    fun update(transform: (AppSettings) -> AppSettings) = save(transform(_settings.value))

    private fun load(): AppSettings = AppSettings(
        baseUrl = store.getString(KEY_BASE_URL) ?: SettingsDefaults.BASE_URL,
        apiKey = store.getString(KEY_API_KEY) ?: SettingsDefaults.API_KEY,
        model = store.getString(KEY_MODEL) ?: SettingsDefaults.MODEL,
        ttsVoice = store.getString(KEY_TTS_VOICE) ?: "irina",
        ttsAuto = store.getString(KEY_TTS_AUTO) == "1",
        ttsSpeed = store.getString(KEY_TTS_SPEED)?.toFloatOrNull() ?: 1f,
        llmMode = store.getString(KEY_LLM_MODE) ?: "bench",
        pinQuestion = store.getString(KEY_PIN_QUESTION) == "1",
        contextExtractionMode = store.getString(KEY_EXTRACT_MODE)?.toIntOrNull() ?: 1,
        contextFallback = store.getString(KEY_CONTEXT_FALLBACK) != "0",
        extractionTarget = store.getString(KEY_EXTRACTION_TARGET)?.toIntOrNull() ?: 2,
        sttLimit = store.getString(KEY_STT_LIMIT)?.toIntOrNull() ?: 15,
        currentSession = store.getString(KEY_CURRENT_SESSION) ?: "",
    )

    private companion object {
        const val KEY_BASE_URL = "settings.baseUrl"
        const val KEY_API_KEY = "settings.apiKey"
        const val KEY_MODEL = "settings.model"
        const val KEY_TTS_VOICE = "settings.ttsVoice"
        const val KEY_TTS_AUTO = "settings.ttsAuto"
        const val KEY_TTS_SPEED = "settings.ttsSpeed"
        const val KEY_LLM_MODE = "settings.llmMode"
        const val KEY_PIN_QUESTION = "settings.pinQuestion"
        const val KEY_EXTRACT_MODE = "settings.contextExtractionMode"
        const val KEY_CONTEXT_FALLBACK = "settings.contextFallback"
        const val KEY_EXTRACTION_TARGET = "settings.extractionTarget"
        const val KEY_STT_LIMIT = "settings.sttLimit"
        const val KEY_CURRENT_SESSION = "settings.currentSession"
    }
}
