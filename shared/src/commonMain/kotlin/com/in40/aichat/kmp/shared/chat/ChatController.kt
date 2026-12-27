package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.db.createDriver
import com.in40.aichat.kmp.shared.epa.EpaClient
import com.in40.aichat.kmp.shared.epa.MamBridge
import com.in40.aichat.kmp.shared.epa.createMamBridge
import com.in40.aichat.kmp.shared.net.ChatEvent
import com.in40.aichat.kmp.shared.net.IftFrontendTools
import com.in40.aichat.kmp.shared.net.ChatMessage
import com.in40.aichat.kmp.shared.net.ChatFile
import com.in40.aichat.kmp.shared.util.AppLog
import com.in40.aichat.kmp.shared.net.ChatRequest
import com.in40.aichat.kmp.shared.net.LangflowClient
import com.in40.aichat.kmp.shared.net.OpenAiClient
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.net.ToolCall
import com.in40.aichat.kmp.shared.settings.AppSettings
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.SettingsDefaults
import com.in40.aichat.kmp.shared.tools.McpToolClient
import com.in40.aichat.kmp.shared.tools.ToolDispatcher
import com.in40.aichat.kmp.shared.tools.ToolRegistry
import com.in40.aichat.kmp.shared.util.ContextExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.put
import com.in40.aichat.kmp.shared.stt.SttClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Общее состояние чата: несколько диалогов-сессий, история из БД, system-промпт,
 * tool-цикл, оценка ответов. Один контроллер используют Android и iOS.
 */
