package com.in40.aichat.kmp.shared.tts

/**
 * iOS-заглушка: sherpa-onnx на iOS требует .xcframework (сборка на macOS,
 * релиз k2-fsa sherpa-onnx-*-ios.zip). Мост будет подключён на Mac; API общий.
 */
private class IosTtsStub : Tts {
    override val available: Boolean = false
    override val isBusy: Boolean = false
    override fun speak(text: String, voice: String, speed: Float, onDone: () -> Unit) = onDone()
    override fun startStream(voice: String, speed: Float) {}
    override fun feedStream(delta: String) {}
    override fun finishStream() {}
    override fun stop() {}
}

actual fun createTts(): Tts = IosTtsStub()
