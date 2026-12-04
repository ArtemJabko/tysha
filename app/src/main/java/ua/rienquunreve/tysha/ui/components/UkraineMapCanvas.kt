package ua.rienquunreve.tysha.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.domain.map.MapCityPin
import ua.rienquunreve.tysha.domain.map.MapPolygonData
import ua.rienquunreve.tysha.domain.map.UkraineMapLoader
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.ui.theme.TyshaExtendedColors
import ua.rienquunreve.tysha.ui.theme.TyshaTheme
import java.util.Locale

private const val DEFAULT_MAP_WIDTH = 1000f
private const val DEFAULT_MAP_HEIGHT = 668.7f
private const val DEFAULT_MAP_ASPECT_RATIO = DEFAULT_MAP_WIDTH / DEFAULT_MAP_HEIGHT
private const val MAX_CITY_HIT_RADIUS_MAP_UNITS = 36f

private val MAP_CANVAS_INSET = 8.dp
private val MIN_CITY_TOUCH_RADIUS = 18.dp

private data class PreparedRegionShape(
    val id: String,
    val cx: Float,
    val cy: Float,
    val paths: List<Path>
)

private data class MapViewportTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float
) {
    fun toCanvasX(mapX: Float): Float = offsetX + mapX * scale
    fun toCanvasY(mapY: Float): Float = offsetY + mapY * scale
    fun toMapX(canvasX: Float): Float = (canvasX - offsetX) / scale
    fun toMapY(canvasY: Float): Float = (canvasY - offsetY) / scale
}

private fun computeViewportTransform(
    canvasWidth: Float,
    canvasHeight: Float,
    mapWidth: Float,
    mapHeight: Float,
    insetPx: Float
): MapViewportTransform {
    val safeMapW = mapWidth.takeIf { it > 0f } ?: DEFAULT_MAP_WIDTH
    val safeMapH = mapHeight.takeIf { it > 0f } ?: DEFAULT_MAP_HEIGHT
    val availW = (canvasWidth - insetPx * 2f).coerceAtLeast(1f)
    val availH = (canvasHeight - insetPx * 2f).coerceAtLeast(1f)
    val scale = minOf(availW / safeMapW, availH / safeMapH)
    val drawnW = safeMapW * scale
    val drawnH = safeMapH * scale
    return MapViewportTransform(
        scale = scale,
        offsetX = (canvasWidth - drawnW) / 2f,
        offsetY = (canvasHeight - drawnH) / 2f
    )
}

/**
 * Calm warm pastel polygon fill color for each [AlertState], shared between the map canvas
 * and dashboard legend so both stay visually aligned across Light, Night, and Dynamic themes.
 */
fun tyshaMapRegionFillColor(
    colors: TyshaExtendedColors,
    state: AlertState,
    isSelected: Boolean = false
): Color {
    val base = when (state) {
        AlertState.CLEAR -> if (colors.isDark) {
            lerp(colors.clearSageSoft, colors.mapLandLight, 0.32f)
        } else {
            lerp(colors.clearSageSoft, colors.mapLandLight, 0.28f)
        }

        AlertState.PARTIAL -> if (colors.isDark) {
            lerp(colors.partialAmberSoft, colors.partialAmber, 0.50f)
        } else {
            lerp(colors.partialAmberSoft, colors.partialAmber, 0.44f)
        }

        AlertState.ACTIVE -> if (colors.isDark) {
            lerp(colors.alertTerracottaSoft, colors.alertTerracotta, 0.64f)
        } else {
            lerp(colors.peach, colors.alertTerracotta, 0.60f)
        }
    }

    if (!isSelected) return base

    return when (state) {
        AlertState.CLEAR -> lerp(base, colors.clearSage, if (colors.isDark) 0.18f else 0.16f)
        AlertState.PARTIAL -> lerp(base, colors.partialAmber, 0.18f)
        AlertState.ACTIVE -> lerp(base, colors.alertTerracotta, 0.16f)
    }
}

