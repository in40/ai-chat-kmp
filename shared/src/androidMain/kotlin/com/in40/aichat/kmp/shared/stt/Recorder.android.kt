package com.in40.aichat.kmp.shared.stt

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import java.io.ByteArrayOutputStream

private const val RATE = 16_000

private class AndroidRecorder : AudioRecorder {
    override val available: Boolean = true

    @Volatile private var cancelled = false

    override fun cancel() { cancelled = true }

    override fun record(maxSeconds: Int): ByteArray {
        cancelled = false
        val minBuf = AudioRecord.getMinBufferSize(
            RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf * 4, RATE),
        )
        return try {
            rec.startRecording()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(3200) // 100 мс
            val deadline = SystemClock.elapsedRealtime() + maxSeconds * 1000L
            val vad = Vad()
            var noSpeech = false
            while (!cancelled && SystemClock.elapsedRealtime() < deadline) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    out.write(buf, 0, n)
                    when (vad.feed(rmsPcm16(buf, n))) {
                        Vad.Event.STOP -> break        // 1.2 с тишины — конец фразы
                        Vad.Event.NO_SPEECH -> { noSpeech = true; break }
                        else -> Unit
                    }
                }
            }
            runCatching { rec.stop() }
            if (cancelled || noSpeech) return ByteArray(0)
            val pcm = out.toByteArray()
            if (pcm.isEmpty()) ByteArray(0) else wavWrap(pcm)
        } finally {
            rec.release()
        }
    }

    private fun wavWrap(pcm: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(44 + pcm.size)
        fun i32(v: Int) { out.write(v and 255); out.write(v shr 8 and 255); out.write(v shr 16 and 255); out.write(v shr 24 and 255) }
        fun i16(v: Int) { out.write(v and 255); out.write(v shr 8 and 255) }
        out.write("RIFF".toByteArray()); i32(36 + pcm.size); out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray()); i32(16); i16(1); i16(1); i32(RATE); i32(RATE * 2); i16(2); i16(16)
        out.write("data".toByteArray()); i32(pcm.size); out.write(pcm)
        return out.toByteArray()
    }
}

actual fun createRecorder(): AudioRecorder = AndroidRecorder()
