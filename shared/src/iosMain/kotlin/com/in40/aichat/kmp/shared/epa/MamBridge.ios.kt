package com.in40.aichat.kmp.shared.epa

/** iOS: MAM SDK от вендора не подтверждён — заглушка (см. вопросы WorksPad). */
private class StubMamBridge : MamBridge {
    override val available: Boolean = false
    override suspend fun proxy(): Pair<String, Int>? = null
    override suspend fun epaCredentials(): Pair<String, String>? = null
    override suspend fun slx(): String? = null
    override fun tunnelClient(): io.ktor.client.HttpClient? = null
    override suspend fun authenticateWith(login: String, password: String, server: String, clientId: String) =
        "MAM SDK на iOS недоступен"
    override suspend fun checkAuthorizedText() = "MAM SDK на iOS недоступен"
    override suspend fun startProxyText() = "MAM SDK на iOS недоступен"
    override suspend fun stopProxyText() = "MAM SDK на iOS недоступен"
    override suspend fun proxyStatusText() = "MAM SDK на iOS недоступен"
}

actual fun createMamBridge(): MamBridge = StubMamBridge()
