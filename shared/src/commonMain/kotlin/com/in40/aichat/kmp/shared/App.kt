package com.in40.aichat.kmp.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.in40.aichat.kmp.shared.chat.ChatController
import com.in40.aichat.kmp.shared.net.ConnectionTester
import com.in40.aichat.kmp.shared.net.Role
import com.in40.aichat.kmp.shared.settings.AppSettings
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.platformSettingsStore
import com.in40.aichat.kmp.shared.ui.MarkdownLite
import com.in40.aichat.kmp.shared.stt.SttClient
import com.in40.aichat.kmp.shared.stt.createRecorder
import com.in40.aichat.kmp.shared.tts.Tts
import com.in40.aichat.kmp.shared.tts.createTts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Общий корень UI: чат поверх общего Ktor+SQLDelight; настройки — вторым экраном. */
@Composable
fun App() {
    MaterialTheme {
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
    val recorder = remember { createRecorder() }
    val sttClient = remember { SttClient() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingText) {
        val total = messages.size + if (streamingText.isNotEmpty()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("AI Chat · KMP", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { chat.clear() }) { Text("Очистить") }
                TextButton(onClick = onOpenSettings) { Text("Настройки") }
            }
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
                                tts.speak(msg.content, onDone = { speakingContent = null })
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
            error?.let {
                Text("⚠ $it", color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(when {
                            recording -> "Слушаю… (тап — стоп)"
                            transcribing -> "Распознаю…"
                            else -> "Сообщение…"
                        })
                    },
                    enabled = !streaming && !transcribing,
                    maxLines = 4,
                )
                if (recorder.available) {
                    Button(
                        enabled = !streaming && !transcribing,
                        onClick = {
                            if (recording) {
                                recorder.cancel()
                            } else {
                                recording = true
                                scope.launch {
                                    val wav = withContext(Dispatchers.Default) { recorder.record(15) }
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
                                            input = input // ошибка видна в логах; можно показать статус
                                        }
                                        transcribing = false
                                    }
                                }
                            }
                        },
                    ) { Text(if (recording) "⏹" else "🎙") }
                }
                Button(
                    enabled = !streaming && input.isNotBlank(),
                    onClick = {
                        chat.send(input, scope)
                        input = ""
                    },
                ) { Text("➤") }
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
            if (!isUser && message.id != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onRate(1) }) {
                        Text(if (message.rating == 1L) "👍✅" else "👍")
                    }
                    TextButton(onClick = { onRate(-1) }) {
                        Text(if (message.rating == -1L) "👎✅" else "👎")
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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    settingsRepo.save(AppSettings(baseUrl, apiKey, model))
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
