package eu.kanade.tachiyomi.ui.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.data.diagnostics.DeviceSnapshot
import eu.kanade.tachiyomi.data.diagnostics.DiagnosticsCollector
import eu.kanade.tachiyomi.data.diagnostics.DiagnosticsRecommender
import eu.kanade.tachiyomi.data.diagnostics.ProfileRecommendation
import eu.kanade.tachiyomi.data.diagnostics.SpeedTestResult
import eu.kanade.tachiyomi.data.diagnostics.SpeedTestSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tachiyomi.domain.download.model.DownloadProfile
import tachiyomi.domain.download.service.DownloadPreferences

data class DiagnosticsUiState(
    val snapshot: DeviceSnapshot? = null,
    val speedTestResult: SpeedTestResult? = null,
    val liveSamples: List<SpeedTestSample> = emptyList(),
    val isRunningBenchmark: Boolean = false,
    val benchmarkError: String? = null,
    val recommendation: ProfileRecommendation? = null,
    val selectedProfile: DownloadProfile = DownloadProfile.BALANCED,
    val activeProfile: DownloadProfile = DownloadProfile.BALANCED,
    val applyConfirmedCount: Int = 0,
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class DiagnosticsViewModel(
    private val collector: DiagnosticsCollector,
    private val downloadPreferences: DownloadPreferences,
) : ViewModel() {

    private val _state = MutableStateFlow(
        DiagnosticsUiState(
            activeProfile = DownloadProfile.fromPreference(downloadPreferences.activeDownloadProfile.get()),
            selectedProfile = DownloadProfile.fromPreference(downloadPreferences.activeDownloadProfile.get()),
        ),
    )
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    private var benchmarkJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val snapshot = collector.collectDeviceSnapshot()
            val persisted = collector.loadPersistedBenchmark()
            val recommendation = DiagnosticsRecommender.recommend(snapshot, persisted)
            val active = DownloadProfile.fromPreference(downloadPreferences.activeDownloadProfile.get())
            _state.update { current ->
                current.copy(
                    snapshot = snapshot,
                    speedTestResult = current.speedTestResult ?: persisted,
                    liveSamples = if (current.liveSamples.isNotEmpty()) {
                        current.liveSamples
                    } else {
                        persisted?.samples.orEmpty()
                    },
                    recommendation = recommendation,
                    activeProfile = active,
                    selectedProfile = recommendation.profile,
                )
            }
        }
    }

    fun runBenchmark() {
        if (benchmarkJob?.isActive == true) return
        benchmarkJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isRunningBenchmark = true,
                    benchmarkError = null,
                    liveSamples = emptyList(),
                )
            }
            val snapshot = collector.collectDeviceSnapshot()
            _state.update { it.copy(snapshot = snapshot) }

            try {
                val result = collector.runNetworkBenchmark { sample ->
                    _state.update { state ->
                        state.copy(liveSamples = state.liveSamples + sample)
                    }
                }
                val recommendation = DiagnosticsRecommender.recommend(snapshot, result)
                _state.update {
                    it.copy(
                        isRunningBenchmark = false,
                        speedTestResult = result,
                        liveSamples = result.samples,
                        recommendation = recommendation,
                        selectedProfile = recommendation.profile,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isRunningBenchmark = false,
                        benchmarkError = e.message ?: "Tes jaringan gagal",
                    )
                }
            }
        }
    }

    fun selectProfile(profile: DownloadProfile) {
        _state.update { it.copy(selectedProfile = profile) }
    }

    fun applySelectedProfile() {
        val profile = _state.value.selectedProfile
        downloadPreferences.applyProfile(profile)
        _state.update {
            it.copy(
                activeProfile = profile,
                applyConfirmedCount = it.applyConfirmedCount + 1,
            )
        }
    }
}
