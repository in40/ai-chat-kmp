package com.in40.aichat.kmp.shared.tts

/**
 * Офлайн-озвучка (sherpa-onnx + Piper). Android — JNI из androidMain,
 * iOS — .xcframework (подключается на Mac), пока заглушка available=false.
 */
interface Tts {
    val available: Boolean
    val isBusy: Boolean

    /** Озвучивает текст голосом [voice] ("irina"/"dmitri"); повторный [stop] прерывает. */
    fun speak(text: String, voice: String = "irina", speed: Float = 1f, onDone: () -> Unit = {})

    fun stop()
}

expect fun createTts(): Tts
