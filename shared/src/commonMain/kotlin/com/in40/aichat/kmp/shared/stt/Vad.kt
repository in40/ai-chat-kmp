package com.in40.aichat.kmp.shared.stt

/**
 * Энергетический VAD на 100 мс RMS-фреймах (PCM16) — порт боевого Vad.kt:
 *  - речь начинается, когда RMS превышает адаптивный порог (шумовой пол ×2.5
 *    или пол+300 — что больше); пол — «дырявой» минимум, растёт на 2/фрейм;
 *  - авто-стоп записи после [SILENCE_FRAMES] (1.2 с) тишины, когда речь была;
 *  - если речи не было вовсе за [NO_SPEECH_FRAMES] (5 с) — запись отменяется:
 *    случайный тап не должен писать пять секунд тишины.
 */
class Vad {
    enum class Event { NONE, SPEECH, STOP, NO_SPEECH }

    private var floor = -1
    private var speechSeen = false
    private var silenceFrames = 0
    private var frames = 0

    fun feed(rms: Int): Event {
        frames++
        if (floor < 0) floor = rms
        // leaky minimum: за тишиной следует сразу, растёт на 2 единицы/фрейм
        floor += 2
        if (rms < floor) floor = rms
        val threshold = maxOf(floor * 5 / 2, floor + 300)
        val speech = rms > threshold
        if (speech) {
            speechSeen = true
            silenceFrames = 0
        } else {
            silenceFrames++
        }
        return when {
            !speechSeen && frames >= NO_SPEECH_FRAMES -> Event.NO_SPEECH
            speechSeen && silenceFrames >= SILENCE_FRAMES -> Event.STOP
            speech -> Event.SPEECH
            else -> Event.NONE
        }
    }

    companion object {
        const val FRAME_MS = 100
        private const val SILENCE_FRAMES = 12   // 1.2 с тишины в хвосте → стоп
        private const val NO_SPEECH_FRAMES = 50 // 5 с без речи → отмена
    }
}

/** RMS фрейма PCM16 little-endian. */
fun rmsPcm16(buf: ByteArray, n: Int): Int {
    var sum = 0.0
    var count = 0
    var i = 0
    while (i + 1 < n) {
        val s = (buf[i].toInt() and 0xFF) or (buf[i + 1].toInt() shl 8)
        val v = if (s >= 0x8000) s - 0x10000 else s
        sum += v.toDouble() * v
        count++
        i += 2
    }
    return if (count == 0) 0 else kotlin.math.sqrt(sum / count).toInt()
}
