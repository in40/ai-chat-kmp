package com.in40.aichat.kmp.shared.epa

/** iOS: MAM SDK от вендора не подтверждён — заглушка (см. вопросы WorksPad). */
private class StubMamBridge : MamBridge {
    override val available: Boolean = false
    override suspend fun proxy(): Pair<String, Int>? = null
    override suspend fun epaCredentials(): Pair<String, String>? = null
    override suspend fun slx(): String? = null
}

actual fun createMamBridge(): MamBridge = StubMamBridge()
