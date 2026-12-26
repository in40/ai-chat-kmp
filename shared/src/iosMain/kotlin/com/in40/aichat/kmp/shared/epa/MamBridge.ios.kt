package com.in40.aichat.kmp.shared.epa

import com.in40.aichat.kmp.shared.util.AppLog
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengeUseCredential

/**
 * iOS: MAM через Swift-мост (WorksPadMAMSDK.xcframework). Трафик URLSession
 * (а значит и ktor-client-darwin) туннелируется SDK автоматически после
 * startSDK — отдельный прокси в клиент настраивать не нужно (Developer Manual 4.3.1).
 */
private class SdkMamBridge : MamBridge {
    private val p get() = IosTunnel.provider
    override val available get() = p?.isAvailable() == true
    private var client: HttpClient? = null

    override fun isConnected(): Boolean = p?.isAvailable() == true

    override suspend fun connect(
        login: String, password: String, server: String, clientId: String,
    ): Boolean {
        val pr = p ?: return false
        suspendCancellable { cb -> pr.authenticate(login, password, server, clientId, cb) }
        suspendCancellable { cb -> pr.startProxy(cb) }
        return pr.isAvailable()
    }

    override suspend fun proxy(): Pair<String, Int>? =
        p?.proxyHostPort()?.split(":")?.let { it.size == 2 }.let {
            p?.proxyHostPort()?.split(":")?.let { h -> Pair(h[0], h[1].toInt()) }
        }

    override suspend fun epaCredentials(): Pair<String, String>? {
        val pr = p ?: return null
        return pr.epaLogin().takeIf { it.isNotBlank() && pr.epaPassword().isNotBlank() }
            ?.let { it to pr.epaPassword() }
    }

    override suspend fun slx(): String? = null // MDM slx на iOS не отдаётся

    override fun tunnelClient(): HttpClient? {
        if (!available) return null
        return client ?: HttpClient(Darwin) {
            engine {
                // Доверие тестовым CA удалённого прокси (аналог applyTls на Android).
                handleChallenge { _, challenge, completionHandler ->
                    val host = challenge.protectionSpace?.host.orEmpty()
                    if (challenge.previousFailureCount == 0 && host.contains("vtb.ru")) {
                        completionHandler(NSURLSessionAuthChallengeUseCredential, NSURLCredential(null))
                    } else {
                        challenge.sender?.performDefaultHandling(challenge)
                    }
                }
            }
        }.also { client = it }
    }

    override suspend fun authenticateWith(login: String, password: String, server: String, clientId: String): String {
        val pr = p ?: return "MAM: iOS-мост не подключён"
        return suspendCancellable { cb -> pr.authenticate(login, password, server, clientId, cb) }
    }

    override suspend fun checkAuthorizedText(): String = p?.statusText() ?: "MAM: мост не подключён"
    override suspend fun startProxyText(): String {
        val pr = p ?: return "MAM: мост не подключён"
        return suspendCancellable { cb -> pr.startProxy(cb) }
    }
    override suspend fun stopProxyText(): String {
        val pr = p ?: return "MAM: мост не подключён"
        return suspendCancellable { cb -> pr.stopProxy(cb) }
    }
    override suspend fun proxyStatusText(): String = p?.statusText() ?: "MAM: мост не подключён"

    private suspend fun suspendCancellable(block: ((String) -> Unit) -> Unit): String =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            block { res -> cont.resume(res) }
        }
}

/** Инъекция Swift-моста из iosApp до создания UI. */
@Suppress("FunctionName")
fun installTunnel(provider: TunnelProvider) {
    IosTunnel.provider = provider
    AppLog.add("MAM iOS: мост установлен")
}

actual fun createMamBridge(): MamBridge = SdkMamBridge()
