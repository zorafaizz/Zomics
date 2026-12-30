package eu.kanade.tachiyomi.data.diagnostics

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.download.model.DownloadProfile
import tachiyomi.domain.download.service.DownloadPreferences

class DiagnosticsRecommenderTest {

    private val gib = 1024L * 1024L * 1024L

    private fun baseSnapshot(
        ramGib: Long = 8L,
        storageGib: Long = 20L,
        cores: Int = 8,
        isWifi: Boolean = true,
    ) = DeviceSnapshot(
        totalRamBytes = ramGib * gib,
        availableRamBytes = (ramGib / 2) * gib,
        appHeapUsedBytes = 64L * 1024 * 1024,
        appHeapMaxBytes = 512L * 1024 * 1024,
        cpuCores = cores,
        cpuAbi = "arm64-v8a",
        cpuMaxFreqMhz = 2400,
        freeStorageBytes = storageGib * gib,
        totalStorageBytes = 128L * gib,
        isWifi = isWifi,
        isOnline = true,
    )

    @Test
    fun `low storage or low ram recommends SAVER`() {
        val result = DiagnosticsRecommender.recommend(
            snapshot = baseSnapshot(ramGib = 8L, storageGib = 2L),
            speedTest = null,
        )
        result.profile shouldBe DownloadProfile.SAVER
        result.reason shouldBe RecommendationReason.LOW_STORAGE_OR_RAM
    }

    @Test
    fun `slow speed recommends SAVER`() {
        val slowSpeed = SpeedTestResult(
            timestampMs = 1L,
            avgThroughputMbps = 3.2f,
            peakThroughputMbps = 4.0f,
            avgLatencyMs = 120,
            totalBytesRead = 1000L,
            elapsedMs = 1000L,
            samples = emptyList(),
            endpointLabel = "Test",
        )
        val result = DiagnosticsRecommender.recommend(baseSnapshot(), slowSpeed)
        result.profile shouldBe DownloadProfile.SAVER
        result.reason shouldBe RecommendationReason.SLOW_OR_METERED_NETWORK
    }

    @Test
    fun `high performance device and fast connection recommend TURBO`() {
        val fastSpeed = SpeedTestResult(
            timestampMs = 1L,
            avgThroughputMbps = 35.0f,
            peakThroughputMbps = 48.0f,
            avgLatencyMs = 45,
            totalBytesRead = 2_000_000L,
            elapsedMs = 500L,
            samples = emptyList(),
            endpointLabel = "Test",
        )
        val result = DiagnosticsRecommender.recommend(baseSnapshot(ramGib = 8L, storageGib = 24L), fastSpeed)
        result.profile shouldBe DownloadProfile.TURBO
        result.reason shouldBe RecommendationReason.HIGH_PERFORMANCE
    }

    @Test
    fun `sample encoding and decoding round-trips cleanly`() {
        val samples = listOf(
            SpeedTestSample(1, "T1", 12.5f, 42),
            SpeedTestSample(2, "T2", 18.75f, 38),
        )
        val decoded = DiagnosticsRecommender.decodeSamples(DiagnosticsRecommender.encodeSamples(samples))
        decoded shouldHaveSize 2
        decoded[0].index shouldBe 1
        decoded[0].latencyMs shouldBe 42
        decoded[1].throughputMbps shouldBe 18.75f
    }

    @Test
    fun `applyProfile updates all download preferences accurately`() {
        val prefs = DownloadPreferences(InMemoryPreferenceStore())
        prefs.applyProfile(DownloadProfile.SAVER)
        prefs.parallelSourceLimit.get() shouldBe 2
        prefs.parallelPageLimit.get() shouldBe 2
        prefs.compressDownloadedImages.get() shouldBe true
        prefs.activeDownloadProfile.get() shouldBe DownloadProfile.SAVER.name

        prefs.applyProfile(DownloadProfile.TURBO)
        prefs.parallelSourceLimit.get() shouldBe 6
        prefs.parallelPageLimit.get() shouldBe 8
        prefs.compressDownloadedImages.get() shouldBe false
        prefs.activeDownloadProfile.get() shouldBe DownloadProfile.TURBO.name
    }
}
