package com.in40.aichat.kmp.shared.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Настройки (дефолты запечены, как в Android-приложении). */
data class AppSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val temperature: Double = 0.7,
    val maxTokens: Int = 65536,
    /** Резервная модель при сбое основной (внешний режим). */
    val backupModel: Boolean = true,
    val systemPrompt: String = SettingsDefaults.SYSTEM_PROMPT,
    /** 0 — системная, 1 — светлая, 2 — тёмная. */
    val themeMode: Int = 0,
    val searchEnabled: Boolean = true,
    /** 0 — выкл, 1 — regex, 2 — только модель, 3 — regex + дозаполнение моделью. */
    val contextExtractionMode: Int = 1,
    /** Неразрешённые плейсхолдеры → «определи из контекста» (слой D). */
    val contextFallback: Boolean = true,
    /** Чем уточнять слоты: 0 — внешняя модель, 1 — флоу ИФТ, 2 — активная в сессии. */
    val extractionTarget: Int = 2,
    val extractionTimeoutSec: Int = 120,
    /** Экстракция слотов без reasoning (Qwen3 enable_thinking=false). */
    val extractionNoThinking: Boolean = false,
    /** Результат автоматизации — сообщением в диалог, а не отдельным окном. */
    val autoInChat: Boolean = false,
    /** Живой markdown во время стрима: готовые блоки рендерятся, хвост — сырым. */
    val streamLiveMarkdown: Boolean = true,
    /** Сколько компаний в сценарии «TOP-N» (кнопка на старте). */
    val digestDepth: Int = 2,
    /** Сколько последних сообщений диалога слать в запрос (модели и флоу). 0 = вся история. */
    val historyLimit: Int = 0,
    /** STT через Langflow-flow на langflow2 вместо прямого whisper-эндпоинта. */
    val sttUseFlow: Boolean = false,
    /** Потолок голосовой записи в секундах (лимит STT-эндпоинта). */
    val voiceMaxSeconds: Int = 60,
    /** Кнопка отправки по умолчанию: false — синяя (ИФТ-флоу), true — зелёная (модель). */
    val defaultSendToModel: Boolean = false,
    val ttsVoice: String = "irina",
    val ttsAuto: Boolean = false,
    val ttsSpeed: Float = 1f,
    val orbSpeed: Float = 1f,
    /** true — кольца статуса вместо точек. */
    val statusRings: Boolean = true,
    /** «Вопрос к верху» при отправке (режимы прокрутки 2–4). */
    val pinQuestion: Boolean = false,
    /** Режим вывода ответа: 1 скролл за ответом, 2 к началу ответа, 3 вопрос+ответ, 4 без скролла. */
    val answerScrollMode: Int = 1,
    /** Компоновка поля ввода: rows | classic | longpress | chip_top | chip_inside. */
    val composerLayout: String = "chip_top",
    /** Распознанный голос сразу отправлять, не вставляя в поле. */
    val sttAutoSend: Boolean = false,
    /** Watchdog тоннеля WorksPad: health-check и автопереподключение. */
    val mamWatchdog: Boolean = true,
    /** Библиотека сценариев-шаблонов (редактируется в настройках). */
    val promptTemplates: List<String> = SettingsDefaults.DEFAULT_PROMPT_TEMPLATES,
    /** Пользовательские автоматизации: JSON-планы (AutomationCodec). */
    val automations: List<String> = listOf(SettingsDefaults.DEMO_AUTOMATION, SettingsDefaults.NEWS_AUTOMATION, SettingsDefaults.DIGEST_AUTOMATION, SettingsDefaults.TOP_AUTOMATION),
    /** "bench" — внешняя модель напрямую; "flow" — ИФТ Langflow. */
    val llmMode: String = "bench",
    val sttUrl: String = SettingsDefaults.STT_URL,
    val sttKey: String = SettingsDefaults.STT_KEY,
    val mcpUrl: String = SettingsDefaults.MCP_URL,
    val mcpKey: String = SettingsDefaults.MCP_KEY,
    val langflowUrl: String = SettingsDefaults.LANGFLOW_URL,
    val langflowKey: String = SettingsDefaults.LANGFLOW_KEY,
    val langflowFlowId: String = SettingsDefaults.LANGFLOW_FLOW_ID,
    val mamServer: String = SettingsDefaults.MAM_SERVER,
    val mamClientId: String = SettingsDefaults.MAM_CLIENT_ID,
    val mamLogin: String = SettingsDefaults.MAM_LOGIN,
    val mamPassword: String = SettingsDefaults.MAM_PASSWORD,
    val epaBase: String = SettingsDefaults.EPA_BASE,
    val epaTokenBase: String = SettingsDefaults.EPA_TOKEN_BASE,
    val epaApi: String = SettingsDefaults.EPA_API,
    val epaSearch: String = SettingsDefaults.EPA_SEARCH,
    val epaSlx: String = SettingsDefaults.EPA_SLX,
    val epaClientId: String = SettingsDefaults.EPA_CLIENT_ID,
    val epaClientSecret: String = SettingsDefaults.EPA_CLIENT_SECRET,
    /** Активный диалог (пусто → будет создан при первом запуске). */
    val currentSession: String = "",
)

