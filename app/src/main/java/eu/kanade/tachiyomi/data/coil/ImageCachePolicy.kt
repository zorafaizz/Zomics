package eu.kanade.tachiyomi.data.coil

import android.content.ComponentCallbacks2
import coil3.size.Size
import kotlin.math.max

/**
 * Central memory, disk, and downsampling bounds for Coil image loading in ZoMics.
 */
object ImageCachePolicy {

    const val MEMORY_CACHE_PERCENT_STANDARD = 0.12
    const val MEMORY_CACHE_PERCENT_LOW_RAM = 0.10
    const val DISK_CACHE_MAX_BYTES = 96L * 1024L * 1024L

    private const val MIN_BITMAP_BOUND_PX = 1080
    private const val MAX_BITMAP_BOUND_PX = 2560

    fun memoryCachePercent(isLowRamDevice: Boolean): Double {
        return if (isLowRamDevice) MEMORY_CACHE_PERCENT_LOW_RAM else MEMORY_CACHE_PERCENT_STANDARD
    }

    /**
     * Bounds decoded cover/thumbnail bitmaps to the device display dimensions so oversized remote
     * assets are downsampled during decode rather than inflating app RAM.
     */
    fun maxBitmapSizeForDisplay(widthPx: Int, heightPx: Int): Size {
        val longestSide = max(widthPx, heightPx).coerceIn(MIN_BITMAP_BOUND_PX, MAX_BITMAP_BOUND_PX)
        return Size(longestSide, longestSide)
    }

    fun shouldClearMemoryCacheOnTrim(level: Int): Boolean {
        return level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
    }
}
