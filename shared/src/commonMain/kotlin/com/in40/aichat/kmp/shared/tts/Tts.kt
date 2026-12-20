package com.in40.aichat.kmp.shared.tts

/**
 * Офлайн-озвучка (sherpa-onnx + Piper). Android — JNI из androidMain,
 * iOS — .xcframework (подключается на Mac), пока заглушка available=false.
 * Два режима: [speak] — целиком, и поток (startStream/feedStream/finishStream) —
 * читаем по мере генерации ответа моделью, как в боевом TtsManager.
 */
interface Tts {
    val available: Boolean
    val isBusy: Boolean

    /** Озвучивает текст голосом [voice] ("irina"/"dmitri"); повторный [stop] прерывает. */
    fun speak(text: String, voice: String = "irina", speed: Float = 1f, onDone: () -> Unit = {})

    fun startStream(voice: String = "irina", speed: Float = 1f)
    fun feedStream(delta: String)
    fun finishStream()

    fun stop()
}

expect fun createTts(): Tts
