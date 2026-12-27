package com.in40.aichat.kmp.shared

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.in40.aichat.kmp.shared.epa.EpaClient
import com.in40.aichat.kmp.shared.epa.createMamBridge
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import com.in40.aichat.kmp.shared.chat.Attachment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import com.in40.aichat.kmp.shared.epa.LinkState
import com.in40.aichat.kmp.shared.epa.MamLink
import com.in40.aichat.kmp.shared.chat.ChatController
import com.in40.aichat.kmp.shared.chat.PendingAttachment
import com.in40.aichat.kmp.shared.chat.PrepareResult
import com.in40.aichat.kmp.shared.chat.prepareAttachment
import com.in40.aichat.kmp.shared.chat.rememberAttachmentPickers
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.settings.AppSettings
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.platformSettingsStore
import com.in40.aichat.kmp.shared.stt.MicSession
import com.in40.aichat.kmp.shared.stt.SttClient
import com.in40.aichat.kmp.shared.stt.createRecorder
import com.in40.aichat.kmp.shared.tts.Tts
import com.in40.aichat.kmp.shared.tts.createTts
import com.in40.aichat.kmp.shared.ui.AiChatTheme
import com.in40.aichat.kmp.shared.util.ContextExtractor
import com.in40.aichat.kmp.shared.ui.BlueFlow
import com.in40.aichat.kmp.shared.ui.AttachmentThumb
import com.in40.aichat.kmp.shared.ui.Composer
import com.in40.aichat.kmp.shared.ui.HtmlViewerDialog
import com.in40.aichat.kmp.shared.chat.decodeDataUrlBitmap
import com.in40.aichat.kmp.shared.ui.GreenModel
import com.in40.aichat.kmp.shared.ui.markdown.MarkdownSanitizer
import com.in40.aichat.kmp.shared.ui.markdown.MarkdownView
import com.in40.aichat.kmp.shared.ui.OrbRipples
import com.in40.aichat.kmp.shared.ui.TypingDots
import com.in40.aichat.kmp.shared.ui.shareText
import com.in40.aichat.kmp.shared.res.Res
import com.in40.aichat.kmp.shared.res.leopard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Общий корень UI: чат поверх общего Ktor+SQLDelight; настройки — вторым экраном. */
/**
 * Граф синглтонов приложения. Хранится в top-level переменной, а не в remember:
 * remember живёт до пересоздания Activity (поворот экрана) — с ним фоновые корутины
 * оставались в «мёртвом» контроллере и работа молча пропадала.
 */
private class AppGraph(
    val settingsRepo: SettingsRepository,
    val mam: com.in40.aichat.kmp.shared.epa.MamBridge,
    val chat: ChatController,
    val tts: com.in40.aichat.kmp.shared.tts.Tts,
    val mamLink: com.in40.aichat.kmp.shared.epa.MamLink,
)

private var appGraph: AppGraph? = null

/**
 * Поля композера (текст и приложенные файлы) переживают поворот экрана:
 * remember живёт до пересоздания Activity, а вложения ждать нельзя — они
 * подготовлены (картинки уже в base64) и терять их больно.
 */
private object ComposerState {
    var input by mutableStateOf("")
    var staged by mutableStateOf<List<PendingAttachment>>(emptyList())
}

