package eu.kanade.tachiyomi.data.download

import android.os.SystemClock
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Per-source adaptive concurrency and HTTP 429 rate-limit controller.
 *
 * Uses AIMD (Additive Increase, Multiplicative Decrease) with proactive pacing,
 * cooldown tracking honoring `Retry-After`, and a backup-plan threshold when a
 * source keeps returning HTTP 429.
 */
@SingleIn(AppScope::class)
class AdaptiveDownloadPolicy internal constructor(
    private val clockMs: () -> Long,
    private val jitterMs: (Int) -> Long,
) {
    @Inject
    constructor() : this(
        clockMs = { SystemClock.elapsedRealtime() },
        jitterMs = { maxJitter -> if (maxJitter <= 0) 0L else Random.nextLong(0, maxJitter.toLong() + 1L) },
    )

    sealed interface RateLimitDecision {
        data class WaitAndRetry(
            val waitMs: Long,
            val consecutiveCount: Int,
            val proactiveWarning: Boolean,
        ) : RateLimitDecision

        data class TriggerBackupPlan(
            val cooldownMs: Long,
            val consecutiveCount: Int,
        ) : RateLimitDecision
    }

    private data class SourceState(
        val mutex: Mutex = Mutex(),
        var inFlight: Int = 0,
        var effectiveConcurrency: Int = 0,
        var successStreak: Int = 0,
        var consecutive429: Int = 0,
        var pacingDelayMs: Long = 0L,
        var cooldownUntilMs: Long = 0L,
        var lastRequestAtMs: Long = 0L,
        var backupPausedUntilMs: Long = 0L,
    )

    private val states = ConcurrentHashMap<Long, SourceState>()

    private fun stateFor(sourceId: Long): SourceState = states.computeIfAbsent(sourceId) { SourceState() }

    /**
     * Configures initial burst boundaries when a source starts downloading.
     */
    suspend fun prepareSource(
        sourceId: Long,
        configuredLimit: Int,
        queuedChaptersForSource: Int,
        smartPreventionEnabled: Boolean,
    ) {
        val state = stateFor(sourceId)
        val safeConfigured = configuredLimit.coerceAtLeast(1)
        state.mutex.withLock {
            val initialCap = if (
                smartPreventionEnabled &&
                queuedChaptersForSource >= SMART_PREVENTION_QUEUE_THRESHOLD &&
                safeConfigured > SMART_PREVENTION_SAFE_CAP
            ) {
                SMART_PREVENTION_SAFE_CAP
            } else {
                safeConfigured
            }
            if (state.effectiveConcurrency <= 0 || state.effectiveConcurrency > safeConfigured) {
                state.effectiveConcurrency = initialCap
            }
            if (smartPreventionEnabled && queuedChaptersForSource >= SMART_PREVENTION_QUEUE_THRESHOLD) {
                state.pacingDelayMs = max(state.pacingDelayMs, PROACTIVE_QUEUE_PACING_MS)
            }
        }
    }

    suspend fun currentEffectiveConcurrency(sourceId: Long, configuredLimit: Int): Int {
        val state = stateFor(sourceId)
        return state.mutex.withLock {
            val safe = configuredLimit.coerceAtLeast(1)
            if (state.effectiveConcurrency <= 0) safe else state.effectiveConcurrency.coerceIn(1, safe)
        }
    }

    /**
     * Acquires an adaptive execution slot for [sourceId], waiting out any active cooldown,
     * pacing interval, or dynamic concurrency cap before issuing a network call.
     */
    suspend fun acquireSlot(
        sourceId: Long,
        configuredLimit: Int,
        smartPreventionEnabled: Boolean,
    ) {
        val state = stateFor(sourceId)
        val safeLimit = configuredLimit.coerceAtLeast(1)

        while (true) {
            var sleepMs = 0L
            var acquired = false

            state.mutex.withLock {
                if (state.effectiveConcurrency <= 0) {
                    state.effectiveConcurrency = safeLimit
                } else {
                    state.effectiveConcurrency = state.effectiveConcurrency.coerceIn(1, safeLimit)
                }

                val now = clockMs()
                val cooldownWait = max(state.cooldownUntilMs, state.backupPausedUntilMs) - now
                val pacingInterval = if (smartPreventionEnabled) {
                    max(state.pacingDelayMs, BASE_JITTER_SPACING_MS)
                } else {
                    0L
                }
                val pacingWait = if (pacingInterval > 0L && state.lastRequestAtMs > 0L) {
                    (state.lastRequestAtMs + pacingInterval) - now
                } else {
                    0L
                }

                when {
                    cooldownWait > 0L -> sleepMs = cooldownWait
                    state.inFlight >= state.effectiveConcurrency -> sleepMs = SLOT_POLL_DELAY_MS
                    pacingWait > 0L -> sleepMs = pacingWait
                    else -> {
                        state.inFlight++
                        state.lastRequestAtMs = now
                        acquired = true
                    }
                }
            }

            if (acquired) return
            delay(sleepMs.coerceIn(15L, 30_000L))
        }
    }

    suspend fun releaseSlot(sourceId: Long) {
        val state = stateFor(sourceId)
        state.mutex.withLock {
            state.inFlight = (state.inFlight - 1).coerceAtLeast(0)
        }
    }

    suspend fun <T> withSlot(
        sourceId: Long,
        configuredLimit: Int,
        smartPreventionEnabled: Boolean,
        block: suspend () -> T,
    ): T {
        acquireSlot(sourceId, configuredLimit, smartPreventionEnabled)
        return try {
            block()
        } finally {
            releaseSlot(sourceId)
        }
    }

    suspend fun recordSuccess(sourceId: Long, configuredLimit: Int, responseDurationMs: Long = 0L) {
        val state = stateFor(sourceId)
        val safeLimit = configuredLimit.coerceAtLeast(1)
        state.mutex.withLock {
            state.consecutive429 = 0
            state.successStreak++

            if (responseDurationMs <= SLOW_RESPONSE_MS && state.successStreak >= SUCCESSES_TO_RECOVER) {
                state.successStreak = 0
                val current = if (state.effectiveConcurrency <= 0) safeLimit else state.effectiveConcurrency
                state.effectiveConcurrency = min(safeLimit, current + 1)
                state.pacingDelayMs = (state.pacingDelayMs / 2L).let { if (it < 50L) 0L else it }
            }
        }
    }

    suspend fun recordTransientFailure(sourceId: Long, configuredLimit: Int, attempt: Int): Long {
        val state = stateFor(sourceId)
        val safeLimit = configuredLimit.coerceAtLeast(1)
        state.mutex.withLock {
            state.successStreak = 0
            val current = if (state.effectiveConcurrency <= 0) safeLimit else state.effectiveConcurrency
            state.effectiveConcurrency = max(1, current / 2)
            state.pacingDelayMs = max(state.pacingDelayMs, TRANSIENT_PACING_MS)
        }
        return ((2L shl attempt.coerceIn(0, 4)) * 1000L) + jitterMs(600)
    }

    /**
     * Handles HTTP 429 rate limits: ramps down concurrency to 1, applies `Retry-After`
     * or exponential backoff + jitter, enables proactive pacing, and triggers a backup plan
     * once consecutive 429s cross the safety threshold.
     */
    suspend fun recordRateLimit(
        sourceId: Long,
        retryAfterSeconds: Long?,
        smartPreventionEnabled: Boolean,
    ): RateLimitDecision {
        val state = stateFor(sourceId)
        return state.mutex.withLock {
            state.consecutive429++
            state.successStreak = 0
            state.effectiveConcurrency = 1

            val baseCooldownMs = retryAfterSeconds?.times(1000L)
                ?: (BASE_429_COOLDOWN_MS shl (state.consecutive429 - 1).coerceIn(0, 3))
            val waitMs = (baseCooldownMs.coerceIn(MIN_429_COOLDOWN_MS, MAX_429_COOLDOWN_MS)) +
                jitterMs(1_500)

            val now = clockMs()
            state.cooldownUntilMs = max(state.cooldownUntilMs, now + waitMs)
            state.pacingDelayMs = if (smartPreventionEnabled) {
                min(MAX_PACING_MS, max(state.pacingDelayMs, BASE_429_PACING_MS) * 3 / 2)
            } else {
                BASE_429_PACING_MS
            }

            if (state.consecutive429 >= MAX_CONSECUTIVE_429_BEFORE_BACKUP) {
                val backupPauseMs = BACKUP_PLAN_PAUSE_MS
                state.backupPausedUntilMs = max(state.backupPausedUntilMs, now + backupPauseMs)
                RateLimitDecision.TriggerBackupPlan(
                    cooldownMs = backupPauseMs,
                    consecutiveCount = state.consecutive429,
                )
            } else {
                RateLimitDecision.WaitAndRetry(
                    waitMs = waitMs,
                    consecutiveCount = state.consecutive429,
                    proactiveWarning = state.consecutive429 >= 2,
                )
            }
        }
    }

    suspend fun clearCooldown(sourceId: Long) {
        val state = stateFor(sourceId)
        state.mutex.withLock {
            state.consecutive429 = 0
            state.cooldownUntilMs = 0L
            state.backupPausedUntilMs = 0L
        }
    }

    companion object {
        const val SMART_PREVENTION_QUEUE_THRESHOLD = 10
        const val SMART_PREVENTION_SAFE_CAP = 4
        const val MAX_CONSECUTIVE_429_BEFORE_BACKUP = 4

        private const val SUCCESSES_TO_RECOVER = 6
        private const val SLOW_RESPONSE_MS = 2_500L
        private const val BASE_JITTER_SPACING_MS = 60L
        private const val PROACTIVE_QUEUE_PACING_MS = 180L
        private const val TRANSIENT_PACING_MS = 250L
        private const val BASE_429_PACING_MS = 650L
        private const val MAX_PACING_MS = 2_500L
        private const val SLOT_POLL_DELAY_MS = 60L
        private const val BASE_429_COOLDOWN_MS = 15_000L
        private const val MIN_429_COOLDOWN_MS = 5_000L
        private const val MAX_429_COOLDOWN_MS = 120_000L
        private const val BACKUP_PLAN_PAUSE_MS = 120_000L
    }
}
