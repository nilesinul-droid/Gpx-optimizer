package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GeoNetworkRepository
import com.example.data.ThemePreferences
import com.example.data.ThemePreferencesRepository
import com.example.domain.GpxAndFeedParsers
import com.example.domain.GpxMathAndRouting
import com.example.model.ActionMode
import com.example.model.AuditResult
import com.example.model.AuditTip
import com.example.model.ExportMode
import com.example.model.LatLon
import com.example.model.OptimizationDelta
import com.example.model.RegionMode
import com.example.model.RouteStats
import com.example.model.StatusBanner
import com.example.model.TravelSpeedOption
import com.example.model.Waypoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.max

enum class MainTab {
    OPTIMIZER,
    TOWN_FEED
}

sealed interface UiEvent {
    data class TriggerSaveGpx(val filename: String, val gpxContent: String) : UiEvent
    data class TriggerShareGpx(val filename: String, val gpxContent: String) : UiEvent
    data class CopyText(val text: String, val toast: String) : UiEvent
    data class OpenUrl(val url: String) : UiEvent
    data class ShowSnackbar(val message: String) : UiEvent
}

data class OptimizerUiState(
    val activeTab: MainTab = MainTab.OPTIMIZER,
    val showThemePanel: Boolean = false,
    val bgUrlInput: String = "",
    val bgStatus: StatusBanner? = null,
    val pasteInput: String = "",
    val autoOptOnPaste: Boolean = true,
    val chosenFileName: String = "",
    val uploadStatus: StatusBanner? = null,
    val maxWaitMin: Double = 1.0,
    val minStopsTargetText: String = "100",
    val travelSpeed: TravelSpeedOption = TravelSpeedOption.WALK_18,
    val exportMode: ExportMode = ExportMode.ROUTE_ONLY,
    val startCoordInput: String = "",
    val pruneSpikes: Boolean = true,
    val renameStops: Boolean = true,
    val originalWaypoints: List<Waypoint> = emptyList(),
    val waypoints: List<Waypoint> = emptyList(),
    val removedWaypoints: List<Waypoint> = emptyList(),
    val tappedWaypoint: Waypoint? = null,
    val tappedStopIndex: Int = -1,
    val loadedSourceTag: String = "",
    val lastActionMode: ActionMode = ActionMode.RAW,
    val stats: RouteStats = RouteStats(),
    val statsSubText: String = "Ready (Offline + Wi-Fi). Pick a file, paste coords, or switch to Town & Feed.",
    val statsSubIsError: Boolean = false,
    val auditResult: AuditResult? = null,
    val deltaBanner: OptimizationDelta? = null,
    val exportBoxText: String? = null,
    val currentExportFilename: String = "optimized_route.gpx",
    val isOptimizing: Boolean = false,
    // Town & Feed state
    val osmCityInput: String = "",
    val osmRadiusKmText: String = "2.5",
    val feedUrlInput: String = "",
    val feedFileLabel: String = "",
    val feedRawInput: String = "",
    val feedKeywordFilter: String = "",
    val feedMaxStopsText: String = "150",
    val feedRegionMode: RegionMode = RegionMode.HOTSPOT,
    val feedCenterCoordInput: String = "",
    val feedRadiusKmText: String = "15",
    val feedAutoOptimize: Boolean = true,
    val feedKeepLabels: Boolean = true,
    val feedStatus: StatusBanner? = null,
    val isFeedBusy: Boolean = false,
    val feedBuiltStops: List<Waypoint> = emptyList(),
    val feedTotalRawCount: Int = 0,
    val feedRegionNote: String = "",
    val feedDistanceKm: Double = 0.0,
    val feedRunMin: Double = 0.0,
    val feedWaitMin: Double = 0.0,
    val feedLabelSlug: String = "feed_route"
)

class RouteOptimizerViewModel(application: Application) : AndroidViewModel(application) {

    private val themeRepo = ThemePreferencesRepository(application)
    private val geoRepo = GeoNetworkRepository()

