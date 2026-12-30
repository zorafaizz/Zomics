package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class WebtoonStripMemoryPolicyTest {

    @Test
    fun `offscreen release thresholds tighten on low-RAM devices`() {
        WebtoonStripImageView.offscreenReleaseThresholdBytes(isLowRamDevice = false) shouldBe
            16L * 1024 * 1024
        WebtoonStripImageView.offscreenReleaseThresholdBytes(isLowRamDevice = true) shouldBe
            8L * 1024 * 1024
    }
}
