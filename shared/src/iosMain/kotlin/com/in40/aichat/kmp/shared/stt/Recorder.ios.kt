package com.in40.aichat.kmp.shared.stt

/** iOS-заглушка: микрофон через AVAudioEngine подключается на Mac (API общий). */
private class IosRecorderStub : AudioRecorder {
    override val available: Boolean = false
    override fun record(maxSeconds: Int): ByteArray = ByteArray(0)
    override fun cancel() {}
}

actual fun createRecorder(): AudioRecorder = IosRecorderStub()
