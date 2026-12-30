package eu.kanade.tachiyomi.data.diagnostics

import tachiyomi.domain.download.model.DownloadProfile
import java.util.Locale

data class DeviceSnapshot(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val appHeapUsedBytes: Long,
    val appHeapMaxBytes: Long,
    val cpuCores: Int,
    val cpuAbi: String,
    val cpuMaxFreqMhz: Int?,
    val freeStorageBytes: Long,
    val totalStorageBytes: Long,
    val isWifi: Boolean,
    val isOnline: Boolean,
)

data class SpeedTestSample(
    val index: Int,
    val label: String,
    val throughputMbps: Float,
    val latencyMs: Int,
)

data class SpeedTestResult(
    val timestampMs: Long,
    val avgThroughputMbps: Float,
    val peakThroughputMbps: Float,
    val avgLatencyMs: Int,
    val totalBytesRead: Long,
    val elapsedMs: Long,
    val samples: List<SpeedTestSample>,
    val endpointLabel: String,
)

enum class RecommendationReason {
    LOW_STORAGE_OR_RAM,
    SLOW_OR_METERED_NETWORK,
    HIGH_PERFORMANCE,
    BALANCED_DEFAULT,
}

data class ProfileRecommendation(
    val profile: DownloadProfile,
    val reason: RecommendationReason,
)

object DiagnosticsRecommender {

    private const val GIB = 1024L * 1024L * 1024L

    fun recommend(
        snapshot: DeviceSnapshot,
        speedTest: SpeedTestResult?,
    ): ProfileRecommendation {
        val totalRamGib = snapshot.totalRamBytes.toDouble() / GIB
        val freeStorageGib = snapshot.freeStorageBytes.toDouble() / GIB

        if ((snapshot.freeStorageBytes > 0L && freeStorageGib < 3.0) ||
            (snapshot.totalRamBytes > 0L && totalRamGib <= 3.2)
        ) {
            return ProfileRecommendation(
                profile = DownloadProfile.SAVER,
                reason = RecommendationReason.LOW_STORAGE_OR_RAM,
            )
        }

        if (speedTest != null && (speedTest.avgThroughputMbps < 6f || speedTest.avgLatencyMs > 300)) {
            return ProfileRecommendation(
                profile = DownloadProfile.SAVER,
                reason = RecommendationReason.SLOW_OR_METERED_NETWORK,
            )
        }

        if (!snapshot.isWifi && (speedTest == null || speedTest.avgThroughputMbps < 12f)) {
            return ProfileRecommendation(
                profile = DownloadProfile.SAVER,
                reason = RecommendationReason.SLOW_OR_METERED_NETWORK,
            )
        }

        if (speedTest != null &&
            speedTest.avgThroughputMbps >= 20f &&
            speedTest.avgLatencyMs in 1..140 &&
            totalRamGib >= 5.5 &&
            freeStorageGib >= 8.0 &&
            snapshot.cpuCores >= 6
        ) {
            return ProfileRecommendation(
                profile = DownloadProfile.TURBO,
                reason = RecommendationReason.HIGH_PERFORMANCE,
            )
        }

        return ProfileRecommendation(
            profile = DownloadProfile.BALANCED,
            reason = RecommendationReason.BALANCED_DEFAULT,
        )
    }

    fun encodeSamples(samples: List<SpeedTestSample>): String {
        return samples.joinToString(separator = ";") { sample ->
            String.format(
                Locale.US,
                "%d|%.2f|%d|%s",
                sample.index,
                sample.throughputMbps,
                sample.latencyMs,
                sample.label.replace("|", "").replace(";", ""),
            )
        }
    }

    fun decodeSamples(encoded: String): List<SpeedTestSample> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(";").mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size < 4) return@mapNotNull null
            val index = parts[0].toIntOrNull() ?: return@mapNotNull null
            val mbps = parts[1].toFloatOrNull() ?: return@mapNotNull null
            val latency = parts[2].toIntOrNull() ?: return@mapNotNull null
            SpeedTestSample(
                index = index,
                label = parts[3],
                throughputMbps = mbps,
                latencyMs = latency,
            )
        }
    }
}
