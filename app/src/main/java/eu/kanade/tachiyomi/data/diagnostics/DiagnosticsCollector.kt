package eu.kanade.tachiyomi.data.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.system.activeNetworkState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.storage.service.StorageManager
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.max

@Inject
@SingleIn(AppScope::class)
class DiagnosticsCollector(
    private val context: Context,
    private val networkHelper: NetworkHelper,
    private val storageManager: StorageManager,
    private val downloadPreferences: DownloadPreferences,
) {
    suspend fun collectDeviceSnapshot(): DeviceSnapshot = withContext(Dispatchers.IO) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)

        val runtime = Runtime.getRuntime()
        val heapUsed = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val heapMax = runtime.maxMemory().coerceAtLeast(1L)

        val storageTarget = storageManager.getDownloadsDirectory()
        val (freeStorage, totalStorage) = if (storageTarget != null) {
            val free = DiskUtil.getAvailableStorageSpace(storageTarget).takeIf { it >= 0L }
            val total = storageTarget.filePath
                ?.let { DiskUtil.getTotalStorageSpace(File(it)) }
                ?.takeIf { it >= 0L }
                ?: runCatching {
                    android.os.StatFs(storageTarget.uri.path).let { it.blockCountLong * it.blockSizeLong }
                }.getOrNull()?.takeIf { it > 0L }
            if (free != null && total != null) {
                free to total
            } else {
                fallbackStorageStats()
            }
        } else {
            fallbackStorageStats()
        }

        val networkState = context.activeNetworkState()

        DeviceSnapshot(
            totalRamBytes = memoryInfo.totalMem,
            availableRamBytes = memoryInfo.availMem,
            appHeapUsedBytes = heapUsed,
            appHeapMaxBytes = heapMax,
            cpuCores = runtime.availableProcessors().coerceAtLeast(1),
            cpuAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
            cpuMaxFreqMhz = readMaxCpuFreqMhz(),
            freeStorageBytes = freeStorage,
            totalStorageBytes = totalStorage,
            isWifi = networkState.isWifi,
            isOnline = networkState.isOnline,
        )
    }

    fun loadPersistedBenchmark(): SpeedTestResult? {
        val timestamp = downloadPreferences.lastDiagnosticsTimestampMs.get()
        if (timestamp <= 0L) return null
        val samples = DiagnosticsRecommender.decodeSamples(downloadPreferences.lastDiagnosticsSamples.get())
        val avgMbps = downloadPreferences.lastDiagnosticsSpeedMbps.get()
        val peakMbps = samples.maxOfOrNull { it.throughputMbps } ?: avgMbps
        return SpeedTestResult(
            timestampMs = timestamp,
            avgThroughputMbps = avgMbps,
            peakThroughputMbps = peakMbps,
            avgLatencyMs = downloadPreferences.lastDiagnosticsLatencyMs.get(),
            totalBytesRead = 0L,
            elapsedMs = 0L,
            samples = samples,
            endpointLabel = "Saved",
        )
    }

    suspend fun runNetworkBenchmark(
        onSample: (SpeedTestSample) -> Unit = {},
    ): SpeedTestResult = withContext(Dispatchers.IO) {
        val networkState = context.activeNetworkState()
        if (!networkState.isOnline) {
            throw IOException("Tidak ada koneksi internet")
        }

        val testClient = networkHelper.client.newBuilder()
            .cache(null)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()

        // 1. Latency probes
        val latencies = mutableListOf<Int>()
        for (probeUrl in LATENCY_PROBES) {
            currentCoroutineContext().ensureActive()
            val req = Request.Builder().url(probeUrl).get().build()
            try {
                val startNs = SystemClock.elapsedRealtimeNanos()
                testClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful || resp.code == 204) {
                        val ms = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                        latencies.add(ms)
                    }
                }
                if (latencies.size >= 4) break
            } catch (_: Exception) {
                // Fallback to next probe
            }
        }
        val avgLatency = if (latencies.isNotEmpty()) latencies.average().toInt() else 0

        // 2. Streaming throughput benchmark with live interval samples for chart plotting
        val samples = mutableListOf<SpeedTestSample>()
        var totalBytes = 0L
        var totalElapsedMs = 0L
        var usedEndpoint = ""

        for ((label, url) in THROUGHPUT_ENDPOINTS) {
            currentCoroutineContext().ensureActive()
            try {
                val req = Request.Builder().url(url).get().build()
                testClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    usedEndpoint = label
                    val body = resp.body
                    val buffer = ByteArray(16 * 1024)
                    val stream = body.byteStream()
                    val startMs = SystemClock.elapsedRealtime()
                    var intervalStartMs = startMs
                    var intervalBytes = 0L
                    var sampleIdx = 1

                    while (totalBytes < TARGET_BENCHMARK_BYTES) {
                        currentCoroutineContext().ensureActive()
                        val read = stream.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        intervalBytes += read

                        val now = SystemClock.elapsedRealtime()
                        val intervalElapsed = now - intervalStartMs
                        if (intervalElapsed >= SAMPLE_INTERVAL_MS) {
                            val mbps = (intervalBytes * 8f) / (intervalElapsed * 1000f)
                            val latencySample = latencies.getOrElse((sampleIdx - 1).coerceAtLeast(0)) { avgLatency }
                            val sample = SpeedTestSample(
                                index = sampleIdx,
                                label = "T$sampleIdx",
                                throughputMbps = mbps,
                                latencyMs = latencySample,
                            )
                            samples.add(sample)
                            onSample(sample)
                            sampleIdx++
                            intervalStartMs = now
                            intervalBytes = 0L
                        }
                    }

                    val endMs = SystemClock.elapsedRealtime()
                    totalElapsedMs = max(1L, endMs - startMs)
                    if (intervalBytes > 0L && samples.size < 8) {
                        val remElapsed = max(40L, endMs - intervalStartMs)
                        val mbps = (intervalBytes * 8f) / (remElapsed * 1000f)
                        val sample = SpeedTestSample(
                            index = sampleIdx,
                            label = "T$sampleIdx",
                            throughputMbps = mbps,
                            latencyMs = latencies.lastOrNull() ?: avgLatency,
                        )
                        samples.add(sample)
                        onSample(sample)
                    }
                }
                if (totalBytes > 0L) break
            } catch (_: Exception) {
                // Try fallback endpoint
            }
        }

        if (totalBytes <= 0L) {
            throw IOException("Gagal mengukur kecepatan jaringan dari server uji")
        }

        val avgMbps = (totalBytes * 8f) / (max(1L, totalElapsedMs) * 1000f)
        val peakMbps = samples.maxOfOrNull { it.throughputMbps } ?: avgMbps
        val normalizedSamples = if (samples.size == 1) {
            val s = samples.first()
            listOf(s, s.copy(index = 2, label = "T2"))
        } else {
            samples
        }

        val result = SpeedTestResult(
            timestampMs = System.currentTimeMillis(),
            avgThroughputMbps = avgMbps,
            peakThroughputMbps = max(avgMbps, peakMbps),
            avgLatencyMs = avgLatency,
            totalBytesRead = totalBytes,
            elapsedMs = totalElapsedMs,
            samples = normalizedSamples,
            endpointLabel = usedEndpoint,
        )

        downloadPreferences.lastDiagnosticsTimestampMs.set(result.timestampMs)
        downloadPreferences.lastDiagnosticsSpeedMbps.set(result.avgThroughputMbps)
        downloadPreferences.lastDiagnosticsLatencyMs.set(result.avgLatencyMs)
        downloadPreferences.lastDiagnosticsSamples.set(DiagnosticsRecommender.encodeSamples(result.samples))

        result
    }

    private fun fallbackStorageStats(): Pair<Long, Long> {
        val dir: File = context.getExternalFilesDir(null) ?: context.filesDir
        return DiskUtil.getAvailableStorageSpace(dir).coerceAtLeast(0L) to
            DiskUtil.getTotalStorageSpace(dir).coerceAtLeast(0L)
    }

    private fun readMaxCpuFreqMhz(): Int? {
        return try {
            val file = File("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")
            if (!file.canRead()) return null
            val khz = file.readText().trim().toLongOrNull() ?: return null
            (khz / 1000L).toInt().takeIf { it > 0 }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val SAMPLE_INTERVAL_MS = 220L
        private const val TARGET_BENCHMARK_BYTES = 2_000_000L

        private val LATENCY_PROBES = listOf(
            "https://cp.cloudflare.com/generate_204",
            "https://cp.cloudflare.com/generate_204",
            "https://cp.cloudflare.com/generate_204",
            "https://connectivitycheck.gstatic.com/generate_204",
        )

        private val THROUGHPUT_ENDPOINTS = listOf(
            "Cloudflare CDN" to "https://speed.cloudflare.com/__down?bytes=2000000",
            "Cloudflare Small" to "https://speed.cloudflare.com/__down?bytes=500000",
            "GitHub Raw" to "https://raw.githubusercontent.com/zorafaizz/Zomics/main/README.md",
        )
    }
}