private fun tyshaMapCityPinColor(
    colors: TyshaExtendedColors,
    state: AlertState
): Color = when (state) {
    AlertState.CLEAR -> colors.clearSage
    AlertState.PARTIAL -> colors.partialAmber
    AlertState.ACTIVE -> colors.alertTerracotta
}

@Composable
fun UkraineMapCanvas(
    mapData: MapPolygonData?,
    statuses: Map<String, RegionAlertStatus>,
    selectedRegionId: String?,
    watchedIds: Set<String>,
    onSelectRegion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tyshaColors = TyshaTheme.colors
    val mapDescription = stringResource(R.string.tysha_map_content_description)

    if (mapData == null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(DEFAULT_MAP_ASPECT_RATIO)
                .clip(RoundedCornerShape(16.dp))
                .background(tyshaColors.softSurface)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.tysha_map_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = tyshaColors.muted
            )
        }
        return
    }

    val safeMapWidth = mapData.width.takeIf { it > 0f } ?: DEFAULT_MAP_WIDTH
    val safeMapHeight = mapData.height.takeIf { it > 0f } ?: DEFAULT_MAP_HEIGHT
    val aspectRatio = safeMapWidth / safeMapHeight

    val preparedRegions = remember(mapData) {
        mapData.regions.map { region ->
            val paths = region.polygons.mapNotNull { ring ->
                if (ring.size < 3) return@mapNotNull null
                val path = Path()
                var moved = false
                for (pt in ring) {
                    if (pt.size < 2) continue
                    if (!moved) {
                        path.moveTo(pt[0], pt[1])
                        moved = true
                    } else {
                        path.lineTo(pt[0], pt[1])
                    }
                }
                if (!moved) return@mapNotNull null
                path.close()
                path
            }
            PreparedRegionShape(
                id = region.id,
                cx = region.cx,
                cy = region.cy,
                paths = paths
            )
        }
    }

    val cityIds = remember(mapData) {
        mapData.cities.mapTo(HashSet(mapData.cities.size)) { it.id }
    }

    val configuration = LocalConfiguration.current
    val languageTag = remember(configuration) {
        val primaryLocale = if (!configuration.locales.isEmpty) {
            configuration.locales[0]
        } else {
            null
        }
        primaryLocale?.toLanguageTag() ?: Locale.getDefault().toLanguageTag()
    }

    val textMeasurer = rememberTextMeasurer()
    val cityLabelStyle = remember(tyshaColors.ink) {
        TextStyle(
            color = tyshaColors.ink,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 12.sp
        )
    }
    val cityLabels: Map<String, TextLayoutResult> = remember(
        mapData.cities,
        languageTag,
        cityLabelStyle,
        textMeasurer
    ) {
        mapData.cities.associate { city ->
            val localized = UkraineRegions.findById(city.id)?.localizedName(languageTag) ?: city.nameUk
            city.id to textMeasurer.measure(text = localized, style = cityLabelStyle)
        }
    }

    val hasAlertedCity = remember(mapData.cities, statuses) {
        mapData.cities.any { city ->
            val state = statuses[city.id]?.state ?: AlertState.CLEAR
            state != AlertState.CLEAR
        }
    }

    val pulseProgress: Float = if (hasAlertedCity) {
        val infiniteTransition = rememberInfiniteTransition(label = "tysha_map_city_pulse")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "tysha_map_pulse_value"
        )
        animated
    } else {
        0f
    }

    val currentMapData by rememberUpdatedState(mapData)
    val currentOnSelectRegion by rememberUpdatedState(onSelectRegion)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .semantics { contentDescription = mapDescription }
            .pointerInput(safeMapWidth, safeMapHeight) {
                detectTapGestures { tapOffset ->
                    val insetPx = MAP_CANVAS_INSET.toPx()
                    val transform = computeViewportTransform(
                        canvasWidth = size.width.toFloat(),
                        canvasHeight = size.height.toFloat(),
                        mapWidth = safeMapWidth,
                        mapHeight = safeMapHeight,
                        insetPx = insetPx
                    )
                    if (transform.scale <= 0f) return@detectTapGestures

                    val mapX = transform.toMapX(tapOffset.x)
                    val mapY = transform.toMapY(tapOffset.y)
                    val minCityRadiusMapUnits = (MIN_CITY_TOUCH_RADIUS.toPx() / transform.scale)
                        .coerceAtMost(MAX_CITY_HIT_RADIUS_MAP_UNITS)
                    val cityHitRadius = maxOf(UkraineMapLoader.CITY_HIT_RADIUS, minCityRadiusMapUnits)

                    val hitRegionId = UkraineMapLoader.hitTest(
                        map = currentMapData,
                        x = mapX,
                        y = mapY,
                        cityHitRadius = cityHitRadius
                    )
                    if (hitRegionId != null) {
                        currentOnSelectRegion(hitRegionId)
                    }
                }
            }
    ) {
        val insetPx = MAP_CANVAS_INSET.toPx()
        val transform = computeViewportTransform(
            canvasWidth = size.width,
            canvasHeight = size.height,
            mapWidth = safeMapWidth,
            mapHeight = safeMapHeight,
            insetPx = insetPx
        )
        if (transform.scale <= 0f) return@Canvas

        val borderStroke = Stroke(
            width = 1.dp.toPx() / transform.scale,
            join = StrokeJoin.Round,
            cap = StrokeCap.Round
        )
        val selectedBackdropStroke = Stroke(
            width = 3.8.dp.toPx() / transform.scale,
            join = StrokeJoin.Round,
            cap = StrokeCap.Round
        )
        val selectedInkStroke = Stroke(
            width = 2.2.dp.toPx() / transform.scale,
            join = StrokeJoin.Round,
            cap = StrokeCap.Round
        )

        var selectedShape: PreparedRegionShape? = null

        withTransform({
            translate(left = transform.offsetX, top = transform.offsetY)
            scale(
                scaleX = transform.scale,
                scaleY = transform.scale,
                pivot = Offset.Zero
            )
        }) {
            // Pass 1: Pastel fills for all 25 oblast polygons
            for (region in preparedRegions) {
                val state = statuses[region.id]?.state ?: AlertState.CLEAR
                val isSelected = region.id == selectedRegionId
                if (isSelected) {
                    selectedShape = region
                }
                val fillColor = tyshaMapRegionFillColor(
                    colors = tyshaColors,
                    state = state,
                    isSelected = isSelected
                )
                for (path in region.paths) {
                    drawPath(path = path, color = fillColor)
                }
            }

            // Pass 2: Crisp subtle borders between regions
            for (region in preparedRegions) {
                if (region.id == selectedRegionId) continue
                for (path in region.paths) {
                    drawPath(
                        path = path,
                        color = tyshaColors.mapBorder,
                        style = borderStroke
                    )
                }
            }

            // Pass 3: Selected oblast elevated with warm paper halo + thick ink stroke
            val highlighted = selectedShape
            if (highlighted != null) {
                for (path in highlighted.paths) {
                    drawPath(
                        path = path,
                        color = tyshaColors.cardBg.copy(alpha = 0.72f),
                        style = selectedBackdropStroke
                    )
                    drawPath(
                        path = path,
                        color = tyshaColors.ink,
                        style = selectedInkStroke
                    )
                }
            }
        }

        // Pass 4: Subtle watched markers on watched oblasts (excluding cities handled below)
        for (region in preparedRegions) {
            if (region.id !in watchedIds || region.id in cityIds) continue
            val center = Offset(
                x = transform.toCanvasX(region.cx),
                y = transform.toCanvasY(region.cy)
            )
            drawCircle(
                color = tyshaColors.cardBg,
                radius = 4.2.dp.toPx(),
                center = center
            )
            drawCircle(
                color = tyshaColors.ink.copy(alpha = 0.78f),
                radius = 2.4.dp.toPx(),
                center = center
            )
        }

        // Pass 5: Interactive city markers (Kyiv & Sevastopol) with compact labels
        for (city in mapData.cities) {
            drawCityMarker(
                city = city,
                state = statuses[city.id]?.state ?: AlertState.CLEAR,
                isSelected = city.id == selectedRegionId,
                isWatched = city.id in watchedIds,
                pulseProgress = pulseProgress,
                labelLayout = cityLabels[city.id],
                transform = transform,
                colors = tyshaColors,
                insetPx = insetPx
            )
        }
    }
}

