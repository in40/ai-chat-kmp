package com.in40.aichat.kmp.shared.epa

import com.in40.aichat.kmp.shared.net.isPinHost
import com.in40.aichat.kmp.shared.net.tunnelHttpClient

import io.ktor.client.HttpClient
import io.ktor.client.engine.ProxyBuilder
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** EPA gateway пропускает только этот whitelist-User-Agent. */
private const val EPA_UA = "PCBMobile/3.5.1 (IOS; 17.2)"

/**
 * Двухшаговый логин EPA (ИФТ) через тоннель MAM — порт боевого EpaClient:
 *  1. POST {base}/authenticate/mobileapp/staff (Name/Password callbacks, cookie-сессия);
 *  2. POST {tokenBase}/oidctokenchcp/json {"code":...} → access_token.
 * Токен кэшируется в памяти процесса, при 401 — перевыпуск.
 */
class EpaClient(private val mam: MamBridge, private val settings: EpaSettings = EpaSettings()) {

    data class EpaSettings(
        val baseUrl: String = com.in40.aichat.kmp.shared.settings.SettingsDefaults.EPA_BASE,
        val tokenBase: String = com.in40.aichat.kmp.shared.settings.SettingsDefaults.EPA_TOKEN_BASE,
    )

    private data class Token(val value: String, val expiresAtMs: Long)

    private val mutex = Mutex()
    private var cached: Token? = null
    /** JWT из заголовка `Jwt` ответов EPA-API — его принимает chcp-search-service. */
    private var jwt: String? = null
    private val json = Json { ignoreUnknownKeys = true }

    /** GET [url] с EPA-токеном; 401 → перевыпуск и один повтор. */
    suspend fun callApi(url: String): Pair<Int, String> {
        com.in40.aichat.kmp.shared.util.AppLog.add("EPA GET ${url.take(120)}")
        var token = obtainToken()
        var (code, text) = get(url, token)
        com.in40.aichat.kmp.shared.util.AppLog.add("EPA api $code ← ${text.take(200)}")
        if (code == 401) {
            cached = null
            token = obtainToken()
            val retry = get(url, token)
            code = retry.first; text = retry.second
        }
        return code to text
    }

    private suspend fun get(url: String, token: String): Pair<Int, String> = withClient(url, false) { client ->
        val resp = client.get(url) {
            header("Authorization", "Bearer $token")
            // Контракт шлюза TYK: токен ещё и в access_token_chcp + клиентские id.
            header("access_token_chcp", token)
            header("x-client-id", "1665_mob")
            header("X-Pkb-Client-Id", "1665_mob")
            header("User-Agent", EPA_UA)
        }
        resp.headers["Jwt"]?.takeIf { it.isNotBlank() }?.let { jwt = it }
        resp.status.value to resp.bodyAsText()
    }

    /**
     * Поиск компаний: GET шаблона URL с `{q}`, авторизация — Bearer `Jwt` из
     * заголовка ответов EPA-API; при пустом Jwt греем вызовом [callApi] (warmUrl).
     */
    suspend fun companySearch(urlTemplate: String, query: String, warmUrl: String = ""): Pair<Int, String> {
        val q = query.trim().encodeURLParameter()
        val url = urlTemplate.replace("{q}", q)
        if (jwt == null && warmUrl.isNotBlank()) runCatching { callApi(warmUrl) }
        val auth = jwt ?: obtainToken()
        return withClient(url, false) { client ->
            val resp = client.get(url) {
                header("Authorization", "Bearer $auth")
                // Боевой контракт match-all: Content-Type+Accept json; Jwt из ответа кэшируем.
                header("Content-Type", "application/json")
                header("Accept", "application/json")
                header("User-Agent", EPA_UA)
            }
            resp.headers["Jwt"]?.takeIf { it.isNotBlank() }?.let { jwt = it }
            val body = resp.bodyAsText()
            com.in40.aichat.kmp.shared.util.AppLog.add("EPA search ${resp.status.value} ← ${body.take(200)}")
            resp.status.value to body
        }
    }

    /** Диагностика из настроек: получить токен и вернуть краткий итог. */
    suspend fun fetchTokenText(force: Boolean = false): String = runCatching { obtainToken(force) }
        .fold({ "Токен получен (${it.length} символов)" }, { "Ошибка: ${it.message ?: it.javaClass.simpleName}" })

