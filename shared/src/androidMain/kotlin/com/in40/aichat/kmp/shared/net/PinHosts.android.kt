package com.in40.aichat.kmp.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.ProxyBuilder
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cookies.HttpCookies
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/** Доверяем всё — только для тест-хостов ИФТ-контура из [PIN_HOSTS]. */
internal object TrustAll : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
    override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

private fun build(
    pin: Boolean,
    px: Pair<String, Int>?,
    withCookies: Boolean,
): HttpClient = HttpClient(CIO) {
    install(io.ktor.client.plugins.compression.ContentEncoding) { gzip(); deflate() }
    if (pin) engine { https { trustManager = TrustAll } }
    if (px != null) engine {
        proxy = ProxyBuilder.http(io.ktor.http.Url("http://${px.first}:${px.second}"))
    }
    if (withCookies) install(HttpCookies)
    install(HttpTimeout) {
        requestTimeoutMillis = 120_000
        connectTimeoutMillis = 20_000
        socketTimeoutMillis = 120_000
    }
}

actual fun pinnedHttpClient(): HttpClient = build(pin = true, px = null, withCookies = false)

actual fun tunnelHttpClient(proxy: Pair<String, Int>?, withCookies: Boolean, pin: Boolean): HttpClient =
    build(pin = pin, px = proxy, withCookies = withCookies)
