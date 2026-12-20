package com.in40.aichat.kmp.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.in40.aichat.kmp.shared.net.ConnectionTester
import com.in40.aichat.kmp.shared.settings.AppSettings
import com.in40.aichat.kmp.shared.settings.SettingsRepository
import com.in40.aichat.kmp.shared.settings.platformSettingsStore
import kotlinx.coroutines.launch

/**
 * Общий корень UI: форма настроек модели + проверка соединения стримом.
 * На Android и iOS рендерится один и тот же Compose-код.
 */
@Composable
fun App(settingsRepo: SettingsRepository = SettingsRepository(platformSettingsStore())) {
    MaterialTheme {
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
                Text("AI Chat · KMP — ${Platform().name}", style = MaterialTheme.typography.titleMedium)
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
}

/** Платформенная метка: expect в common, actual в androidMain/iosMain. */
expect class Platform() {
    val name: String
}
