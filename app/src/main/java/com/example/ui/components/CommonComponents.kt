package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.GpxMathAndRouting
import com.example.model.LatLon
import com.example.model.StatusBanner
import com.example.model.Waypoint
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalRouteColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HtmlCard(
    hasWallpaper: Boolean,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val containerColor = if (hasWallpaper) {
        Color(0xD10F1520) // rgba(15,21,32,.82)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor ?: MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content
        )
    }
}

@Composable
fun CardHeaderRow(
    title: String,
    trailing: String? = null,
    accentColor: Color = Color(0xFF93C5FD)
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                letterSpacing = 0.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = accentColor
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(bottom = 5.dp)
    )
}

@Composable
fun CompactDarkInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    readOnly: Boolean = false,
    monospace: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingContent: (@Composable () -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val borderCol = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val textStyle = (if (monospace) {
        MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp, lineHeight = 17.sp)
    } else {
        MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp)
    }).copy(color = MaterialTheme.colorScheme.onSurface)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = if (singleLine) 42.dp else 54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, borderCol, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)),
                        maxLines = if (singleLine) 1 else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    readOnly = readOnly,
                    singleLine = singleLine,
                    minLines = minLines,
                    maxLines = maxLines,
                    textStyle = textStyle,
                    keyboardOptions = keyboardOptions,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused }
                )
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(6.dp))
                trailingContent()
            }
        }
    }
}

@Composable
fun DashedFileDropButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dashColor = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .drawBehind {
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                )
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
            color = Color(0xFFE2E8F0),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.White,
    borderColor: Color? = null,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.5f),
            disabledContentColor = contentColor.copy(alpha = 0.6f)
        ),
        border = borderColor?.let { BorderStroke(1.dp, it) },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier = modifier.defaultMinSize(minHeight = 42.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusBannerView(
    banner: StatusBanner?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = banner != null) {
        if (banner != null) {
            val bg = if (banner.isOk) Color(0x2410B981) else Color(0x24EF4444)
            val border = if (banner.isOk) Color(0x7310B981) else Color(0x73EF4444)
            val fg = if (banner.isOk) Color(0xFFA7F3D0) else Color(0xFFFECACA)
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 11.dp, vertical = 9.dp)
            ) {
                Text(
                    text = banner.message,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                    color = fg
                )
            }
        }
    }
}

