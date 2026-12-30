package eu.kanade.tachiyomi.network

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class OkHttpExtensionsRetryAfterTest {

    @Test
    fun `HttpException preserves single-argument constructor for extension compatibility`() {
        val ex = HttpException(429)
        ex.code shouldBe 429
        ex.retryAfterSeconds shouldBe null
    }

    @Test
    fun `parseRetryAfterSeconds handles numeric seconds and clamps bounds`() {
        parseRetryAfterSeconds("12") shouldBe 12L
        parseRetryAfterSeconds("0") shouldBe 1L
        parseRetryAfterSeconds("999") shouldBe 300L
        parseRetryAfterSeconds(null) shouldBe null
        parseRetryAfterSeconds("invalid") shouldBe null
    }

    @Test
    fun `parseRetryAfterSeconds handles RFC-1123 HTTP dates`() {
        val now = java.time.Instant.parse("2026-12-30T00:00:00Z").toEpochMilli()
        val targetHeader = "Wed, 30 Dec 2026 00:00:25 GMT"
        parseRetryAfterSeconds(targetHeader, now) shouldBe 25L
    }
}