    val themePreferences: StateFlow<ThemePreferences> = themeRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreferences())

    private val _uiState = MutableStateFlow(OptimizerUiState())
    val uiState: StateFlow<OptimizerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    private var auditJob: Job? = null

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleThemePanel() {
        _uiState.update { it.copy(showThemePanel = !it.showThemePanel) }
    }

    fun updateBgUrlInput(url: String) {
        _uiState.update { it.copy(bgUrlInput = url) }
    }

    fun applyBgUrl() {
        val raw = _uiState.value.bgUrlInput.trim()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(bgStatus = StatusBanner(false, "Paste an image URL first.")) }
            return
        }
        val normalized = if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            "https://$raw"
        } else raw
        viewModelScope.launch {
            themeRepo.saveWallpaper(normalized)
            _uiState.update { it.copy(bgUrlInput = normalized, bgStatus = StatusBanner(true, "Theme wallpaper applied and saved!")) }
        }
    }

    fun applyPickedPhoto(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(bgStatus = StatusBanner(true, "Applying selected photo...")) }
            val savedPath = withContext(Dispatchers.IO) {
                try {
                    val resolver = getApplication<Application>().contentResolver
                    val outFile = File(getApplication<Application>().filesDir, "custom_wallpaper.jpg")
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    Uri.fromFile(outFile).toString()
                } catch (_: Exception) {
                    null
                }
            }
            if (savedPath != null) {
                themeRepo.saveWallpaper(savedPath)
                _uiState.update { it.copy(bgStatus = StatusBanner(true, "Wallpaper saved from gallery!")) }
            } else {
                _uiState.update { it.copy(bgStatus = StatusBanner(false, "Could not read selected image.")) }
            }
        }
    }

    fun updateBgTint(tint: Float) {
        viewModelScope.launch {
            themeRepo.saveTint(tint)
        }
    }

    fun resetBackground() {
        viewModelScope.launch {
            themeRepo.resetWallpaper()
            _uiState.update { it.copy(bgUrlInput = "", bgStatus = null) }
        }
    }

    // --- Optimizer Input ---

    fun updatePasteInput(text: String) {
        _uiState.update { it.copy(pasteInput = text) }
    }

    fun onPasteAction(pastedText: String) {
        _uiState.update { it.copy(pasteInput = pastedText) }
        val trimmed = pastedText.trim()
        if (trimmed.isNotEmpty() && _uiState.value.autoOptOnPaste) {
            parseAndLoad(trimmed, "pasted_route", autoImprove = true)
        }
    }

    fun toggleAutoOptOnPaste(checked: Boolean) {
        _uiState.update { it.copy(autoOptOnPaste = checked) }
    }

    fun loadPasted() {
        val txt = _uiState.value.pasteInput.trim()
        if (txt.isEmpty()) {
            _uiState.update { it.copy(uploadStatus = StatusBanner(false, "Paste box is empty.")) }
            return
        }
        parseAndLoad(txt, "pasted_route", autoImprove = _uiState.value.autoOptOnPaste)
    }

    fun loadSampleRoute() {
        _uiState.update { it.copy(pasteInput = GpxAndFeedParsers.SAMPLE_ROUTE_TEXT, chosenFileName = "sample_route.txt") }
        parseAndLoad(GpxAndFeedParsers.SAMPLE_ROUTE_TEXT, "sample_route.txt", autoImprove = false)
    }

    fun importFileFromUri(uri: Uri, displayName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(chosenFileName = displayName, uploadStatus = StatusBanner(true, "Reading $displayName...")) }
            val text = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
            if (text == null) {
                _uiState.update { it.copy(uploadStatus = StatusBanner(false, "Could not read $displayName.")) }
            } else {
                parseAndLoad(text, displayName, autoImprove = false)
            }
        }
    }

    private fun parseAndLoad(text: String, labelName: String, autoImprove: Boolean) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.Default) {
                GpxAndFeedParsers.parseInput(text)
            }
            if (parsed == null || parsed.points.isEmpty()) {
                val preview = text.trim().take(70).replace(Regex("""\s+"""), " ").ifEmpty { "(empty)" }
                _uiState.update {
                    it.copy(uploadStatus = StatusBanner(false, "No coordinates found in $labelName. Preview: $preview"))
                }
                return@launch
            }
            _uiState.update { it.copy(currentExportFilename = "optimized_route.gpx") }
            loadWaypointsIntoOptimizer(parsed.points, labelName, parsed.sourceTag, skipAudit = autoImprove)
            if (autoImprove && parsed.points.size >= 2) {
                applyImprovementPipeline(triggerDownload = false)
            }
        }
    }

    private fun loadWaypointsIntoOptimizer(
        parsed: List<Waypoint>,
        labelName: String,
        sourceType: String,
        skipAudit: Boolean
    ) {
        val base = parsed.mapIndexed { idx, w -> w.copy(id = idx) }
        val st = _uiState.value
        val stats = GpxMathAndRouting.computeRouteStats(
            kept = base,
            originalCount = base.size,
            maxWaitMin = st.maxWaitMin,
            speedKmh = st.travelSpeed.kmh
        )
        _uiState.update {
            it.copy(
                originalWaypoints = base,
                waypoints = base,
                removedWaypoints = emptyList(),
                tappedWaypoint = null,
                tappedStopIndex = -1,
                loadedSourceTag = sourceType,
                lastActionMode = ActionMode.RAW,
                uploadStatus = StatusBanner(true, "Loaded $labelName — ${base.size} stops ($sourceType)."),
                deltaBanner = null,
                exportBoxText = null,
                stats = stats,
                statsSubText = "Source: $sourceType · Tap any dot on map to set Start.",
                statsSubIsError = false
            )
        }
        if (!skipAudit && base.size >= 2) {
            scheduleAudit(skipHeavy = base.size > 220)
        } else if (base.size < 2) {
            _uiState.update {
                it.copy(auditResult = AuditResult(100, listOf(AuditTip("Load at least 2 stops to see cooldown jumps and optimization tips."))))
            }
        }
    }

    // --- Controls & Sliders ---

    fun onMaxWaitSliderChange(value: Double) {
        val rounded = (value * 2.0).toInt() / 2.0
        updateMaxWaitInternal(rounded, runAuditNow = false)
    }

    fun onMaxWaitSliderFinished() {
        val st = _uiState.value
        if (st.waypoints.size >= 2) {
            scheduleAudit(skipHeavy = st.waypoints.size > 220)
        }
    }

    fun onMaxWaitTextChange(raw: String) {
        val v = raw.toDoubleOrNull()
        if (v != null && v >= 0.0 && v <= 120.0) {
            updateMaxWaitInternal(v, runAuditNow = true)
        }
    }

    fun setQuickWait(min: Double) {
        updateMaxWaitInternal(min, runAuditNow = true)
    }

    private fun updateMaxWaitInternal(min: Double, runAuditNow: Boolean) {
        val st = _uiState.value
        val stats = if (st.waypoints.isNotEmpty()) {
            GpxMathAndRouting.computeRouteStats(st.waypoints, st.originalWaypoints.size, min, st.travelSpeed.kmh)
        } else st.stats
        _uiState.update { it.copy(maxWaitMin = min, stats = stats) }
        if (runAuditNow && st.waypoints.size >= 2) {
            scheduleAudit(skipHeavy = st.waypoints.size > 220)
        }
    }

    fun onMinStopsChange(raw: String) {
        _uiState.update { it.copy(minStopsTargetText = raw) }
        if (_uiState.value.waypoints.size >= 2) {
            scheduleAudit(skipHeavy = _uiState.value.waypoints.size > 220)
        }
    }

    fun onTravelSpeedChange(option: TravelSpeedOption) {
        val st = _uiState.value
        val stats = if (st.waypoints.isNotEmpty()) {
            GpxMathAndRouting.computeRouteStats(st.waypoints, st.originalWaypoints.size, st.maxWaitMin, option.kmh)
        } else st.stats
        _uiState.update { it.copy(travelSpeed = option, stats = stats) }
        if (st.waypoints.size >= 2) {
            scheduleAudit(skipHeavy = st.waypoints.size > 220)
        }
    }

    fun onExportModeChange(mode: ExportMode) {
        _uiState.update { st ->
            val updatedPreview = if (st.exportBoxText != null && st.waypoints.isNotEmpty()) {
                GpxMathAndRouting.buildGpxString(st.waypoints, mode, st.renameStops)
            } else st.exportBoxText
            st.copy(exportMode = mode, exportBoxText = updatedPreview)
        }
    }

    fun onStartCoordInputChange(raw: String) {
        _uiState.update { it.copy(startCoordInput = raw) }
    }

    fun clearStartPin() {
        _uiState.update { it.copy(startCoordInput = "", tappedWaypoint = null, tappedStopIndex = -1) }
    }

    fun onPruneSpikesChange(checked: Boolean) {
        _uiState.update { it.copy(pruneSpikes = checked) }
        if (_uiState.value.waypoints.size >= 2) {
            scheduleAudit(skipHeavy = _uiState.value.waypoints.size > 220)
        }
    }

    fun onRenameStopsChange(checked: Boolean) {
        _uiState.update { st ->
            val updatedPreview = if (st.exportBoxText != null && st.waypoints.isNotEmpty()) {
                GpxMathAndRouting.buildGpxString(st.waypoints, st.exportMode, checked)
            } else st.exportBoxText
            st.copy(renameStops = checked, exportBoxText = updatedPreview)
        }
    }

    fun onMapDotTapped(wp: Waypoint?, index: Int) {
        _uiState.update { it.copy(tappedWaypoint = wp, tappedStopIndex = index) }
    }

    fun applyTappedStart() {
        val wp = _uiState.value.tappedWaypoint ?: return
        val coordStr = String.format(Locale.US, "%.6f, %.6f", wp.lat, wp.lon)
        _uiState.update { it.copy(startCoordInput = coordStr, tappedWaypoint = null, tappedStopIndex = -1) }
        when (_uiState.value.lastActionMode) {
            ActionMode.IMPROVE -> applyImprovementPipeline(triggerDownload = false)
            ActionMode.TRIM -> trimAndSort()
            else -> sortOnly()
        }
    }

    private fun getMinStopsTarget(): Int = _uiState.value.minStopsTargetText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    private fun getStartPin(): LatLon? = GpxAndFeedParsers.parseLocationQuery(_uiState.value.startCoordInput)

    // --- Core Route Actions ---

    fun resetStops() {
        val st = _uiState.value
        if (st.originalWaypoints.isEmpty()) {
            _uiState.update { it.copy(statsSubText = "Load at least 1 stop first (or tap Sample).", statsSubIsError = true) }
            return
        }
        val restored = st.originalWaypoints
        val stats = GpxMathAndRouting.computeRouteStats(restored, restored.size, st.maxWaitMin, st.travelSpeed.kmh)
        _uiState.update {
            it.copy(
                waypoints = restored,
                removedWaypoints = emptyList(),
                tappedWaypoint = null,
                tappedStopIndex = -1,
                lastActionMode = ActionMode.RAW,
                deltaBanner = null,
                stats = stats,
                statsSubText = "Source: ${st.loadedSourceTag.ifEmpty { "stops" }} · Tap any dot on map to set Start.",
                statsSubIsError = false
            )
        }
        if (restored.size >= 2) scheduleAudit(skipHeavy = restored.size > 220)
    }

    fun sortOnly() {
        val st = _uiState.value
        if (st.originalWaypoints.size < 2) {
            _uiState.update { it.copy(statsSubText = "Load at least 2 stops first (or tap Sample).", statsSubIsError = true) }
            return
        }
        val pin = getStartPin()
        viewModelScope.launch {
            _uiState.update { it.copy(isOptimizing = true) }
            val sorted = withContext(Dispatchers.Default) {
                GpxMathAndRouting.orderByCloseness(st.originalWaypoints, pin)
            }
            val stats = GpxMathAndRouting.computeRouteStats(sorted, st.originalWaypoints.size, st.maxWaitMin, st.travelSpeed.kmh)
            _uiState.update {
                it.copy(
                    waypoints = sorted,
                    removedWaypoints = emptyList(),
                    tappedWaypoint = null,
                    tappedStopIndex = -1,
                    lastActionMode = ActionMode.SORT,
                    deltaBanner = null,
                    stats = stats,
                    statsSubText = "Source: ${st.loadedSourceTag.ifEmpty { "stops" }} · Sorted all ${sorted.size} stops.",
                    statsSubIsError = false,
                    isOptimizing = false
                )
            }
            scheduleAudit(skipHeavy = true)
        }
    }

    fun trimAndSort() {
        val st = _uiState.value
        if (st.originalWaypoints.size < 2) {
            _uiState.update { it.copy(statsSubText = "Load at least 2 stops first (or tap Sample).", statsSubIsError = true) }
            return
        }
        val maxW = st.maxWaitMin
        val minT = getMinStopsTarget()
        val prune = st.pruneSpikes
        val pin = getStartPin()
        viewModelScope.launch {
            _uiState.update { it.copy(isOptimizing = true) }
            val result = withContext(Dispatchers.Default) {
                GpxMathAndRouting.buildOptimizedList(st.originalWaypoints, maxW, minT, prune, pin, dedupFirst = false)
            }
            if (result.size < 2) {
                _uiState.update {
                    it.copy(
                        isOptimizing = false,
                        statsSubText = "Threshold ${GpxMathAndRouting.formatWait(maxW)} is too tight — fewer than 2 stops fit.",
                        statsSubIsError = true
                    )
                }
                return@launch
            }
            val keptIds = result.mapTo(HashSet()) { it.id }
            val removed = st.originalWaypoints.filter { it.id !in keptIds }
            val stats = GpxMathAndRouting.computeRouteStats(result, st.originalWaypoints.size, maxW, st.travelSpeed.kmh)
            _uiState.update {
                it.copy(
                    waypoints = result,
                    removedWaypoints = removed,
                    tappedWaypoint = null,
                    tappedStopIndex = -1,
                    lastActionMode = ActionMode.TRIM,
                    deltaBanner = null,
                    stats = stats,
                    statsSubText = "Source: ${st.loadedSourceTag.ifEmpty { "stops" }} · Cut: ${removed.size} · Tap dot to set Start.",
                    statsSubIsError = false,
                    isOptimizing = false
                )
            }
            scheduleAudit(skipHeavy = true)
        }
    }

    fun improveNow() {
        applyImprovementPipeline(triggerDownload = true)
    }

    fun applyImprovementPipeline(triggerDownload: Boolean) {
        val st = _uiState.value
        if (st.originalWaypoints.size < 2) {
            _uiState.update { it.copy(statsSubText = "Load at least 2 stops first (or tap Sample).", statsSubIsError = true) }
            return
        }
        val prevScore = st.auditResult?.score
        val prevD = GpxMathAndRouting.pathDistance(st.waypoints)
        val prevS = GpxMathAndRouting.pathTimeSummary(st.waypoints, st.travelSpeed.kmh)
        val maxW = st.maxWaitMin
        val minT = getMinStopsTarget()
        val prune = st.pruneSpikes
        val pin = getStartPin()

        viewModelScope.launch {
            _uiState.update { it.copy(isOptimizing = true) }
            val outcome = withContext(Dispatchers.Default) {
                val ded = GpxMathAndRouting.deduplicate(st.originalWaypoints, 15.0)
                val dups = st.originalWaypoints.size - ded.size
                val res = GpxMathAndRouting.buildOptimizedList(st.originalWaypoints, maxW, minT, prune, pin, dedupFirst = true)
                if (res.size < 2) {
                    null
                } else {
                    val keptIds = res.mapTo(HashSet()) { it.id }
                    val removed = st.originalWaypoints.filter { it.id !in keptIds }
                    val cut = max(0, ded.size - res.size)
                    val newD = GpxMathAndRouting.pathDistance(res)
                    val newS = GpxMathAndRouting.pathTimeSummary(res, st.travelSpeed.kmh)
                    var bridged = 0
                    for (i in 1 until res.size) {
                        val d = GpxMathAndRouting.haversine(res[i - 1].lat, res[i - 1].lon, res[i].lat, res[i].lon)
                        if (GpxMathAndRouting.estimateCooldownExact(d) > maxW + 0.02) bridged++
                    }
                    val audit = GpxMathAndRouting.runAudit(res, maxW, minT, prune, pin, st.travelSpeed.kmh, skipHeavy = true)
                    val stats = GpxMathAndRouting.computeRouteStats(res, st.originalWaypoints.size, maxW, st.travelSpeed.kmh)
                    val gpx = GpxMathAndRouting.buildGpxString(res, st.exportMode, st.renameStops)
                    val delta = OptimizationDelta(
                        prevScore = prevScore,
                        newScore = audit.score,
                        keptCount = res.size,
                        totalCount = st.originalWaypoints.size,
                        dupCount = dups,
                        cutCount = cut,
                        savedKm = max(0.0, prevD - newD),
                        savedWaitMin = max(0.0, prevS.waitMin - newS.waitMin),
                        bridgedOverCount = bridged,
                        maxWaitMin = maxW,
                        minStopsTarget = minT
                    )
                    Triple(res, removed, Triple(audit, stats, Pair(delta, gpx)))
                }
            }

            if (outcome == null) {
                _uiState.update {
                    it.copy(
                        isOptimizing = false,
                        statsSubText = "Threshold ${GpxMathAndRouting.formatWait(maxW)} is too tight — fewer than 2 stops fit.",
                        statsSubIsError = true
                    )
                }
                return@launch
            }

            val (res, removed, rest) = outcome
            val (audit, stats, deltaAndGpx) = rest
            val (delta, gpx) = deltaAndGpx

            _uiState.update {
                it.copy(
                    waypoints = res,
                    removedWaypoints = removed,
                    tappedWaypoint = null,
                    tappedStopIndex = -1,
                    lastActionMode = ActionMode.IMPROVE,
                    auditResult = audit,
                    stats = stats,
                    deltaBanner = delta,
                    exportBoxText = gpx,
                    statsSubText = "Source: ${st.loadedSourceTag.ifEmpty { "stops" }} · Cut: ${removed.size} · Tap dot to set Start.",
                    statsSubIsError = false,
                    isOptimizing = false
                )
            }
            if (triggerDownload) {
                _events.emit(UiEvent.TriggerSaveGpx(_uiState.value.currentExportFilename, gpx))
            }
        }
    }

    fun reAuditNow() {
        scheduleAudit(skipHeavy = false)
    }

    private fun scheduleAudit(skipHeavy: Boolean) {
        val st = _uiState.value
        if (st.waypoints.size < 2) return
        val wps = st.waypoints
        val maxW = st.maxWaitMin
        val minT = getMinStopsTarget()
        val prune = st.pruneSpikes
        val pin = getStartPin()
        val speed = st.travelSpeed.kmh
        auditJob?.cancel()
        auditJob = viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                GpxMathAndRouting.runAudit(wps, maxW, minT, prune, pin, speed, skipHeavy)
            }
            _uiState.update { it.copy(auditResult = res) }
        }
    }

    // --- Export & Share ---

    fun downloadCurrentGpx() {
        val st = _uiState.value
        if (st.waypoints.isEmpty()) {
            _uiState.update { it.copy(statsSubText = "Load at least 1 stop first (or tap Sample).", statsSubIsError = true) }
            return
        }
        val gpx = GpxMathAndRouting.buildGpxString(st.waypoints, st.exportMode, st.renameStops)
        _uiState.update { it.copy(exportBoxText = gpx) }
        viewModelScope.launch {
            _events.emit(UiEvent.TriggerSaveGpx(st.currentExportFilename, gpx))
        }
    }

    fun shareCurrentGpx() {
        val st = _uiState.value
        if (st.waypoints.isEmpty()) {
            _uiState.update { it.copy(statsSubText = "Load at least 1 stop first (or tap Sample).", statsSubIsError = true) }
            return
        }
        val gpx = GpxMathAndRouting.buildGpxString(st.waypoints, st.exportMode, st.renameStops)
        _uiState.update { it.copy(exportBoxText = gpx) }
        viewModelScope.launch {
            _events.emit(UiEvent.TriggerShareGpx(st.currentExportFilename, gpx))
        }
    }

    fun copyExportGpx() {
        val text = _uiState.value.exportBoxText ?: run {
            val st = _uiState.value
            if (st.waypoints.isEmpty()) return
            GpxMathAndRouting.buildGpxString(st.waypoints, st.exportMode, st.renameStops)
        }
        viewModelScope.launch {
            _events.emit(UiEvent.CopyText(text, "GPX copied to clipboard!"))
        }
    }

    // --- Town & Feed Maker ---

    fun updateOsmCityInput(v: String) = _uiState.update { it.copy(osmCityInput = v) }
    fun updateOsmRadiusKm(v: String) = _uiState.update { it.copy(osmRadiusKmText = v) }
    fun updateFeedUrlInput(v: String) = _uiState.update { it.copy(feedUrlInput = v) }
    fun updateFeedRawInput(v: String) = _uiState.update { it.copy(feedRawInput = v) }
    fun updateFeedKeywordFilter(v: String) = _uiState.update { it.copy(feedKeywordFilter = v) }
    fun updateFeedMaxStops(v: String) = _uiState.update { it.copy(feedMaxStopsText = v) }
    fun updateFeedRegionMode(m: RegionMode) = _uiState.update { it.copy(feedRegionMode = m) }
    fun updateFeedCenterCoord(v: String) = _uiState.update { it.copy(feedCenterCoordInput = v) }
    fun updateFeedRadiusKm(v: String) = _uiState.update { it.copy(feedRadiusKmText = v) }
    fun updateFeedAutoOptimize(v: Boolean) = _uiState.update { it.copy(feedAutoOptimize = v) }
    fun updateFeedKeepLabels(v: Boolean) = _uiState.update { it.copy(feedKeepLabels = v) }

    fun loadSampleFeed() {
        _uiState.update {
            it.copy(
                feedRawInput = GpxAndFeedParsers.SAMPLE_FEED_TEXT,
                feedLabelSlug = "sample_feed",
                feedStatus = StatusBanner(true, "Loaded sample mixed-city feed. Tap Preview Feed or Build & Open Map!")
            )
        }
    }

    fun importFeedFileFromUri(uri: Uri, displayName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(feedFileLabel = displayName, feedStatus = StatusBanner(true, "Reading $displayName...")) }
            val text = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
            if (text == null) {
                _uiState.update { it.copy(feedStatus = StatusBanner(false, "Could not read $displayName.")) }
            } else {
                _uiState.update {
                    it.copy(
                        feedRawInput = text,
                        feedStatus = StatusBanner(true, "Loaded $displayName. Tap Preview Feed or Build & Open Map.")
                    )
                }
            }
        }
    }

    fun openFeedUrlInBrowser() {
        val raw = _uiState.value.feedUrlInput.trim()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(feedStatus = StatusBanner(false, "Enter a URL first.")) }
            return
        }
        val url = if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            "https://$raw"
        } else raw
        viewModelScope.launch {
            _events.emit(UiEvent.OpenUrl(url))
        }
    }

    fun fetchFeedUrl() {
        val raw = _uiState.value.feedUrlInput.trim()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(feedStatus = StatusBanner(false, "Enter a URL first.")) }
            return
        }
        val url = if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            "https://$raw"
        } else raw

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    feedUrlInput = url,
                    isFeedBusy = true,
                    feedStatus = StatusBanner(true, "Fetching $url...")
                )
            }
            try {
                val text = geoRepo.fetchText(url)
                if (Regex("""<html|<!doctype html""", RegexOption.IGNORE_CASE).containsMatchIn(text.take(4000))) {
                    _uiState.update {
                        it.copy(
                            isFeedBusy = false,
                            feedStatus = StatusBanner(false, "Loaded webpage HTML, but it has 0 raw coordinates. Tap Open to copy/export from the site and paste below.")
                        )
                    }
                    return@launch
                }
                val parsed = withContext(Dispatchers.Default) { GpxAndFeedParsers.parseFeedText(text) }
                if (parsed.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            isFeedBusy = false,
                            feedRawInput = text,
                            feedStatus = StatusBanner(true, "Fetched — found ${parsed.size} stops! Tap Preview or Build & Open Map.")
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isFeedBusy = false,
                            feedRawInput = text,
                            feedStatus = StatusBanner(false, "Fetched (${text.length} chars), but found no coordinates.")
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isFeedBusy = false,
                        feedStatus = StatusBanner(false, "Could not fetch (${e.message ?: "Network error"}). Tap Open to copy from the site.")
                    )
                }
            }
        }
    }

    fun autoBuildCityGpx(sendToOpt: Boolean) {
        val q = _uiState.value.osmCityInput.trim()
        if (q.isEmpty()) {
            _uiState.update { it.copy(feedStatus = StatusBanner(false, "Enter a town/city name (e.g. Galway, Dublin) or Lat,Lon first.")) }
            return
        }
        var radKm = (_uiState.value.osmRadiusKmText.toDoubleOrNull() ?: 2.5).coerceIn(0.5, 10.0)
        val minT = getMinStopsTarget()

        viewModelScope.launch {
            _uiState.update { it.copy(isFeedBusy = true) }
            try {
                val direct = GpxAndFeedParsers.parseLocationQuery(q)
                val center: LatLon
                val place: String
                if (direct != null) {
                    center = direct
                    place = String.format(Locale.US, "%.3f,%.3f", direct.lat, direct.lon)
                } else {
                    _uiState.update { it.copy(feedStatus = StatusBanner(true, "Looking up $q...")) }
                    val geo = geoRepo.geocodePlace(q)
                    center = geo.center
                    place = geo.displayPlace
                }

                _uiState.update { it.copy(feedStatus = StatusBanner(true, "Pulling landmarks within $radKm km of $place...")) }
                var uniq = geoRepo.queryOverpassPois(center.lat, center.lon, radKm)
                if (minT > 0 && uniq.size < minT && radKm < 7.0) {
                    val exp = ((radKm * 1.9) * 10.0).toInt() / 10.0
                    val clampedExp = exp.coerceAtMost(10.0)
                    _uiState.update {
                        it.copy(feedStatus = StatusBanner(true, "Found ${uniq.size} stops at $radKm km — expanding to $clampedExp km to hit $minT+ stops..."))
                    }
                    uniq = geoRepo.queryOverpassPois(center.lat, center.lon, clampedExp)
                    radKm = clampedExp
                }
                if (uniq.isEmpty()) {
                    _uiState.update {
                        it.copy(isFeedBusy = false, feedStatus = StatusBanner(false, "No landmarks found within $radKm km of $place."))
                    }
                    return@launch
                }

                val formattedFeed = uniq.joinToString("\n") { p ->
                    String.format(Locale.US, "%s | %.6f, %.6f", p.origName.ifEmpty { p.name }, p.lat, p.lon)
                }
                val startPinStr = String.format(Locale.US, "%.6f, %.6f", center.lat, center.lon)
                val slugBase = place.split(',').firstOrNull()?.lowercase(Locale.US)
                    ?.replace(Regex("""[^a-z0-9]+"""), "_")?.trim('_').orEmpty().ifEmpty { "city" }

                _uiState.update {
                    it.copy(
                        feedRawInput = formattedFeed,
                        startCoordInput = startPinStr,
                        feedLabelSlug = "${slugBase}_route",
                        feedStatus = StatusBanner(true, "Found ${uniq.size} landmarks around $place!")
                    )
                }
                buildFeedRouteInternal(sendToOpt = sendToOpt)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isFeedBusy = false,
                        feedStatus = StatusBanner(false, "Online lookup failed (${e.message ?: "Network error"}). Check Wi-Fi and try again.")
                    )
                }
            }
        }
    }

    fun buildFeedRoute(sendToOpt: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isFeedBusy = true) }
            buildFeedRouteInternal(sendToOpt = sendToOpt)
        }
    }

    private suspend fun buildFeedRouteInternal(sendToOpt: Boolean) {
        val st = _uiState.value
        val raw = st.feedRawInput.trim()
        if (raw.isEmpty()) {
            _uiState.update {
                it.copy(isFeedBusy = false, feedStatus = StatusBanner(false, "Enter a town above, paste a feed, or tap Sample."))
            }
            return
        }

        val pin = getStartPin()
        val maxWait = st.maxWaitMin
        val minStops = getMinStopsTarget()
        val prune = st.pruneSpikes
        val speedKmh = st.travelSpeed.kmh
        val kwRaw = st.feedKeywordFilter.trim()
        val rm = st.feedRegionMode
        val centerRaw = st.feedCenterCoordInput
        val radKm = st.feedRadiusKmText.toDoubleOrNull() ?: 15.0
        val maxStops = st.feedMaxStopsText.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val keepLabels = st.feedKeepLabels
        val autoOpt = st.feedAutoOptimize

        val result = withContext(Dispatchers.Default) {
            val all = GpxAndFeedParsers.parseFeedText(raw)
            if (all.isEmpty()) {
                return@withContext FeedBuildOutcome.Error("Could not find any GPS coordinates in that feed.")
            }
            var filt = all
            if (kwRaw.isNotEmpty()) {
                val kws = kwRaw.split(',').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
                if (kws.isNotEmpty()) {
                    filt = all.filter { p ->
                        val hay = "${p.origName} ${p.rawText}".lowercase(Locale.US)
                        kws.any { k -> hay.contains(k) }
                    }
                }
            }
            if (filt.isEmpty()) {
                return@withContext FeedBuildOutcome.Error("Found ${all.size} coords, but 0 matched \"$kwRaw\".")
            }

            var work = GpxMathAndRouting.deduplicate(filt, 15.0).mapIndexed { i, p -> p.copy(id = i) }
            var rNote = "All regions"
            if (rm == RegionMode.HOTSPOT && work.size > 1) {
                val clusters = GpxMathAndRouting.buildClusters(work, 15.0)
                if (clusters.isNotEmpty()) {
                    work = clusters[0]
                    rNote = if (clusters.size > 1) {
                        "Densest area (${work.size} of ${filt.size} across ${clusters.size} regions)"
                    } else {
                        "Single area (${work.size} stops)"
                    }
                }
            } else if (rm == RegionMode.RADIUS) {
                val c = GpxAndFeedParsers.parseLocationQuery(centerRaw) ?: pin
                ?: return@withContext FeedBuildOutcome.Error("Enter a valid Center Lat, Lon for Radius mode.")
                work = work.filter { p -> GpxMathAndRouting.haversine(c.lat, c.lon, p.lat, p.lon) <= radKm }
                rNote = "Within $radKm km (${work.size} stops)"
                if (work.isEmpty()) {
                    return@withContext FeedBuildOutcome.Error("No stops found within $radKm km of center.")
                }
            }

            if (maxStops > 0 && work.size > maxStops) {
                val cLat = pin?.lat ?: (work.sumOf { it.lat } / work.size)
                val cLon = pin?.lon ?: (work.sumOf { it.lon } / work.size)
                work = work.map { p -> p to GpxMathAndRouting.haversine(cLat, cLon, p.lat, p.lon) }
                    .sortedBy { it.second }
                    .take(maxStops)
                    .mapIndexed { i, x -> x.first.copy(id = i) }
            }

            var built = work.mapIndexed { i, p ->
                p.copy(
                    id = i,
                    origName = if (keepLabels) p.origName else "",
                    name = if (keepLabels && p.origName.isNotEmpty()) p.origName else "WP$i"
                )
            }
            if (autoOpt && built.size >= 2) {
                val o = GpxMathAndRouting.buildOptimizedList(built, maxWait, minStops, prune, pin, dedupFirst = false)
                built = if (o.size >= 2) o else GpxMathAndRouting.orderByCloseness(built, pin)
            }
            val dk = GpxMathAndRouting.pathDistance(built)
            val sum = GpxMathAndRouting.pathTimeSummary(built, speedKmh)
            FeedBuildOutcome.Success(built, all.size, rNote, dk, sum.runMin, sum.waitMin)
        }

        when (result) {
            is FeedBuildOutcome.Error -> {
                _uiState.update { it.copy(isFeedBusy = false, feedStatus = StatusBanner(false, result.message)) }
            }
            is FeedBuildOutcome.Success -> {
                _uiState.update {
                    it.copy(
                        isFeedBusy = false,
                        feedBuiltStops = result.stops,
                        feedTotalRawCount = result.totalRaw,
                        feedRegionNote = result.regionNote,
                        feedDistanceKm = result.distanceKm,
                        feedRunMin = result.runMin,
                        feedWaitMin = result.waitMin,
                        feedStatus = StatusBanner(true, "Built route: ${result.stops.size} stops from ${result.totalRaw} feed entries!")
                    )
                }
                if (sendToOpt) {
                    sendFeedToOptimizer()
                }
            }
        }
    }

    fun sendFeedToOptimizer() {
        val st = _uiState.value
        if (st.feedBuiltStops.isEmpty()) {
            _uiState.update { it.copy(feedStatus = StatusBanner(false, "Build a feed route first.")) }
            return
        }
        val rename = !st.feedKeepLabels
        val fname = "${st.feedLabelSlug.ifEmpty { "route" }}_${st.feedBuiltStops.size}stops.gpx"
        _uiState.update {
            it.copy(
                renameStops = rename,
                currentExportFilename = fname,
                activeTab = MainTab.OPTIMIZER
            )
        }
        loadWaypointsIntoOptimizer(st.feedBuiltStops, st.feedLabelSlug.ifEmpty { "feed_route" }, "town/feed", skipAudit = true)
        val gpx = GpxMathAndRouting.buildGpxString(st.feedBuiltStops, _uiState.value.exportMode, rename)
        _uiState.update { it.copy(exportBoxText = gpx) }
        if (st.feedBuiltStops.size >= 2) {
            scheduleAudit(skipHeavy = true)
        }
    }

    fun downloadFeedGpx() {
        val st = _uiState.value
        if (st.feedBuiltStops.isEmpty()) {
            _uiState.update { it.copy(feedStatus = StatusBanner(false, "Build a feed route first.")) }
            return
        }
        val rename = !st.feedKeepLabels
        val fname = "${st.feedLabelSlug.ifEmpty { "route" }}_${st.feedBuiltStops.size}stops.gpx"
        _uiState.update {
            it.copy(
                renameStops = rename,
                currentExportFilename = fname
            )
        }
        loadWaypointsIntoOptimizer(st.feedBuiltStops, st.feedLabelSlug.ifEmpty { "feed_route" }, "town/feed", skipAudit = true)
        val gpx = GpxMathAndRouting.buildGpxString(st.feedBuiltStops, _uiState.value.exportMode, rename)
        _uiState.update { it.copy(exportBoxText = gpx) }
        if (st.feedBuiltStops.size >= 2) {
            scheduleAudit(skipHeavy = true)
        }
        viewModelScope.launch {
            _events.emit(UiEvent.TriggerSaveGpx(fname, gpx))
        }
    }

    private sealed interface FeedBuildOutcome {
        data class Error(val message: String) : FeedBuildOutcome
        data class Success(
            val stops: List<Waypoint>,
            val totalRaw: Int,
            val regionNote: String,
            val distanceKm: Double,
            val runMin: Double,
            val waitMin: Double
        ) : FeedBuildOutcome
    }
}