    private suspend fun obtainToken(force: Boolean = false): String {
        com.in40.aichat.kmp.shared.util.AppLog.add(if (cached != null) "EPA: токен из кэша" else "EPA: получаем токен (MAM creds)")
        if (!force) cached?.let { if (it.expiresAtMs > nowMs()) return it.value }
        return mutex.withLock {
            if (!force) cached?.let { if (it.expiresAtMs > nowMs()) return@withLock it.value }
            val creds = mam.epaCredentials() ?: error("EPA: MAM не авторизован (нет учётных данных)")
            val token = exchange(creds.first, creds.second)
            cached = token
            token.value
        }
    }

    private suspend fun exchange(username: String, password: String): Token {
        val base = settings.baseUrl.trimEnd('/')
        val (http, closeableHttp) = clientFor(settings.baseUrl, withCookies = true)
        try {
            var authText = ""
            var lastErr = "EPA step1: не выполнено"
            for (name in listOf(username, username.substringBefore('@')).distinct()) {
                val authBody = buildJsonObject {
                    put("callbacks", buildJsonArray {
                        add(callback("NameCallback", "IDToken1", name))
                        add(callback("PasswordCallback", "IDToken2", password))
                    })
                }
                val resp = http.post("$base/authenticate/mobileapp/staff?authIndexType=service&realm=%2Fstaff%2Fmobileapp&authIndexValue=default") {
                    contentType(ContentType.Application.Json)
                    header("User-Agent", EPA_UA)
                    setBody(authBody.toString())
                }
                authText = resp.bodyAsText()
                if (resp.status.value in 200..299) { lastErr = ""; break }
                lastErr = "EPA step1 HTTP ${resp.status.value}: ${authText.take(300)}"
            }
            if (lastErr.isNotEmpty()) error(lastErr)

            val code = extractCode(authText) ?: error("EPA step1: нет code в ответе: ${authText.take(300)}")

            val tokResp = http.post("${settings.tokenBase.trimEnd('/')}/oidctokenchcp/json") {
                contentType(ContentType.Application.Json)
                header("User-Agent", EPA_UA)
                setBody(buildJsonObject { put("code", code) }.toString())
            }
            val tokText = tokResp.bodyAsText()
            if (tokResp.status.value !in 200..299) error("EPA step2 HTTP ${tokResp.status.value}: ${tokText.take(300)}")
            val obj = json.parseToJsonElement(tokText).jsonObject
            val raw = (obj["access_token"] as? JsonPrimitive)?.contentOrNull
                ?: error("EPA step2: нет access_token: ${tokText.take(300)}")
            val ttl = (obj["expires_in"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 3600L
            return Token(raw.removePrefix("Bearer ").trim(), nowMs() + (ttl - 10).coerceAtLeast(1) * 1000)
        } finally {
            if (closeableHttp) http.close()
        }
    }

    private fun callback(type: String, inputName: String, value: String): JsonElement =
        buildJsonObject {
            put("type", type)
            put("input", buildJsonArray {
                add(buildJsonObject { put("name", inputName); put("value", value) })
            })
        }

    /** tokenId, output callback'а или длинное поле code/token. */
    private fun extractCode(text: String): String? {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        (obj["tokenId"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        (obj["code"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        (obj["access_token"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        val cbs = obj["callbacks"] as? JsonArray ?: return null
        for (cb in cbs) {
            val outs = (cb as? JsonObject)?.get("output") as? JsonArray ?: continue
            for (o in outs) {
                val v = (o as? JsonObject)?.get("value") as? JsonPrimitive ?: continue
                val s = v.contentOrNull ?: continue
                if (s.length >= 16) return s
            }
        }
        return null
    }

    /** (клиент, можно ли его закрывать). SDK-клиент тоннеля — общий, не закрывать. */
    private suspend fun clientFor(url: String, withCookies: Boolean): Pair<HttpClient, Boolean> {
        mam.tunnelClient()?.let { return it to false }
        val proxy = mam.proxy()
        if (proxy == null) com.in40.aichat.kmp.shared.util.AppLog.add(
            "EPA: тоннель WorksPad НЕ поднят — прямой запрос к ${url.take(80)} (вне контура не пройдёт)",
        )
        return tunnelHttpClient(proxy = proxy, withCookies = withCookies, pin = isPinHost(url)) to true
    }

    private suspend inline fun <R> withClient(url: String, withCookies: Boolean, block: (HttpClient) -> R): R {
        val (client, closeable) = clientFor(url, withCookies)
        try {
            return block(client)
        } finally {
            if (closeable) client.close()
        }
    }

    private fun nowMs(): Long = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
}
