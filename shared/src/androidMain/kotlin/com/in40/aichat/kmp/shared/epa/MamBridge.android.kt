package com.in40.aichat.kmp.shared.epa

import android.util.Log
import com.in40.aichat.kmp.shared.settings.AndroidContext
import com.in40.aichat.kmp.shared.settings.SettingsDefaults
import com.workspad.mamsdk.client.AuthListener
import com.workspad.mamsdk.client.WorksPadMamClient
import com.workspad.mamsdk.data.security.Credentials
import com.workspad.mamsdk.errors.ProxyError
import com.workspad.mamsdk.managers.ProxyListener
import kotlin.concurrent.thread
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Мост к WorksPad MAM SDK: авторизация учёткой ИФТ, локальный прокси-туннель,
 * учётные данные для EPA. Работает только когда приложение зарегистрировано
 * в WorksPad (боевой applicationId) и стоит в управляемом профиле.
 */
private class AndroidMamBridge : MamBridge {
    private val client: WorksPadMamClient? = runCatching {
        WorksPadMamClient.getInstance(AndroidContext.appContext)
    }.onFailure {
        Log.w(TAG, "MAM SDK недоступен", it)
        com.in40.aichat.kmp.shared.util.AppLog.add(
            "MAM getInstance: ${it.javaClass.simpleName}: ${it.message}",
        )
    }.getOrNull()

    @Volatile private var authed = false
    @Volatile private var proxyHost = ""
    @Volatile private var proxyPort = 0

    override val available: Boolean get() = client != null && authed

    private val authListener = object : AuthListener {
        override fun onSuccess() {
            Log.i(TAG, "auth: SUCCESS")
            com.in40.aichat.kmp.shared.util.AppLog.add("MAM auth: SUCCESS")
            authed = true
            runCatching { client?.getProxyManager()?.startProxy(proxyListener) }
                .onFailure { Log.w(TAG, "startProxy threw", it) }
        }

        override fun onFailure(e: Exception) {
            Log.w(TAG, "auth: FAILURE ${e.javaClass.simpleName}: ${e.message}")
            com.in40.aichat.kmp.shared.util.AppLog.add("MAM auth: FAILURE ${e.javaClass.simpleName}: ${e.message}")
            authed = false
        }
    }

    private val proxyListener = object : ProxyListener {
        override fun onSuccessProxyLaunch(hostname: String, port: Int) {
            Log.i(TAG, "proxy: $hostname:$port")
            com.in40.aichat.kmp.shared.util.AppLog.add("MAM proxy: $hostname:$port")
            proxyHost = hostname
            proxyPort = port
        }

        override fun onProxyError(proxyError: ProxyError) {
            Log.w(TAG, "proxy error: ${proxyError.javaClass.simpleName}")
            com.in40.aichat.kmp.shared.util.AppLog.add("MAM proxy error: ${proxyError.javaClass.simpleName}")
        }

        override fun onSuccessProxyStop() {
            Log.i(TAG, "proxy: stopped")
            proxyHost = ""
            proxyPort = 0
            tunnelCache = null
        }
    }

    init {
        // Авторизация MAM — вне главной нити: сеть ИФТ может быть недоступна,
        // синхронный вызов блокировал бы первый кадр (splash «залипал»).
        if (client == null) {
            Log.i(TAG, "MAM client null — EPA будет недоступен")
        } else {
            val c = client
            thread(name = "kmp-mam-auth") {
                runCatching {
                    c.authenticate(
                        authListener,
                        Credentials(
                            login = SettingsDefaults.MAM_LOGIN,
                            password = SettingsDefaults.MAM_PASSWORD,
                            serverUrl = SettingsDefaults.MAM_SERVER,
                            clientId = SettingsDefaults.MAM_CLIENT_ID,
                        ),
                    )
                }.onFailure { Log.w(TAG, "authenticate threw", it) }
            }
        }
    }

    override fun isConnected(): Boolean =
        client != null && authed && proxyHost.isNotEmpty() &&
            runCatching { client?.getProxyManager()?.isProxyRunning() }.getOrNull() == true

    override suspend fun connect(
        login: String, password: String, server: String, clientId: String,
    ): Boolean {
        if (client == null) return false
        if (authenticateWith(login, password, server, clientId) != "Авторизован") return false
        // authenticateWith уже стартует прокси в onSuccess — ждём порт;
        // если не поднялся (гонка/ошибка) — пробуем стартовать явно ещё раз.
        repeat(25) { if (proxy() != null) return true; delay(200) }
        runCatching { client?.getProxyManager()?.startProxy(proxyListener) }
        repeat(15) { if (proxy() != null) return true; delay(200) }
        return false
    }

    override suspend fun proxy(): Pair<String, Int>? =
        if (proxyHost.isNotEmpty() && proxyPort > 0) proxyHost to proxyPort else null

    override suspend fun epaCredentials(): Pair<String, String>? =
        if (authed) SettingsDefaults.MAM_LOGIN to SettingsDefaults.MAM_PASSWORD else null

