package com.in40.aichat.kmp.shared.util

import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Кольцевой лог приложения для отладки на телефоне: ключевые шаги (MAM, EPA,
 * Langflow, отправка) видны в настройках без подключения adb.
 */
object AppLog {
    private const val MAX_LINES = 400

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    /** Дуп в logcat (tag KmpAppLog) — читать с телефона без разблокировки UI. */
    var logcatMirror: ((String) -> Unit)? = null

    fun add(msg: String) {
        val stamp = Clock.System.now()
            .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
        val line = "%02d:%02d:%02d %s".format(stamp.hour, stamp.minute, stamp.second, msg)
        _lines.value = (_lines.value + line).takeLast(MAX_LINES)
        platformLog(line)
        logcatMirror?.invoke(line)
    }

    fun clear() { _lines.value = emptyList() }
}

/** Зеркало лога в системный logcat (adb) — actual по платформам. */
expect fun platformLog(line: String)
