package eu.kanade.tachiyomi.network

import com.sun.net.httpserver.HttpServer
import eu.kanade.tachiyomi.network.interceptor.CloudflareBypassException
import eu.kanade.tachiyomi.network.interceptor.UserAgentInterceptor
import eu.kanade.tachiyomi.network.interceptor.resolveWithPrimaryThenFallback
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class FlareSolverrClientTest {

    private fun <T> mockPref(value: T): Preference<T> = mockk {
        every { get() } returns value
    }

    private fun buildPrefs(
        enabled: Boolean = true,
        url: String = "",
        apiKey: String = "",
        cfClientId: String = "",
        cfClientSecret: String = "",
    ): NetworkPreferences = mockk(relaxed = true) {
        every { flaresolverrEnabled } returns mockPref(enabled)
        every { flaresolverrUrl } returns mockPref(url)
        every { flaresolverrApiKey } returns mockPref(apiKey)
        every { flaresolverrCfClientId } returns mockPref(cfClientId)
        every { flaresolverrCfClientSecret } returns mockPref(cfClientSecret)
    }

    @Test
    fun `normalizeEndpointUrl appends v1 on root and keeps valid paths`() {
        FlareSolverrClient.normalizeEndpointUrl("") shouldBe ""
        FlareSolverrClient.normalizeEndpointUrl("   ") shouldBe ""
        FlareSolverrClient.normalizeEndpointUrl("https://bypass.itsfaiz.my.id") shouldBe
            "https://bypass.itsfaiz.my.id/v1"
        FlareSolverrClient.normalizeEndpointUrl("https://bypass.itsfaiz.my.id/v1/") shouldBe
            "https://bypass.itsfaiz.my.id/v1"
        FlareSolverrClient.normalizeEndpointUrl("bypass.itsfaiz.my.id") shouldBe
            "https://bypass.itsfaiz.my.id/v1"
        FlareSolverrClient.normalizeEndpointUrl("127.0.0.1:8191") shouldBe
            "http://127.0.0.1:8191/v1"
        FlareSolverrClient.normalizeEndpointUrl("ftp://invalid.host/v1") shouldBe ""
        FlareSolverrClient.deriveHealthUrl("https://bypass.itsfaiz.my.id/v1").toString() shouldBe
            "https://bypass.itsfaiz.my.id/health"
    }

    @Test
    fun `testConnection sends dual auth headers and parses sessions list plus health metrics`() = runTest {
        val capturedHeaders = ConcurrentHashMap<String, String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1") { ex ->
            capturedHeaders["auth"] = ex.requestHeaders.getFirst("Authorization").orEmpty()
            capturedHeaders["xapikey"] = ex.requestHeaders.getFirst("X-API-Key").orEmpty()
            capturedHeaders["cfid"] = ex.requestHeaders.getFirst("CF-Access-Client-Id").orEmpty()
            capturedHeaders["cfsec"] = ex.requestHeaders.getFirst("CF-Access-Client-Secret").orEmpty()
            capturedHeaders["ua"] = ex.requestHeaders.getFirst("User-Agent").orEmpty()
            val body = """{"status":"ok","version":"3.5.2","sessions":[]}""".toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/health") { ex ->
            val body = (
                """{"status":"ok","flaresolverr":{"reachable":true,"version":"3.5.2"},""" +
                    """"metrics":{"activeSolves":1,"maxConcurrentSolves":2}}"""
                ).toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}/v1"
            val prefs = buildPrefs(
                enabled = true,
                url = baseUrl,
                apiKey = "secret-key-123",
                cfClientId = "cf-id-abc",
                cfClientSecret = "cf-sec-xyz",
            )
            val client = FlareSolverrClient(
                preferences = prefs,
                saveCookies = { _, _ -> },
                getCookies = { emptyList() },
                baseClient = OkHttpClient(),
                defaultUserAgentProvider = { "ZoMics-Test/1.0" },
            )

            val res = client.testConnection()
            res.success shouldBe true
            res.httpCode shouldBe 200
            res.engineVersion shouldBe "3.5.2"
            res.activeSolves shouldBe 1
            res.maxConcurrentSolves shouldBe 2
            capturedHeaders["auth"] shouldBe "Bearer secret-key-123"
            capturedHeaders["xapikey"] shouldBe "secret-key-123"
            capturedHeaders["cfid"] shouldBe "cf-id-abc"
            capturedHeaders["cfsec"] shouldBe "cf-sec-xyz"
            capturedHeaders["ua"] shouldBe "ZoMics-Test/1.0"
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `testConnection reports 401 and HTML 403 errors cleanly`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1") { ex ->
            val mode = ex.requestHeaders.getFirst("X-API-Key")
            if (mode == "html-block") {
                val html = "<html><title>Access Denied</title></html>".toByteArray()
                ex.responseHeaders.add("Content-Type", "text/html")
                ex.sendResponseHeaders(403, html.size.toLong())
                ex.responseBody.use { it.write(html) }
            } else {
                val err = """{"status":"error","message":"Unauthorized API key"}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(401, err.size.toLong())
                ex.responseBody.use { it.write(err) }
            }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}/v1"
            val client = FlareSolverrClient(
                preferences = buildPrefs(url = baseUrl),
                saveCookies = { _, _ -> },
                getCookies = { emptyList() },
                baseClient = OkHttpClient(),
            )

            val res401 = client.testConnection(rawUrl = baseUrl, apiKey = "wrong")
            res401.success shouldBe false
            res401.httpCode shouldBe 401
            res401.message shouldBe "Unauthorized API key"

            val res403 = client.testConnection(rawUrl = baseUrl, apiKey = "html-block")
            res403.success shouldBe false
            res403.httpCode shouldBe 403
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `solveChallenge stores cookies and pins solved User-Agent per host`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1") { ex ->
            val body = """
                {
                  "status": "ok",
                  "version": "3.5.2",
                  "solution": {
                    "url": "https://manga.example.org/chapter/1",
                    "status": 200,
                    "userAgent": "Mozilla/5.0 Chrome/152.0.0.0 Safari/537.36",
                    "cookies": [
                      {
                        "name": "cf_clearance",
                        "value": "clearance_abc",
                        "domain": ".example.org",
                        "path": "/",
                        "expiry": 1893456000,
                        "httpOnly": true,
                        "secure": true
                      }
                    ]
                  }
                }
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/target") { ex ->
            val ua = ex.requestHeaders.getFirst("User-Agent").orEmpty().toByteArray()
            ex.sendResponseHeaders(200, ua.size.toLong())
            ex.responseBody.use { it.write(ua) }
        }
        server.start()
        try {
            val savedCookies = mutableListOf<Cookie>()
            val baseUrl = "http://127.0.0.1:${server.address.port}/v1"
            val client = FlareSolverrClient(
                preferences = buildPrefs(enabled = true, url = baseUrl),
                saveCookies = { _: HttpUrl, cookies: List<Cookie> -> savedCookies.addAll(cookies) },
                getCookies = { emptyList() },
                baseClient = OkHttpClient(),
            )

            val result = client.solveChallenge("https://manga.example.org/chapter/1".toHttpUrl())
            result.userAgent shouldBe "Mozilla/5.0 Chrome/152.0.0.0 Safari/537.36"
            result.cookieCount shouldBe 1
            savedCookies.single().name shouldBe "cf_clearance"
            savedCookies.single().value shouldBe "clearance_abc"

            val observedUa = AtomicReference("")
            val interceptor = UserAgentInterceptor(
                defaultUserAgentProvider = { "Android-WebView-UA/1.0" },
                hostUserAgentProvider = { host ->
                    if (host == "127.0.0.1") client.getUserAgentForHost("manga.example.org") else null
                },
            )
            val httpClient = OkHttpClient.Builder().addInterceptor(interceptor).build()
            httpClient.newCall(
                Request.Builder().url("http://127.0.0.1:${server.address.port}/target").build(),
            ).execute().use { res ->
                observedUa.set(res.body.string())
            }
            observedUa.get() shouldBe "Mozilla/5.0 Chrome/152.0.0.0 Safari/537.36"
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `resolveWithPrimaryThenFallback keeps WebView primary and uses FlareSolverr only on failure`() {
        val fallbackCalled = AtomicBoolean(false)
        resolveWithPrimaryThenFallback(
            webViewResolver = { /* primary succeeds */ },
            isFallbackEnabled = { true },
            fallbackResolver = { fallbackCalled.set(true) },
        )
        fallbackCalled.get() shouldBe false

        assertThrows(CloudflareBypassException::class.java) {
            resolveWithPrimaryThenFallback(
                webViewResolver = { throw CloudflareBypassException() },
                isFallbackEnabled = { false },
                fallbackResolver = { fallbackCalled.set(true) },
            )
        }
        fallbackCalled.get() shouldBe false

        resolveWithPrimaryThenFallback(
            webViewResolver = { throw CloudflareBypassException() },
            isFallbackEnabled = { true },
            fallbackResolver = { fallbackCalled.set(true) },
        )
        fallbackCalled.get() shouldBe true
    }
}