    override suspend fun slx(): String? = SettingsDefaults.EPA_SLX


    // --- тоннель: клиент самого SDK (боевой MamTunnelTransport.getOkHttpClientBuilder)
    @Volatile private var tunnelCache: io.ktor.client.HttpClient? = null
    @Volatile private var tunnelCacheGen = ""

    override fun tunnelClient(): io.ktor.client.HttpClient? {
        val pm = client?.getProxyManager() ?: return null
        if (!runCatching { pm.isProxyRunning() }.getOrDefault(false)) return null
        val gen = "$proxyHost:$proxyPort"
        tunnelCache?.let { if (tunnelCacheGen == gen) return it }
        return runCatching {
            // Боевой applyTls: берём OkHttp-билдер SDK и ставим свои якоря доверия —
            // серверы тест-контура ИФТ chained к нестандартным CA (Минцифры/ВТБ/fake K8s).
            val builder = pm.getOkHttpClientBuilder() ?: error("SDK не отдал OkHttp builder")
            val ssl = javax.net.ssl.SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<javax.net.ssl.X509TrustManager>(
                    com.in40.aichat.kmp.shared.net.TrustAll,
                ), java.security.SecureRandom())
            }
            builder.sslSocketFactory(ssl.socketFactory, com.in40.aichat.kmp.shared.net.TrustAll)
            builder.hostnameVerifier { _, _ -> true }
            val ok = builder.build()
            io.ktor.client.HttpClient(io.ktor.client.engine.okhttp.OkHttp) {
                engine { preconfigured = ok }
                expectSuccess = false
                install(io.ktor.client.plugins.compression.ContentEncoding) { gzip(); deflate() }
                install(io.ktor.client.plugins.HttpTimeout) {
                    requestTimeoutMillis = 120_000
                    connectTimeoutMillis = 20_000
                    socketTimeoutMillis = 120_000
                }
            }
        }.onSuccess {
            tunnelCache = it; tunnelCacheGen = gen
            com.in40.aichat.kmp.shared.util.AppLog.add("MAM tunnelClient: SDK-клиент готов ($gen)")
        }.onFailure {
            com.in40.aichat.kmp.shared.util.AppLog.add("MAM tunnelClient: ${'$'}{it.javaClass.simpleName}: ${'$'}{it.message}")
        }.getOrNull()
    }

    // --- диагностика для настроек -------------------------------------------------

    override suspend fun authenticateWith(
        login: String, password: String, server: String, clientId: String,
    ): String {
        val c = client ?: return "MAM SDK недоступен (приложение не в контейнере WorksPad)"
        if (login.isBlank() || password.isBlank() || server.isBlank() || clientId.isBlank())
            return "Заполните сервер, ClientID, логин и пароль"
        return suspendCancellableCoroutine { cont ->
            val listener = object : AuthListener {
                override fun onSuccess() {
                    authed = true
                    runCatching { c.getProxyManager()?.startProxy(proxyListener) }
                    if (cont.isActive) cont.resume("Авторизован")
                }
                override fun onFailure(e: Exception) {
                    authed = false
                    if (cont.isActive) cont.resume("Ошибка: ${e.javaClass.simpleName}: ${e.message}")
                }
            }
            runCatching {
                c.authenticate(
                    listener,
                    Credentials(login.trim(), password, server.trim().trimEnd('/'), clientId.trim()),
                )
            }.onFailure { if (cont.isActive) cont.resume("Исключение: ${it.message}") }
        }
    }

    override suspend fun checkAuthorizedText(): String {
        val c = client ?: return "MAM SDK недоступен"
        return runCatching { c.checkIsUserAuthorized() }.fold(
            onSuccess = { if (it) { authed = true; "Авторизован" } else { authed = false; "Не авторизован" } },
            onFailure = { "Ошибка: ${it.message ?: "проверка не удалась"}" },
        )
    }

    override suspend fun startProxyText(): String {
        val pm = client?.getProxyManager() ?: return "MAM SDK недоступен"
        runCatching { pm.startProxy(proxyListener) }.onFailure { return "Исключение: ${it.message}" }
        repeat(20) {
            delay(200)
            if (proxyHost.isNotEmpty()) return "Прокси: $proxyHost:$proxyPort"
        }
        return "Запуск… (не поднялся)"
    }

    override suspend fun stopProxyText(): String {
        val pm = client?.getProxyManager() ?: return "MAM SDK недоступен"
        return runCatching { pm.stopProxy() }
            .fold({ "Прокси остановлен" }, { "Ошибка: ${it.message}" })
    }

    override suspend fun proxyStatusText(): String {
        val pm = client?.getProxyManager() ?: return "MAM SDK недоступен"
        return runCatching { pm.isProxyRunning() }
            .fold(
                { if (it) "Работает${if (proxyHost.isNotEmpty()) ": $proxyHost:$proxyPort" else ""}" else "Остановлен" },
                { "Ошибка: ${it.message}" },
            )
    }

    private companion object { const val TAG = "KmpMamBridge" }
}

actual fun createMamBridge(): MamBridge = AndroidMamBridge()
