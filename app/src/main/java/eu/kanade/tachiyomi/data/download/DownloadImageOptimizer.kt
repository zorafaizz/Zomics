package eu.kanade.tachiyomi.data.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import okio.buffer
import okio.source
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.domain.download.model.DownloadCompressionFormat
import tachiyomi.domain.download.service.DownloadPreferences

@Inject
@SingleIn(AppScope::class)
class DownloadImageOptimizer(
    private val downloadPreferences: DownloadPreferences,
) {
    enum class Result {
        DISABLED,
        SKIPPED_ANIMATED,
        SKIPPED_DECODE_ERROR,
        SKIPPED_NOT_SMALLER,
        COMPRESSED,
    }

    /**
     * Optionally re-encodes [file] to save storage space when compression is enabled.
     * Animated images are preserved untouched, and compressed output is kept only when
     * strictly smaller than the original file.
     */
    fun optimizeIfEnabled(
        tmpDir: UniFile,
        file: UniFile,
        baseFilename: String,
    ): Pair<UniFile, Result> {
        if (!downloadPreferences.compressDownloadedImages.get()) {
            return file to Result.DISABLED
        }

        val isAnimated = try {
            file.openInputStream().use { input ->
                ImageUtil.isAnimatedAndSupported(input.source().buffer())
            }
        } catch (_: Exception) {
            false
        }
        if (isAnimated) {
            return file to Result.SKIPPED_ANIMATED
        }

        val quality = downloadPreferences.downloadCompressionQuality.get().coerceIn(40, 95)
        val format = downloadPreferences.downloadCompressionFormat.get()
        val (compressFormat, targetExtension) = resolveBitmapFormat(format)

        val originalSize = file.length()
        if (originalSize <= 0L) return file to Result.SKIPPED_DECODE_ERROR

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            file.openInputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (_: Exception) {
            return file to Result.SKIPPED_DECODE_ERROR
        }

        val sampleSize = computeSafeSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION)
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = try {
            file.openInputStream().use { BitmapFactory.decodeStream(it, null, decodeOptions) }
        } catch (_: Exception) {
            null
        } ?: return file to Result.SKIPPED_DECODE_ERROR

        val optTmpName = "$baseFilename.opt.tmp"
        tmpDir.findFile(optTmpName)?.delete()
        val optTmpFile = tmpDir.createFile(optTmpName) ?: run {
            bitmap.recycle()
            return file to Result.SKIPPED_DECODE_ERROR
        }

        return try {
            val encoded = optTmpFile.openOutputStream().use { output ->
                bitmap.compress(compressFormat, quality, output)
            }
            if (!encoded) {
                optTmpFile.delete()
                return file to Result.SKIPPED_DECODE_ERROR
            }

            val compressedSize = optTmpFile.length()
            if (!shouldKeepCompressedOutput(originalSize, compressedSize)) {
                optTmpFile.delete()
                return file to Result.SKIPPED_NOT_SMALLER
            }

            val targetName = "$baseFilename.$targetExtension"
            if (file.name != targetName) {
                tmpDir.findFile(targetName)?.delete()
            }
            file.delete()
            optTmpFile.renameTo(targetName)
            optTmpFile to Result.COMPRESSED
        } catch (_: Exception) {
            optTmpFile.delete()
            file to Result.SKIPPED_DECODE_ERROR
        } finally {
            bitmap.recycle()
        }
    }

    private fun resolveBitmapFormat(format: DownloadCompressionFormat): Pair<Bitmap.CompressFormat, String> {
        return when (format) {
            DownloadCompressionFormat.WEBP -> {
                val compressFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                compressFormat to "webp"
            }
            DownloadCompressionFormat.JPEG -> Bitmap.CompressFormat.JPEG to "jpg"
        }
    }

    companion object {
        private const val MAX_IMAGE_DIMENSION = 4096

        internal fun shouldKeepCompressedOutput(originalSize: Long, compressedSize: Long): Boolean {
            return originalSize > 0L && compressedSize in 1L until originalSize
        }

        internal fun computeSafeSampleSize(width: Int, height: Int, maxDim: Int): Int {
            if (width <= 0 || height <= 0 || maxDim <= 0) return 1
            var sampleSize = 1
            while ((width / sampleSize) > maxDim || (height / sampleSize) > maxDim) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}