class ChatController(
    private val settingsRepo: SettingsRepository,
    private val chatRepo: ChatRepository = ChatRepository(ChatDatabase(createDriver())),
    private val client: OpenAiClient = OpenAiClient(),
    mamProvider: () -> MamBridge = { createMamBridge() },
) {
    // MAM SDK ленивый: getInstance/authenticate могут блокировать сеть ИФТ —
    // не должны тормозить первый кадр приложения.
    private val mam: MamBridge by lazy(mamProvider)
    data class UiMessage(
        val id: Long?,
        val role: Role,
        val content: String,
        val rating: Long? = null,
        val attachments: List<Attachment> = emptyList(),
    )

    /** Идентификатор сессии Langflow (постоянный на запуск приложения). */
    /** Сессия Langflow = id диалога: память флоу изолирована per-dialog, а не на всё приложение. */
    private fun lfSession(sid: String): String = "kmp-" + sid

    // --- диалоги (сессии) -------------------------------------------------------

    private val _dialog: MutableStateFlow<String> = MutableStateFlow(initDialog())
    val dialog: StateFlow<String> = _dialog.asStateFlow()

    private fun initDialog(): String {
        val saved = settingsRepo.settings.value.currentSession
        if (saved.isNotEmpty() && chatRepo.sessions().any { it.id == saved }) return saved
        val id = chatRepo.createSession()
        settingsRepo.update { it.copy(currentSession = id) }
        return id
    }

    fun dialogs(): List<ChatRepository.SessionRow> = chatRepo.sessionRows()

    /** ⋮ в списке диалогов (как в бою): переименовать. */
    fun renameDialog(id: String, title: String) =
        chatRepo.renameSession(id, title.trim().ifBlank { "AI Chat" })

    fun dialogTitle(): String = chatRepo.sessionTitle(_dialog.value) ?: "Диалог"

    fun switchDialog(id: String) {
        if (id == _dialog.value) return
        settingsRepo.update { it.copy(currentSession = id) }
        _dialog.value = id
        _messages.value = chatRepo.history(id).map { UiMessage(it.id, it.role, it.content, it.rating, Attachment.decode(it.attachments)) }
        slotCacheKey = ""
        if (jobSid == id && liveSid == id) {
            _streaming.value = true
            _streamingText.value = liveBuf?.toString().orEmpty()
        } else {
            _streaming.value = false
            _streamingText.value = ""
        }
    }

    fun newDialog() {
        val id = chatRepo.createSession()
        settingsRepo.update { it.copy(currentSession = id) }
        _dialog.value = id
        _messages.value = emptyList()
        slotCacheKey = ""
        // чужие фоновые прогоны не должны показывать в новом диалоге свой прогресс/стоп
        _streaming.value = false
        _streamingText.value = ""
        _status.value = null
    }

    fun deleteDialog(id: String) {
        chatRepo.deleteSession(id)
        if (id == _dialog.value) newDialog()
    }

    // --- сообщения ---------------------------------------------------------------

    private val _messages = MutableStateFlow(
        chatRepo.history(_dialog.value).map { UiMessage(it.id, it.role, it.content, it.rating) }
    )
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    /** Текст ответа, прилетающий стримом (ещё не сохранён). */
    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _streaming = MutableStateFlow(false)
    val streaming: StateFlow<Boolean> = _streaming.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Крюки для потоковой озвучки: старт/дельты/конец генерации ответа. */
    interface TtsHooks {
        fun onStreamStart()
        fun onDelta(text: String)
        fun onStreamEnd()
    }

    var ttsHooks: TtsHooks? = null

    /** slxId для подстановки в шаблоны: из настроек (в бою — из MDM). */
    fun slx(): String = settingsRepo.settings.value.epaSlx

    fun ratingStats(): Pair<Int, Int> = chatRepo.ratingStats()

    // --- слоты сценариев -------------------------------------------------------

    private val _slotInfo = MutableStateFlow<Map<String, String>>(emptyMap())
    val slotInfo: StateFlow<Map<String, String>> = _slotInfo.asStateFlow()
    private val _slotsBusy = MutableStateFlow(false)
    val slotsBusy: StateFlow<Boolean> = _slotsBusy.asStateFlow()
    private val _slotsNote = MutableStateFlow<String?>(null)
    val slotsNote: StateFlow<String?> = _slotsNote.asStateFlow()
    /** Скоуп вне жизненного цикла Compose: поворот экрана не рвёт генерацию/автоматизации. */
    private val bgScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default,
    )

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private var slotCacheKey = ""
    private var slotCache: Map<String, String> = emptyMap()

    init {
        // Боевые сценарии по умолчанию, если библиотека пуста.
        if (chatRepo.templates().isEmpty()) {
            SettingsDefaults.DEFAULT_PROMPT_TEMPLATES.forEach { chatRepo.addTemplate(it.take(48), it) }
        }
    }

    /**
     * Пересчитать слоты для окна «Сценарии» (порт боевого refreshSlots):
     * режим 1 — только regex, 2 — только модель, 3 — regex + дозаполнение моделью.
     */
    fun refreshSlots(scope: CoroutineScope) {
        val s = settingsRepo.settings.value
        if (s.contextExtractionMode == 0) {
            _slotInfo.value = emptyMap(); _slotsBusy.value = false; return
        }
        val key = _dialog.value + ":" + _messages.value.size
        if (key == slotCacheKey) {
            _slotInfo.value = slotCache; _slotsBusy.value = false; return
        }
        scope.launch {
            val msgs = _messages.value
            val regex = if (s.contextExtractionMode == 2) emptyMap()
            else ContextExtractor.extract(msgs.map { it.content })
            _slotInfo.value = regex
            if (s.contextExtractionMode < 2) {
                slotCacheKey = key; slotCache = regex
                _slotsBusy.value = false
                return@launch
            }
            _slotsBusy.value = true
            val (llm, note) = extractWithModel(s, msgs)
            val merged = regex + llm.filterKeys { it !in regex }
            slotCacheKey = key; slotCache = merged
            _slotInfo.value = merged; _slotsBusy.value = false; _slotsNote.value = note
        }
    }

    /** Слой B: один запрос «верни JSON с сущностями»; цель — по настройке extractionTarget. */
    private suspend fun extractWithModel(
        s: AppSettings, msgs: List<UiMessage>,
    ): Pair<Map<String, String>, String> {
        val dialogText = msgs.takeLast(20).joinToString("\n") {
            (if (it.role == Role.USER) "Клиент: " else "Модель: ") + it.content.take(500)
        }
        val prompt = "Извлеки из диалога сущности и верни ТОЛЬКО JSON вида " +
            "{\"client\":\"...\",\"company\":\"...\",\"inn\":\"...\",\"date\":\"...\",\"slx\":\"...\"}. " +
            "Если сущности нет — пропусти ключ. Диалог:\n$dialogText"
        val useFlow = when (s.extractionTarget) { 0 -> false; 1 -> true; else -> s.llmMode == "flow" }
        val sb = StringBuilder()
        val outcome = runCatching {
            kotlinx.coroutines.withTimeout(s.extractionTimeoutSec * 1000L) {
                if (useFlow) {
                    sb.append(flowAsk(s, prompt))
                } else {
                    val req = ChatRequest(s.baseUrl, s.apiKey, s.model, listOf(ChatMessage(Role.USER, prompt)), maxTokens = s.maxTokens, noThinking = s.extractionNoThinking)
                    client.streamChatFallback(req, backupReq(s, req))
                        .collect { ev -> if (ev is ChatEvent.Content) sb.append(ev.text) }
                }
            }
        }
        val note = outcome.fold(
            onSuccess = { "модель (${if (useFlow) "ИФТ" else "внешняя"})" },
            onFailure = { "сбой: ${it.message?.take(60) ?: it.javaClass.simpleName}" },
        )
        return ContextExtractor.parseSlotsJson(sb.toString()) to note
    }

    /** Подстановка слотов из контекста диалога (не из настроек) с учётом слоя D. */
    fun fillTemplate(body: String): String {
        val s = settingsRepo.settings.value
        return if (s.contextFallback) ContextExtractor.fillWithFallback(body, _slotInfo.value)
        else ContextExtractor.fill(body, _slotInfo.value)
    }

    /**
     * Отправляемый/хранимый текст: набранное сообщение плюс fenced-блок на каждый
     * текстовый файл (боевой composeBody). Картинки в тело не попадают — частями.
     */
    private fun composeBody(text: String, staged: List<PendingAttachment>): String {
        val sb = StringBuilder(text)
        staged.filter { it.kind == AttachmentKind.TEXT }.forEach { file ->
            if (sb.isNotEmpty()) sb.append("\n\n")
            sb.append(Attachment.textBlock(file.name, file.text.orEmpty()))
        }
        return sb.toString().trim()
    }


    // --- Автоматизации (детерминированные цепочки поверх инструментов) --------

    private val _autoStatus = MutableStateFlow<String?>(null)
    val autoStatus: StateFlow<String?> = _autoStatus.asStateFlow()
    private val _autoResult = MutableStateFlow<com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result?>(null)
    val autoResult: StateFlow<com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result?> = _autoResult.asStateFlow()

    fun automationPlans(): List<Pair<String, String>> =
        settingsRepo.settings.value.automations.mapNotNull { raw ->
            com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw)?.title?.let { it to raw }
        }

    /** Добавить готовый текст как ответ ассистента (результат автоматизации в диалог). */
    fun appendAssistantMessage(text: String) {
        val sid = _dialog.value
        val id = chatRepo.insertAndId(sid, Role.ASSISTANT, text)
        _messages.update { it + UiMessage(id, Role.ASSISTANT, text) }
    }

    /** Запуск автоматизации в НОВОМ диалоге: видно прогресс, результат — сообщением. */
    fun runAutomationInChat(planRaw: String, inputs: Map<String, String>, scope: CoroutineScope) {
        val plan = com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(planRaw) ?: return
        newDialog()
        val label = plan.title + (inputs["count"]?.let { " (TOP-$it)" } ?: "")
        val sid = _dialog.value
        val uid = chatRepo.insertAndId(sid, Role.USER, label)
        _messages.update { it + UiMessage(uid, Role.USER, label) }
        job = bgScope.launch {
            jobSid = sid
            _streaming.value = true
            _status.value = "«${plan.title}»: ищем новости и компании…"
            val mine = { _dialog.value == sid }
            automationExecFlow = plan.executor
            val s = settingsRepo.settings.value
            val epa = EpaClient(mam, EpaClient.EpaSettings(baseUrl = s.epaBase, tokenBase = s.epaTokenBase))
            val dispatcher = ToolDispatcher(McpToolClient(s.mcpUrl, s.mcpKey), epa, s.epaApi, s.epaSearch, s.epaSlx, llmCall = automationLlm(), llmModel = modelLlm())
            val exec = com.in40.aichat.kmp.shared.automation.AutomationExecutor(
                toolCall = { name, args -> dispatcher.execute(name, args) },
                llmCall = automationLlm(),
                onProgress = { if (mine()) _status.value = it },
            )
            val res = exec.run(plan, inputs, mapOf("slx" to s.epaSlx))
            if (mine()) { _status.value = null; _streaming.value = false }
            val text = when (res) {
                is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Html ->
                    res.md + dispatcher.photosMd() + dispatcher.sourcesMd()
                is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Text -> res.text
                is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Failed ->
                    "Сбой «${plan.title}» на шаге ${res.stepId}: ${res.message}"
            }
            // результат уходит в свой диалог, даже если пользователь уже ушёл в другой
            if (mine()) appendAssistantMessage(text)
            else chatRepo.insertAndId(sid, Role.ASSISTANT, text)
        }
    }

    /** Диспетчер текущего send'а: автоматизация-инструмент добавляет источники в тот же список. */
    private var activeDispatcher: com.in40.aichat.kmp.shared.tools.ToolDispatcher? = null

    /** Распознать wav: прямым эндпоинтом или ИФТ Langflow-flow (переключатель в настройках). */
    suspend fun sttTranscribe(wav: ByteArray): String {
        val s = settingsRepo.settings.value
        return if (s.sttUseFlow) SttClient().transcribeFlow(
            com.in40.aichat.kmp.shared.settings.SettingsDefaults.STT_FLOW_URL,
            com.in40.aichat.kmp.shared.settings.SettingsDefaults.STT_FLOW_KEY,
            com.in40.aichat.kmp.shared.settings.SettingsDefaults.STT_FLOW_ID, wav,
        ) else SttClient().transcribe(s.sttUrl, s.sttKey, wav)
    }

    fun automationPlanOf(raw: String): com.in40.aichat.kmp.shared.automation.AutomationPlan? =
        com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw)

    fun addAutomation(planRaw: String) =
        settingsRepo.update { it.copy(automations = it.automations + planRaw) }

    fun deleteAutomation(title: String) = settingsRepo.update { st ->
        st.copy(automations = st.automations.filterNot { raw ->
            com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw)?.title == title
        })
    }

    fun clearAutomationResult() { _autoResult.value = null }

    /** Последний собранный дашборд (title, html): доступен из чата полосой «Открыть». */
    private val _autoHtml = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
    val autoHtml: kotlinx.coroutines.flow.StateFlow<Pair<String, String>?> = _autoHtml
    fun setAutoHtml(v: Pair<String, String>?) { _autoHtml.value = v }

    /** Цель последней отправки в диалоге — для режима «active» у автоматизаций. */
    private var lastTarget: String? = null

    fun setAutomationExecutor(title: String, executor: String) = settingsRepo.update { st ->
        st.copy(automations = st.automations.map { raw ->
            val plan = com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw)
            if (plan?.title == title) com.in40.aichat.kmp.shared.automation.AutomationCodec.encode(plan.copy(executor = executor))
            else raw
        })
    }

    /**
     * Ключ по URL: внутренний контур (chcp-if.test) — внутренний ключ, бенч
     * (sorokinonline) — бенчевый. Спасает от устаревшего сохранённого значения
     * после обновления (настройки при -r установке не сбрасываются).
     */
    private fun langflowKeyFor(s: AppSettings): String {
        val internal = "chcp-if" in s.langflowUrl || "vtb.ru" in s.langflowUrl
        return when {
            internal && (s.langflowKey.isBlank() || s.langflowKey == com.in40.aichat.kmp.shared.settings.SettingsDefaults.LANGFLOW_KEY_BENCH) ->
                com.in40.aichat.kmp.shared.settings.SettingsDefaults.LANGFLOW_KEY
            !internal && s.langflowKey == com.in40.aichat.kmp.shared.settings.SettingsDefaults.LANGFLOW_KEY ->
                com.in40.aichat.kmp.shared.settings.SettingsDefaults.LANGFLOW_KEY_BENCH
            else -> s.langflowKey
        }
    }

    /**
     * Свободный вопрос через ИФТ-флоу по контракту v1: input_value — JSON-строка
     * {"q": вопрос, "tools": []} (пустой tools = просто ответ текстом), через туннель.
     */
    private suspend fun flowAsk(s: AppSettings, question: String, system: String = ""): String =
        LangflowClient().run(
            s.langflowUrl, langflowKeyFor(s), s.langflowFlowId,
            kotlinx.serialization.json.buildJsonObject {
                if (system.isNotBlank()) put("messages", kotlinx.serialization.json.buildJsonArray {
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("role", "system"); put("content", system)
                    })
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("role", "user"); put("content", question)
                    })
                }) else put("q", question)
                put("tools", kotlinx.serialization.json.buildJsonArray { })
            }.toString(),
            lfSession(_dialog.value), tunnel = mam.tunnelClient(),
        )

    /** Резервный запрос на 35B (chat122b), если основная внешняя модель недоступна. */
    private fun backupReq(s: AppSettings, main: ChatRequest): ChatRequest? =
        if (!s.backupModel || s.baseUrl == com.in40.aichat.kmp.shared.settings.SettingsDefaults.BACKUP_URL) null
        else main.copy(baseUrl = com.in40.aichat.kmp.shared.settings.SettingsDefaults.BACKUP_URL,
            apiKey = s.apiKey.ifBlank { "sk-22c7d786a8c5f6cdd6e0ef3b88cdb9d1d7f435ba31726dff" },
            model = com.in40.aichat.kmp.shared.settings.SettingsDefaults.BACKUP_MODEL)

    /** LLM-шаги автоматизаций: исполнитель из плана (ИФТ/внешняя/активная цель). */
    /** Внутренние LLM-нужды инструментов (перевод запроса фото): всегда внешняя модель,
     *  с резервом — ИФТ для служебных вызовов недоступен без тоннеля. */
    private fun modelLlm(): suspend (String, String) -> String {
        val s = settingsRepo.settings.value
        return { sys, prompt ->
            val sb = StringBuilder()
            val req = ChatRequest(
                s.baseUrl, s.apiKey, s.model,
                listOf(ChatMessage(Role.SYSTEM, sys), ChatMessage(Role.USER, prompt)),
                maxTokens = 64, // перевод/классификация: длинные ответы не нужны, а 65536 тормозит вызов
            )
            client.streamChatFallback(req, backupReq(s, req))
                .collect { ev -> if (ev is ChatEvent.Content) sb.append(ev.text) }
            sb.toString()
        }
    }

    /** Вызовы инструментов, напечатанные моделью как текст {"tool_calls": [...]}. */
    private fun parseTextToolCalls(text: String): List<ToolCall> = runCatching {
        val key = text.indexOf("\"tool_calls\"")
        if (key < 0) return emptyList()
        val start = text.lastIndexOf('{', key)
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return emptyList()
        val json = kotlinx.serialization.json.Json
        val obj = json.parseToJsonElement(text.substring(start, end + 1))
            as? kotlinx.serialization.json.JsonObject ?: return emptyList()
        val arr = obj["tool_calls"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
        arr.mapIndexedNotNull { n, el ->
            val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapIndexedNotNull null
            val f = o["function"] as? kotlinx.serialization.json.JsonObject
                ?: return@mapIndexedNotNull null
            val name = (f["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                ?: return@mapIndexedNotNull null
            val args = (f["arguments"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "{}"
            val id = (o["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                ?: ("call_text_" + n)
            ToolCall(id, name, args)
        }
    }.getOrDefault(emptyList())

    private fun automationLlm(): suspend (String, String) -> String {
        val s = settingsRepo.settings.value
        return { sys, prompt ->
            val useFlow = automationExecFlow == "flow" ||
                (automationExecFlow == "active" && lastTarget != "model")
            val sb = StringBuilder()
            if (useFlow) {
                sb.append(flowAsk(s, prompt, system = sys))
            } else {
                val req = ChatRequest(
                    s.baseUrl, s.apiKey, s.model,
                    listOf(ChatMessage(Role.SYSTEM, sys), ChatMessage(Role.USER, prompt)),
                    maxTokens = s.maxTokens,
                )
                client.streamChatFallback(req, backupReq(s, req))
                    .collect { ev -> if (ev is ChatEvent.Content) sb.append(ev.text) }
            }
            sb.toString()
        }
    }

    /** Какой исполнитель выбран у текущего прогона (ставит runAutomation/runAutomationSync). */
    private var automationExecFlow: String = "flow"

    /** Имя инструмента → JSON плана (run_automation_N по порядку списка). */
    private fun automationByName(): Map<String, String> =
        settingsRepo.settings.value.automations.mapIndexed { i, raw ->
            "run_automation_${i + 1}" to raw
        }.toMap()

    /**
     * Автоматизации как инструменты: модель (внешняя или ИФТ-флоу) может вызвать
     * их сама — в том числе по голосовой просьбе «запусти справку по клиенту».
     */
    fun automationTools(): List<com.in40.aichat.kmp.shared.net.ToolDef> =
        settingsRepo.settings.value.automations.mapIndexedNotNull { i, raw ->
            val plan = com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw) ?: return@mapIndexedNotNull null
            com.in40.aichat.kmp.shared.net.ToolDef(
                name = "run_automation_${i + 1}",
                description = "Запускает пользовательскую автоматизацию «${plan.title}». " +
                    "ОБЯЗАТЕЛЬНО используй этот инструмент, когда пользователь просит «${plan.title}» " +
                    "или описывает такую задачу, — вместо обычного ответа текстом. " +
                    "Параметры: " + plan.params.joinToString("; ") { "${it.name} — ${it.label}" } +
                    ". Возвращает JSON с собранными данными (карточка клиента, новости).",
                parametersJson = """{"type":"object","properties":{""" +
                    plan.params.joinToString(",") {
                        """"${it.name}":{"type":"string","description":"${it.label}"}"""
                    } + "},\"required\":[" +
                    plan.params.joinToString(",") { "\"" + it.name + "\"" } + "]}",
            )
        }

    /** Синхронный прогон (для вызова как инструмента): результат и в UI, и модели. */
    private suspend fun runAutomationSync(raw: String, inputs: Map<String, String>): String {
        val plan = com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw)
            ?: return "Некорректный план автоматизации"
        automationExecFlow = plan.executor
        val s = settingsRepo.settings.value
        val epa = EpaClient(mam, EpaClient.EpaSettings(baseUrl = s.epaBase, tokenBase = s.epaTokenBase))
        val dispatcher = activeDispatcher ?: ToolDispatcher(McpToolClient(s.mcpUrl, s.mcpKey), epa, s.epaApi, s.epaSearch, s.epaSlx, llmCall = automationLlm(), llmModel = modelLlm())
        val exec = com.in40.aichat.kmp.shared.automation.AutomationExecutor(
            toolCall = { name, args -> dispatcher.execute(name, args) },
            llmCall = automationLlm(),
            onProgress = { _autoStatus.value = it },
        )
        return when (val r = exec.run(plan, inputs, mapOf("slx" to (_slotInfo.value["slx"]?.takeIf { it.isNotBlank() } ?: s.epaSlx)))) {
            is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Html -> r.dataJson
            is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Text -> r.text
            is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Failed ->
                "Сбой автоматизации «${plan.title}» на шаге ${r.stepId}: ${r.message}"
        }
    }

    fun runAutomation(planRaw: String, inputs: Map<String, String>, scope: CoroutineScope) {
        val plan = com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(planRaw) ?: return
        _autoResult.value = null
        val sid = _dialog.value
        jobSid = sid
        bgScope.launch {
            _autoStatus.value = "Запуск «${plan.title}»…"
            val mine = { _dialog.value == sid }
            automationExecFlow = plan.executor
            val s = settingsRepo.settings.value
            val epa = EpaClient(mam, EpaClient.EpaSettings(baseUrl = s.epaBase, tokenBase = s.epaTokenBase))
            val dispatcher = ToolDispatcher(McpToolClient(s.mcpUrl, s.mcpKey), epa, s.epaApi, s.epaSearch, s.epaSlx, llmCall = automationLlm(), llmModel = modelLlm())
            val exec = com.in40.aichat.kmp.shared.automation.AutomationExecutor(
                toolCall = { name, args -> dispatcher.execute(name, args) },
                llmCall = automationLlm(),
                onProgress = { if (mine()) _autoStatus.value = it },
            )
            val res = exec.run(plan, inputs, mapOf("slx" to (_slotInfo.value["slx"]?.takeIf { it.isNotBlank() } ?: s.epaSlx))).let {
                if (it is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Html) it.copy(md = it.md + dispatcher.photosMd() + dispatcher.sourcesMd()) else it
            }
            if (mine()) {
                _autoStatus.value = null
                _autoResult.value = res
            } else if (res is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Html) {
                // пользователь ушёл в другой диалог — результат в свой, молча
                chatRepo.insertAndId(sid, Role.ASSISTANT, res.md)
            }
        }
    }

    /** LLM-компилятор: пользовательское описание → план автоматизации (JSON). */
    suspend fun compileAutomation(description: String): String? {
        val s = settingsRepo.settings.value
        val meta = """Составь план автоматизации по описанию: «${'$'}description».
Доступные инструменты:
- search_companies(аргумент query) — поиск компаний по названию, ответ JSON со slxId внутри;
- get_client_data(аргумент slxId) — карточка клиента ИФТ;
- internet_search(аргументы query, count) — поиск в интернете;
- news_digest(аргументы query, count) — поиск + текст найденных страниц (для дайджестов);
- photos_search(аргументы query, count) — поиск фото в интернете, возвращает прямые ссылки на картинки;
- top_clients(аргумент count) — новости за сутки → TOP-N компаний → slxId → карточки ИФТ;
- get_current_datetime() — текущие дата и время.
Ответь СТРОГО одним JSON без пояснений по схеме:
{"title":"название","executor":"flow|model|active","params":[{"name":"latynica","label":"подпись","default":""}],
"steps":[{"id":"s1","tool":"search_companies","args":{"query":"{latynica}"}},
{"id":"s2","tool":"get_client_data","args":{"slxId":"{s1.slxId}"}},
{"id":"itog","dashboard":{"sections":[{"title":"подпись","from":"{s2}"},{"title":"ещё","from":"{s1}"}],"summary":"промпт краткого вывода (можно пустая строка)"}}]}
Последний шаг — dashboard. Подстановки: {param}, {shag}, {shag.klyuch}."""
        return runCatching {
            val sb = StringBuilder()
            val req = ChatRequest(
                s.baseUrl, s.apiKey, s.model,
                listOf(
                    ChatMessage(Role.SYSTEM, "Ты — составитель планов автоматизации. Отвечай только валидным JSON."),
                    ChatMessage(Role.USER, meta),
                ),
                maxTokens = s.maxTokens,
            )
            client.streamChatFallback(req, backupReq(s, req))
                .collect { ev -> if (ev is ChatEvent.Content) sb.append(ev.text) }
            val raw = sb.toString().trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw)?.let {
                com.in40.aichat.kmp.shared.automation.AutomationCodec.encode(it)
            }
        }.getOrNull()
    }


    private var job: kotlinx.coroutines.Job? = null
    /** Диалог-владелец текущего job: ⏹ и UI-обновления только для него. */
    private var jobSid: String? = null

    /** Буфер недопечатанного текста активного чата: возвращение в диалог допечатывает его. */
    private var liveBuf: StringBuilder? = null
    private var liveSid: String? = null

    fun send(
        text: String,
        scope: CoroutineScope,
        target: String? = null,
        staged: List<PendingAttachment> = emptyList(),
    ) {
        val trimmed = text.trim()
        if ((trimmed.isEmpty() && staged.isEmpty()) || _streaming.value) return
        _error.value = null
        _status.value = null
        val sid = _dialog.value
        val body = composeBody(trimmed, staged)
        val attJson = Attachment.encode(staged.map { it.toAttachment() })
        val userId = chatRepo.insertAndId(sid, Role.USER, body, attJson)
        // Заголовок диалога — первый вопрос (как в бою).
        if (_messages.value.none { it.role == Role.USER }) {
            chatRepo.renameSession(sid, trimmed.ifBlank { staged.firstOrNull()?.name ?: "Файл" }.take(48))
        }
        _messages.update { it + UiMessage(userId, Role.USER, body, attachments = staged.map { it.toAttachment() }) }
        job = bgScope.launch {
            jobSid = sid
            _streaming.value = true
            _streamingText.value = ""
            ttsHooks?.onStreamStart()
            // Ответ копим локально и пишем в UI только пока открыт свой диалог:
            // переключение/новый диалог во время генерации не должен переливать
            // текст и историю в чужой диалог.
            val answerBuf = StringBuilder()
            liveBuf = answerBuf
            liveSid = sid
            val mine = { _dialog.value == sid }
            try {
            val s = settingsRepo.settings.value
            val mode = target ?: s.llmMode
            lastTarget = mode
            var msgs = buildList {
                add(ChatMessage(Role.SYSTEM, s.systemPrompt))
                chatRepo.history(sid).forEach { m ->
                    val att = Attachment.decode(m.attachments)
                    add(ChatMessage(
                        m.role, m.content,
                        images = att.mapNotNull { a -> a.dataUrl.takeIf { a.kind == AttachmentKind.IMAGE } },
                        files = att.mapNotNull { a ->
                            a.dataUrl?.let { ChatFile(a.name, a.mime, it.substringAfter("base64,", it)) }
                                ?.takeIf { a.kind == AttachmentKind.DOCUMENT }
                        },
                    ))
                }
            }
            // Бюджет контекста: окно из настроек (по умолчанию — вся история),
            // каждое сообщение ≤4000 и суммарно ≤40000 симв. — скользящее окно
            // с бюджетом (best practice: капать контекст, а не слать без лимита:
            // дайджесты на десятки килосимов иначе вытесняют окно и роняют запрос).
            val window = if (s.historyLimit <= 0) Int.MAX_VALUE else s.historyLimit
            msgs = run {
                val kept = ArrayList<ChatMessage>()
                var total = 0
                for (m in msgs.drop(1).takeLast(window).asReversed()) {
                    val c = if (m.content.length > 4000) m.content.take(4000) + "…" else m.content
                    if (total + c.length > 40000) break
                    total += c.length
                    kept.add(m.copy(content = c))
                }
                AppLog.add("send: история " + kept.size + " сообщ. [" +
                    kept.asReversed().joinToString("") { if (it.role == Role.USER) "Я" else "М" } +
                    "] ~" + total + " симв.")
                listOf(msgs.first()) + kept.asReversed()
            }
            val mcp = McpToolClient(s.mcpUrl, s.mcpKey)
            val epa = EpaClient(
                mam,
                EpaClient.EpaSettings(baseUrl = s.epaBase, tokenBase = s.epaTokenBase),
            )
            val autoMap = automationByName()
            val dispatcher = ToolDispatcher(mcp, epa, s.epaApi, s.epaSearch, s.epaSlx, llmCall = automationLlm(), llmModel = modelLlm(),
                automationCall = { name, argsJson ->
                    val raw = autoMap[name] ?: return@ToolDispatcher null
                    val inputs = runCatching {
                        kotlinx.serialization.json.Json.parseToJsonElement(argsJson)
                            .let { it as? kotlinx.serialization.json.JsonObject }
                            ?.mapValues { (_, v) -> (v as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty() }
                    }.getOrNull().orEmpty()
                    runAutomationSync(raw, inputs)
                },
            )
            activeDispatcher = dispatcher
            // Боевой критерий EPA-доступности: заполненные поля настроек, а не факт авторизации MAM.
            val epaReady = s.epaBase.isNotBlank() && s.epaApi.isNotBlank() &&
                s.mamLogin.isNotBlank() && s.mamPassword.isNotBlank()
            val toolDefs = ToolRegistry.forSettings(s.searchEnabled, epaReady || mam.available) + automationTools()
            // Страховка: модель не всегда зовёт photos_search (особенно резервная 122b).
            // На явную просьбу о фото ищем сами — блок [[ФОТО]] приложится к ответу.
            if (s.searchEnabled && Regex("(?i)фото|картинк|изображ").containsMatchIn(trimmed)) {
                _status.value = "ищем фото…"
                val q = trimmed
                    .replace(Regex("(?i)найди|найти|покажи|ищи|погугли|пожалуйста"), " ")
                    .replace(Regex("\\s+"), " ").trim()
                    .filterNot { it == '"' || it == '\\' }.ifEmpty { trimmed }
                AppLog.add("photos: принудительный поиск по реплике «" + q.take(40) + "»")
                runCatching {
                    dispatcher.execute(ToolDispatcher.TOOL_PHOTOS, "{\"query\":\"$q\",\"count\":\"4\"}")
                }
                if (dispatcher.photos.isNotEmpty()) {
                    // Модель должна знать, что фото уже есть: иначе честно жалуется,
                    // что «не может показать изображения», хотя блок [[ФОТО]] под ответом.
                    // ВАЖНО: пометку кладём в тело последней реплики пользователя — сообщение
                    // с ролью system посреди истории шаблон Qwen (vLLM) молча выбрасывает.
                    val note = "\n\n(Служебно: приложение уже нашло фото и покажет их пользователю " +
                        "картинками: " + dispatcher.photos.joinToString(" ") +
                        ". Не пиши, что не можешь показать изображения, — просто подпиши, что нашлось.)"
                    val i = msgs.indexOfLast { it.role == Role.USER }
                    if (i >= 0) msgs = msgs.mapIndexed { j, m ->
                        if (j == i) m.copy(content = m.content + note) else m
                    }
                }
            }
            if (mode == "flow") {
                // ИФТ: Frontend Tools поверх Langflow-флоу (tool-цикл ≤5 раундов).
                // Внутренний контур требует тоннеля WorksPad — боевой Transport.
                val tunnel = mam.tunnelClient()
                AppLog.add("send → ИФТ ${s.langflowUrl} flow=${s.langflowFlowId} tunnel=${if (tunnel != null) "SDK" else "НЕТ"}")
                if (tunnel == null && s.langflowUrl.contains("chcp-if")) {
                    // Внутренний контур без туннеля недоступен в принципе — честная ошибка вместо reset.
                    _error.value = "ИФТ требует туннель WorksPad, а он не поднят (сбой MDM-агента). " +
                        "Отправьте зелёной кнопкой — через внешнюю модель."
                    _streaming.value = false
                    return@launch
                }
                runCatching {
                    // Память флоу короткая/не сессионная — контекст диалога подкладываем
                    // сами: последние реплики из нашей БД прямо в тексте вопроса.
                    // msgs — сохранённая история БЕЗ текущего вопроса (он в trimmed),
                    // drop(1) — сбросить системный промпт.
                    // Окно широкое (16 реплик): цепочка коротких уточняющих вопросов
                    // вытесняла настоящую тему диалога за 8-сообщенный край.
                    val hist = msgs.drop(1).takeLast(window)
                        .filter { it.role == Role.USER || it.role == Role.ASSISTANT }
                        .joinToString("\n") { m ->
                            (if (m.role == Role.USER) "В: " else "О: ") +
                                m.content.substringBefore("\n\n[[").take(1000)
                        }.take(30000)
                    val iftQuery = if (hist.isBlank()) trimmed
                        else "Контекст предыдущих реплик диалога (для связности ответа):\n$hist\n\n" +
                            "Новый вопрос: $trimmed"
                    AppLog.add("ИФТ: контекст " + hist.length + " симв., вопрос " + trimmed.length)
                    IftFrontendTools(LangflowClient(), dispatcher).run(
                        s.langflowUrl, langflowKeyFor(s), s.langflowFlowId, lfSession(sid),
                        iftQuery, toolDefs, { status -> _status.value = status },
                        files = msgs.lastOrNull { it.role == Role.USER }?.files.orEmpty(),
                        tunnel = tunnel,
                        system = s.systemPrompt,
                    )
                }.onSuccess { if (mine()) { answerBuf.append(it); _streamingText.value = it }; ttsHooks?.onDelta(it) }
                    .onFailure { if (mine()) _error.value = it.message }
            } else {
                AppLog.add("send → внешняя модель ${s.baseUrl} model=${s.model}")
                var round = 0
                while (round < 4) {
                    round++
                    val roundStart = answerBuf.length
                    var calls = mutableListOf<ToolCall>()
                    client.streamChatFallback(
                        ChatRequest(
                            baseUrl = s.baseUrl,
                            apiKey = s.apiKey,
                            model = s.model,
                            messages = msgs,
                            temperature = s.temperature,
                            maxTokens = s.maxTokens,
                            tools = toolDefs,
                        ),
                        backupReq(s, ChatRequest(s.baseUrl, s.apiKey, s.model, msgs,
                            temperature = s.temperature, maxTokens = s.maxTokens, tools = toolDefs)),
                    ).collect { event ->
                        when (event) {
                            is ChatEvent.Content -> {
                                answerBuf.append(event.text)
                                if (mine()) _streamingText.value = answerBuf.toString()
                                ttsHooks?.onDelta(event.text)
                            }
                            is ChatEvent.Reasoning -> Unit
                            is ChatEvent.ToolCallReady -> calls.add(event.call)
                            ChatEvent.Done -> Unit
                            is ChatEvent.Failed -> if (mine()) _error.value = event.message
                        }
                    }
                    // Резервная модель (122b) иногда печатает вызов инструмента ТЕКСТОМ
                    // ({"tool_calls": [...]}) вместо штатного протокола — распознаём
                    // и исполняем сами, иначе пользователь видит голый JSON.
                    if (calls.isEmpty() && _error.value == null) {
                        val textCalls = parseTextToolCalls(answerBuf.substring(roundStart))
                        if (textCalls.isNotEmpty()) {
                            AppLog.add("tool_calls текстом — исполняем: " +
                                textCalls.joinToString { it.name })
                            calls = textCalls.toMutableList()
                            answerBuf.setLength(roundStart) // JSON-блоком ответ быть не должен
                            if (mine()) _streamingText.value = answerBuf.toString()
                        }
                    }
                    if (calls.isEmpty() || _error.value != null) break
                    // Модель вызвала инструменты: отдаём ей результаты и спрашиваем снова.
                    msgs += ChatMessage(Role.ASSISTANT, answerBuf.toString(), toolCalls = calls)
                    for (call in calls) {
                        if (mine()) _status.value = "Инструмент: ${call.name}…"
                        val result = runCatching {
                            kotlinx.coroutines.withTimeout(60_000) {
                                dispatcher.execute(call.name, call.arguments)
                            }
                        }.getOrElse { e -> "Ошибка инструмента ${call.name}: ${e.message}" }
                        msgs += ChatMessage(Role.TOOL, result, toolCallId = call.id)
                    }
                    if (mine()) _status.value = null
                }
            }
            var answer = answerBuf.toString()
            if (answer.isNotEmpty()) answer += dispatcher.photosMd() + dispatcher.sourcesMd()
            if (answer.isBlank() && _error.value == null) {
                _error.value = if (mode == "flow") "Флоу вернул пустой ответ"
                else "Модель вернула пустой ответ (HTTP 200, 0 символов)"
            }
            ttsHooks?.onStreamEnd()
            if (answer.isNotEmpty()) {
                val assistantId = chatRepo.insertAndId(sid, Role.ASSISTANT, answer)
                if (mine()) _messages.update { it + UiMessage(assistantId, Role.ASSISTANT, answer) }
            }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mine()) _error.value = e.message ?: e.javaClass.simpleName
            } finally {
                activeDispatcher = null
                if (liveSid == sid) { liveSid = null; liveBuf = null }
                if (mine()) {
                    _streamingText.value = ""
                    _status.value = null
                    _streaming.value = false
                }
            }
        }
    }

    /** ⏹: прервать генерацию; уже набранный текст ответа сохраняется. */
    fun stopStreaming() {
        if (jobSid != null && jobSid != _dialog.value) return // стоп относится только к текущему диалогу
        job?.cancel()
        job = null
        if (!_streaming.value) return
        val partial = _streamingText.value
        if (partial.isNotEmpty()) {
            val id = chatRepo.insertAndId(_dialog.value, Role.ASSISTANT, partial)
            _messages.update { it + UiMessage(id, Role.ASSISTANT, partial) }
        }
        _streamingText.value = ""
        _streaming.value = false
        ttsHooks?.onStreamEnd()
    }

    /** 👍=1 / 👎=-1; повторное нажатие на ту же оценку снимает её. */
    fun rate(message: UiMessage, value: Long) {
        val id = message.id ?: return
        val newValue = if (message.rating == value) null else value
        chatRepo.rate(id, newValue)
        _messages.update { list -> list.map { if (it.id == id) it.copy(rating = newValue) else it } }
    }

    /** Удалить сообщение (как боевой Delete в пиктограммах). */
    fun deleteMessage(message: UiMessage) {
        val id = message.id ?: return
        chatRepo.deleteMessage(id)
        _messages.update { list -> list.filterNot { it.id == id } }
    }

        /** «Редактировать и отправить»: оригинал остаётся на месте, правленная копия уходит новым сообщением. */
    fun editResendText(message: UiMessage): String? = message.content

    /** ⟳ Перегенерировать: прежние вопрос/ответ остаются, копия вопроса отправляется заново. */
    fun retryFrom(message: UiMessage, scope: CoroutineScope) {
        val id = message.id ?: return
        val idx = _messages.value.indexOfFirst { it.id == id }
        if (idx < 0) return
        val qIdx = _messages.value.take(idx).lastIndexOfFirst { it.role == Role.USER }
        if (qIdx < 0) return
        send(_messages.value[qIdx].content, scope)
    }

    /** ⑂ Форк: новый диалог с историей до этого сообщения включительно. */
    fun forkFrom(message: UiMessage) {
        val id = message.id ?: return
        val idx = _messages.value.indexOfFirst { it.id == id }
        if (idx < 0) return
        val sid = chatRepo.createSession()
        // Как в бою (SessionLogic.branchTitle): заголовок ветки = заголовок оригинала + « (ветка)».
        val base = chatRepo.sessionTitle(_dialog.value)?.trim()?.ifBlank { null }
            ?: _messages.value.firstOrNull { it.role == Role.USER }?.content?.take(48)
            ?: "Форк"
        chatRepo.renameSession(sid, base + " (ветка)")
        _messages.value.take(idx + 1).forEach {
            chatRepo.insertAndId(sid, it.role, it.content, Attachment.encode(it.attachments))
        }
        switchDialog(sid)
    }

    private fun <T> List<T>.lastIndexOfFirst(predicate: (T) -> Boolean): Int {
        for (i in indices.reversed()) if (predicate(this[i])) return i
        return -1
    }

    fun search(query: String): List<ChatRepository.Hit> =
        if (query.isBlank()) emptyList() else chatRepo.search(query.trim())

    fun templates(): List<Triple<Long, String, String>> =
        chatRepo.templates().map { Triple(it.first, it.second.first, it.second.second) }

    fun addTemplate(title: String, body: String) = chatRepo.addTemplate(title, body)

    fun deleteTemplate(id: Long) = chatRepo.deleteTemplate(id)

    fun transcript(): String =
        _messages.value.joinToString("\n\n") { (if (it.role == Role.USER) "Я: " else "Модель: ") + it.content }

    fun clear() {
        chatRepo.clear(_dialog.value)
        _messages.value = emptyList()
        _error.value = null
    }
}
