package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GpxAndFeedParsers
import com.example.domain.GpxMathAndRouting
import com.example.model.AuditSeverity
import com.example.model.ExportMode
import com.example.model.TravelSpeedOption
import com.example.ui.OptimizerUiState
import com.example.ui.RouteOptimizerViewModel
import com.example.ui.components.CardHeaderRow
import com.example.ui.components.CompactButton
import com.example.ui.components.CompactDarkInput
import com.example.ui.components.DashedFileDropButton
import com.example.ui.components.FieldLabel
import com.example.ui.components.HtmlCard
import com.example.ui.components.RouteMapCanvas
import com.example.ui.components.StatusBannerView
import com.example.ui.theme.LocalRouteColors
import java.util.Locale
import kotlin.math.abs

@Composable
fun OptimizerScreen(
    state: OptimizerUiState,
    hasWallpaper: Boolean,
    viewModel: RouteOptimizerViewModel,
    onPickGpxFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val routeColors = LocalRouteColors.current
    val clipboard = LocalClipboardManager.current
    var showAdvancedSettings by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Import Route Card
        HtmlCard(hasWallpaper = hasWallpaper) {
            CardHeaderRow(title = "1. Import Route", trailing = "GPX / TXT / Coords")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DashedFileDropButton(
                    text = if (state.chosenFileName.isNotEmpty()) "📁 ${state.chosenFileName}" else "📁 Choose GPX / TXT File",
                    onClick = onPickGpxFile,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("choose_gpx_file_button")
                )
                CompactButton(
                    text = "Sample",
                    onClick = { viewModel.loadSampleRoute() },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color(0xFFE2E8F0),
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .width(100.dp)
                        .testTag("load_sample_button")
                )
            }

            if (state.uploadStatus != null) {
                Spacer(modifier = Modifier.height(8.dp))
                StatusBannerView(banner = state.uploadStatus)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                CompactDarkInput(
                    value = state.pasteInput,
                    onValueChange = { viewModel.updatePasteInput(it) },
                    placeholder = "Or paste GPX XML / lat,lon lines here...",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    monospace = true,
                    trailingContent = {
                        Text(
                            text = "📋",
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clickable {
                                    val clip = clipboard.getText()?.text
                                    if (!clip.isNullOrBlank()) {
                                        viewModel.onPasteAction(clip)
                                    }
                                }
                                .padding(2.dp)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("paste_route_input")
                )
                CompactButton(
                    text = "Load",
                    onClick = { viewModel.loadPasted() },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color(0xFFE2E8F0),
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .width(85.dp)
                        .heightIn(min = 54.dp)
                        .testTag("load_pasted_button")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            CompactCheckboxRow(
                checked = state.autoOptOnPaste,
                label = "Auto-optimize immediately when pasting",
                onCheckedChange = { viewModel.toggleAutoOptOnPaste(it) }
            )
        }

        // 2. Max Cooldown Between Stops Card
        HtmlCard(hasWallpaper = hasWallpaper) {
            val kmLimit = GpxMathAndRouting.cooldownToMaxKm(state.maxWaitMin)
            val kmHint = if (kmLimit.isInfinite()) "No limit" else "~${String.format(Locale.US, "%.1f", kmLimit)} km"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2. Max Cooldown Between Stops",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = Color(0xFFE2E8F0)
                )
                Text(
                    text = "${GpxMathAndRouting.formatWait(state.maxWaitMin)} CD ($kmHint)",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                    color = Color(0xFF60A5FA)
                )
            }

            Slider(
                value = state.maxWaitMin.toFloat().coerceIn(0f, 15f),
                onValueChange = { viewModel.onMaxWaitSliderChange(it.toDouble()) },
                onValueChangeFinished = { viewModel.onMaxWaitSliderFinished() },
                valueRange = 0f..15f,
                steps = 29,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.testTag("max_wait_slider")
            )

            // Quick chips
            val presets = listOf(
                0.0 to "0s (≤200m)",
                1.0 to "1m (~2km)",
                2.0 to "2m (~5km)",
                4.0 to "4m (~6.6km)"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { (waitVal, label) ->
                    val active = abs(state.maxWaitMin - waitVal) < 0.05
                    Surface(
                        onClick = { viewModel.setQuickWait(waitVal) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) Color(0x383B82F6) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chip_wait_${waitVal.toInt()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 3.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = if (active) Color(0xFF93C5FD) else Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (state.isOptimizing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactButton(
                    text = "⚡ Improve & Download",
                    onClick = { viewModel.improveNow() },
                    enabled = !state.isOptimizing,
                    containerColor = routeColors.amberAction,
                    contentColor = Color.White,
                    modifier = Modifier
                        .weight(1.45f)
                        .testTag("improve_download_button")
                )
                CompactButton(
                    text = "Sort All",
                    onClick = { viewModel.sortOnly() },
                    enabled = !state.isOptimizing,
                    containerColor = routeColors.violetAction,
                    contentColor = Color.White,
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("sort_all_button")
                )
                CompactButton(
                    text = "Reset",
                    onClick = { viewModel.resetStops() },
                    enabled = !state.isOptimizing,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color(0xFFE2E8F0),
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .width(72.dp)
                        .testTag("reset_stops_button")
                )
            }
        }

        // 3. 2x2 Stat Grid + Sub-status bar
        val hasStops = state.stats.keptCount > 0 || state.stats.originalCount > 0
        val speedLbl = if (state.travelSpeed == TravelSpeedOption.TELEPORT) "Teleport" else "${state.travelSpeed.kmh.toInt()} km/h"
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HtmlStatTile(
                    label = "Stops Kept",
                    value = if (hasStops) "${state.stats.keptCount} / ${state.stats.originalCount}" else "-- / --",
                    hasWallpaper = hasWallpaper,
                    modifier = Modifier.weight(1f)
                )
                HtmlStatTile(
                    label = "Route Distance",
                    value = if (hasStops) "${String.format(Locale.US, "%.2f", state.stats.distanceKm)} km" else "-- km",
                    hasWallpaper = hasWallpaper,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HtmlStatTile(
                    label = "Est. Run ($speedLbl)",
                    value = if (hasStops) {
                        "~${GpxMathAndRouting.formatWait(state.stats.runMin)} (CD ~${GpxMathAndRouting.formatWait(state.stats.waitMin)})"
                    } else "--",
                    hasWallpaper = hasWallpaper,
                    modifier = Modifier.weight(1f)
                )
                HtmlStatTile(
                    label = "Longest Hop",
                    value = if (hasStops) {
                        if (state.stats.overCount > 0) {
                            "~${GpxMathAndRouting.formatWait(state.stats.maxWaitSeenMin)} (${state.stats.overCount} over)"
                        } else {
                            "~${GpxMathAndRouting.formatWait(state.stats.maxWaitSeenMin)} (${String.format(Locale.US, "%.2f", state.stats.maxHopKm)} km)"
                        }
                    } else "--",
                    isAlert = state.stats.overCount > 0,
                    hasWallpaper = hasWallpaper,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (hasWallpaper) Color(0xD10F1520) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            val legendSuffix = if (state.waypoints.isNotEmpty()) " Legend: 🟡 Start · 🟠 End · 🔵 Pin · × Cut" else ""
            Text(
                text = "${state.statsSubText}$legendSuffix",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = if (state.statsSubIsError) routeColors.cutMark else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            )
        }

        // Tapped Stop Bar
        AnimatedVisibility(visible = state.tappedWaypoint != null) {
            val tapped = state.tappedWaypoint
            if (tapped != null) {
                val lbl = tapped.origName.ifEmpty { tapped.name.ifEmpty { "Stop #${state.tappedStopIndex + 1}" } }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1E293B),
                    border = BorderStroke(1.dp, Color(0xFF475569)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "#${state.tappedStopIndex + 1} ($lbl): ${String.format(Locale.US, "%.5f, %.5f", tapped.lat, tapped.lon)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.applyTappedStart() },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEAB308)),
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("set_tapped_start_button")
                        ) {
                            Text("Set as Start", color = Color(0xFF111111), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Route Map Canvas
        RouteMapCanvas(
            waypoints = state.waypoints,
            removedWaypoints = state.removedWaypoints,
            tappedWaypoint = state.tappedWaypoint,
            startPin = GpxAndFeedParsers.parseLocationQuery(state.startCoordInput),
            maxWaitMin = state.maxWaitMin,
            hasWallpaper = hasWallpaper,
            onStopTapped = { wp, idx -> viewModel.onMapDotTapped(wp, idx) }
        )

        // 4. Audit Card
        HtmlCard(hasWallpaper = hasWallpaper, padding = 14.dp) {
            val delta = state.deltaBanner
            if (delta != null) {
                val scoreProgression = if (delta.prevScore != null) "${delta.prevScore}/100 → ${delta.newScore}/100" else "Score: ${delta.newScore}/100"
                val bridgeNote = if (delta.bridgedOverCount > 0 && delta.minStopsTarget > 0) {
                    " · Bridged ${delta.bridgedOverCount}× (>${GpxMathAndRouting.formatWait(delta.maxWaitMin)}) for ${delta.minStopsTarget}+ stops"
                } else ""
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x2410B981))
                        .border(1.dp, Color(0x7310B981), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Optimized! $scoreProgression · Kept ${delta.keptCount}/${delta.totalCount} (${delta.dupCount} dups, ${delta.cutCount} cut) · Saved ${String.format(Locale.US, "%.2f", delta.savedKm)} km (~${GpxMathAndRouting.formatWait(delta.savedWaitMin)} CD)$bridgeNote",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = Color(0xFFA7F3D0)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ROUTE EFFICIENCY SCORE",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, letterSpacing = 0.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val score = state.auditResult?.score
                    val scoreColor = when {
                        score == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        score >= 85 -> routeColors.successText
                        score >= 60 -> routeColors.startStop
                        else -> routeColors.cutMark
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (score != null) "Score: $score/100" else "Score: --/100",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold),
                            color = scoreColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.width(196.dp)
                ) {
                    CompactButton(
                        text = "Download",
                        onClick = { viewModel.downloadCurrentGpx() },
                        containerColor = Color(0xFF059669),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("download_gpx_button")
                    )
                    CompactButton(
                        text = "Share/Copy",
                        onClick = { viewModel.shareCurrentGpx() },
                        containerColor = routeColors.tealAction,
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("share_gpx_button")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val tips = state.auditResult?.tips
            if (tips.isNullOrEmpty()) {
                Text(
                    text = "• Load or generate a route to see cooldown jumps and optimization tips.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                    color = Color(0xFFCBD5E1)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tips.forEach { tip ->
                        val tipColor = when (tip.severity) {
                            AuditSeverity.ERROR -> routeColors.cutMark
                            AuditSeverity.WARN -> routeColors.routeWarn
                            AuditSeverity.INFO -> Color(0xFFCBD5E1)
                        }
                        Text(
                            text = "• ${tip.text}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                            color = tipColor
                        )
                    }
                }
            }

            if (state.exportBoxText != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GPX Output (${state.waypoints.size} stops — ${state.exportMode.label}):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    CompactButton(
                        text = "Copy Text",
                        onClick = { viewModel.copyExportGpx() },
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = Color(0xFFE2E8F0),
                        borderColor = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("copy_gpx_button")
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                CompactDarkInput(
                    value = state.exportBoxText,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = false,
                    minLines = 3,
                    maxLines = 5,
                    monospace = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 120.dp)
                )
            }
        }

        // 5. Collapsible Route & Export Settings
        HtmlCard(hasWallpaper = hasWallpaper, padding = 12.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvancedSettings = !showAdvancedSettings }
                    .padding(vertical = 2.dp)
                    .testTag("advanced_settings_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "⚙️ Route & Export Settings",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                    color = Color(0xFFCBD5E1)
                )
                Text(
                    text = if (showAdvancedSettings) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = showAdvancedSettings) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FieldLabel("Custom Max Wait (min)")
                            var maxWaitText by remember(state.maxWaitMin) {
                                mutableStateOf(String.format(Locale.US, "%.1f", state.maxWaitMin))
                            }
                            CompactDarkInput(
                                value = maxWaitText,
                                onValueChange = {
                                    maxWaitText = it
                                    viewModel.onMaxWaitTextChange(it)
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            FieldLabel("Min Stops Target (0 = No min)")
                            CompactDarkInput(
                                value = state.minStopsTargetText,
                                onValueChange = { viewModel.onMinStopsChange(it) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FieldLabel("Run Time Speed")
                            CompactDropdownSelector(
                                selectedLabel = state.travelSpeed.label,
                                items = TravelSpeedOption.entries.map { it to it.label },
                                onSelect = { viewModel.onTravelSpeedChange(it) }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            FieldLabel("GPX Format")
                            CompactDropdownSelector(
                                selectedLabel = state.exportMode.label,
                                items = ExportMode.entries.map { it to it.label },
                                onSelect = { viewModel.onExportModeChange(it) }
                            )
                        }
                    }

                    Column {
                        FieldLabel("Start Near Lat, Lon (or Tap Dot on Map)")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactDarkInput(
                                value = state.startCoordInput,
                                onValueChange = { viewModel.onStartCoordInputChange(it) },
                                placeholder = "e.g. 53.3498, -6.2603",
                                modifier = Modifier.weight(1f)
                            )
                            CompactButton(
                                text = "Clear",
                                onClick = { viewModel.clearStartPin() },
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = Color(0xFFE2E8F0),
                                borderColor = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.width(85.dp)
                            )
                        }
                    }

                    CompactCheckboxRow(
                        checked = state.pruneSpikes,
                        label = "Trim tiny isolated spikes (unless needed for Min Stops)",
                        onCheckedChange = { viewModel.onPruneSpikesChange(it) }
                    )
                    CompactCheckboxRow(
                        checked = state.renameStops,
                        label = "Rename exported stops sequentially (WP0, WP1...)",
                        onCheckedChange = { viewModel.onRenameStopsChange(it) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactButton(
                            text = "Apply Filter Only",
                            onClick = { viewModel.trimAndSort() },
                            modifier = Modifier.weight(1f)
                        )
                        CompactButton(
                            text = "Re-Audit",
                            onClick = { viewModel.reAuditNow() },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = Color(0xFFE2E8F0),
                            borderColor = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun <T> CompactDropdownSelector(
    selectedLabel: String,
    items: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedLabel,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "▾",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun CompactCheckboxRow(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
            color = Color(0xFFCBD5E1)
        )
    }
}

@Composable
private fun HtmlStatTile(
    label: String,
    value: String,
    hasWallpaper: Boolean,
    modifier: Modifier = Modifier,
    isAlert: Boolean = false
) {
    val routeColors = LocalRouteColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (hasWallpaper) Color(0xD10F1520) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, letterSpacing = 0.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold),
                color = if (isAlert) routeColors.cutMark else Color(0xFFF8FAFC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
