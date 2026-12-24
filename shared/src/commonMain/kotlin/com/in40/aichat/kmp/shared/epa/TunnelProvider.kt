package com.in40.aichat.kmp.shared.epa

/**
 * Провайдер тоннеля WorksPad MAM для iOS: реализует Swift-мост из iosApp
 * (SDK — чистый Swift, из Kotlin напрямую не виден). Android использует
 * MamBridge.android.kt напрямую через aar, этот путь — только iOS.
 */
interface TunnelProvider {
    fun isAvailable(): Boolean
    /** host:port локального прокси SDK; null — тоннель не поднят. */
    fun proxyHostPort(): String?
    fun epaLogin(): String
    fun epaPassword(): String
    fun authenticate(login: String, password: String, server: String, clientId: String, cb: (String) -> Unit)
    fun startProxy(cb: (String) -> Unit)
    fun stopProxy(cb: (String) -> Unit)
    fun statusText(): String
}

/** Точка инъекции: iosApp вызывает installTunnel(provider) до создания UI. */
object IosTunnel {
    var provider: TunnelProvider? = null
}
