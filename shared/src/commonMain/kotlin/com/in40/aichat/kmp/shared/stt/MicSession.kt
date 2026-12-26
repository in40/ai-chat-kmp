package com.in40.aichat.kmp.shared.stt

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Сессия микрофона живёт вне композиции: поворот экрана убивает композицию и
 * rememberCoroutineScope — запись и распознавание продолжаются здесь, а
 * результат забирает новая композиция через [result].
 */
object MicSession {
    val recorder: AudioRecorder by lazy { createRecorder() }
    var recording by mutableStateOf(false)
        private set
    var transcribing by mutableStateOf(false)
        private set

    /** Распознанный текст; UI обнуляет после забира. */
    var result by mutableStateOf<String?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start(maxSeconds: Int, transcribe: suspend (ByteArray) -> String) {
        if (recording) { recorder.cancel(); return }
        recording = true
        scope.launch {
            val wav = recorder.record(maxSeconds)
            recording = false
            if (wav.isEmpty()) return@launch
            transcribing = true
            runCatching { transcribe(wav) }
                .onSuccess { if (it.isNotBlank()) result = it }
            transcribing = false
        }
    }
}
