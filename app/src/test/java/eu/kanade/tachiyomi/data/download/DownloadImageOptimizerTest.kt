package eu.kanade.tachiyomi.data.download

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.download.service.DownloadPreferences

class DownloadImageOptimizerTest {

    @Test
    fun `image compression preference defaults to false`() {
        val prefs = DownloadPreferences(InMemoryPreferenceStore())
        prefs.compressDownloadedImages.get() shouldBe false
        prefs.smartRateLimitPrevention.get() shouldBe true
    }

    @Test
    fun `shouldKeepCompressedOutput rejects empty or non-smaller outputs`() {
        DownloadImageOptimizer.shouldKeepCompressedOutput(10_000L, 6_500L) shouldBe true
        DownloadImageOptimizer.shouldKeepCompressedOutput(10_000L, 10_000L) shouldBe false
        DownloadImageOptimizer.shouldKeepCompressedOutput(10_000L, 12_000L) shouldBe false
        DownloadImageOptimizer.shouldKeepCompressedOutput(10_000L, 0L) shouldBe false
    }

    @Test
    fun `computeSafeSampleSize respects maximum image dimension`() {
        DownloadImageOptimizer.computeSafeSampleSize(1200, 1800, 4096) shouldBe 1
        DownloadImageOptimizer.computeSafeSampleSize(2000, 6000, 4096) shouldBe 2
        DownloadImageOptimizer.computeSafeSampleSize(2000, 9000, 4096) shouldBe 4
    }
}
