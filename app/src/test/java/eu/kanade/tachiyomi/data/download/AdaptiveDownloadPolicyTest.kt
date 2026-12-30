package eu.kanade.tachiyomi.data.download

import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.longs.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class AdaptiveDownloadPolicyTest {

    @Test
    fun `smart prevention caps initial burst for large source queues`() = runBlocking {
        var now = 1_000L
        val policy = AdaptiveDownloadPolicy(clockMs = { now }, jitterMs = { 0L })

        policy.prepareSource(
            sourceId = 10L,
            configuredLimit = 10,
            queuedChaptersForSource = AdaptiveDownloadPolicy.SMART_PREVENTION_QUEUE_THRESHOLD,
            smartPreventionEnabled = true,
        )

        policy.currentEffectiveConcurrency(10L, 10) shouldBe AdaptiveDownloadPolicy.SMART_PREVENTION_SAFE_CAP
    }

    @Test
    fun `http 429 drops concurrency to 1, honors retry-after, and triggers backup plan`() = runBlocking {
        var now = 5_000L
        val policy = AdaptiveDownloadPolicy(clockMs = { now }, jitterMs = { 0L })
        policy.prepareSource(20L, configuredLimit = 6, queuedChaptersForSource = 1, smartPreventionEnabled = true)

        val d1 = policy.recordRateLimit(20L, retryAfterSeconds = 18L, smartPreventionEnabled = true)
        d1.shouldBeInstanceOf<AdaptiveDownloadPolicy.RateLimitDecision.WaitAndRetry>()
        d1.waitMs shouldBe 18_000L
        d1.proactiveWarning shouldBe false
        policy.currentEffectiveConcurrency(20L, 6) shouldBe 1

        val d2 = policy.recordRateLimit(20L, retryAfterSeconds = null, smartPreventionEnabled = true)
        d2.shouldBeInstanceOf<AdaptiveDownloadPolicy.RateLimitDecision.WaitAndRetry>()
        d2.proactiveWarning.shouldBeTrue()
        d2.waitMs shouldBeGreaterThanOrEqual 30_000L

        val d3 = policy.recordRateLimit(20L, retryAfterSeconds = null, smartPreventionEnabled = true)
        d3.shouldBeInstanceOf<AdaptiveDownloadPolicy.RateLimitDecision.WaitAndRetry>()

        val d4 = policy.recordRateLimit(20L, retryAfterSeconds = null, smartPreventionEnabled = true)
        d4.shouldBeInstanceOf<AdaptiveDownloadPolicy.RateLimitDecision.TriggerBackupPlan>()
    }

    @Test
    fun `clean successes recover concurrency gradually up to configured limit`() = runBlocking {
        val policy = AdaptiveDownloadPolicy(clockMs = { 10_000L }, jitterMs = { 0L })
        policy.prepareSource(30L, configuredLimit = 4, queuedChaptersForSource = 1, smartPreventionEnabled = true)
        policy.recordTransientFailure(30L, configuredLimit = 4, attempt = 0)
        policy.currentEffectiveConcurrency(30L, 4) shouldBe 2

        repeat(6) {
            policy.recordSuccess(30L, configuredLimit = 4, responseDurationMs = 300L)
        }
        policy.currentEffectiveConcurrency(30L, 4) shouldBe 3

        repeat(6) {
            policy.recordSuccess(30L, configuredLimit = 4, responseDurationMs = 300L)
        }
        policy.currentEffectiveConcurrency(30L, 4) shouldBe 4
    }
}
