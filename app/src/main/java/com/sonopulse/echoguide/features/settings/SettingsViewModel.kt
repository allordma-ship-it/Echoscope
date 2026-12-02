package com.sonopulse.echoguide.features.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.AppSettings
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.EchoRepository
import com.sonopulse.echoguide.core.data.GalleryImage
import com.sonopulse.echoguide.core.data.ProtocolState
import com.sonopulse.echoguide.core.data.SettingsRepository
import com.sonopulse.echoguide.core.data.ThemeMode
import com.sonopulse.echoguide.core.data.localizedOrientationAsset
import com.sonopulse.echoguide.core.media.MediaRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Result of checking the bundled offline database (protocol JSON + every referenced asset). */
sealed interface DatabaseStatus {
    data object Checking : DatabaseStatus
    data class Active(
        val views: Int,
        val steps: Int,
        val loops: Int,
        val pathologyCases: Int,
        val valves: Int,
        val schemaVersion: Int,
        val verifiedAt: Long
    ) : DatabaseStatus
    data class Error(val message: String) : DatabaseStatus
}

data class SettingsUiState(
    val settings: AppSettings,
    val database: DatabaseStatus,
    /** False until the stored settings have been read (the app waits instead of guessing language / theme). */
    val loaded: Boolean = true
)

/**
 * Settings & info: theme mode, language (instant, no restart) and the offline-database status.
 * The stored settings are read asynchronously (no disk access on the main thread); until they
 * arrive [SettingsUiState.loaded] is false and the app shows only its background, so it never
 * flashes the wrong language or theme on launch.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application)
    private val database = MutableStateFlow<DatabaseStatus>(DatabaseStatus.Checking)

    val uiState: StateFlow<SettingsUiState> = combine(repository.settings, database) { s, db -> SettingsUiState(s, db) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState(AppSettings(), DatabaseStatus.Checking, loaded = false))

    init {
        verifyDatabase()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun setCaliperOverlay(enabled: Boolean) {
        viewModelScope.launch { repository.setCaliperOverlay(enabled) }
    }

    /** Parses the protocol and checks that every loop, drawing and case it references is bundled. */
    fun verifyDatabase() {
        database.value = DatabaseStatus.Checking
        viewModelScope.launch {
            val app = getApplication<Application>()
            database.value = when (val state = EchoRepository.load(app)) {
                is ProtocolState.Error -> DatabaseStatus.Error(state.message)
                ProtocolState.Loading -> DatabaseStatus.Checking
                is ProtocolState.Ready -> withContext(Dispatchers.IO) {
                    val p = state.protocol
                    val loops = protocolLoopAssets(p)
                    val images = protocolImageAssets(p)
                    // Checked as the app loads them: through the licence registry (replacements included).
                    MediaRegistry.load(app)
                    val missing = (loops + images).map { MediaRegistry.resolve(it) }.distinct()
                        .filterNot { EchoRepository.assetExists(app, it) }
                    if (missing.isNotEmpty()) {
                        DatabaseStatus.Error("${missing.size} missing: ${missing.take(3).joinToString()}")
                    } else {
                        val now = System.currentTimeMillis()
                        val status = DatabaseStatus.Active(
                            views = p.allViews.size,
                            steps = p.allViews.sumOf { it.steps.size },
                            loops = loops.size,
                            pathologyCases = p.pathology.size,
                            valves = p.valves.size,
                            schemaVersion = p.schemaVersion,
                            verifiedAt = now
                        )
                        repository.setDatabaseVerified(now, "${status.views}/${status.steps}/${status.loops}/${status.pathologyCases}")
                        status
                    }
                }
            }
        }
    }
}

/** Every cine loop the protocol references: view loops, colour Doppler loops, pathology and valve-measurement loops. */
internal fun protocolLoopAssets(p: EchoProtocol): List<String> =
    (p.allViews.map { it.videoAsset } +
        p.colorLoops.values.map { it.asset } +
        p.pathology.flatMap { c -> c.media.filter { it.isLoop }.map { it.asset } } +
        p.valves.flatMap { v -> v.measurements.map { it.loop } }).distinct()

/**
 * Every bundled image the protocol references: view diagrams and legacy schematics, the orientation
 * illustration in all three languages, probe / atlas / schema galleries (with the end-systolic frame
 * and, for caliper schemas, the light-theme raster), step and valve examples, valve-measurement
 * examples and spectral traces, and the pathology stills.
 */
internal fun protocolImageAssets(p: EchoProtocol): List<String> {
    fun GalleryImage.assets(): List<String> {
        val own = listOfNotNull(asset, systolicAsset)
        val light = if (calipers) own.filter { it.endsWith("_dark.webp") }.map { it.replace("_dark.webp", "_light.webp") } else emptyList()
        return own + light
    }
    return (p.allViews.flatMap { v ->
        listOfNotNull(v.diagramAsset, v.svgAsset) +
            (v.orientationAsset?.let { o -> AppLanguage.entries.map { localizedOrientationAsset(o, it) } } ?: emptyList()) +
            (v.probeGallery + v.atlasGallery + v.schemaGallery).flatMap { it.assets() } +
            v.steps.flatMap { s -> s.examples.flatMap { it.assets() } }
    } +
        p.valves.flatMap { v ->
            v.examples.flatMap { it.assets() } +
                v.measurements.flatMap { m -> listOfNotNull(m.example, m.trace?.asset) }
        } +
        p.pathology.flatMap { c -> c.media.filterNot { it.isLoop }.map { it.asset } }).distinct()
}
