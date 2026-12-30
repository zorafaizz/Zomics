package eu.kanade.tachiyomi.data.coil

import android.content.ComponentCallbacks2
import coil3.size.Dimension
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ImageCachePolicyTest {

    @Test
    fun `memoryCachePercent scales down cleanly for low-RAM and standard devices`() {
        ImageCachePolicy.memoryCachePercent(isLowRamDevice = true) shouldBe 0.10
        ImageCachePolicy.memoryCachePercent(isLowRamDevice = false) shouldBe 0.12
        ImageCachePolicy.DISK_CACHE_MAX_BYTES shouldBe 96L * 1024L * 1024L
    }

    @Test
    fun `maxBitmapSizeForDisplay clamps decoded bitmap bounds to display size range`() {
        val phoneSize = ImageCachePolicy.maxBitmapSizeForDisplay(1080, 2400)
        (phoneSize.width as Dimension.Pixels).px shouldBe 2400
        (phoneSize.height as Dimension.Pixels).px shouldBe 2400

        val tinySize = ImageCachePolicy.maxBitmapSizeForDisplay(480, 800)
        (tinySize.width as Dimension.Pixels).px shouldBe 1080

        val tablet4kSize = ImageCachePolicy.maxBitmapSizeForDisplay(3840, 2160)
        (tablet4kSize.width as Dimension.Pixels).px shouldBe 2560
    }

    @Test
    fun `shouldClearMemoryCacheOnTrim triggers on UI hidden and background levels`() {
        ImageCachePolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) shouldBe true
        ImageCachePolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) shouldBe true
        ImageCachePolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_COMPLETE) shouldBe true
        ImageCachePolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) shouldBe false
    }
}
