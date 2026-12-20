package com.in40.aichat.kmp.shared.stt

/**
 * Запись микрофона: Android — AudioRecord, iOS — AVAudio (на Mac).
 * [record] блокирует до [cancel] или истечения лимита; возвращает WAV 16 кГц моно PCM16.
 */
interface AudioRecorder {
    val available: Boolean
    fun record(maxSeconds: Int): ByteArray
    fun cancel()
}

expect fun createRecorder(): AudioRecorder