@Composable
fun ThemeWallpaperPanel(
    visible: Boolean,
    hasWallpaper: Boolean,
    bgUrlInput: String,
    tint: Float,
    bgStatus: StatusBanner?,
    onUrlChange: (String) -> Unit,
    onApplyUrl: () -> Unit,
    onPickPhoto: () -> Unit,
    onTintChange: (Float) -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    AnimatedVisibility(visible = visible) {
        HtmlCard(
            hasWallpaper = hasWallpaper,
            borderColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            CardHeaderRow(title = "Custom Wallpaper")
            FieldLabel("Direct Image URL")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDarkInput(
                    value = bgUrlInput,
                    onValueChange = onUrlChange,
                    placeholder = "https://example.com/wallpaper.jpg",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallpaper_url_input")
                )
                CompactButton(
                    text = "Apply",
                    onClick = onApplyUrl,
                    modifier = Modifier
                        .width(84.dp)
                        .testTag("wallpaper_apply_button")
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FieldLabel("Or Pick Photo From Phone")
            DashedFileDropButton(
                text = "📷 Choose Wallpaper Photo",
                onClick = onPickPhoto,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallpaper_pick_photo_button")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Darkness Tint",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${(tint * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF60A5FA)
                )
            }
            Slider(
                value = tint,
                onValueChange = onTintChange,
                valueRange = 0.20f..0.90f,
                steps = 13,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.testTag("wallpaper_tint_slider")
            )
            if (bgStatus != null) {
                StatusBannerView(banner = bgStatus)
                Spacer(modifier = Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactButton(
                    text = "Reset",
                    onClick = onReset,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color(0xFFE2E8F0),
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallpaper_reset_button")
                )
                CompactButton(
                    text = "Done",
                    onClick = onDone,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color(0xFFE2E8F0),
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallpaper_done_button")
                )
            }
        }
    }
}

private data class HopLabel(
    val center: Offset,
    val text: String,
    val isOver: Boolean
)

@Composable
fun RouteMapCanvas(
    waypoints: List<Waypoint>,
    removedWaypoints: List<Waypoint>,
    tappedWaypoint: Waypoint?,
    startPin: LatLon?,
    maxWaitMin: Double,
    hasWallpaper: Boolean,
    onStopTapped: (Waypoint?, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val routeColors = LocalRouteColors.current
    val textMeasurer = rememberTextMeasurer()
    val mapDesc = stringResource(R.string.cd_route_map)

    val containerBg = if (hasWallpaper) {
        Color(0xD10F1520)
    } else {
        routeColors.canvasBackground
    }

    val bounds = remember(waypoints) {
        if (waypoints.isEmpty()) null
        else {
            var minLat = Double.POSITIVE_INFINITY
            var maxLat = Double.NEGATIVE_INFINITY
            var minLon = Double.POSITIVE_INFINITY
            var maxLon = Double.NEGATIVE_INFINITY
            for (w in waypoints) {
                if (w.lat < minLat) minLat = w.lat
                if (w.lat > maxLat) maxLat = w.lat
                if (w.lon < minLon) minLon = w.lon
                if (w.lon > maxLon) maxLon = w.lon
            }
            val cosLat = cos(((minLat + maxLat) / 2.0) * PI / 180.0).let { if (it == 0.0) 1.0 else it }
            val spanLon = ((maxLon - minLon) * cosLat).let { if (it == 0.0) 0.001 else it }
            val spanLat = (maxLat - minLat).let { if (it == 0.0) 0.001 else it }
            listOf(minLat, minLon, cosLat, spanLon, spanLat)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerBg)
            .border(1.dp, routeColors.border, RoundedCornerShape(14.dp))
            .semantics { contentDescription = mapDesc }
            .testTag("route_map_canvas")
    ) {
        if (waypoints.isEmpty() || bounds == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Route map preview will appear here",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        } else {
            val minLat = bounds[0]
            val minLon = bounds[1]
            val cosLat = bounds[2]
            val spanLon = bounds[3]
            val spanLat = bounds[4]

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(waypoints, bounds) {
                        detectTapGestures { tapOffset ->
                            val dw = size.width.toFloat()
                            val dh = size.height.toFloat()
                            val pad = 28.dp.toPx()
                            val scale = min((dw - pad * 2f) / spanLon.toFloat(), (dh - pad * 2f) / spanLat.toFloat())
                            val ox = (dw - spanLon.toFloat() * scale) / 2f
                            val oy = (dh - spanLat.toFloat() * scale) / 2f

                            var closestWp: Waypoint? = null
                            var closestIdx = -1
                            var minPx = 24.dp.toPx()
                            waypoints.forEachIndexed { idx, wp ->
                                val px = ox + ((wp.lon - minLon) * cosLat * scale).toFloat()
                                val py = dh - (oy + ((wp.lat - minLat) * scale).toFloat())
                                val distPx = hypot(px - tapOffset.x, py - tapOffset.y)
                                if (distPx < minPx) {
                                    minPx = distPx
                                    closestWp = wp
                                    closestIdx = idx
                                }
                            }
                            onStopTapped(closestWp, closestIdx)
                        }
                    }
            ) {
                val dw = size.width
                val dh = size.height
                val pad = 28.dp.toPx()
                val scale = min((dw - pad * 2f) / spanLon.toFloat(), (dh - pad * 2f) / spanLat.toFloat())
                val ox = (dw - spanLon.toFloat() * scale) / 2f
                val oy = (dh - spanLat.toFloat() * scale) / 2f

                fun toXY(lat: Double, lon: Double): Offset {
                    val x = ox + ((lon - minLon) * cosLat * scale).toFloat()
                    val y = dh - (oy + ((lat - minLat) * scale).toFloat())
                    return Offset(x, y)
                }

                // Cut markers
                val markSize = 3.5.dp.toPx()
                val cutColor = routeColors.cutMark.copy(alpha = 0.55f)
                for (rem in removedWaypoints) {
                    val p = toXY(rem.lat, rem.lon)
                    if (p.x in 6f..(dw - 6f) && p.y in 6f..(dh - 6f)) {
                        drawLine(cutColor, Offset(p.x - markSize, p.y - markSize), Offset(p.x + markSize, p.y + markSize), strokeWidth = 1.5.dp.toPx())
                        drawLine(cutColor, Offset(p.x + markSize, p.y - markSize), Offset(p.x - markSize, p.y + markSize), strokeWidth = 1.5.dp.toPx())
                    }
                }

                // Segments + directional arrows
                val labels = ArrayList<HopLabel>()
                val arrowMinPx = 28.dp.toPx()
                val arrowSize = 6.dp.toPx()
                for (i in 1 until waypoints.size) {
                    val prev = waypoints[i - 1]
                    val curr = waypoints[i]
                    val dKm = GpxMathAndRouting.haversine(prev.lat, prev.lon, curr.lat, curr.lon)
                    val waitMin = GpxMathAndRouting.estimateCooldownExact(dKm)
                    val isOver = waitMin > maxWaitMin + 0.02
                    val isWarn = !isOver && waitMin > 0.5
                    val segColor = when {
                        isOver -> routeColors.routeOver
                        isWarn -> routeColors.routeWarn
                        else -> routeColors.routeNormal
                    }
                    val strokePx = when {
                        isOver -> 2.5.dp.toPx()
                        isWarn -> 2.2.dp.toPx()
                        else -> 1.8.dp.toPx()
                    }
                    val p1 = toXY(prev.lat, prev.lon)
                    val p2 = toXY(curr.lat, curr.lon)
                    drawLine(segColor, p1, p2, strokeWidth = strokePx)

                    val segLenPx = hypot(p2.x - p1.x, p2.y - p1.y)
                    if (segLenPx >= arrowMinPx) {
                        val angle = atan2(p2.y - p1.y, p2.x - p1.x)
                        val mx = (p1.x + p2.x) / 2f
                        val my = (p1.y + p2.y) / 2f
                        val arrowPath = Path().apply {
                            moveTo(mx + cos(angle) * arrowSize, my + sin(angle) * arrowSize)
                            lineTo(mx + cos(angle + 2.5f) * arrowSize, my + sin(angle + 2.5f) * arrowSize)
                            lineTo(mx + cos(angle - 2.5f) * arrowSize, my + sin(angle - 2.5f) * arrowSize)
                            close()
                        }
                        drawPath(arrowPath, color = segColor)
                    }
                    if (isOver || isWarn) {
                        val txt = "${GpxMathAndRouting.formatWait(waitMin)} (${String.format(Locale.US, "%.1f", dKm)}km)"
                        labels.add(HopLabel(Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f), txt, isOver))
                    }
                }

                // Waypoint dots
                val startR = 5.5.dp.toPx()
                val normR = 4.dp.toPx()
                val tappedR = 8.dp.toPx()
                waypoints.forEachIndexed { idx, wp ->
                    val pt = toXY(wp.lat, wp.lon)
                    val dotColor = when (idx) {
                        0 -> routeColors.startStop
                        waypoints.lastIndex -> routeColors.endStop
                        else -> routeColors.midStop
                    }
                    drawCircle(dotColor, radius = if (idx == 0) startR else normR, center = pt)
                    if (tappedWaypoint != null && tappedWaypoint.id == wp.id) {
                        drawCircle(Color.White, radius = tappedR, center = pt, style = Stroke(width = 2.dp.toPx()))
                    }
                }

                // Start Pin Crosshair
                if (startPin != null) {
                    val pp = toXY(startPin.lat, startPin.lon)
                    if (pp.x in -10f..(dw + 10f) && pp.y in -10f..(dh + 10f)) {
                        val r = 8.dp.toPx()
                        val arm = 11.dp.toPx()
                        val stroke = 1.8.dp.toPx()
                        drawCircle(routeColors.pinCrosshair, radius = r, center = pp, style = Stroke(width = stroke))
                        drawLine(routeColors.pinCrosshair, Offset(pp.x - arm, pp.y), Offset(pp.x + arm, pp.y), strokeWidth = stroke)
                        drawLine(routeColors.pinCrosshair, Offset(pp.x, pp.y - arm), Offset(pp.x, pp.y + arm), strokeWidth = stroke)
                    }
                }

                // Hop badges
                val labelStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                for (lbl in labels.take(16)) {
                    val measured = textMeasurer.measure(lbl.text, style = labelStyle)
                    val padH = 4.dp.toPx()
                    val boxW = measured.size.width + padH * 2f
                    val boxH = 16.dp.toPx()
                    val left = (lbl.center.x - boxW / 2f).coerceIn(4f, dw - boxW - 4f)
                    val top = (lbl.center.y - boxH / 2f).coerceIn(4f, dh - boxH - 4f)
                    val bgCol = if (lbl.isOver) Color(0xEB7F1D1D) else Color(0xE678350F)
                    val fgCol = if (lbl.isOver) Color(0xFFFECACA) else Color(0xFFFDE68A)
                    drawRect(
                        color = bgCol,
                        topLeft = Offset(left, top),
                        size = Size(boxW, boxH)
                    )
                    drawText(
                        textLayoutResult = measured,
                        color = fgCol,
                        topLeft = Offset(left + padH, top + (boxH - measured.size.height) / 2f)
                    )
                }
            }
        }
    }
}
