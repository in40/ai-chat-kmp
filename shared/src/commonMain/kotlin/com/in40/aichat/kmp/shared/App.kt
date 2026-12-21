package com.in40.aichat.kmp.shared

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import com.in40.aichat.kmp.shared.chat.ChatController
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.platformSettingsStore
import com.in40.aichat.kmp.shared.stt.SttClient
import com.in40.aichat.kmp.shared.stt.createRecorder
import com.in40.aichat.kmp.shared.tts.Tts
import com.in40.aichat.kmp.shared.tts.createTts
import com.in40.aichat.kmp.shared.ui.AiChatTheme
import com.in40.aichat.kmp.shared.ui.BlueFlow
import com.in40.aichat.kmp.shared.ui.GreenModel
import com.in40.aichat.kmp.shared.ui.MarkdownLite
import com.in40.aichat.kmp.shared.ui.OrbRipples
import com.in40.aichat.kmp.shared.ui.shareText
import com.in40.aichat.kmp.shared.res.Res
import com.in40.aichat.kmp.shared.res.leopard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Общий корень UI: чат поверх общего Ktor+SQLDelight; настройки — вторым экраном. */
@Composable
fun App() {
    AiChatTheme {
        val settingsRepo = remember { SettingsRepository(platformSettingsStore()) }
        var showSettings by remember { mutableStateOf(false) }
        if (showSettings) {
            SettingsScreen(settingsRepo) { showSettings = false }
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
    val messages by chat.messages.collectAsState()
    val streamingText by chat.streamingText.collectAsState()
    val streaming by chat.streaming.collectAsState()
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
    var msgTarget by remember { mutableStateOf(settingsRepo.settings.value.llmMode) }
    val recorder = remember { createRecorder() }
    val sttClient = remember { SttClient() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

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
                    recorder.record(settingsRepo.settings.value.sttLimit)
                }
                recording = false
                if (wav.isNotEmpty()) {
                    transcribing = true
                    runCatching {
                        val s = settingsRepo.settings.value
                        withContext(Dispatchers.IO) { sttClient.transcribe(s.sttUrl, s.sttKey, wav) }
                    }.onSuccess { text ->
                        if (text.isNotBlank()) input = (input + " " + text).trim()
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
            Column(Modifier.fillMaxHeight().width(300.dp).padding(12.dp)) {
                Text("Диалоги", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    chat.newDialog(); dialogTick++
                    scope.launch { drawerState.close() }
                }) { Text("+ Новый диалог") }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = drawerSearch, onValueChange = { drawerSearch = it },
                    placeholder = { Text("Поиск по диалогам") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        chat.switchDialog(s.id); dialogTick++
                                        scope.launch { drawerState.close() }
                                    },
                                ) {
                                    Text(
                                        s.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        color = if (s.id == dialogId) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                IconButton(onClick = { chat.deleteDialog(s.id); dialogTick++ },
                                    modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Filled.Delete, "Удалить", modifier = Modifier.size(16.dp))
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
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(when {
                                    recording -> "Слушаю… (тап — стоп)"
                                    transcribing -> "Распознаю…"
                                    else -> "Спросите что угодно…"
                                })
                            },
                            enabled = !transcribing,
                            maxLines = 6,
                            shape = MaterialTheme.shapes.extraLarge,
                            leadingIcon = {
                                if (recorder.available) {
                                    IconButton(onClick = ::doMic, enabled = !streaming) {
                                        Icon(
                                            if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                                            "Микрофон", modifier = Modifier.size(22.dp),
                                            tint = if (recording) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                            trailingIcon = {
                                if (streaming) {
                                    FilledIconButton(onClick = { chat.stopStreaming() }) {
                                        Icon(Icons.Filled.Stop, "Стоп", modifier = Modifier.size(22.dp))
                                    }
                                } else {
                                    SendCircle(
                                        bg = if (msgTarget == "model") GreenModel else BlueFlow,
                                        enabled = sendEnabled,
                                        onClick = ::doSend,
                                        onLongClick = {
                                            msgTarget = if (msgTarget == "model") "flow" else "model"
                                        },
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { if (!streaming && input.isNotBlank()) doSend() },
                            ),
                        )
                    }
                }
            },
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                if (messages.isEmpty() && streamingText.isEmpty()) {
                    EmptyState(onSuggestion = { chat.send(it, scope, msgTarget) })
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
                // Индикатор генерации — фиксированный оверлей (как в бою).
                if (streaming && streamingText.isEmpty()) {
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OrbRipples(Modifier.size(30.dp), strokePulse = true)
                        Text(
                            "Генерирую…",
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
        val tpls = remember(tplTick) { chat.templates() }
        LaunchedEffect(templatesOpen) {
            if (settingsRepo.settings.value.contextExtractionMode >= 2) chat.slotsLlm()
        }
        var newTitle by remember { mutableStateOf("") }
        var newBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { templatesOpen = false },
            title = { Text("Сценарии") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val slots = chat.slots()
                    if (slots.isNotEmpty()) {
                        Text(
                            "Из диалога: " + slots.entries.joinToString(" · ") { "${it.key}=${it.value}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    tpls.forEach { (id, title, body) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    input = (input + " " + chat.fillTemplate(body)).trim()
                                    templatesOpen = false
                                },
                            ) { Text(title, maxLines = 1) }
                            TextButton(onClick = { chat.deleteTemplate(id); tplTick++ }) { Text("✕") }
                        }
                    }
                    OutlinedTextField(newTitle, { newTitle = it },
                        label = { Text("Заголовок") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(newBody, { newBody = it },
                        label = { Text("Текст шаблона") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        if (newBody.isNotBlank()) {
                            chat.addTemplate(newTitle.ifBlank { "шаблон" }, newBody)
                            newTitle = ""; newBody = ""; tplTick++
                        }
                    }) { Text("Добавить") }
                }
            },
            confirmButton = { TextButton(onClick = { templatesOpen = false }) { Text("Закрыть") } },
        )
    }
}

/** Круг отправки 48dp: цвет = адресат; долгий тап переключает цель. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SendCircle(bg: Color, enabled: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(bg, CircleShape)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.Send, "Отправить", tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun EmptyState(onSuggestion: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(Res.drawable.leopard),
            contentDescription = null,
            modifier = Modifier.size(120.dp).clip(RoundedCornerShape(24.dp)),
        )
        Spacer(Modifier.height(16.dp))
        Text("AI-ассистент ВТБ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Спросите о клиентах, документах и продуктах",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        listOf(
            "Досье клиента {slx}",
            "Что нового в новостях регуляторов?",
            "Ставка ЦБ сегодня",
        ).forEach { s ->
            AssistChip(
                onClick = { onSuggestion(s) },
                label = { Text(s, style = MaterialTheme.typography.bodyMedium) },
                colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.padding(vertical = 4.dp),
            )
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
        if (!isUser && message.id != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                ActionIcon(Icons.Filled.ContentCopy, "Копировать",
                    MaterialTheme.colorScheme.outline) {
                    clipboard.setText(AnnotatedString(message.content))
                }
                if (ttsAvailable) {
                    ActionIcon(
                        if (speaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                        "Озвучить",
                        if (speaking) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                        onToggleSpeak,
                    )
                }
                ActionIcon(
                    Icons.Filled.ThumbUp, "Полезно",
                    if (message.rating == 1L) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                ) { onRate(1) }
                ActionIcon(
                    Icons.Filled.ThumbDown, "Не полезно",
                    if (message.rating == -1L) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.outline,
                ) { onRate(-1) }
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
private fun SettingsScreen(settingsRepo: SettingsRepository, onBack: () -> Unit) {
    val saved by settingsRepo.settings.collectAsState()

    var baseUrl by remember { mutableStateOf(saved.baseUrl) }
    var apiKey by remember { mutableStateOf(saved.apiKey) }
    var model by remember { mutableStateOf(saved.model) }
    var status by remember { mutableStateOf("Готово к тесту") }
    var output by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Модель", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = baseUrl, onValueChange = { baseUrl = it },
                label = { Text("Сервер (baseUrl)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = apiKey, onValueChange = { apiKey = it },
                label = { Text("API key") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = model, onValueChange = { model = it },
                label = { Text("Модель") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Речь", style = MaterialTheme.typography.titleSmall)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Голос:")
                Button(onClick = { settingsRepo.update { it.copy(ttsVoice = "irina") } }) {
                    Text(if (saved.ttsVoice == "irina") "Ирина ✓" else "Ирина")
                }
                Button(onClick = { settingsRepo.update { it.copy(ttsVoice = "dmitri") } }) {
                    Text(if (saved.ttsVoice == "dmitri") "Дмитрий ✓" else "Дмитрий")
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Switch(
                    checked = saved.ttsAuto,
                    onCheckedChange = { v -> settingsRepo.update { it.copy(ttsAuto = v) } },
                )
                Text("Читать сразу")
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Switch(
                    checked = saved.pinQuestion,
                    onCheckedChange = { v -> settingsRepo.update { it.copy(pinQuestion = v) } },
                )
                Text("Вопрос к верху")
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Темп речи")
                androidx.compose.material3.Slider(
                    value = saved.ttsSpeed,
                    onValueChange = { v -> settingsRepo.update { it.copy(ttsSpeed = (v * 10).roundToInt() / 10f) } },
                    valueRange = 0.5f..2f,
                    modifier = Modifier.weight(1f),
                )
                Text("${(saved.ttsSpeed * 10).roundToInt() / 10f}×")
            }
            Text("Сценарии", style = MaterialTheme.typography.titleSmall)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Слоты:")
                Button(onClick = { settingsRepo.update { it.copy(contextExtractionMode = 0) } }) {
                    Text(if (saved.contextExtractionMode == 0) "Выкл ✓" else "Выкл")
                }
                Button(onClick = { settingsRepo.update { it.copy(contextExtractionMode = 1) } }) {
                    Text(if (saved.contextExtractionMode == 1) "Текст ✓" else "Текст")
                }
                Button(onClick = { settingsRepo.update { it.copy(contextExtractionMode = 2) } }) {
                    Text(if (saved.contextExtractionMode == 2) "+LLM ✓" else "+LLM")
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Switch(
                    checked = saved.contextFallback,
                    onCheckedChange = { v -> settingsRepo.update { it.copy(contextFallback = v) } },
                )
                Text("«определи из контекста»")
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Режим:")
                Button(onClick = { settingsRepo.update { it.copy(llmMode = "bench") } }) {
                    Text(if (saved.llmMode == "bench") "Модель ✓" else "Модель")
                }
                Button(onClick = { settingsRepo.update { it.copy(llmMode = "flow") } }) {
                    Text(if (saved.llmMode == "flow") "ИФТ flow ✓" else "ИФТ flow")
                }
            }
            Button(onClick = {
                settingsRepo.update { it.copy(baseUrl = baseUrl, apiKey = apiKey, model = model) }
                status = "Сохранено"
            }) { Text("Сохранить") }
            Text(status, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Платформенная метка: expect в common, actual в androidMain/iosMain. */
expect class Platform() {
    val name: String
}