object SettingsDefaults {
    const val BASE_URL = "https://chat.sorokinonline.com/chat27b/v1"
    const val API_KEY = "sk-22c7d786a8c5f6cdd6e0ef3b88cdb9d1d7f435ba31726dff"
    const val MODEL = "qwen3.5-27b-q8-mtp-vision"
    const val BACKUP_URL = "https://chat.sorokinonline.com/chat122b/v1"
    const val BACKUP_MODEL = "qwen3.5-122b"
    const val STT_URL = "https://langflow2.sorokinonline.com/stt"
    const val STT_FLOW_URL = "https://langflow2.sorokinonline.com"
    const val STT_FLOW_ID = "2d73abcc-e32e-4e65-9210-91c68d61da9e"
    const val STT_FLOW_KEY = "sk-iwCdPU9zaXhPRFMSL0Koa005fQWDqqLcLp66MeRTNiU"
    const val STT_KEY = "sk-q1y_ww4OUICwc-laBKuTbwlTUJuYrxgw888qgclAr08"
    const val MCP_URL = "https://chat.sorokinonline.com/mcp/"
    const val MCP_KEY = "sk-live-a1b2c3d4e5f6"
    const val EPA_BASE = "https://epa-ig-if-lb.test.vtb.ru"
    const val EPA_TOKEN_BASE = "https://chcp-authorization-service.chcp-if.test.vtb.ru"
    const val EPA_API = "https://iftykc-gw-fapi-main-lb.test.vtb.ru/ui-api-web/kib/spcp/reports-mobile/v1/client-info?slxid={id}&vtb_orgid=0"
    const val EPA_SEARCH = "https://chcp-search-service.chcp-if.test.vtb.ru/ss/match-all?searchText={q}&page=0&size=20&cutIds=1"
    const val EPA_SLX = "Q6UJ9A90ZXSH"
    const val EPA_CLIENT_ID = "tuz_if_pcacib_gnai@app.b2c.vtb.ru"
    const val EPA_CLIENT_SECRET = "AM4#6LRccsMnvefCZjh2IOjg!vm2wki@sKpwz9SXA9Be4JIZ7CEAXvt#leY0xgqx"
    const val LANGFLOW_URL = "https://langflow-ui.chcp-if.test.vtb.ru"
    // Внутренний ИФТ Langflow (langflow-ui.chcp-if.test) — свой ключ; бенч-ключ
    // (sk-q1y_…) годится только для langflow2.sorokinonline.com.
    const val LANGFLOW_KEY = "sk-o31k9PyX_JSga1QjwscgGVGVWggFgOHaKy7ezFp4lI8"
    const val LANGFLOW_KEY_BENCH = "sk-q1y_ww4OUICwc-laBKuTbwlTUJuYrxgw888qgclAr08"
    const val LANGFLOW_FLOW_ID = "a46fe6ea-2604-4ad6-b333-eb11fb7c088e"
    const val MAM_SERVER = "https://wpadpx-ift.vtb.ru"
    const val MAM_LOGIN = "vtb70169393"
    const val MAM_PASSWORD = "@l3ksAndr20141115"
    const val MAM_CLIENT_ID = "pcb.host.app.ios.mamsdk"