private fun DrawScope.drawCityMarker(
    city: MapCityPin,
    state: AlertState,
    isSelected: Boolean,
    isWatched: Boolean,
    pulseProgress: Float,
    labelLayout: TextLayoutResult?,
    transform: MapViewportTransform,
    colors: TyshaExtendedColors,
    insetPx: Float
) {
    val center = Offset(
        x = transform.toCanvasX(city.cx),
        y = transform.toCanvasY(city.cy)
    )
    val pinRadius = if (isSelected) 7.5.dp.toPx() else 6.dp.toPx()
    val pinColor = tyshaMapCityPinColor(colors = colors, state = state)

    // Gentle calm pulse ring when the city has an active or partial alert
    if (state != AlertState.CLEAR) {
        val pulseRadius = pinRadius + 3.dp.toPx() + pulseProgress * 7.dp.toPx()
        val pulseAlpha = ((1f - pulseProgress) * 0.34f).coerceIn(0f, 1f)
        drawCircle(
            color = pinColor.copy(alpha = pulseAlpha),
            radius = pulseRadius,
            center = center
        )
    }

    // Warm paper halo separating the city marker from the underlying oblast
    drawCircle(
        color = colors.cardBg,
        radius = pinRadius + 2.dp.toPx(),
        center = center
    )

    // Selected warm ink ring
    if (isSelected) {
        drawCircle(
            color = colors.ink,
            radius = pinRadius + 3.2.dp.toPx(),
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
    } else {
        drawCircle(
            color = colors.mapBorder,
            radius = pinRadius + 2.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
    }

    // Main city status circle
    drawCircle(
        color = pinColor,
        radius = pinRadius,
        center = center
    )

    // Inner dot indicates the city is in "My regions"
    if (isWatched) {
        drawCircle(
            color = colors.cardBg,
            radius = 2.2.dp.toPx(),
            center = center
        )
    }

    // Compact editorial label pill beside the pin, clamped cleanly inside canvas bounds
    if (labelLayout != null) {
        val padH = 5.dp.toPx()
        val padV = 2.dp.toPx()
        val pillWidth = labelLayout.size.width + padH * 2f
        val pillHeight = labelLayout.size.height + padV * 2f
        val gap = 5.dp.toPx()

        val placeLeft = city.id == "sevastopol" || center.x > size.width * 0.72f
        val rawLeft = if (placeLeft) {
            center.x - pinRadius - gap - pillWidth
        } else {
            center.x + pinRadius + gap
        }
        val rawTop = center.y - pillHeight / 2f

        val maxLeft = (size.width - insetPx - pillWidth).coerceAtLeast(insetPx)
        val maxTop = (size.height - insetPx - pillHeight).coerceAtLeast(insetPx)
        val clampedLeft = rawLeft.coerceIn(insetPx, maxLeft)
        val clampedTop = rawTop.coerceIn(insetPx, maxTop)

        val pillCorner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        drawRoundRect(
            color = colors.cardBg.copy(alpha = 0.90f),
            topLeft = Offset(clampedLeft, clampedTop),
            size = Size(pillWidth, pillHeight),
            cornerRadius = pillCorner
        )
        drawRoundRect(
            color = if (isSelected) colors.ink.copy(alpha = 0.72f) else colors.hairline,
            topLeft = Offset(clampedLeft, clampedTop),
            size = Size(pillWidth, pillHeight),
            cornerRadius = pillCorner,
            style = Stroke(width = if (isSelected) 1.2.dp.toPx() else 0.8.dp.toPx())
        )
        drawText(
            textLayoutResult = labelLayout,
            topLeft = Offset(clampedLeft + padH, clampedTop + padV)
        )
    }
}
