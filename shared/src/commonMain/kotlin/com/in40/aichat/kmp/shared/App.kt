package com.in40.aichat.kmp.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.in40.aichat.kmp.shared.chat.ChatController
import com.in40.aichat.kmp.shared.net.ConnectionTester
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.settings.AppSettings
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.platformSettingsStore
import com.in40.aichat.kmp.shared.ui.AiChatTheme
import com.in40.aichat.kmp.shared.ui.BlueFlow
import com.in40.aichat.kmp.shared.ui.GreenModel
import com.in40.aichat.kmp.shared.ui.MarkdownLite
import com.in40.aichat.kmp.shared.ui.OrbRipples
import com.in40.aichat.kmp.shared.ui.shareText
import com.in40.aichat.kmp.shared.stt.SttClient
import com.in40.aichat.kmp.shared.stt.createRecorder
import com.in40.aichat.kmp.shared.tts.Tts
import com.in40.aichat.kmp.shared.tts.createTts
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
    var input by remember { mutableStateOf("") }
    var speakingContent by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQ by remember { mutableStateOf("") }
    var templatesOpen by remember { mutableStateOf(false) }
    var tplTick by remember { mutableStateOf(0) }
    var msgTarget by remember { mutableStateOf(settingsRepo.settings.value.llmMode) }
    var dialogTick by remember { mutableStateOf(0) }
    val dialogId by chat.dialog.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val recorder = remember { createRecorder() }
    val sttClient = remember { SttClient() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val voice = settingsRepo.settings.value.ttsVoice
    var autoSpeaking by remember { mutableStateOf(false) }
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

    val pin = settingsRepo.settings.value.pinQuestion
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
                                    s.title, maxLines = 1,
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
        },
    ) {
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                    Icon(Icons.Filled.Menu, "Диалоги")
                }
                Text(chat.dialogTitle(), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Spacer(Modifier.weight(1f))
                val stats = remember(messages.size) { chat.ratingStats() }
                if (stats.first + stats.second > 0) {
                    Text("👍${stats.first} 👎${stats.second}", style = MaterialTheme.typography.labelMedium)
                }
                if (streaming) {
                    OrbRipples(Modifier.size(34.dp), strokePulse = true)
                }
                IconButton(onClick = { searchOpen = !searchOpen }) { Icon(Icons.Filled.Search, "Поиск") }
                IconButton(onClick = { templatesOpen = true }) { Icon(Icons.Filled.List, "Сценарии") }
                IconButton(onClick = { shareText(chat.transcript()) }) { Icon(Icons.Filled.Share, "Экспорт") }
                IconButton(onClick = { chat.clear() }) { Icon(Icons.Filled.Delete, "Очистить") }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "Настройки") }
            }
            if (searchOpen) {
                OutlinedTextField(
                    value = searchQ, onValueChange = { searchQ = it },
                    placeholder = { Text("Поиск по диалогу") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
                val results = chat.search(searchQ)
                if (searchQ.isNotBlank()) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        items(results) { r ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                onClick = {
                                    if (r.sessionId.isNotEmpty()) {
                                        chat.switchDialog(r.sessionId); dialogTick++
                                    }
                                    searchOpen = false
                                },
                            ) {
                                Text(
                                    (if (r.role == Role.USER) "Я: " else "Модель: ") +
                                        r.content.take(160),
                                    Modifier.padding(8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
            if (messages.isEmpty() && streamingText.isEmpty()) {
                // Пустой экран: орб по центру + подсказки (уходят на текущий адресат).
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OrbRipples(Modifier.size(140.dp))
                    Spacer(Modifier.height(24.dp))
                    Text("Спросите что-нибудь", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Ставка ЦБ сегодня", "Курс доллара", "Новости технологий").forEach { hint ->
                            OutlinedButton(onClick = { chat.send(hint, scope, msgTarget) }) {
                                Text(hint, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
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
                            ChatController.UiMessage(null, Role.ASSISTANT, streamingText + " ▋"),
                            ttsAvailable = false, speaking = false,
                            onToggleSpeak = {}, onRate = {},
                        )
                    }
                }
            }
            }
            error?.let {
                Text("⚠ $it", color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp))
            }
            // «Пилюля» (chip_top): чип цели над полем; долгий тап по отправке тоже переключает.
            val targetColor = if (msgTarget == "model") GreenModel else BlueFlow
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Start,
            ) {
                Surface(
                    shape = CircleShape,
                    color = targetColor,
                    onClick = { msgTarget = if (msgTarget == "model") "flow" else "model" },
                ) {
                    Text(
                        if (msgTarget == "model") "● Модель" else "● ИФТ-флоу",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.extraLarge,
                placeholder = {
                    Text(when {
                        recording -> "Слушаю… (тап — стоп)"
                        transcribing -> "Распознаю…"
                        else -> "Сообщение…"
                    })
                },
                enabled = !streaming && !transcribing,
                maxLines = 4,
                leadingIcon = if (recorder.available) {
                    {
                        Surface(
                            shape = CircleShape,
                            color = if (recording) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            onClick = {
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
                                            try {
                                                val s = settingsRepo.settings.value
                                                val text = withContext(Dispatchers.IO) {
                                                    sttClient.transcribe(s.sttUrl, s.sttKey, wav)
                                                }
                                                if (text.isNotBlank()) input = (input + " " + text).trim()
                                            } catch (e: Exception) {
                                                transcribing = false
                                            }
                                            transcribing = false
                                        }
                                    }
                                }
                            },
                        ) {
                            Icon(
                                if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                                "Микрофон", Modifier.padding(10.dp),
                            )
                        }
                    }
                } else null,
                trailingIcon = {
                    if (streaming) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            onClick = { chat.stopStreaming() },
                        ) { Icon(Icons.Filled.Stop, "Стоп", Modifier.padding(10.dp), tint = Color.White) }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = targetColor,
                            enabled = input.isNotBlank() && !recording,
                            onClick = { chat.send(input, scope, msgTarget); input = "" },
                        ) { Icon(Icons.Filled.Send, "Отправить", Modifier.padding(10.dp), tint = Color.White) }
                    }
                },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Send,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSend = {
                        if (!streaming && input.isNotBlank()) {
                            chat.send(input, scope, msgTarget); input = ""
                        }
                    },
                ),
            )
            if (templatesOpen) {
                val tpls = remember(tplTick) { chat.templates() }
                LaunchedEffect(templatesOpen) {
                    if (settingsRepo.settings.value.contextExtractionMode >= 2) chat.slotsLlm()
                }
                var newTitle by remember { mutableStateOf("") }
                var newBody by remember { mutableStateOf("") }
                Dialog(onDismissRequest = { templatesOpen = false }) {
                    Surface(shape = MaterialTheme.shapes.large) {
                        Column(
                            Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Шаблоны", style = MaterialTheme.typography.titleMedium)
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
                            OutlinedTextField(newTitle, { newTitle = it }, label = { Text("Заголовок") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(newBody, { newBody = it }, label = { Text("Текст шаблона") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = {
                                if (newBody.isNotBlank()) {
                                    chat.addTemplate(newTitle.ifBlank { "шаблон" }, newBody)
                                    newTitle = ""; newBody = ""; tplTick++
                                }
                            }) { Text("Добавить") }
                        }
                    }
                }
            }
        }
    }
    }
}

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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (isUser) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.widthIn(max = 300.dp),
            ) {
                if (isUser) Text(message.content, Modifier.padding(12.dp))
                else Text(MarkdownLite.render(message.content), Modifier.padding(12.dp))
            }
            if (isUser) {
                TextButton(onClick = { clipboard.setText(AnnotatedString(message.content)) }) {
                    Text("⧉", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (!isUser && message.id != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = { onRate(1) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.ThumbUp, "Полезно", modifier = Modifier.size(18.dp),
                            tint = if (message.rating == 1L) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline)
                    }
                    IconButton(onClick = { onRate(-1) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.ThumbDown, "Не полезно", modifier = Modifier.size(18.dp),
                            tint = if (message.rating == -1L) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.outline)
                    }
                    TextButton(onClick = { clipboard.setText(AnnotatedString(message.content)) }) {
                        Text("⧉", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (ttsAvailable) {
            TextButton(onClick = onToggleSpeak) { Text(if (speaking) "⏹" else "🔊") }
        }
    }
}

@Composable
private fun SettingsScreen(settingsRepo: SettingsRepository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val tester = remember { ConnectionTester() }
    val saved by settingsRepo.settings.collectAsState()

    var baseUrl by remember { mutableStateOf(saved.baseUrl) }
    var apiKey by remember { mutableStateOf(saved.apiKey) }
    var model by remember { mutableStateOf(saved.model) }
    var status by remember { mutableStateOf("Готово к тесту") }
    var output by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Настройки модели", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onBack) { Text("← Чат") }
            }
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Темп речи")
                Slider(
                    value = saved.ttsSpeed,
                    onValueChange = { v -> settingsRepo.update { it.copy(ttsSpeed = (v * 10).roundToInt() / 10f) } },
                    valueRange = 0.5f..2f,
                    modifier = Modifier.weight(1f),
                )
                Text("${(saved.ttsSpeed * 10).roundToInt() / 10f}×")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    settingsRepo.update { it.copy(baseUrl = baseUrl, apiKey = apiKey, model = model) }
                    status = "Сохранено"
                }) { Text("Сохранить") }
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        output = ""
                        status = "Стрим…"
                        val req = AppSettings(baseUrl, apiKey, model)
                        scope.launch {
                            val result = tester.test(req) { delta -> output += delta }
                            status = result.fold(
                                onSuccess = { "OK, ответ получен" },
                                onFailure = { "Ошибка: ${it.message}" },
                            )
                            busy = false
                        }
                    },
                ) { Text(if (busy) "Тест…" else "Тест соединения") }
            }
            if (output.isNotEmpty()) {
                Text("Ответ:", style = MaterialTheme.typography.labelLarge)
                Text(output)
            }
            Text(status, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Платформенная метка: expect в common, actual в androidMain/iosMain. */
expect class Platform() {
    val name: String
}