    /** Демо-автоматизация «Справка по клиенту» (пример для потребителей). */
    /** Демо без EPA: только интернет-поиск → дашборд (работает и без тоннеля). */
    val NEWS_AUTOMATION: String = com.in40.aichat.kmp.shared.automation.AutomationCodec.encode(
        com.in40.aichat.kmp.shared.automation.AutomationPlan(
            title = "Новости из интернета",
            params = listOf(com.in40.aichat.kmp.shared.automation.AutoParam("topic", "Тема", "главные новости")),
            executor = "model",
            steps = listOf(
                com.in40.aichat.kmp.shared.automation.AutoStep.Tool(
                    "pages", "news_digest", mapOf("query" to "{topic}", "count" to "4"),
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Llm(
                    "digest",
                    "Первой строкой напиши «Просмотрено N страниц, прочитано M» (N — сколько блоков «## http» " +
                        "в данных, M — без пометки о нечитаемости). Дальше сожми в 5 коротких буллетов " +
                        "по-русски; каждый буллет — факт и ссылка вида [источник](url); дубли объедини; заголовки из блока «RSS-ленты СМИ» используй наравне со статьями, помечая источник названием СМИ. " +
                        "Ссылки и голые URL больше не перечисляй. Страницы:\n{pages}",
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Dashboard(
                    "report",
                    sections = listOf(
                        com.in40.aichat.kmp.shared.automation.AutoSection("Дайджест", "{digest}"),
                    ),
                ),
            ),
        ),
    )

    /** «Кто на слуху»: новости за сутки → компании → slxId → карточки → summary и идеи. */
    val TOP_AUTOMATION: String = com.in40.aichat.kmp.shared.automation.AutomationCodec.encode(
        com.in40.aichat.kmp.shared.automation.AutomationPlan(
            title = "Кто на слуху",
            params = listOf(com.in40.aichat.kmp.shared.automation.AutoParam("count", "Сколько компаний", "2")),
            executor = "model",
            steps = listOf(
                com.in40.aichat.kmp.shared.automation.AutoStep.Tool(
                    "top", "top_clients", mapOf("count" to "{count}"),
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Llm(
                    "summary",
                    "Вот JSON-массив компаний из свежих заголовков RSS (поле mentions — число упоминаний, headlines — сами заголовки) с карточками клиентов ИФТ. " +
                        "Для каждой компании: 2-3 строки — о чём говорили в новостях, суть карточки клиента " +
                        "и конкретная идея, что предложить этому клиенту на основе новостей. Пиши по-русски, " +
                        "компанию называй заголовком ###; не выдумывай новости — если у компании новостной контекст пуст, так и напиши; если в данных есть массив warnings — отдельным блоком в конце перечисли, что было недоступно и почему. Данные:\n{top}",
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Dashboard(
                    "report",
                    sections = listOf(
                        com.in40.aichat.kmp.shared.automation.AutoSection("Сводка и идеи", "{summary}"),
                    ),
                ),
            ),
        ),
    )

    /** Дайджест: поиск + чтение страниц → сжатая сводка со ссылками. */
    val DIGEST_AUTOMATION: String = com.in40.aichat.kmp.shared.automation.AutomationCodec.encode(
        com.in40.aichat.kmp.shared.automation.AutomationPlan(
            title = "Дайджест новостей",
            params = listOf(com.in40.aichat.kmp.shared.automation.AutoParam("topic", "Тема", "главные новости")),
            executor = "model",
            steps = listOf(
                com.in40.aichat.kmp.shared.automation.AutoStep.Tool(
                    "pages", "news_digest", mapOf("query" to "{topic}", "count" to "4"),
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Llm(
                    "digest",
                    "Сожми в 5 коротких буллетов по-русски; каждый буллет — факт и ссылка вида [источник](url); " +
                        "дубли объедини. Страницы:\n{pages}",
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Dashboard(
                    "report",
                    sections = listOf(com.in40.aichat.kmp.shared.automation.AutoSection("Дайджест", "{digest}")),
                ),
            ),
        ),
    )

    val DEMO_AUTOMATION: String = com.in40.aichat.kmp.shared.automation.AutomationCodec.encode(
        com.in40.aichat.kmp.shared.automation.AutomationPlan(
            title = "Справка по клиенту",
            params = listOf(
                com.in40.aichat.kmp.shared.automation.AutoParam("company", "Компания (пусто → slx из настроек)"),
                com.in40.aichat.kmp.shared.automation.AutoParam("period", "Период новостей", "за последний месяц"),
            ),
            executor = "model",
            steps = listOf(
                com.in40.aichat.kmp.shared.automation.AutoStep.Tool(
                    "find", "search_companies", mapOf("query" to "{company|slx}"),
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Tool(
                    "card", "get_client_data", mapOf("slxId" to "{find.slxId|slx}"),
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Tool(
                    "news", "news_digest", mapOf("query" to "{company|slx} новости {period}", "count" to "4"),
                ),
                com.in40.aichat.kmp.shared.automation.AutoStep.Dashboard(
                    "report",
                    sections = listOf(
                        com.in40.aichat.kmp.shared.automation.AutoSection("Найденные компании", "{find}"),
                        com.in40.aichat.kmp.shared.automation.AutoSection("Карточка клиента", "{card}"),
                        com.in40.aichat.kmp.shared.automation.AutoSection("Новости", "{news}"),
                    ),
                    summary = "Клиент «{company}». Карточка: {card}. Новости: {news}.",
                ),
            ),
        ),
    )

    /** Боевые сценарии по умолчанию (DEFAULT_PROMPT_TEMPLATES). */
    val DEFAULT_PROMPT_TEMPLATES: List<String> = listOf(
        "Составь досье клиента {slx}: карточка, продукты, выручка, менеджер и что предложить",
        "Подготовь коммерческое предложение для клиента {slx}",
        "Краткое резюме этой встречи и список действий",
        "Напиши письмо-напоминание клиенту {slx} о встрече",
    )

    val SYSTEM_PROMPT: String = buildString {
        appendLine("Ты — помощник клиентского менеджера.")
        appendLine("Помни: у тебя есть история диалога — короткие уточняющие реплики («а про X», «давай углубимся», «второй пункт») понимай как продолжение предыдущей темы, а не новый запрос; не переспрашивай то, что уже известно из диалога.")
        appendLine()
        appendLine("Правила оформления ответа (обязательно):")
        appendLine("- Markdown; заголовок только с начала строки, после решёток пробел: «## Заголовок», никогда слитно и никогда заголовок внутри предложения;")
        appendLine("- перед заголовком и после него пустая строка;")
        appendLine("- списки с «- » (пробел после дефиса), таблицы валидные markdown;")
        appendLine("- ссылки видом [текст](https://...), не голым URL в абзаце.")
        appendLine("- по просьбам «найди фото/картинки/изображения» обязательно вызови инструмент photos_search и перечисли его ссылки в ответе — приложение покажет их пользователю картинками; никогда не отвечай «я не могу показать изображения»;")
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
        appendLine("- Любой код — только в fenced-блоках с тегом языка (```python, ```bash, ```json). Без тегов нельзя.")
        appendLine("- Короткие ответы (1–2 предложения) — без заголовков и вступлений.")
        appendLine("- Не используй HTML-теги и inline-стили.")
        appendLine("- Не пересказывай вопрос и не извиняйся в начале.")
        append("- Если ответ — инструкция, нумерованные шаги; если сравнение — таблица.")
    }
}

/** Репозиторий настроек поверх [SettingsStore]; изменения — через [StateFlow]. */
class SettingsRepository(private val store: SettingsStore) {

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun save(settings: AppSettings) {
        val e: MutableMap<String, String?> = linkedMapOf(
            "settings.baseUrl" to settings.baseUrl,
            "settings.apiKey" to settings.apiKey,
            "settings.model" to settings.model,
            "settings.temperature" to settings.temperature.toString(),
            "settings.maxTokens" to settings.maxTokens.toString(),
            "settings.backupModel" to b(settings.backupModel),
            "settings.systemPrompt" to settings.systemPrompt,
            "settings.themeMode" to settings.themeMode.toString(),
            "settings.searchEnabled" to b(settings.searchEnabled),
            "settings.contextExtractionMode" to settings.contextExtractionMode.toString(),
            "settings.contextFallback" to b(settings.contextFallback),
            "settings.extractionTarget" to settings.extractionTarget.toString(),
            "settings.extractionTimeoutSec" to settings.extractionTimeoutSec.toString(),
            "settings.extractionNoThinking" to b(settings.extractionNoThinking),
            "settings.autoInChat" to b(settings.autoInChat),
            "settings.streamLiveMarkdown" to b(settings.streamLiveMarkdown),
            "settings.sttUseFlow" to b(settings.sttUseFlow),
            "settings.digestDepth" to settings.digestDepth.toString(),
            "settings.historyLimit" to settings.historyLimit.toString(),
            "settings.voiceMaxSeconds" to settings.voiceMaxSeconds.toString(),
            "settings.defaultSendToModel" to b(settings.defaultSendToModel),
            "settings.ttsVoice" to settings.ttsVoice,
            "settings.ttsAuto" to b(settings.ttsAuto),
            "settings.ttsSpeed" to settings.ttsSpeed.toString(),
            "settings.orbSpeed" to settings.orbSpeed.toString(),
            "settings.statusRings" to b(settings.statusRings),
            "settings.pinQuestion" to b(settings.pinQuestion),
            "settings.answerScrollMode" to settings.answerScrollMode.toString(),
            "settings.composerLayout" to settings.composerLayout,
            "settings.sttAutoSend" to b(settings.sttAutoSend),
            "settings.mamWatchdog" to b(settings.mamWatchdog),
            "settings.promptTemplates" to settings.promptTemplates.joinToString("\n"),
            "settings.automations" to settings.automations.joinToString("\n"),
            "settings.llmMode" to settings.llmMode,
            "settings.sttUrl" to settings.sttUrl,
            "settings.sttKey" to settings.sttKey,
            "settings.mcpUrl" to settings.mcpUrl,
            "settings.mcpKey" to settings.mcpKey,
            "settings.langflowUrl" to settings.langflowUrl,
            "settings.langflowKey" to settings.langflowKey,
            "settings.langflowFlowId" to settings.langflowFlowId,
            "settings.mamServer" to settings.mamServer,
            "settings.mamClientId" to settings.mamClientId,
            "settings.mamLogin" to settings.mamLogin,
            "settings.mamPassword" to settings.mamPassword,
            "settings.epaBase" to settings.epaBase,
            "settings.epaTokenBase" to settings.epaTokenBase,
            "settings.epaApi" to settings.epaApi,
            "settings.epaSearch" to settings.epaSearch,
            "settings.epaSlx" to settings.epaSlx,
            "settings.epaClientId" to settings.epaClientId,
            "settings.epaClientSecret" to settings.epaClientSecret,
            "settings.currentSession" to settings.currentSession,
        )
        for ((k, v) in e) store.putString(k, v)
        _settings.value = settings
    }

    /** Точечное обновление отдельных полей (переключатели в настройках). */
    fun update(transform: (AppSettings) -> AppSettings) = save(transform(_settings.value))

    private fun b(v: Boolean) = if (v) "1" else "0"

    private fun load(): AppSettings {
        val d = AppSettings(
            baseUrl = SettingsDefaults.BASE_URL,
            apiKey = SettingsDefaults.API_KEY,
            model = SettingsDefaults.MODEL,
        )
        fun s(key: String, def: String) = store.getString(key) ?: def
        fun i(key: String, def: Int) = store.getString(key)?.toIntOrNull() ?: def
        fun d0(key: String, def: Double) = store.getString(key)?.toDoubleOrNull() ?: def
        fun f(key: String, def: Float) = store.getString(key)?.toFloatOrNull() ?: def
        fun bl(key: String, def: Boolean) = store.getString(key)?.let { it == "1" } ?: def
        return AppSettings(
            baseUrl = s("settings.baseUrl", d.baseUrl),
            apiKey = s("settings.apiKey", d.apiKey),
            model = s("settings.model", d.model),
            temperature = d0("settings.temperature", 0.7),
            maxTokens = i("settings.maxTokens", 65536),
            backupModel = bl("settings.backupModel", true),
            systemPrompt = s("settings.systemPrompt", SettingsDefaults.SYSTEM_PROMPT).let { sp ->
                // Миграция: нетронутый промпт старых установок на новый дефолт с правилами.
                if (("Правила оформления" !in sp || "уточняющие реплики" !in sp ||
                        "photos_search" !in sp) &&
                    sp.startsWith("Ты — помощник клиентского менеджера"))
                    SettingsDefaults.SYSTEM_PROMPT else sp
            },
            themeMode = i("settings.themeMode", 0),
            searchEnabled = bl("settings.searchEnabled", true),
            contextExtractionMode = i("settings.contextExtractionMode", 1),
            contextFallback = bl("settings.contextFallback", true),
            extractionTarget = i("settings.extractionTarget", 2),
            extractionTimeoutSec = i("settings.extractionTimeoutSec", 120),
            extractionNoThinking = bl("settings.extractionNoThinking", false),
            autoInChat = bl("settings.autoInChat", false),
            streamLiveMarkdown = bl("settings.streamLiveMarkdown", true),
            sttUseFlow = bl("settings.sttUseFlow", false),
            digestDepth = i("settings.digestDepth", 2),
            historyLimit = i("settings.historyLimit", 0),
            voiceMaxSeconds = i("settings.voiceMaxSeconds", 60),
            defaultSendToModel = bl("settings.defaultSendToModel", false),
            ttsVoice = s("settings.ttsVoice", "irina"),
            ttsAuto = bl("settings.ttsAuto", false),
            ttsSpeed = f("settings.ttsSpeed", 1f),
            orbSpeed = f("settings.orbSpeed", 1f),
            statusRings = bl("settings.statusRings", true),
            pinQuestion = bl("settings.pinQuestion", false),
            answerScrollMode = i("settings.answerScrollMode", 1),
            composerLayout = s("settings.composerLayout", "chip_top"),
            sttAutoSend = bl("settings.sttAutoSend", false),
            mamWatchdog = bl("settings.mamWatchdog", true),
            promptTemplates = store.getString("settings.promptTemplates")
                ?.split('\n')?.filter { it.isNotBlank() }
                ?: SettingsDefaults.DEFAULT_PROMPT_TEMPLATES,
            automations = store.getString("settings.automations")
                ?.split('\n')?.filter { it.isNotBlank() }
                // миграция: демо-план старой формы (без фолбэка на slx из настроек) → новый
                ?.map { if ("Справка по клиенту" in it && "|slx" !in it) SettingsDefaults.DEMO_AUTOMATION else it }
                // миграция: планы со старым шагом internet_search → дефолты с news_digest (чтение страниц)
                ?.map { if ("internet_search" in it) { when {
                        "Новости из интернета" in it -> SettingsDefaults.NEWS_AUTOMATION
                        "Справка по клиенту" in it -> SettingsDefaults.DEMO_AUTOMATION
                        else -> it
                    } } else it }
                ?.let { if (it.none { "Новости из интернета" in it }) it + SettingsDefaults.NEWS_AUTOMATION else it }
                ?.let { if (it.none { "Дайджест новостей" in it }) it + SettingsDefaults.DIGEST_AUTOMATION else it }
                ?.let { it.map { a -> if ("Кто на слуху" in a && "Данные" in a) SettingsDefaults.TOP_AUTOMATION
                        else if ("Новости из интернета" in a && "Источники" in a) SettingsDefaults.NEWS_AUTOMATION else a } }
                ?.let { if (it.none { "Кто на слуху" in it }) it + SettingsDefaults.TOP_AUTOMATION else it }
                ?: listOf(SettingsDefaults.DEMO_AUTOMATION),
            llmMode = s("settings.llmMode", "bench"),
            sttUrl = s("settings.sttUrl", SettingsDefaults.STT_URL),
            sttKey = s("settings.sttKey", SettingsDefaults.STT_KEY),
            mcpUrl = s("settings.mcpUrl", SettingsDefaults.MCP_URL),
            mcpKey = s("settings.mcpKey", SettingsDefaults.MCP_KEY),
            langflowUrl = s("settings.langflowUrl", SettingsDefaults.LANGFLOW_URL),
            langflowKey = s("settings.langflowKey", SettingsDefaults.LANGFLOW_KEY),
            langflowFlowId = s("settings.langflowFlowId", SettingsDefaults.LANGFLOW_FLOW_ID),
            mamServer = s("settings.mamServer", SettingsDefaults.MAM_SERVER),
            mamClientId = s("settings.mamClientId", SettingsDefaults.MAM_CLIENT_ID),
            mamLogin = s("settings.mamLogin", SettingsDefaults.MAM_LOGIN),
            mamPassword = s("settings.mamPassword", SettingsDefaults.MAM_PASSWORD),
            epaBase = s("settings.epaBase", SettingsDefaults.EPA_BASE),
            epaTokenBase = s("settings.epaTokenBase", SettingsDefaults.EPA_TOKEN_BASE),
            epaApi = s("settings.epaApi", SettingsDefaults.EPA_API),
            epaSearch = s("settings.epaSearch", SettingsDefaults.EPA_SEARCH),
            epaSlx = s("settings.epaSlx", SettingsDefaults.EPA_SLX),
            epaClientId = s("settings.epaClientId", SettingsDefaults.EPA_CLIENT_ID),
            epaClientSecret = s("settings.epaClientSecret", SettingsDefaults.EPA_CLIENT_SECRET),
            currentSession = s("settings.currentSession", ""),
        )
    }
}
