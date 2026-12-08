package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.GpxMathAndRouting
import com.example.model.RegionMode
import com.example.ui.OptimizerUiState
import com.example.ui.RouteOptimizerViewModel
import com.example.ui.components.CardHeaderRow
import com.example.ui.components.CompactButton
import com.example.ui.components.CompactDarkInput
import com.example.ui.components.DashedFileDropButton
import com.example.ui.components.FieldLabel
import com.example.ui.components.HtmlCard
import com.example.ui.components.StatusBannerView
import com.example.ui.theme.LocalRouteColors
import java.util.Locale

@Composable
fun TownFeedScreen(
    state: OptimizerUiState,
    hasWallpaper: Boolean,
    viewModel: RouteOptimizerViewModel,
    onPickFeedFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val routeColors = LocalRouteColors.current
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Unified single card matching #pageFeed in GpxOptimizer.html
        HtmlCard(hasWallpaper = hasWallpaper) {
            // 1-Tap Town / City Auto-GPX Hero Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x1410B981)) // rgba(16,185,129,.08)
                    .border(1.dp, Color(0x5910B981), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text(
                        text = "🌍 1-TAP TOWN / CITY AUTO-GPX",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFF4ADE80)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Enter any town, city, Lat/Lon, or PogoMap link. Fetches parks, monuments, churches, murals, fountains & playgrounds, auto-expands radius if needed for your Min Stops target, and optimizes it.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactDarkInput(
                            value = state.osmCityInput,
                            onValueChange = { viewModel.updateOsmCityInput(it) },
                            placeholder = "e.g. Galway, Dublin, Cork, or pogomap link",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("osm_city_input")
                        )
                        CompactDarkInput(
                            value = state.osmRadiusKmText,
                            onValueChange = { viewModel.updateOsmRadiusKm(it) },
                            placeholder = "2.5",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .width(78.dp)
                                .testTag("osm_radius_input")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactButton(
                            text = "Auto-Build City GPX",
                            onClick = { viewModel.autoBuildCityGpx(sendToOpt = true) },
                            enabled = !state.isFeedBusy,
                            containerColor = Color(0xFF059669),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auto_build_city_button")
                        )
                        CompactButton(
                            text = "Preview",
                            onClick = { viewModel.autoBuildCityGpx(sendToOpt = false) },
                            enabled = !state.isFeedBusy,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = Color(0xFFE2E8F0),
                            borderColor = MaterialTheme.colorScheme.outline,
                            modifier = Modifier
                                .width(105.dp)
                                .testTag("preview_city_button")
                        )
                    }
                }
            }

            if (state.isFeedBusy) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.feedStatus != null) {
                Spacer(modifier = Modifier.height(8.dp))
                StatusBannerView(banner = state.feedStatus)
            }

            Spacer(modifier = Modifier.height(12.dp))
            CardHeaderRow(title = "⚡ Build From Custom Feed / Text")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDarkInput(
                    value = state.feedUrlInput,
                    onValueChange = { viewModel.updateFeedUrlInput(it) },
                    placeholder = "https://example.com/feed.json or raw link",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("feed_url_input")
                )
                CompactButton(
                    text = "Fetch",
                    onClick = { viewModel.fetchFeedUrl() },
                    enabled = !state.isFeedBusy,
                    modifier = Modifier
                        .width(78.dp)
                        .testTag("fetch_feed_button")
                )
                CompactButton(
                    text = "Open",
                    onClick = { viewModel.openFeedUrlInBrowser() },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color(0xFFE2E8F0),
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .width(66.dp)
                        .testTag("open_feed_url_button")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DashedFileDropButton(
                    text = if (state.feedFileLabel.isNotEmpty()) "📄 ${state.feedFileLabel}" else "📄 Choose Feed File (.txt/.json)",
                    onClick = onPickFeedFile,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("choose_feed_file_button")
                )
                CompactButton(
                    text = "Sample",
                    onClick = { viewModel.loadSampleFeed() },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color(0xFFE2E8F0),
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .width(100.dp)
                        .testTag("load_sample_feed_button")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            CompactDarkInput(
                value = state.feedRawInput,
                onValueChange = { viewModel.updateFeedRawInput(it) },
                placeholder = "Paste PokeXperience coords, Discord quest feeds, Google Maps links, or JSON here...",
                singleLine = false,
                minLines = 4,
                maxLines = 6,
                monospace = true,
                trailingContent = {
                    Text(
                        text = "📋",
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clickable {
                                val clip = clipboard.getText()?.text
                                if (!clip.isNullOrBlank()) viewModel.updateFeedRawInput(clip)
                            }
                            .padding(2.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feed_raw_input")
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FieldLabel("Keyword Filter (Optional)")
                    CompactDarkInput(
                        value = state.feedKeywordFilter,
                        onValueChange = { viewModel.updateFeedKeywordFilter(it) },
                        placeholder = "e.g. spinda, candy, 100%"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    FieldLabel("Max Stops (0 = All)")
                    CompactDarkInput(
                        value = state.feedMaxStopsText,
                        onValueChange = { viewModel.updateFeedMaxStops(it) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            FieldLabel("Region Grouping")
            CompactDropdownSelector(
                selectedLabel = state.feedRegionMode.label,
                items = RegionMode.entries.map { it to it.label },
                onSelect = { viewModel.updateFeedRegionMode(it) }
            )

            AnimatedVisibility(visible = state.feedRegionMode == RegionMode.RADIUS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        FieldLabel("Center Lat, Lon")
                        CompactDarkInput(
                            value = state.feedCenterCoordInput,
                            onValueChange = { viewModel.updateFeedCenterCoord(it) },
                            placeholder = "53.3498, -6.2603"
                        )
                    }
                    Column(modifier = Modifier.width(95.dp)) {
                        FieldLabel("Radius (km)")
                        CompactDarkInput(
                            value = state.feedRadiusKmText,
                            onValueChange = { viewModel.updateFeedRadiusKm(it) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            CompactCheckboxRow(
                checked = state.feedAutoOptimize,
                label = "Auto-order by closeness & apply Max Wait / Min Stops rules",
                onCheckedChange = { viewModel.updateFeedAutoOptimize(it) }
            )
            CompactCheckboxRow(
                checked = state.feedKeepLabels,
                label = "Keep landmark/reward names in GPX <name> tags",
                onCheckedChange = { viewModel.updateFeedKeepLabels(it) }
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactButton(
                    text = "Preview Feed",
                    onClick = { viewModel.buildFeedRoute(sendToOpt = false) },
                    enabled = !state.isFeedBusy,
                    containerColor = routeColors.violetAction,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_feed_button")
                )
                CompactButton(
                    text = "Build & Open Map →",
                    onClick = { viewModel.buildFeedRoute(sendToOpt = true) },
                    enabled = !state.isFeedBusy,
                    containerColor = routeColors.amberAction,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("build_open_map_button")
                )
            }

            // Feed Preview Wrap inside same card just like HTML
            AnimatedVisibility(visible = state.feedBuiltStops.isNotEmpty()) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Ready: ${state.feedBuiltStops.size} stops · ${state.feedRegionNote}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF93C5FD)
                            )
                            Text(
                                text = "Distance: ${String.format(Locale.US, "%.2f", state.feedDistanceKm)} km · Est. Run: ~${GpxMathAndRouting.formatWait(state.feedRunMin)} (CD: ~${GpxMathAndRouting.formatWait(state.feedWaitMin)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF93C5FD)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            state.feedBuiltStops.take(25).forEachIndexed { idx, p ->
                                Text(
                                    text = "#${idx + 1} ${p.origName.ifEmpty { p.name }} — ${String.format(Locale.US, "%.5f, %.5f", p.lat, p.lon)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                            if (state.feedBuiltStops.size > 25) {
                                Text(
                                    text = "...and ${state.feedBuiltStops.size - 25} more stops",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactButton(
                            text = "Download .GPX",
                            onClick = { viewModel.downloadFeedGpx() },
                            containerColor = Color(0xFF059669),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_feed_gpx_button")
                        )
                        CompactButton(
                            text = "Open on Map →",
                            onClick = { viewModel.sendFeedToOptimizer() },
                            containerColor = routeColors.tealAction,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_feed_on_map_button")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.osm_attribution),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
