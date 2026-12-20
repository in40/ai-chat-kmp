package com.in40.aichat.kmp.shared.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.in40.aichat.kmp.shared.settings.AndroidContext
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Android-реализация TTS: sherpa-onnx (vendored JNI) + Piper-модели из assets.
 * Логика упрощённо повторяет боевой TtsManager: извлечение ассетов по маркеру,
 * синтез по предложениям, запись в AudioTrack с дренажем.
 */
private class AndroidTts(private val context: Context) : Tts {
    override val available: Boolean = true

    private val setId = "v5"
    private val root: File get() = File(context.filesDir, "tts/$setId")
    private val readyMarker: File get() = File(context.filesDir, "tts/.ready-$setId")

    private var engine: OfflineTts? = null
    private var engineVoice: String? = null
    private val busy = AtomicBoolean(false)
    @Volatile private var cancelled = false

    override val isBusy: Boolean get() = busy.get()

    override fun speak(text: String, voice: String, speed: Float, onDone: () -> Unit) {
        stop()
        busy.set(true)
        cancelled = false
        thread {
            try {
                val tts = ensureEngine(voice) ?: return@thread
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(tts.sampleRate())
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                    )
                    .setBufferSizeInBytes(tts.sampleRate() * 4)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                    .apply {
                        play()
                        if (speed != 1f) runCatching { playbackParams = playbackParams.setSpeed(speed) }
                    }
                var frames = 0L
                for (sentence in splitSentences(stripMarkdown(text))) {
                    if (cancelled) break
                    val audio = tts.generate(sentence, sid = 0, speed = 1.0f)
                    val pcm = toPcm16(audio.samples)
                    frames += audio.samples.size
                    var off = 0
                    while (off < pcm.size && !cancelled) {
                        off += track.write(pcm, off, pcm.size - off, AudioTrack.WRITE_BLOCKING)
                    }
                }
                // Ждём фактического окончания воспроизведения (drain).
                while (!cancelled && track.playbackHeadPosition.toLong() < frames) {
                    Thread.sleep(20)
                }
                track.stop()
                track.release()
            } catch (e: Exception) {
                Log.w(TAG, "tts speak failed", e)
            } finally {
                busy.set(false)
                onDone()
            }
        }
    }

    override fun stop() {
        cancelled = true
        busy.set(false)
    }

    private fun ensureEngine(voice: String): OfflineTts? {
        engine?.let { if (engineVoice == voice) return it }
        synchronized(this) {
            engine?.let { if (engineVoice == voice) return it }
            return runCatching {
                extractIfNeeded()
                OfflineTts(
                    config = OfflineTtsConfig(
                        model = OfflineTtsModelConfig(
                            vits = OfflineTtsVitsModelConfig(
                                model = File(root, "$voice/model.onnx").absolutePath,
                                tokens = File(root, "$voice/tokens.txt").absolutePath,
                                dataDir = File(root, "espeak-ng-data").absolutePath,
                            ),
                            numThreads = 2,
                        ),
                    ),
                ).also { engine = it; engineVoice = voice }
            }.onFailure { Log.w(TAG, "tts engine init failed", it) }.getOrNull()
        }
    }

    private fun extractIfNeeded() {
        if (readyMarker.exists() && root.exists()) return
        val am = context.assets
        val manifest = am.open("tts/$setId/manifest.sha256").bufferedReader().readLines()
            .mapNotNull { line ->
                val i = line.indexOf("  ")
                if (i < 64) null else line.substring(i + 2).removePrefix("*") to line.substring(0, i)
            }
        root.deleteRecursively()
        root.mkdirs()
        for ((path, sha) in manifest) {
            val dst = File(root, path)
            dst.parentFile?.mkdirs()
            am.open("tts/$setId/$path").use { input -> dst.outputStream().use { out -> input.copyTo(out) } }
            if (!sha256(dst).equals(sha, ignoreCase = true)) error("tts asset checksum mismatch: $path")
        }
        readyMarker.parentFile?.mkdirs()
        val tmp = File(readyMarker.absolutePath + ".tmp")
        tmp.writeText("$setId\n")
        tmp.renameTo(readyMarker)
        Log.i(TAG, "tts assets extracted: ${manifest.size} files")
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun stripMarkdown(s: String): String = s
        .replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("`([^`]*)`"), "$1")
        .replace(Regex("\\*\\*?([^*]*)\\*\\*?"), "$1")
        .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("\\[([^]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("^[\\-\\*]\\s+", RegexOption.MULTILINE), "")

    private fun splitSentences(text: String): List<String> = text
        .split(Regex("(?<=[.!?…])\\s+|\\n+"))
        .flatMap { if (it.length <= 240) listOf(it) else it.chunked(240) }
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    private fun toPcm16(samples: FloatArray): ShortArray {
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val v = (samples[i] * 32767f).toInt()
            out[i] = v.coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private companion object { const val TAG = "KmpTts" }
}

actual fun createTts(): Tts = AndroidTts(AndroidContext.appContext)
