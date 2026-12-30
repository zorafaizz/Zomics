package eu.kanade.tachiyomi.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.system.logcat
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class FlareSolverrTestResult(
    val success: Boolean,
    val httpCode: Int?,
    val engineVersion: String?,
    val latencyMs: Long,
    val message: String,
    val activeSolves: Int? = null,
    val maxConcurrentSolves: Int? = null,
)

data class FlareSolverrSolveResult(
    val userAgent: String?,
    val cookieCount: Int,
)

/**
 * Fallback Cloudflare solver client using FlareSolverr (and optional Cloudflare Access + API Key gateway).
 *
 * Built-in WebView remains primary; [CloudflareInterceptor] invokes this client only when WebView fails
 * and [isFallbackEnabled] is true.
 */
class FlareSolverrClient(
    private val preferences: NetworkPreferences,
    private val saveCookies: (HttpUrl, List<Cookie>) -> Unit,
    private val getCookies: (HttpUrl) -> List<Cookie>,
    private val baseClient: OkHttpClient,
    private val defaultUserAgentProvider: () -> String = { "ZoMics/1.0" },
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
) {

    private val hostUserAgents = ConcurrentHashMap<String, String>()

    fun isFallbackEnabled(): Boolean {
        return preferences.flaresolverrEnabled.get() &&
            normalizeEndpointUrl(preferences.flaresolverrUrl.get()).isNotBlank()
    }

    fun getUserAgentForHost(host: String): String? = hostUserAgents[host]

    fun clearHostUserAgent(host: String) {
        hostUserAgents.remove(host)
    }

    /**
     * Tests connectivity and authentication against the configured FlareSolverr `/v1` endpoint.
     */
    suspend fun testConnection(
        rawUrl: String = preferences.flaresolverrUrl.get(),
        apiKey: String = preferences.flaresolverrApiKey.get(),
        cfClientId: String = preferences.flaresolverrCfClientId.get(),
        cfClientSecret: String = preferences.flaresolverrCfClientSecret.get(),
    ): FlareSolverrTestResult = withContext(Dispatchers.IO) {
        val endpointUrl = normalizeEndpointUrl(rawUrl)
        if (endpointUrl.isBlank()) {
            return@withContext FlareSolverrTestResult(
                success = false,
                httpCode = null,
                engineVersion = null,
                latencyMs = 0L,
                message = "URL endpoint FlareSolverr tidak valid atau kosong",
            )
        }

        val payload = json.encodeToString(
            FlareSolverrRequestPayload(
                cmd = "sessions.list",
                maxTimeout = 15_000,
            ),
        )

        val requestBuilder = Request.Builder()
            .url(endpointUrl)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
        applyAuthAndUaHeaders(requestBuilder, apiKey, cfClientId, cfClientSecret)

        val testClient = baseClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()

        val startNanos = System.nanoTime()
        try {
            testClient.newCall(requestBuilder.build()).execute().use { response ->
                val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)
                val bodyString = response.body.string()
                val contentType = response.header("Content-Type").orEmpty()

                if (contentType.contains("text/html", ignoreCase = true) && !bodyString.trimStart().startsWith("{")) {
                    return@withContext FlareSolverrTestResult(
                        success = false,
                        httpCode = response.code,
                        engineVersion = null,
                        latencyMs = latencyMs,
                        message = "Ditolak Cloudflare Access (HTTP ${response.code}). Periksa Client ID & Secret.",
                    )
                }

                val parsed = runCatching {
                    json.decodeFromString<FlareSolverrResponsePayload>(bodyString)
                }.getOrNull()

                if (!response.isSuccessful || parsed?.status != "ok") {
                    val detail = parsed?.message?.takeIf { it.isNotBlank() }
                        ?: when (response.code) {
                            401 -> "API Key tidak valid atau belum diisi"
                            403 -> "Akses ditolak Cloudflare Access (periksa Service Token)"
                            else -> "HTTP ${response.code}"
                        }
                    return@withContext FlareSolverrTestResult(
                        success = false,
                        httpCode = response.code,
                        engineVersion = parsed?.version,
                        latencyMs = latencyMs,
                        message = detail,
                    )
                }

                val healthStats = fetchHealthMetrics(testClient, endpointUrl)
                return@withContext FlareSolverrTestResult(
                    success = true,
                    httpCode = response.code,
                    engineVersion = parsed.version ?: healthStats?.flaresolverr?.version,
                    latencyMs = latencyMs,
                    message = "Terhubung",
                    activeSolves = healthStats?.metrics?.activeSolves,
                    maxConcurrentSolves = healthStats?.metrics?.maxConcurrentSolves,
                )
            }
        } catch (e: IOException) {
            val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)
            logcat(LogPriority.WARN, e) { "FlareSolverr connection test failed for $endpointUrl" }
            return@withContext FlareSolverrTestResult(
                success = false,
                httpCode = null,
                engineVersion = null,
                latencyMs = latencyMs,
                message = e.message ?: "Gagal menghubungi server",
            )
        }
    }

    /**
     * Synchronously calls FlareSolverr `request.get` for [targetUrl], stores solved cookies in [saveCookies],
     * and remembers the solved User-Agent per host so downstream OkHttp calls match `cf_clearance`.
     */
    @Throws(IOException::class)
    fun solveChallenge(
        targetUrl: HttpUrl,
        maxTimeoutMs: Int = 60_000,
    ): FlareSolverrSolveResult {
        val endpointUrl = normalizeEndpointUrl(preferences.flaresolverrUrl.get())
        if (endpointUrl.isBlank()) {
            throw IOException("URL endpoint FlareSolverr belum diatur")
        }

        val existingCookies = getCookies(targetUrl)
            .filter { it.name != "cf_clearance" }
            .map {
                FlareSolverrCookiePayload(
                    name = it.name,
                    value = it.value,
                    domain = it.domain,
                    path = it.path,
                )
            }
            .takeIf { it.isNotEmpty() }

        val payload = json.encodeToString(
            FlareSolverrRequestPayload(
                cmd = "request.get",
                url = targetUrl.toString(),
                maxTimeout = maxTimeoutMs,
                cookies = existingCookies,
            ),
        )

        val requestBuilder = Request.Builder()
            .url(endpointUrl)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
        applyAuthAndUaHeaders(
            requestBuilder = requestBuilder,
            apiKey = preferences.flaresolverrApiKey.get(),
            cfClientId = preferences.flaresolverrCfClientId.get(),
            cfClientSecret = preferences.flaresolverrCfClientSecret.get(),
        )

        val solveClient = baseClient.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout((maxTimeoutMs / 1000L) + 20L, TimeUnit.SECONDS)
            .callTimeout((maxTimeoutMs / 1000L) + 30L, TimeUnit.SECONDS)
            .build()

        solveClient.newCall(requestBuilder.build()).execute().use { response ->
            val bodyString = response.body.string()
            val parsed = runCatching {
                json.decodeFromString<FlareSolverrResponsePayload>(bodyString)
            }.getOrNull()

            if (!response.isSuccessful || parsed?.status != "ok" || parsed.solution == null) {
                val reason = parsed?.message?.takeIf { it.isNotBlank() } ?: "HTTP ${response.code}"
                throw IOException("FlareSolverr gagal ($reason)")
            }

            val solution = parsed.solution
            val mappedCookies = solution.cookies.orEmpty().mapNotNull { toOkHttpCookie(targetUrl, it) }
            if (mappedCookies.isNotEmpty()) {
                saveCookies(targetUrl, mappedCookies)
            }

            val solvedUa = solution.userAgent?.trim()?.takeIf { it.isNotBlank() }
            if (solvedUa != null) {
                hostUserAgents[targetUrl.host] = solvedUa
            }

            return FlareSolverrSolveResult(
                userAgent = solvedUa,
                cookieCount = mappedCookies.size,
            )
        }
    }

    private fun fetchHealthMetrics(client: OkHttpClient, endpointUrl: String): GatewayHealthPayload? {
        val healthUrl = deriveHealthUrl(endpointUrl) ?: return null
        val req = Request.Builder()
            .url(healthUrl)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", safeUserAgent())
            .build()
        return runCatching {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                json.decodeFromString<GatewayHealthPayload>(res.body.string())
            }
        }.getOrNull()
    }

    private fun applyAuthAndUaHeaders(
        requestBuilder: Request.Builder,
        apiKey: String,
        cfClientId: String,
        cfClientSecret: String,
    ) {
        requestBuilder.header("User-Agent", safeUserAgent())

        val trimmedKey = apiKey.trim()
        if (trimmedKey.isNotEmpty()) {
            requestBuilder.header("Authorization", "Bearer $trimmedKey")
            requestBuilder.header("X-API-Key", trimmedKey)
        }

        val trimmedId = cfClientId.trim()
        val trimmedSecret = cfClientSecret.trim()
        if (trimmedId.isNotEmpty() && trimmedSecret.isNotEmpty()) {
            requestBuilder.header("CF-Access-Client-Id", trimmedId)
            requestBuilder.header("CF-Access-Client-Secret", trimmedSecret)
        }
    }

    private fun safeUserAgent(): String {
        return defaultUserAgentProvider().trim().ifBlank { "ZoMics/1.0" }
    }

    private fun toOkHttpCookie(targetUrl: HttpUrl, src: FlareSolverrCookiePayload): Cookie? {
        val name = src.name.trim()
        if (name.isEmpty()) return null

        val rawDomain = src.domain?.trim().orEmpty()
        val cleanDomain = rawDomain.trimStart('.').lowercase()
        val cookiePath = src.path?.trim()?.takeIf { it.startsWith("/") } ?: "/"

        fun buildWithDomain(domainToUse: String, hostOnly: Boolean): Cookie? {
            return runCatching {
                Cookie.Builder()
                    .name(name)
                    .value(src.value)
                    .path(cookiePath)
                    .apply {
                        if (hostOnly) hostOnlyDomain(domainToUse) else domain(domainToUse)
                        val exp = src.expiry
                        if (exp != null && exp > 0L) {
                            val millis = if (exp < 10_000_000_000L) exp * 1000L else exp
                            expiresAt(millis)
                        }
                        if (src.secure == true) secure()
                        if (src.httpOnly == true) httpOnly()
                    }
                    .build()
            }.getOrNull()
        }

        val preferred = if (cleanDomain.isNotEmpty()) {
            val isHostOnly = !rawDomain.startsWith(".") && cleanDomain == targetUrl.host.lowercase()
            buildWithDomain(cleanDomain, isHostOnly)
        } else {
            null
        }

        return if (preferred != null && preferred.matches(targetUrl)) {
            preferred
        } else {
            buildWithDomain(targetUrl.host, hostOnly = true)
        }
    }

    @Serializable
    private data class FlareSolverrRequestPayload(
        val cmd: String,
        val url: String? = null,
        val maxTimeout: Int? = null,
        val cookies: List<FlareSolverrCookiePayload>? = null,
    )

    @Serializable
    private data class FlareSolverrCookiePayload(
        val name: String,
        val value: String,
        val domain: String? = null,
        val path: String? = null,
        val expiry: Long? = null,
        val httpOnly: Boolean? = null,
        val secure: Boolean? = null,
    )

    @Serializable
    private data class FlareSolverrResponsePayload(
        val status: String? = null,
        val message: String? = null,
        val version: String? = null,
        val sessions: List<String>? = null,
        val solution: FlareSolverrSolutionPayload? = null,
    )

    @Serializable
    private data class FlareSolverrSolutionPayload(
        val url: String? = null,
        val status: Int? = null,
        val userAgent: String? = null,
        val cookies: List<FlareSolverrCookiePayload>? = null,
    )

    @Serializable
    private data class GatewayHealthPayload(
        val status: String? = null,
        val flaresolverr: GatewayUpstreamInfo? = null,
        val metrics: GatewayMetricsInfo? = null,
    )

    @Serializable
    private data class GatewayUpstreamInfo(
        val reachable: Boolean? = null,
        val version: String? = null,
    )

    @Serializable
    private data class GatewayMetricsInfo(
        val activeSolves: Int? = null,
        val maxConcurrentSolves: Int? = null,
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun normalizeEndpointUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""

            val candidate = if (trimmed.contains("://")) {
                trimmed
            } else {
                val lower = trimmed.lowercase()
                val localPrefix = lower.startsWith("localhost") ||
                    lower.startsWith("127.") ||
                    lower.startsWith("10.") ||
                    lower.startsWith("192.168.") ||
                    lower.startsWith("172.")
                if (localPrefix) "http://$trimmed" else "https://$trimmed"
            }

            val parsed = candidate.toHttpUrlOrNull() ?: return ""
            if (parsed.scheme != "http" && parsed.scheme != "https") return ""

            val segments = parsed.pathSegments.filter { it.isNotEmpty() }
            val builder = parsed.newBuilder()
                .query(null)
                .fragment(null)
                .encodedPath("/")
            if (segments.isEmpty()) {
                builder.addPathSegment("v1")
            } else {
                segments.forEach { builder.addPathSegment(it) }
            }
            return builder.build().toString()
        }

        fun deriveHealthUrl(endpointUrl: String): HttpUrl? {
            val normalized = normalizeEndpointUrl(endpointUrl).toHttpUrlOrNull() ?: return null
            val segments = normalized.pathSegments.filter { it.isNotEmpty() }
            val builder = normalized.newBuilder()
                .query(null)
                .fragment(null)
                .encodedPath("/")
            if (segments.isNotEmpty() && segments.last() == "v1") {
                segments.dropLast(1).forEach { builder.addPathSegment(it) }
            }
            builder.addPathSegment("health")
            return builder.build()
        }
    }
}