@Composable
fun App(buildStamp: String = "dev") {
    val g = remember {
        appGraph ?: run {
            val repo = SettingsRepository(platformSettingsStore())
            val mam = createMamBridge()
            AppGraph(repo, mam, ChatController(repo, mamProvider = { mam }), createTts(), MamLink(mam) { repo.settings.value })
                .also { appGraph = it }
        }
    }
    val settingsRepo = g.settingsRepo
    val saved by settingsRepo.settings.collectAsState()
    LaunchedEffect(Unit) { com.in40.aichat.kmp.shared.util.AppLog.add("старт: сборка $buildStamp") }
    LaunchedEffect(Unit) { g.mamLink.start() }
    val dark = when (saved.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    AiChatTheme(darkTheme = dark) {
        var showSettings by remember { mutableStateOf(false) }
        if (showSettings) {
            SettingsScreen(settingsRepo, buildStamp, g.mam, g.mamLink) { showSettings = false }
        } else {
            ChatScreen(g.chat, g.tts, settingsRepo, onOpenSettings = { showSettings = true })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreen(
    chat: ChatController,
    tts: Tts,
    settingsRepo: SettingsRepository,
    onOpenSettings: () -> Unit,
) {
    val settings by settingsRepo.settings.collectAsState()
    val messages by chat.messages.collectAsState()
    val streamingText by chat.streamingText.collectAsState()
    val streaming by chat.streaming.collectAsState()
    val status by chat.status.collectAsState()
    val error by chat.error.collectAsState()
    val dialogId by chat.dialog.collectAsState()
    var input by ComposerState::input
    var speakingContent by remember { mutableStateOf<String?>(null) }
    var autoSpeaking by remember { mutableStateOf(false) }
    var ttsLive by remember { mutableStateOf(false) }
    var templatesOpen by remember { mutableStateOf(false) }
    var attachSheet by remember { mutableStateOf(false) }
    var autoRunRaw by remember { mutableStateOf<String?>(null) }
    var autoInputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var autoHtmlShow by remember { mutableStateOf(false) }
    val autoHtml by chat.autoHtml.collectAsState()
    var autoDesc by remember { mutableStateOf("") }
    var compiling by remember { mutableStateOf(false) }
    var tplTick by remember { mutableStateOf(0) }
    var dialogTick by remember { mutableStateOf(0) }
    var drawerSearch by remember { mutableStateOf("") }
    var msgTarget by remember {
        mutableStateOf(if (settingsRepo.settings.value.defaultSendToModel) "model" else "flow")
    }
    LaunchedEffect(settings.defaultSendToModel) {
        msgTarget = if (settings.defaultSendToModel) "model" else "flow"
    }
    // Полоса «Озвучиваю…» — только когда Tts реально играет (не с момента отправки).
    LaunchedEffect(Unit) {
        while (true) {
            ttsLive = tts.isBusy
            kotlinx.coroutines.delay(250)
        }
    }
    fun stopTts() {
        tts.stop(); autoSpeaking = false; speakingContent = null; ttsLive = false
    }
    val sttClient = remember { SttClient() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snack = remember { SnackbarHostState() }
    var staged by ComposerState::staged
    var menuOpenId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    val attach = rememberAttachmentPickers { uri ->
        scope.launch {
            when (val r = prepareAttachment(uri)) {
                is PrepareResult.Ready -> staged = staged + r.pending
                PrepareResult.Unsupported -> snack.showSnackbar("Этот формат не отправляется")
                PrepareResult.TooLarge -> snack.showSnackbar("Файл слишком большой")
                PrepareResult.Failed -> snack.showSnackbar("Не удалось прочитать файл")
            }
        }
    }

    val voice = settingsRepo.settings.value.ttsVoice

    // Потоковая озвучка: «Читать сразу» кормит TTS дельтами стрима.
    LaunchedEffect(Unit) {
        chat.ttsHooks = object : ChatController.TtsHooks {
            // Бой: озвучка открывается на первой дельте текста (не на отправке),
            // поэтому полоса «Озвучиваю…» появляется только когда реально зазвучало.
            private var open = false
            override fun onStreamStart() { open = false }
            override fun onDelta(text: String) {
                if (!settingsRepo.settings.value.ttsAuto || !tts.available) return
                if (!open) {
                    open = true; autoSpeaking = true
                    tts.startStream(
                        voice = settingsRepo.settings.value.ttsVoice,
                        speed = settingsRepo.settings.value.ttsSpeed,
                    )
                }
                tts.feedStream(text)
            }
            override fun onStreamEnd() {
                if (open) { tts.finishStream(); open = false }
                autoSpeaking = false
            }
        }
    }

    // Порт боевого answerScrollMode: 1 — скролл за ответом, 2 — к началу ответа,
    // 3 — вопрос+ответ (вопрос прибит к верху, по окончании видно оба), 4 — без скролла.
    val wasStreaming = remember { mutableStateOf(false) }
    val pinTop = remember { mutableStateOf(false) }
    val following = remember { mutableStateOf(true) }
    LaunchedEffect(messages.size, streamingText, streaming) {
        val mode = settings.answerScrollMode
        val last = messages.lastOrNull() ?: return@LaunchedEffect
        val finished = wasStreaming.value && !streaming
        wasStreaming.value = streaming
        val streamBubble = streamingText.isNotEmpty()
        val lastIdx = (messages.size - 1 + if (streamBubble) 1 else 0).coerceAtLeast(0)
        if (last.role == Role.USER && streaming && !streamBubble) {
            // Новый вопрос: в режимах 2–4 при наличии прежнего ответа прибиваем к верху.
            val hasPriorAnswer = messages.take(messages.lastIndex).any { it.role == Role.ASSISTANT }
            if (mode == 5 || (hasPriorAnswer && mode != 1)) {
                pinTop.value = true; following.value = false
                listState.animateScrollToItem(messages.lastIndex, 0)
            } else {
                pinTop.value = false; following.value = true
                listState.animateScrollToItem(messages.lastIndex)
            }
        } else if (finished && last.role == Role.ASSISTANT) {
            if (mode == 2 || mode == 3 || mode == 5) { pinTop.value = false; following.value = false }
            if (mode == 2) listState.animateScrollToItem(lastIdx, 0)
            else if (mode == 3) listState.animateScrollToItem((lastIdx - 1).coerceAtLeast(0), 0)
        } else if (streaming && streamBubble) {
            if (mode == 5) {
                // «Заполнение сверху»: на каждом чанке просим поставить верх ответа к верху.
                // Пока ответ короче экрана — список упирается в конец и скроллится
                // «до низа ответа» (вопрос сам постепенно уезжает вверх); как только ответ
                // стал выше вьюпорта — его верх прибит к верху, хвост растёт за экраном.
                listState.scrollToItem(lastIdx, 0)
                return@LaunchedEffect
            }
            if (pinTop.value) {
                if (mode != 4) {
                    val info = listState.layoutInfo
                    val answerItem = info.visibleItemsInfo.firstOrNull { it.index == lastIdx }
                    if (answerItem != null &&
                        answerItem.offset + answerItem.size >= info.viewportEndOffset) {
                        if (mode == 5) {
                            // «Заполнение сверху»: ответ заполнил экран — его верх к верху
                            // (раньше нельзя: последний корот item список за конец не скроллит),
                            // дальше хвост дописывается за видимой областью без движений.
                            pinTop.value = false; following.value = false
                            // scrollToItem (мгновенный): animateScrollToItem — suspend, его
                            // убивает перезапуск LaunchedEffect'а следующим чанком, и край
                            // так и не достигался.
                            listState.scrollToItem(lastIdx, 0)
                        } else { pinTop.value = false; following.value = true }
                    }
                }
            } else if (following.value) {
                val info = listState.layoutInfo
                val lastItem = info.visibleItemsInfo.lastOrNull { it.index == info.totalItemsCount - 1 }
                if (lastItem != null) {
                    val overflow = lastItem.offset + lastItem.size - info.viewportEndOffset
                    if (overflow > 0) scope.launch { listState.scrollBy(overflow.toFloat()) }
                } else {
                    scope.launch { listState.scrollToItem(lastIdx) }
                }
            }
        }
    }
    // Ошибку видно сразу: прокручиваем к карточке с текстом ошибки.
    LaunchedEffect(error) {
        if (error != null) listState.animateScrollToItem(messages.size + if (streamingText.isNotEmpty()) 1 else 0)
    }

    val focus = LocalFocusManager.current
    val sendEnabled = (input.isNotBlank() || staged.isNotEmpty()) && !streaming && !MicSession.recording
    fun doSend() {
        // /НазваниеАвтоматизации: аргумент — детерминированный запуск без усмотрения модели.
        val m = Regex("^/([^:]+?)(?::\\s*(.*))?$").find(input.trim())
        if (m != null) {
            val name = m.groupValues[1].trim()
            val arg = m.groupValues[2].trim()
            val hit = chat.automationPlans().firstOrNull { it.first.equals(name, ignoreCase = true) }
            if (hit != null) {
                val plan = chat.automationPlanOf(hit.second)
                val inputs = (plan?.params ?: emptyList()).mapIndexed { i, pr ->
                    pr.name to (if (i == 0 && arg.isNotBlank()) arg else pr.default)
                }.toMap()
                chat.runAutomation(hit.second, inputs, scope)
                input = ""
                focus.clearFocus()
                return
            }
        }
        chat.send(input, scope, msgTarget, staged)
        staged = emptyList()
        input = ""
        focus.clearFocus() // как в бою: после отправки клавиатура прячется
    }
    fun doMic() {
        MicSession.start(settingsRepo.settings.value.voiceMaxSeconds) { wav ->
            chat.sttTranscribe(wav)
        }
    }
    // Распознанный текст мог дозреть и после поворота экрана (сессия живёт вне композиции).
    LaunchedEffect(MicSession.result) {
        val text = MicSession.result ?: return@LaunchedEffect
        MicSession.result = null
        val combined = (input + " " + text).trim()
        if (settingsRepo.settings.value.sttAutoSend && !streaming) {
            input = ""
            // вложения из скрепки (фото/файлы) уходят вместе с диктовкой
            chat.send(combined, scope, msgTarget, staged)
            staged = emptyList()
        } else {
            input = combined
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            val sessions = remember(dialogTick) { chat.dialogs() }
            ModalDrawerSheet(
                modifier = Modifier.width(300.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface,
            ) {
            Column(Modifier.fillMaxHeight().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Банк ВТБ (ПАО) — ИФТ",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = {
                    chat.newDialog(); dialogTick++
                    scope.launch { drawerState.close() }
                }) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Новый диалог")
                }
                HorizontalDivider()
                // Как в бою (SessionDrawer): поле поиска всегда видно, фильтрует список по заголовку.
                OutlinedTextField(
                    value = drawerSearch, onValueChange = { drawerSearch = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text("Поиск по диалогам", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                val shownSessions = if (drawerSearch.isBlank()) sessions
                else sessions.filter { it.title.contains(drawerSearch.trim(), ignoreCase = true) }
                if (shownSessions.isEmpty()) {
                    Text(
                        if (drawerSearch.isBlank()) "Нет диалогов" else "Ничего не найдено",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                } else {
                    LazyColumn(Modifier.weight(1f)) {
                        items(shownSessions) { s ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable {
                                        chat.switchDialog(s.id); dialogTick++
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        s.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        color = if (s.id == dialogId) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        s.preview, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    s.time, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                // ⋮ как в боевом SessionDrawer: переименовать/удалить.
                                Box {
                                    IconButton(onClick = { menuOpenId = s.id },
                                        modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.MoreVert, "Меню", modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(
                                        expanded = menuOpenId == s.id,
                                        onDismissRequest = { menuOpenId = null },
                                    ) {
                                        DropdownMenuItem(text = { Text("Переименовать") }, onClick = {
                                            menuOpenId = null
                                            renameText = s.title; renameTarget = s.id
                                        })
                                        DropdownMenuItem(text = { Text("Удалить") }, onClick = {
                                            menuOpenId = null
                                            deleteTarget = s.id
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Text(chat.dialogTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium)
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, "Диалоги")
                        }
                    },
                    actions = {
                        // Как в ChatGPT/Claude: «новый чат» — карандаш в шапке, без шторки.
                        IconButton(onClick = { if (chat.messages.value.isNotEmpty()) chat.newDialog() }) {
                            Icon(Icons.Filled.Edit, "Новый диалог")
                        }
                        IconButton(onClick = { shareText(chat.transcript()) }) {
                            Icon(Icons.Filled.Share, "Экспорт")
                        }
                        IconButton(onClick = { templatesOpen = true }) {
                            Icon(Icons.Filled.Category, "Сценарии")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, "Настройки")
                        }
                    },
                )
            },
            bottomBar = {
                Column {
                if (ttsLive) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.VolumeUp, null, modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("Озвучиваю…", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = ::stopTts) { Text("Остановить") }
                    }
                }
                autoHtml?.let { (t, _) ->
                    if (!autoHtmlShow) Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Результат: «$t»", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { autoHtmlShow = true }) { Text("Открыть") }
                    }
                }
                Composer(
                    value = input,
                    streaming = streaming,
                    onValueChange = { input = it },
                    onSend = ::doSend,
                    onSendModel = {
                        chat.send(input, scope, "model", staged)
                        staged = emptyList(); input = ""; focus.clearFocus()
                    },
                    onStop = { chat.stopStreaming() },
                    onAttach = { attachSheet = true },
                    attachments = staged,
                    onRemoveAttachment = { id -> staged = staged.filterNot { it.id == id } },
                    onMic = ::doMic,
                    recording = MicSession.recording,
                    sttBusy = MicSession.transcribing,
                    micAvailable = MicSession.recorder.available,
                    layout = settings.composerLayout,
                    sendToModel = msgTarget == "model",
                    onToggleTarget = {
                        msgTarget = if (msgTarget == "model") "flow" else "model"
                    },
                )
                }
            },
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                if (messages.isEmpty() && streamingText.isEmpty()) {
                    EmptyState(
                    orbSpeed = settings.orbSpeed,
                    depth = settings.digestDepth,
                    onAsk = { input = it },
                    onRun = { name, inputs ->
                        chat.automationPlans().firstOrNull { it.first == name }?.let {
                            chat.runAutomationInChat(it.second, inputs, scope)
                        }
                    },
                    hint = chat.slotInfo.collectAsState().value["slx"]?.let { "Клиент $it — справка" },
                )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 16.dp),
                    ) {
                        items(messages) { msg ->
                            MessageRow(
                                message = msg,
                                ttsAvailable = tts.available && msg.role == Role.ASSISTANT,
                                speaking = speakingContent == msg.content,
                                onToggleSpeak = {
                                    if (speakingContent != null) {
                                        tts.stop(); speakingContent = null
                                    } else {
                                        speakingContent = msg.content
                                        tts.speak(msg.content, voice = voice,
                                            speed = settingsRepo.settings.value.ttsSpeed,
                                            onDone = { speakingContent = null })
                                    }
                                },
                                onRate = { chat.rate(msg, it) },
                                onEdit = { chat.editResendText(msg)?.let { input = it } },
                                onDelete = { chat.deleteMessage(msg) },
                                onRetry = { chat.retryFrom(msg, scope) },
                                liveMd = settingsRepo.settings.value.streamLiveMarkdown,
                                onFork = { chat.forkFrom(msg); dialogTick++ },
                            )
                        }
                        if (streamingText.isNotEmpty()) {
                            item {
                                MessageRow(
                                    ChatController.UiMessage(null, Role.ASSISTANT, streamingText),
                                    ttsAvailable = false, speaking = false,
                                    onToggleSpeak = {}, onRate = {},
                                    streaming = true,
                                    liveMd = settingsRepo.settings.value.streamLiveMarkdown,
                                )
                            }
                        }
                        error?.let { err ->
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("Ошибка", style = MaterialTheme.typography.titleSmall)
                                        Text(err, style = MaterialTheme.typography.bodyMedium)
                                        val lastUser = messages.lastOrNull { it.role == Role.USER }?.content
                                        if (lastUser != null) {
                                            TextButton(onClick = { chat.send(lastUser, scope, msgTarget) }) {
                                                Text("Повторить")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Индикатор генерации — фиксированный оверлей (как в бою): кольца или точки.
                if (streaming && streamingText.isEmpty()) {
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (settings.statusRings) {
                            OrbRipples(Modifier.size(30.dp), strokePulse = true, speed = settings.orbSpeed)
                        } else {
                            TypingDots(Modifier.size(30.dp), color = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            status ?: "Генерирую…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }

    // ⋮ диалогов: переименование и удаление с подтверждением (боевой SessionDrawer).
    renameTarget?.let { id ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Переименовать диалог") },
            text = {
                OutlinedTextField(
                    value = renameText, onValueChange = { renameText = it },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    chat.renameDialog(id, renameText)
                    renameTarget = null; dialogTick++
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Отмена") } },
        )
    }
    deleteTarget?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить диалог?") },
            text = { Text("Сообщения будут удалены безвозвратно.") },
            confirmButton = {
                TextButton(onClick = {
                    chat.deleteDialog(id)
                    deleteTarget = null; dialogTick++
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } },
        )
    }

    val autoResult by chat.autoResult.collectAsState()
    LaunchedEffect(autoResult) {
        when (val r = autoResult) {
            is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Html -> {
                if (settingsRepo.settings.value.autoInChat) {
                    // Секции уже свёрнуты в markdown («## заголовок\nданные») — вставляем в диалог.
                    chat.appendAssistantMessage(r.md)
                } else {
                    chat.setAutoHtml(r.title to r.html); autoHtmlShow = true
                }
                chat.clearAutomationResult()
            }
            is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Text -> {
                snack.showSnackbar("Нет HTML: ${r.text.take(120)}"); chat.clearAutomationResult()
            }
            is com.in40.aichat.kmp.shared.automation.AutomationExecutor.Result.Failed -> {
                snack.showSnackbar("Сбой на шаге ${r.stepId}: ${r.message}"); chat.clearAutomationResult()
            }
            null -> Unit
        }
    }
    if (autoHtmlShow) autoHtml?.let { (t, h) ->
        HtmlViewerDialog(title = t, html = h, onDismiss = { autoHtmlShow = false })
    }

    if (attachSheet) {
        // Паттерн ChatGPT/Claude: скрепка открывает нижний лист с источниками вложения.
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { attachSheet = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                AttachOption(Icons.Filled.Image, "Фото из галереи") { attachSheet = false; attach.gallery() }
                AttachOption(Icons.Filled.PhotoCamera, "Снять на камеру") { attachSheet = false; attach.camera() }
                AttachOption(Icons.Filled.AttachFile, "Приложить файл") { attachSheet = false; attach.file() }
            }
        }
    }

    if (templatesOpen) {
        val tpls = settingsRepo.settings.value.promptTemplates
        val slotMap by chat.slotInfo.collectAsState()
        val slotsBusy by chat.slotsBusy.collectAsState()
        val slotsNote by chat.slotsNote.collectAsState()
        LaunchedEffect(templatesOpen) { chat.refreshSlots(scope) }
        AlertDialog(
            onDismissRequest = { templatesOpen = false },
            title = { Text("Сценарии") },
            text = {
                // heightIn + verticalScroll: без явной высоты AlertDialog не даёт скроллироваться.
                Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                    if (slotMap.isNotEmpty()) {
                        Text(
                            "Из диалога: " + slotMap.entries.joinToString(" · ") { "${it.key}=${it.value}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (slotsBusy) {
                        Text(
                            "Уточняем по модели…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    slotsNote?.let { note ->
                        Text(
                            "Экстракция: $note",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Скролл всего диалога — шаблоны и «Автоматизации» всегда достижимы.
                        tpls.forEach { tpl ->
                            // Подстановка слотов из диалога; неразрешённые — явной пометкой.
                            val filled = ContextExtractor.fill(tpl, slotMap)
                            val un = ContextExtractor.unresolvedNames(tpl, slotMap)
                            val shown = if (un.isNotEmpty())
                                filled + "\n\n(неизвестное определи из контекста диалога: " +
                                    un.joinToString(", ") { "{$it}" } + ")"
                            else filled
                            Text(
                                text = shown,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        input = shown
                                        templatesOpen = false
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                            )
                        }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Автоматизации", style = MaterialTheme.typography.titleSmall)
                    val autoStatus by chat.autoStatus.collectAsState()
                    val autoResult by chat.autoResult.collectAsState()
                    chat.automationPlans().forEach { (title, raw) ->
                        val plan = com.in40.aichat.kmp.shared.automation.AutomationCodec.decode(raw)
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            shape = MaterialTheme.shapes.medium,
                            tonalElevation = 2.dp,
                        ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title, style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f))
                                IconButton(onClick = { chat.deleteAutomation(title) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Filled.Delete, "Удалить", modifier = Modifier.size(16.dp))
                                }
                            }
                            Text("или вводом: /" + title + ": <" +
                                (plan?.params?.firstOrNull()?.label?.lowercase() ?: "параметр") + ">",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    if (autoRunRaw == raw) autoRunRaw = null
                                    else {
                                        autoRunRaw = raw
                                        autoInputs = (plan?.params ?: emptyList())
                                            .associate { it.name to it.default }
                                    }
                                }) { Text(if (autoRunRaw == raw) "Свернуть" else "▶ Запустить") }
                                if (autoHtml != null)
                                    TextButton(onClick = { autoHtmlShow = true }) { Text("Результат") }
                                Spacer(Modifier.width(4.dp))
                                Text("Исполнитель:", style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.width(4.dp))
                                // «Исполнитель» llm-шагов: ИФТ / внешняя модель / активная цель диалога
                                listOf("flow" to "ИФТ", "model" to "Модель", "active" to "Актив.")
                                    .forEach { (ex, label) ->
                                        FilterChip(
                                            selected = plan?.executor == ex,
                                            onClick = { chat.setAutomationExecutor(title, ex) },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        )
                                    }
                            }
                            if (autoRunRaw == raw && plan != null) {
                                plan.params.forEach { pr ->
                                    OutlinedTextField(
                                        value = autoInputs[pr.name].orEmpty(),
                                        onValueChange = { autoInputs = autoInputs + (pr.name to it) },
                                        label = { Text(pr.label) }, singleLine = true,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    )
                                }
                                Button(
                                    onClick = { chat.runAutomation(raw, autoInputs, scope) },
                                    enabled = autoStatus == null,
                                    modifier = Modifier.padding(top = 4.dp),
                                ) { Text("Выполнить") }
                            }
                        }
                        }
                    }
                    autoStatus?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    // LLM-компилятор: описание словами → план
                    OutlinedTextField(
                        value = autoDesc, onValueChange = { autoDesc = it },
                        label = { Text("Опиши автоматизацию словами") },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                    Button(
                        onClick = {
                            compiling = true
                            scope.launch {
                                chat.compileAutomation(autoDesc)?.let { chat.addAutomation(it) }
                                    ?: snack.showSnackbar("Модель не смогла составить план")
                                autoDesc = ""; compiling = false
                            }
                        },
                        enabled = !compiling && autoDesc.isNotBlank(),
                    ) { Text(if (compiling) "Составляю…" else "Составить из описания") }
                }
            },
            confirmButton = { TextButton(onClick = { templatesOpen = false }) { Text("Закрыть") } },
        )
    }
}

/** Пустой экран: боевой — только кольца VTB-синим + подсказки (FlowRow). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyState(
    orbSpeed: Float,
    depth: Int,
    onAsk: (String) -> Unit,
    onRun: (String, Map<String, String>) -> Unit,
    hint: String?,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OrbRipples(
            color = MaterialTheme.colorScheme.primary,
            speed = orbSpeed,
            modifier = Modifier.size(150.dp),
        )
        Text(
            "С чего начнём?",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 20.dp),
            textAlign = TextAlign.Center,
        )
        // Карточки возможностей (паттерн Claude): конкретные задачи, а не абстрактные примеры.
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CapabilityCard(Modifier.weight(1f), Icons.Filled.Description, "TOP $depth",
                    "кто на слуху: новости за сутки → карточки ИФТ") {
                    onRun("Кто на слуху", mapOf("count" to depth.toString()))
                }
                CapabilityCard(Modifier.weight(1f), Icons.Filled.Public, "Новости из интернета",
                    "свежие заголовки со ссылками") { onRun("Новости из интернета", emptyMap()) }
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CapabilityCard(Modifier.weight(1f), Icons.Filled.Email, "Письмо клиенту",
                    "деловой ответ по пунктам") { onAsk("Напиши деловое письмо клиенту. Ключевые пункты: ") }
                CapabilityCard(Modifier.weight(1f), Icons.Filled.Search, "Разобраться",
                    "термины, регуляторика, сравнения") { onAsk("Объясни простым языком и таблицей: ") }
            }
        }
        hint?.let {
            TextButton(onClick = { onRun("Справка по клиенту", emptyMap()) }, modifier = Modifier.padding(top = 6.dp)) {
                Text("▶ $it", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * Markwon не превращает голые URL в ссылки (нужен markdown-синтаксис).
 * Для блоков источников оборачиваем каждую ссылку в [текст](url);
 * уже оформленные [..](..) не трогаем.
 */
internal fun linkifyBareUrls(text: String): String {
    val re = Regex("""(?<![\[(="'])(https?://[^\s<>()]+|www\.[^\s<>()]+)""")
    return re.replace(text) { m ->
        val u = m.value
        val url = if (u.startsWith("www.")) "https://$u" else u
        "[$u]($url)"
    }
}

@Composable
private fun AttachOption(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun CapabilityCard(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 2.dp,
        // Высота по содержимому (при крупном шрифте фиксум резал подпись), ряды —
        // IntrinsicSize.Min, чтобы обе карточки в ряду были равной высоты.
        modifier = modifier.fillMaxHeight().heightIn(min = 96.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Icon(icon, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Пользователь — пузырь справа; ответ модели — текст без пузыря (как в бою). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    message: ChatController.UiMessage,
    ttsAvailable: Boolean,
    speaking: Boolean,
    onToggleSpeak: () -> Unit,
    onRate: (Long) -> Unit,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
    onRetry: () -> Unit = {},
    onFork: () -> Unit = {},
    streaming: Boolean = false,
    liveMd: Boolean = false,
) {
    val isUser = message.role == Role.USER
    val clipboard = LocalClipboardManager.current
    var viewerIdx by remember { mutableStateOf(-1) }
    var photoViewer by remember { mutableStateOf(-1) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            contentColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            shape = if (isUser) RoundedCornerShape(20.dp) else RectangleShape,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .combinedClickable(
                    onClick = {},
                    onLongClick = { clipboard.setText(AnnotatedString(message.content)) },
                ),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.attachments.isNotEmpty()) {
                    val imageAtts = message.attachments.filter { it.isImage }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 6.dp),
                    ) {
                        message.attachments.forEach { a ->
                            if (a.isImage) {
                                AttachmentThumb(
                                    a.dataUrl,
                                    Modifier.size(96.dp).clip(RoundedCornerShape(12.dp))
                                        .clickable { viewerIdx = imageAtts.indexOf(a) },
                                )
                            } else {
                                Surface(shape = MaterialTheme.shapes.small, tonalElevation = 2.dp) {
                                    Row(
                                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Filled.Description, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(a.name, style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
                if (isUser) Text(message.content, style = MaterialTheme.typography.bodyLarge)
                else if (streaming) {
                    if (liveMd) {
                        // Живой рендер как у ChatGPT: завершённые блоки — markdown
                        // (кэш сегментов, перерисовывается только хвост), печатающийся
                        // хвостовой блок — сырым текстом до закрытия.
                        val done = com.in40.aichat.kmp.shared.ui.markdown.MarkdownSegmenter
                            .completedPrefix(message.content)
                        if (done.isNotBlank()) MarkdownView(
                            markdown = done,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            onCopy = { clipboard.setText(AnnotatedString(it)) },
                        )
                        val tail = message.content.substring(done.length)
                        if (tail.isNotEmpty()) Text(tail, style = MaterialTheme.typography.bodyLarge)
                    } else {
                        // Бой: во время стрима — сырой текст, полный рендер по окончании.
                        Text(message.content, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                else {
                    // Блок источников (EPA/инструменты/интернет) — сворачиваемым катом после ответа.
                    val body = message.content
                        .substringBefore("\n\n[[ФОТО]]").substringBefore("\n\n[[ИСТОЧНИКИ]]")
                    val photoUrls = message.content.substringAfter("\n\n[[ФОТО]]", "")
                        .substringBefore("\n\n[[ИСТОЧНИКИ]]").lines()
                        .map { it.trim() }.filter { it.startsWith("http") }
                    val src = message.content.substringAfter("\n\n[[ИСТОЧНИКИ]]", "").trim()
                        .takeIf { it.isNotEmpty() }
                    if (body.isNotBlank()) MarkdownView(
                        markdown = body,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                    )
                    if (photoUrls.isNotEmpty()) {
                        // Обложки из photos_search: миниатюры качаются по URL, тап — вьюер.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 6.dp)
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            photoUrls.forEachIndexed { i, u ->
                                com.in40.aichat.kmp.shared.ui.RemoteImage(
                                    url = u, maxSide = 320,
                                    modifier = Modifier.size(96.dp).clip(RoundedCornerShape(12.dp))
                                        .clickable { photoViewer = i },
                                )
                            }
                        }
                    }
                    if (src != null) {
                        var srcOpen by remember(message.id) { mutableStateOf(false) }
                        TextButton(onClick = { srcOpen = !srcOpen }) {
                            Text((if (srcOpen) "▾" else "▸") + " Источники",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        if (srcOpen) MarkdownView(
                            markdown = linkifyBareUrls(src),
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onCopy = { clipboard.setText(AnnotatedString(it)) },
                        )
                    }
                }
            }
        }
        if (message.id != null) {
            val tint = MaterialTheme.colorScheme.outline
            if (isUser) {
                // Под вопросом: удалить (слева), ✎ переслать, копировать (справа, под пальцем).
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ActionIcon(Icons.Filled.DeleteOutline, "Удалить", tint, onDelete)
                    ActionIcon(Icons.Filled.Edit, "Редактировать и отправить", tint, onEdit)
                    ActionIcon(Icons.Filled.ContentCopy, "Копировать", tint) {
                        clipboard.setText(AnnotatedString(message.content))
                    }
                }
            } else {
                // Под ответом: удалить (слева), ⟳ перегенерировать, озвучка, 👍/👎, ⑂ форк,
                // копировать (справа — самое частое, под пальцем правой руки).
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ActionIcon(Icons.Filled.DeleteOutline, "Удалить", tint, onDelete)
                    ActionIcon(Icons.Filled.Refresh, "Перегенерировать", tint, onRetry)
                    if (ttsAvailable) {
                        ActionIcon(
                            if (speaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                            "Озвучить",
                            if (speaking) MaterialTheme.colorScheme.primary else tint,
                            onToggleSpeak,
                        )
                    }
                    ActionIcon(
                        if (message.rating == 1L) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                        "Полезно",
                        if (message.rating == 1L) MaterialTheme.colorScheme.primary else tint,
                    ) { onRate(1) }
                    ActionIcon(
                        if (message.rating == -1L) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                        "Не полезно",
                        if (message.rating == -1L) MaterialTheme.colorScheme.error else tint,
                    ) { onRate(-1) }
                    ActionIcon(Icons.Filled.CallSplit, "Продолжить в новом диалоге", tint, onFork)
                    ActionIcon(Icons.Filled.ContentCopy, "Копировать", tint) {
                        clipboard.setText(AnnotatedString(message.content))
                    }
                }
            }
        }
    }

    // Тап по картинке — полноэкранный просмотр (боевой ImageViewer).
    // Паттерн Telegram/ChatGPT: свайп по всем картинкам сообщения, счётчик «2/5»,
    // тап по фону — закрыть.
    val viewerImgs = message.attachments.filter { it.isImage }
    if (viewerIdx in viewerImgs.indices) {
        val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = viewerIdx) {
            viewerImgs.size
        }
        Dialog(
            onDismissRequest = { viewerIdx = -1 },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))
                    .clickable { viewerIdx = -1 },
            ) {
                androidx.compose.foundation.pager.HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    val img = viewerImgs[page]
                    val bmp = remember(img) { decodeDataUrlBitmap(img.dataUrl) }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp, contentDescription = img.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                            )
                        } else {
                            Text("Не удалось показать изображение", color = Color.White)
                        }
                    }
                }
                if (viewerImgs.size > 1) {
                    Surface(
                        Modifier.align(Alignment.TopCenter).padding(12.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                    ) {
                        Text(
                            "${pager.currentPage + 1} / ${viewerImgs.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
    val answerPhotos = message.content.substringAfter("\n\n[[ФОТО]]", "")
        .substringBefore("\n\n[[ИСТОЧНИКИ]]").lines()
        .map { it.trim() }.filter { it.startsWith("http") }
    if (photoViewer in answerPhotos.indices) {
        val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = photoViewer) {
            answerPhotos.size
        }
        Dialog(
            onDismissRequest = { photoViewer = -1 },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))
                    .clickable { photoViewer = -1 },
            ) {
                androidx.compose.foundation.pager.HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        com.in40.aichat.kmp.shared.ui.RemoteImage(
                            url = answerPhotos[page],
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                        )
                    }
                }
                if (answerPhotos.size > 1) {
                    Surface(
                        Modifier.align(Alignment.TopCenter).padding(12.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                    ) {
                        Text(
                            "${pager.currentPage + 1} / ${answerPhotos.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionIcon(
    image: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tint: Color,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(image, desc, modifier = Modifier.size(18.dp), tint = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    settingsRepo: SettingsRepository,
    buildStamp: String,
    mam: com.in40.aichat.kmp.shared.epa.MamBridge,
    link: com.in40.aichat.kmp.shared.epa.MamLink,
    onBack: () -> Unit,
) {
    val saved by settingsRepo.settings.collectAsState()
    fun upd(t: (AppSettings) -> AppSettings) = settingsRepo.update(t)
    val scope = rememberCoroutineScope()
    var mamBusy by remember { mutableStateOf(false) }
    var mamResult by remember { mutableStateOf("") }
    var epaBusy by remember { mutableStateOf(false) }
    var epaResult by remember { mutableStateOf("") }
    var epaQuery by remember { mutableStateOf("газпром") }
    fun epa() = EpaClient(
        mam, EpaClient.EpaSettings(baseUrl = saved.epaBase, tokenBase = saved.epaTokenBase),
    )
    suspend fun epaRun(block: suspend (EpaClient) -> Pair<Int, String>): String =
        runCatching {
            val (code, body) = block(epa())
            "HTTP $code: ${body.take(500)}"
        }.getOrElse { "Ошибка: ${it.message ?: it.javaClass.simpleName}" }
    fun cardUrl(s: AppSettings): String {
        val t = s.epaApi
        return when {
            t.contains("{id}") -> t.replace("{id}", s.epaSlx)
            Regex("([?&]slxid=)[^&]*").containsMatchIn(t) ->
                Regex("([?&]slxid=)[^&]*").replace(t) { it.groupValues[1] + s.epaSlx }
            else -> "$t?slxid=${s.epaSlx}&vtb_orgid=0"
        }
    }
    @Composable
    fun field(label: String, value: String, lines: Int = 1, onChange: (String) -> Unit) {
        OutlinedTextField(
            value = value, onValueChange = onChange,
            label = { Text(label) }, singleLine = lines == 1, maxLines = if (lines == 1) 1 else 8,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    @Composable
    fun switchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Switch(checked = checked, onCheckedChange = onChange)
            Text(label)
        }
    }
    @Composable
    fun pick(label: String, options: List<Pair<String, () -> Unit>>) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label)
            options.forEach { (t, f) -> TextButton(onClick = f) { Text(t) } }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Настройки")
                        Text(
                            "Сборка: $buildStamp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                    }
                },
            )
        },
    ) { padding ->
        val secState = rememberLazyListState()
        val sections: List<Pair<String, @Composable () -> Unit>> = listOf(
            "Подключение" to @Composable {
            Text("WorksPad MAM", style = MaterialTheme.typography.titleSmall)
            // Индикатор watchdog: видно, соединены ли прямо сейчас, и ручная переподключалка.
            val linkState by link.state.collectAsState()
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val (dot, label) = when (linkState) {
                    LinkState.ONLINE -> MaterialTheme.colorScheme.primary to
                        "Тоннель подключён, watchdog следит"
                    LinkState.CONNECTING -> MaterialTheme.colorScheme.tertiary to
                        "Подключение к тоннелю…"
                    LinkState.OFFLINE -> MaterialTheme.colorScheme.error to
                        "Тоннель не подключён — переподключаемся сами"
                }
                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { link.kick() }) { Text("Переподключить") }
            }
            switchRow("Watchdog тоннеля (автопереподключение)", saved.mamWatchdog) {
                v -> upd { it.copy(mamWatchdog = v) }
            }
            field("Сервер", saved.mamServer) { v -> upd { s -> s.copy(mamServer = v) } }
            field("ClientID", saved.mamClientId) { v -> upd { s -> s.copy(mamClientId = v) } }
            field("Логин", saved.mamLogin) { v -> upd { s -> s.copy(mamLogin = v) } }
            field("Пароль", saved.mamPassword) { v -> upd { s -> s.copy(mamPassword = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    mamBusy = true
                    scope.launch {
                        mamResult = mam.authenticateWith(
                            saved.mamLogin, saved.mamPassword, saved.mamServer, saved.mamClientId)
                        mamBusy = false
                    }
                }, enabled = !mamBusy) { Text("Авторизация") }
                Button(onClick = {
                    mamBusy = true
                    scope.launch { mamResult = mam.checkAuthorizedText(); mamBusy = false }
                }, enabled = !mamBusy) { Text("Проверить") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    mamBusy = true
                    scope.launch { mamResult = mam.startProxyText(); mamBusy = false }
                }, enabled = !mamBusy) { Text("Прокси старт") }
                Button(onClick = {
                    mamBusy = true
                    scope.launch { mamResult = mam.stopProxyText(); mamBusy = false }
                }, enabled = !mamBusy) { Text("Прокси стоп") }
                Button(onClick = {
                    mamBusy = true
                    scope.launch { mamResult = mam.proxyStatusText(); mamBusy = false }
                }, enabled = !mamBusy) { Text("Статус прокси") }
            }
            if (mamResult.isNotEmpty()) {
                Text(mamResult, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }

            Text("EPA (ИФТ)", style = MaterialTheme.typography.titleSmall)
            field("EPA base URL", saved.epaBase) { v -> upd { s -> s.copy(epaBase = v) } }
            field("EPA ClientID", saved.epaClientId) { v -> upd { s -> s.copy(epaClientId = v) } }
            field("EPA ClientSecret", saved.epaClientSecret) { v -> upd { s -> s.copy(epaClientSecret = v) } }
            field("Токен base", saved.epaTokenBase) { v -> upd { s -> s.copy(epaTokenBase = v) } }
            field("URL API (не флоу)", saved.epaApi) { v -> upd { s -> s.copy(epaApi = v) } }
            field("URL поиска", saved.epaSearch) { v -> upd { s -> s.copy(epaSearch = v) } }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    field("slxId клиента", saved.epaSlx) { v -> upd { s -> s.copy(epaSlx = v) } }
                }
                Button(
                    onClick = {
                        epaBusy = true
                        scope.launch { epaResult = epaRun { it.callApi(cardUrl(saved)) }; epaBusy = false }
                    },
                    enabled = !epaBusy && saved.epaSlx.isNotBlank(),
                ) { Text("Данные клиента") }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    field("Запрос поиска", epaQuery) { epaQuery = it }
                }
                Button(
                    onClick = {
                        epaBusy = true
                        scope.launch {
                            epaResult = epaRun {
                                it.companySearch(saved.epaSearch, epaQuery, warmUrl = cardUrl(saved))
                            }
                            epaBusy = false
                        }
                    },
                    enabled = !epaBusy && saved.epaSearch.isNotBlank() && epaQuery.isNotBlank(),
                ) { Text("Искать") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    epaBusy = true
                    scope.launch { epaResult = epa().fetchTokenText(); epaBusy = false }
                }, enabled = !epaBusy) { Text("Токен EPA") }
                Button(onClick = {
                    epaBusy = true
                    scope.launch { epaResult = epa().fetchTokenText(force = true); epaBusy = false }
                }, enabled = !epaBusy) { Text("Заново") }
                Button(onClick = {
                    epaBusy = true
                    scope.launch { epaResult = epaRun { it.callApi(saved.epaApi) }; epaBusy = false }
                }, enabled = !epaBusy && saved.epaApi.isNotBlank()) { Text("Дёрнуть API") }
            }
            Button(onClick = {
                epaBusy = true
                scope.launch {
                    epaResult = epaRun {
                        it.companySearch(saved.epaSearch, "газпром", warmUrl = cardUrl(saved))
                    }
                    epaBusy = false
                }
            }, enabled = !epaBusy && saved.epaSearch.isNotBlank()) { Text("Тест фильтров") }
            if (epaResult.isNotEmpty()) {
                Text(epaResult, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }

            },
            "Модель и ИФТ" to @Composable {
            Text("Модель", style = MaterialTheme.typography.titleSmall)
            field("Сервер (baseUrl)", saved.baseUrl) { v -> upd { s -> s.copy(baseUrl = v) } }
            field("API key", saved.apiKey) { v -> upd { s -> s.copy(apiKey = v) } }
            field("Модель", saved.model) { v -> upd { s -> s.copy(model = v) } }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("t=${(saved.temperature * 10).roundToInt() / 10f}")
                Slider(
                    value = saved.temperature.toFloat(),
                    onValueChange = { v -> upd { it.copy(temperature = (v * 10).roundToInt() / 10.0) } },
                    valueRange = 0f..1.5f,
                    modifier = Modifier.weight(1f),
                )
            }
            field("max_tokens", saved.maxTokens.toString()) {
                it.toIntOrNull()?.let { n -> upd { s -> s.copy(maxTokens = n) } }
            }
            Text("История диалога в запросе", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(saved.historyLimit == 0, { upd { it.copy(historyLimit = 0) } },
                    { Text("Вся") })
                FilterChip(saved.historyLimit == 64, { upd { it.copy(historyLimit = 64) } },
                    { Text("64") })
                FilterChip(saved.historyLimit == 32, { upd { it.copy(historyLimit = 32) } },
                    { Text("32") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(saved.historyLimit == 16, { upd { it.copy(historyLimit = 16) } },
                    { Text("16") })
                FilterChip(saved.historyLimit == 8, { upd { it.copy(historyLimit = 8) } },
                    { Text("8") })
            }
            field("Системный промпт", saved.systemPrompt, lines = 6) { v -> upd { s -> s.copy(systemPrompt = v) } }

            Text("ИФТ (Langflow)", style = MaterialTheme.typography.titleSmall)
            field("URL", saved.langflowUrl) { v -> upd { s -> s.copy(langflowUrl = v) } }
            field("API key", saved.langflowKey) { v -> upd { s -> s.copy(langflowKey = v) } }
            field("Flow ID", saved.langflowFlowId) { v -> upd { s -> s.copy(langflowFlowId = v) } }
            Text("Кнопка отправки по умолчанию", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!saved.defaultSendToModel, { upd { it.copy(defaultSendToModel = false) } },
                    { Text("Синяя — ИФТ-флоу") })
                FilterChip(saved.defaultSendToModel, { upd { it.copy(defaultSendToModel = true) } },
                    { Text("Зелёная — модель") })
            }

            },
            "Сценарии" to @Composable {
            Text("Поиск", style = MaterialTheme.typography.titleSmall)
            switchRow("Интернет-поиск (MCP)", saved.searchEnabled) { v -> upd { it.copy(searchEnabled = v) } }

            Text("Сценарии (шаблоны запросов)", style = MaterialTheme.typography.titleSmall)
            saved.promptTemplates.forEachIndexed { i, tpl ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tpl, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        upd { it.copy(promptTemplates = it.promptTemplates.filterIndexed { j, _ -> j != i }) }
                    }) { Icon(Icons.Filled.Close, "Удалить", modifier = Modifier.size(18.dp)) }
                }
            }
            var newTpl by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    newTpl, { newTpl = it }, label = { Text("Новый сценарий") },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    if (newTpl.isNotBlank()) {
                        upd { it.copy(promptTemplates = it.promptTemplates + newTpl.trim()) }
                        newTpl = ""
                    }
                }) { Icon(Icons.Filled.Add, "Добавить") }
            }

            Text("Сценарии", style = MaterialTheme.typography.titleSmall)
            pick("Слоты:", listOf(
                (if (saved.contextExtractionMode == 0) "Выкл ✓" else "Выкл") to { upd { it.copy(contextExtractionMode = 0) } },
                (if (saved.contextExtractionMode == 1) "Текст ✓" else "Текст") to { upd { it.copy(contextExtractionMode = 1) } },
                (if (saved.contextExtractionMode == 2) "Модель ✓" else "Модель") to { upd { it.copy(contextExtractionMode = 2) } },
                (if (saved.contextExtractionMode == 3) "Т+М ✓" else "Т+М") to { upd { it.copy(contextExtractionMode = 3) } },
            ))
            switchRow("«определи из контекста»", saved.contextFallback) { v -> upd { it.copy(contextFallback = v) } }
            switchRow("Экстракция без reasoning", saved.extractionNoThinking) { v -> upd { it.copy(extractionNoThinking = v) } }
            switchRow("Результат автоматизаций — в диалог", saved.autoInChat) { v -> upd { it.copy(autoInChat = v) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Глубина дайджеста (TOP-N)", style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f))
                OutlinedTextField(
                    value = saved.digestDepth.toString(), onValueChange = { v: String ->
                        upd { it.copy(digestDepth = v.filter { c -> c.isDigit() }.take(2).toIntOrNull()?.coerceIn(1, 10) ?: 1) }
                    }, modifier = Modifier.width(72.dp), singleLine = true,
                )
            }
            switchRow("Резервная модель 35B при сбое", saved.backupModel) { v -> upd { it.copy(backupModel = v) } }
            switchRow("Живой markdown при стриминге", saved.streamLiveMarkdown) { v -> upd { it.copy(streamLiveMarkdown = v) } }
            pick("Уточнять чем:", listOf(
                (if (saved.extractionTarget == 0) "Модель ✓" else "Модель") to { upd { it.copy(extractionTarget = 0) } },
                (if (saved.extractionTarget == 1) "ИФТ ✓" else "ИФТ") to { upd { it.copy(extractionTarget = 1) } },
                (if (saved.extractionTarget == 2) "Активная ✓" else "Активная") to { upd { it.copy(extractionTarget = 2) } },
            ))
            field("Таймаут экстракции, с", saved.extractionTimeoutSec.toString()) {
                it.toIntOrNull()?.let { n -> upd { s -> s.copy(extractionTimeoutSec = n) } }
            }
            // Отладочный лог: видно на телефоне без adb (MAM/EPA/Langflow/отправка).
            },
            "Речь" to @Composable {
            Text("Речь", style = MaterialTheme.typography.titleSmall)
            switchRow("STT через flow (langflow2)", saved.sttUseFlow) { v -> upd { it.copy(sttUseFlow = v) } }
            switchRow("Голос — сразу отправлять", saved.sttAutoSend) { v -> upd { it.copy(sttAutoSend = v) } }
            pick("Голос:", listOf(
                (if (saved.ttsVoice == "irina") "Ирина ✓" else "Ирина") to { upd { it.copy(ttsVoice = "irina") } },
                (if (saved.ttsVoice == "dmitri") "Дмитрий ✓" else "Дмитрий") to { upd { it.copy(ttsVoice = "dmitri") } },
            ))
            switchRow("Читать сразу", saved.ttsAuto) { v -> upd { it.copy(ttsAuto = v) } }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Темп ${(saved.ttsSpeed * 10).roundToInt() / 10f}×")
                Slider(
                    value = saved.ttsSpeed,
                    onValueChange = { v -> upd { it.copy(ttsSpeed = (v * 10).roundToInt() / 10f) } },
                    valueRange = 0.5f..2f,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Запись ${saved.voiceMaxSeconds}с")
                Slider(
                    value = saved.voiceMaxSeconds.toFloat(),
                    onValueChange = { v -> upd { it.copy(voiceMaxSeconds = v.roundToInt()) } },
                    valueRange = 5f..120f,
                    modifier = Modifier.weight(1f),
                )
            }

            },
            "Интерфейс" to @Composable {
            Text("Интерфейс", style = MaterialTheme.typography.titleSmall)
            pick("Тема:", listOf(
                (if (saved.themeMode == 0) "Системная ✓" else "Системная") to { upd { it.copy(themeMode = 0) } },
                (if (saved.themeMode == 1) "Светлая ✓" else "Светлая") to { upd { it.copy(themeMode = 1) } },
                (if (saved.themeMode == 2) "Тёмная ✓" else "Тёмная") to { upd { it.copy(themeMode = 2) } },
            ))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Орбы ${(saved.orbSpeed * 10).roundToInt() / 10f}×")
                Slider(
                    value = saved.orbSpeed,
                    onValueChange = { v -> upd { it.copy(orbSpeed = (v * 10).roundToInt() / 10f) } },
                    valueRange = 0.2f..3f,
                    modifier = Modifier.weight(1f),
                )
            }
            switchRow("Кольца вместо точек", saved.statusRings) { v -> upd { it.copy(statusRings = v) } }
            Text("Режим вывода ответа", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(saved.answerScrollMode == 1, { upd { it.copy(answerScrollMode = 1) } },
                    { Text("Скролл за ответом") })
                FilterChip(saved.answerScrollMode == 2, { upd { it.copy(answerScrollMode = 2) } },
                    { Text("К началу ответа") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(saved.answerScrollMode == 3, { upd { it.copy(answerScrollMode = 3) } },
                    { Text("Вопрос + ответ") })
                FilterChip(saved.answerScrollMode == 4, { upd { it.copy(answerScrollMode = 4) } },
                    { Text("Без скролла") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(saved.answerScrollMode == 5, { upd { it.copy(answerScrollMode = 5) } },
                    { Text("Заполнение сверху") })
            }
            Text("Поле ввода", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(saved.composerLayout == "classic", { upd { it.copy(composerLayout = "classic") } },
                    { Text("В одну строку") })
                FilterChip(saved.composerLayout == "rows", { upd { it.copy(composerLayout = "rows") } },
                    { Text("В две строки") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(saved.composerLayout == "longpress", { upd { it.copy(composerLayout = "longpress") } },
                    { Text("Долгое нажатие") })
                FilterChip(saved.composerLayout == "chip_top", { upd { it.copy(composerLayout = "chip_top") } },
                    { Text("Пилюля") })
            }

            },
            "Логи" to @Composable {
            Text("Логи", style = MaterialTheme.typography.titleSmall)
            val logLines by com.in40.aichat.kmp.shared.util.AppLog.lines.collectAsState()
            val logScroll = rememberScrollState()
            LaunchedEffect(logLines.size) { logScroll.scrollTo(logScroll.maxValue) }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.height(220.dp).verticalScroll(logScroll).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (logLines.isEmpty()) Text("пусто", style = MaterialTheme.typography.labelSmall)
                    logLines.forEach {
                        Text(it, style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val clip = LocalClipboardManager.current
                Button(onClick = { clip.setText(AnnotatedString(logLines.joinToString("\n"))) }) {
                    Text("Копировать")
                }
                Button(onClick = { com.in40.aichat.kmp.shared.util.AppLog.clear() }) { Text("Очистить") }
            }

            },
        )
        Column(Modifier.fillMaxSize().padding(padding)) {
            // One-page с оглавлением (best practice для плотных настроек: чипы-якоря,
            // активный подсвечивается при прокрутке; табы прячут часть настроек).
            LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sections.forEachIndexed { i, s ->
                    item {
                        FilterChip(
                            secState.firstVisibleItemIndex == i,
                            { scope.launch { secState.animateScrollToItem(i) } },
                            { Text(s.first) },
                        )
                    }
                }
            }
            LazyColumn(
                state = secState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                sections.forEach { (name, content) ->
                    item(key = name) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            content()
                        }
                    }
                }
                item { TextButton(onClick = onBack) { Text("Готово") } }
            }
        }
    }
}

/** Платформенная метка: expect в common, actual в androidMain/iosMain. */
expect class Platform() {
    val name: String
}
