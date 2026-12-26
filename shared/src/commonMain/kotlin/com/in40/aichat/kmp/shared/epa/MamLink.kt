package com.in40.aichat.kmp.shared.epa

import com.in40.aichat.kmp.shared.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class LinkState { OFFLINE, CONNECTING, ONLINE }

/**
 * Watchdog тоннеля WorksPad — отраслевой паттерн для долгоживущих соединений:
 * периодический health-check, переподключение с экспоненциальным backoff
 * (3с → 60с) и ручным «Переподключить». Лечит главные причины «иногда не
 * соединено»: разовая попытка авторизации на старте при ещё не поднявшейся
 * сети, тихо упавший прокси, смену Wi-Fi/LTE.
 */
class MamLink(private val mam: MamBridge, private val creds: () -> AppSettings) {
    private val _state = MutableStateFlow(LinkState.OFFLINE)
    val state = _state.asStateFlow()
    private val kickFlow = MutableStateFlow(0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    /** Немедленная внеочередная попытка (кнопка в настройках), работает и с выключенным watchdog. */
    fun kick() { force = true; kickFlow.value++ }

    @Volatile private var force = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            var backoff = 3_000L
            while (true) {
                val cfg = creds()
                if (!cfg.mamWatchdog && !force) {
                    // Наблюдение выключено: состояние показываем честное,
                    // но сами ничего не переподключаем (кроме ручного kick).
                    set(if (mam.isConnected()) LinkState.ONLINE else LinkState.OFFLINE)
                    nap(3_000); continue
                }
                force = false
                // Не фильтруем по mam.available: он включает «уже авторизован»,
                // а наша задача — именно авторизовать. connect() сам вернёт false,
                // если SDK не доступен (неуправляемое устройство).
                if (mam.isConnected()) {
                    backoff = 3_000L
                    set(LinkState.ONLINE)
                    nap(15_000); continue
                }
                set(LinkState.CONNECTING)
                val s = cfg
                val ok = runCatching {
                    mam.connect(s.mamLogin, s.mamPassword, s.mamServer, s.mamClientId)
                }.getOrDefault(false)
                if (ok) {
                    backoff = 3_000L
                    set(LinkState.ONLINE)
                    nap(15_000)
                } else {
                    set(LinkState.OFFLINE)
                    nap(backoff)
                    backoff = (backoff * 2).coerceAtMost(60_000L)
                }
            }
        }
    }

    private fun set(v: LinkState) {
        if (_state.value == v) return
        _state.value = v
        com.in40.aichat.kmp.shared.util.AppLog.add("MAM link: $v")
    }

    /** Сон до [ms], прерываемый kick(). */
    private suspend fun nap(ms: Long) {
        val k0 = kickFlow.value
        var waited = 0L
        while (waited < ms) {
            if (kickFlow.value != k0) return
            delay(300); waited += 300
        }
    }
}
