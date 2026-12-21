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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import com.in40.aichat.kmp.shared.chat.ChatController
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.settings.AppSettings
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.platformSettingsStore
import com.in40.aichat.kmp.shared.stt.SttClient
import com.in40.aichat.kmp.shared.stt.createRecorder
import com.in40.aichat.kmp.shared.tts.Tts
import com.in40.aichat.kmp.shared.tts.createTts
import com.in40.aichat.kmp.shared.ui.AiChatTheme
import com.in40.aichat.kmp.shared.util.ContextExtractor
import com.in40.aichat.kmp.shared.ui.BlueFlow
import com.in40.aichat.kmp.shared.ui.Composer
import com.in40.aichat.kmp.shared.ui.GreenModel
import com.in40.aichat.kmp.shared.ui.MarkdownLite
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
@Composable
fun App(buildStamp: String = "dev") {
    val settingsRepo = remember { SettingsRepository(platformSettingsStore()) }
    val saved by settingsRepo.settings.collectAsState()
    val dark = when (saved.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    AiChatTheme(darkTheme = dark) {
        var showSettings by remember { mutableStateOf(false) }
        if (showSettings) {
            SettingsScreen(settingsRepo, buildStamp) { showSettings = false }
        } else {
            val chat = remember { ChatController(settingsRepo) }
            val tts = remember { createTts() }
            ChatScreen(chat, tts, settingsRepo, onOpenSettings = { showSettings = true })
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
    var input by remember { mutableStateOf("") }
    var speakingContent by remember { mutableStateOf<String?>(null) }
    var autoSpeaking by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var templatesOpen by remember { mutableStateOf(false) }
    var tplTick by remember { mutableStateOf(0) }
    var dialogTick by remember { mutableStateOf(0) }
    var drawerSearch by remember { mutableStateOf("") }
    var msgTarget by remember {
        mutableStateOf(if (settingsRepo.settings.value.defaultSendToModel) "model" else "flow")
    }
    val recorder = remember { createRecorder() }
    val sttClient = remember { SttClient() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snack = remember { SnackbarHostState() }

    val voice = settingsRepo.settings.value.ttsVoice
    val pin = settingsRepo.settings.value.pinQuestion

    // Потоковая озвучка: «Читать сразу» кормит TTS дельтами стрима.
    LaunchedEffect(Unit) {
        chat.ttsHooks = object : ChatController.TtsHooks {
            override fun onStreamStart() {
                if (settingsRepo.settings.value.ttsAuto && tts.available) {
                    autoSpeaking = true
                    tts.startStream(
                        voice = settingsRepo.settings.value.ttsVoice,
                        speed = settingsRepo.settings.value.ttsSpeed,
                    )
                }
            }
            override fun onDelta(text: String) { if (autoSpeaking) tts.feedStream(text) }
            override fun onStreamEnd() {
                if (autoSpeaking) { tts.finishStream(); autoSpeaking = false }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isEmpty()) return@LaunchedEffect
        val target = if (pin) messages.size - 1
        else messages.size - 1 + if (streamingText.isNotEmpty()) 1 else 0
        listState.animateScrollToItem(target.coerceAtLeast(0))
    }
    LaunchedEffect(streamingText) {
        if (!pin && streaming && streamingText.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }
    // Ошибку видно сразу: прокручиваем к карточке с текстом ошибки.
    LaunchedEffect(error) {
        if (error != null) listState.animateScrollToItem(messages.size + if (streamingText.isNotEmpty()) 1 else 0)
    }

    val sendEnabled = input.isNotBlank() && !streaming && !recording
    fun doSend() {
        chat.send(input, scope, msgTarget)
        input = ""
    }
    fun doMic() {
        if (recording) {
            recorder.cancel()
        } else {
            recording = true
            scope.launch {
                val wav = withContext(Dispatchers.Default) {
                    recorder.record(settingsRepo.settings.value.voiceMaxSeconds)
                }
                recording = false
                if (wav.isNotEmpty()) {
                    transcribing = true
                    runCatching {
                        val s = settingsRepo.settings.value
                        withContext(Dispatchers.IO) { sttClient.transcribe(s.sttUrl, s.sttKey, wav) }
                    }.onSuccess { text ->
                        if (text.isNotBlank()) {
                            if (settingsRepo.settings.value.sttAutoSend && !streaming) {
                                chat.send(text, scope, msgTarget)
                            } else {
                                input = (input + " " + text).trim()
                            }
                        }
                    }
                    transcribing = false
                }
            }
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
                    IconButton(onClick = { drawerSearch = " " }) {
                        Icon(Icons.Filled.Search, "Поиск")
                    }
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
                if (drawerSearch.isNotBlank()) {
                    OutlinedTextField(
                        value = drawerSearch, onValueChange = { drawerSearch = it },
                        placeholder = { Text("Поиск по диалогам") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (drawerSearch.isNotBlank()) {
                    val hits = chat.search(drawerSearch)
                    LazyColumn(Modifier.weight(1f)) {
                        items(hits) { r ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                onClick = {
                                    if (r.sessionId.isNotEmpty()) {
                                        chat.switchDialog(r.sessionId); dialogTick++
                                    }
                                    drawerSearch = ""
                                    scope.launch { drawerState.close() }
                                },
                            ) {
                                Text(
                                    (if (r.role == Role.USER) "Я: " else "Модель: ") + r.content.take(120),
                                    Modifier.padding(8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f)) {
                        items(sessions) { s ->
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
                Composer(
                    value = input,
                    streaming = streaming,
                    onValueChange = { input = it },
                    onSend = ::doSend,
                    onSendModel = {
                        chat.send(input, scope, "model"); input = ""
                    },
                    onStop = { chat.stopStreaming() },
                    onAttach = {
                        scope.launch { snack.showSnackbar("Вложения в порте пока недоступны") }
                    },
                    onMic = ::doMic,
                    recording = recording,
                    sttBusy = transcribing,
                    micAvailable = recorder.available,
                    layout = settings.composerLayout,
                    sendToModel = msgTarget == "model",
                    onToggleTarget = {
                        msgTarget = if (msgTarget == "model") "flow" else "model"
                    },
                )
            },
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                if (messages.isEmpty() && streamingText.isEmpty()) {
                    EmptyState(orbSpeed = settings.orbSpeed, onSuggestion = { chat.send(it, scope, msgTarget) })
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
                                onFork = { chat.forkFrom(msg); dialogTick++ },
                            )
                        }
                        if (streamingText.isNotEmpty()) {
                            item {
                                MessageRow(
                                    ChatController.UiMessage(null, Role.ASSISTANT, streamingText),
                                    ttsAvailable = false, speaking = false,
                                    onToggleSpeak = {}, onRate = {},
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
                Column {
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
                    // Список скроллится, если сценариев много и они не влезают.
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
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
                    }
                }
            },
            confirmButton = { TextButton(onClick = { templatesOpen = false }) { Text("Закрыть") } },
        )
    }
}

/** Пустой экран: боевой — только кольца VTB-синим + подсказки (FlowRow). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyState(orbSpeed: Float, onSuggestion: (String) -> Unit) {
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
            "Спросите что-нибудь",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 20.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            "Ответы приходят потоком и сразу оформляются в Markdown: заголовки, списки " +
                "и таблицы читаются с первого взгляда.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "Напиши деловое письмо клиенту",
                "Резюмируй протокол встречи",
                "Объясни, что такое фишинг и его виды",
                "Составь таблицу сравнения продуктов",
            ).forEach { suggestion ->
                AssistChip(
                    onClick = { onSuggestion(suggestion) },
                    label = { Text(suggestion) },
                )
            }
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
) {
    val isUser = message.role == Role.USER
    val clipboard = LocalClipboardManager.current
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
                if (isUser) Text(message.content, style = MaterialTheme.typography.bodyLarge)
                else Text(MarkdownLite.render(message.content), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (message.id != null) {
            val tint = MaterialTheme.colorScheme.outline
            if (isUser) {
                // Боевой набор под вопросом: ✎ переслать, копировать, удалить.
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ActionIcon(Icons.Filled.Edit, "Редактировать и отправить", tint, onEdit)
                    ActionIcon(Icons.Filled.ContentCopy, "Копировать", tint) {
                        clipboard.setText(AnnotatedString(message.content))
                    }
                    ActionIcon(Icons.Filled.DeleteOutline, "Удалить", tint, onDelete)
                }
            } else {
                // Под ответом: копировать, ⟳ перегенерировать, озвучка, 👍/👎, ⑂ форк, удалить.
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ActionIcon(Icons.Filled.ContentCopy, "Копировать", tint) {
                        clipboard.setText(AnnotatedString(message.content))
                    }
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
                    ActionIcon(Icons.Filled.DeleteOutline, "Удалить", tint, onDelete)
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
private fun SettingsScreen(settingsRepo: SettingsRepository, buildStamp: String, onBack: () -> Unit) {
    val saved by settingsRepo.settings.collectAsState()
    fun upd(t: (AppSettings) -> AppSettings) = settingsRepo.update(t)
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
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("WorksPad MAM", style = MaterialTheme.typography.titleSmall)
            field("Сервер", saved.mamServer) { v -> upd { s -> s.copy(mamServer = v) } }
            field("ClientID", saved.mamClientId) { v -> upd { s -> s.copy(mamClientId = v) } }
            field("Логин", saved.mamLogin) { v -> upd { s -> s.copy(mamLogin = v) } }
            field("Пароль", saved.mamPassword) { v -> upd { s -> s.copy(mamPassword = v) } }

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
            field("Системный промпт", saved.systemPrompt, lines = 6) { v -> upd { s -> s.copy(systemPrompt = v) } }

            Text("ИФТ (Langflow)", style = MaterialTheme.typography.titleSmall)
            field("URL", saved.langflowUrl) { v -> upd { s -> s.copy(langflowUrl = v) } }
            field("API key", saved.langflowKey) { v -> upd { s -> s.copy(langflowKey = v) } }
            field("Flow ID", saved.langflowFlowId) { v -> upd { s -> s.copy(langflowFlowId = v) } }
            pick("Источник по умолчанию:", listOf(
                (if (saved.llmMode == "bench") "Модель ✓" else "Модель") to { upd { it.copy(llmMode = "bench") } },
                (if (saved.llmMode == "flow") "ИФТ ✓" else "ИФТ") to { upd { it.copy(llmMode = "flow") } },
            ))

            Text("EPA", style = MaterialTheme.typography.titleSmall)
            field("EPA base", saved.epaBase) { v -> upd { s -> s.copy(epaBase = v) } }
            field("Токен base", saved.epaTokenBase) { v -> upd { s -> s.copy(epaTokenBase = v) } }
            field("API (карточка)", saved.epaApi) { v -> upd { s -> s.copy(epaApi = v) } }
            field("API (поиск)", saved.epaSearch) { v -> upd { s -> s.copy(epaSearch = v) } }
            field("slxId", saved.epaSlx) { v -> upd { s -> s.copy(epaSlx = v) } }

            Text("Поиск", style = MaterialTheme.typography.titleSmall)
            switchRow("Интернет-поиск (MCP)", saved.searchEnabled) { v -> upd { it.copy(searchEnabled = v) } }

            Text("Речь", style = MaterialTheme.typography.titleSmall)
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
            switchRow("Зелёная кнопка по умолчанию", saved.defaultSendToModel) { v -> upd { it.copy(defaultSendToModel = v) } }
            switchRow("Вопрос к верху", saved.pinQuestion) { v -> upd { it.copy(pinQuestion = v) } }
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
            switchRow("Голос — сразу отправлять", saved.sttAutoSend) { v -> upd { it.copy(sttAutoSend = v) } }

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
            pick("Уточнять чем:", listOf(
                (if (saved.extractionTarget == 0) "Модель ✓" else "Модель") to { upd { it.copy(extractionTarget = 0) } },
                (if (saved.extractionTarget == 1) "ИФТ ✓" else "ИФТ") to { upd { it.copy(extractionTarget = 1) } },
                (if (saved.extractionTarget == 2) "Активная ✓" else "Активная") to { upd { it.copy(extractionTarget = 2) } },
            ))
            field("Таймаут экстракции, с", saved.extractionTimeoutSec.toString()) {
                it.toIntOrNull()?.let { n -> upd { s -> s.copy(extractionTimeoutSec = n) } }
            }
            TextButton(onClick = onBack) { Text("Готово") }
        }
    }
}

/** Платформенная метка: expect в common, actual в androidMain/iosMain. */
expect class Platform() {
    val name: String
}
