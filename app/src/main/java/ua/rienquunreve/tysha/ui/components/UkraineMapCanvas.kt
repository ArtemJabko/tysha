package ua.rienquunreve.tysha.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.domain.map.MapCityPin
import ua.rienquunreve.tysha.domain.map.MapPolygonData
import ua.rienquunreve.tysha.domain.map.UkraineMapLoader
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.threats.AirTargetMarker
import ua.rienquunreve.tysha.domain.threats.AirTargetType
import ua.rienquunreve.tysha.ui.theme.TyshaExtendedColors
import ua.rienquunreve.tysha.ui.theme.TyshaTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DEFAULT_MAP_WIDTH = 1000f
private const val DEFAULT_MAP_HEIGHT = 668.7f
private const val DEFAULT_MAP_ASPECT_RATIO = DEFAULT_MAP_WIDTH / DEFAULT_MAP_HEIGHT
private const val MAX_CITY_HIT_RADIUS_MAP_UNITS = 36f
private const val TARGET_HIT_RADIUS_MAP_UNITS = 28f
private const val MIN_MAP_ZOOM = 1f
private const val MAX_MAP_ZOOM = 3.2f
private const val RESET_ZOOM_CHIP_THRESHOLD = 1.05f
private const val TOOLTIP_AGE_TICK_MS = 30_000L

private val MAP_CANVAS_INSET = 8.dp
private val MIN_CITY_TOUCH_RADIUS = 18.dp
private val TARGET_UAV_RADIUS = 10.5.dp
private val TARGET_MISSILE_RADIUS = 11.2.dp
private val TARGET_BALLISTIC_RADIUS = 11.5.dp
private val TARGET_KAB_RADIUS = 10.dp
private val TARGET_RECON_RADIUS = 9.4.dp
private val TARGET_UNKNOWN_RADIUS = 9.4.dp

private val TARGET_CREAM_FILL = Color(0xFFFFFDF9)
private val TARGET_INK_STROKE = Color(0xFF2A221E)
private val TARGET_DROP_SHADOW = Color(0xFF1A1411)
private val TARGET_JET_AFTERBURNER = Color(0xFFD96B38)
private val TARGET_JET_AFTERBURNER_GLOW = Color(0xFFF09A5E)
private val TARGET_MISSILE_FILL = Color(0xFFD96B52)
private val TARGET_BALLISTIC_FILL = Color(0xFFC84B3B)
private val TARGET_KAB_FILL = Color(0xFFE0A33A)
private val TARGET_RECON_FILL = Color(0xFFE7EFE6)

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

private fun computeBaseViewportTransform(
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

private fun computeViewportTransform(
    canvasWidth: Float,
    canvasHeight: Float,
    mapWidth: Float,
    mapHeight: Float,
    insetPx: Float,
    userScale: Float = MIN_MAP_ZOOM,
    userPan: Offset = Offset.Zero
): MapViewportTransform {
    val safeMapW = mapWidth.takeIf { it > 0f } ?: DEFAULT_MAP_WIDTH
    val safeMapH = mapHeight.takeIf { it > 0f } ?: DEFAULT_MAP_HEIGHT
    val base = computeBaseViewportTransform(
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
        mapWidth = safeMapW,
        mapHeight = safeMapH,
        insetPx = insetPx
    )
    val effectiveScale = base.scale * userScale
    val drawnW = safeMapW * effectiveScale
    val drawnH = safeMapH * effectiveScale
    val clampedPan = if (userScale <= MIN_MAP_ZOOM + 0.001f || canvasWidth <= 0f || canvasHeight <= 0f) {
        Offset.Zero
    } else {
        val maxPanX = ((drawnW - canvasWidth) / 2f + insetPx).coerceAtLeast(0f)
        val maxPanY = ((drawnH - canvasHeight) / 2f + insetPx).coerceAtLeast(0f)
        Offset(
            x = userPan.x.coerceIn(-maxPanX, maxPanX),
            y = userPan.y.coerceIn(-maxPanY, maxPanY)
        )
    }
    return MapViewportTransform(
        scale = effectiveScale,
        offsetX = (canvasWidth - drawnW) / 2f + clampedPan.x,
        offsetY = (canvasHeight - drawnH) / 2f + clampedPan.y
    )
}

private fun clampMapPan(
    pan: Offset,
    userScale: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    mapWidth: Float,
    mapHeight: Float,
    insetPx: Float
): Offset {
    if (userScale <= MIN_MAP_ZOOM + 0.001f || canvasWidth <= 0f || canvasHeight <= 0f) {
        return Offset.Zero
    }
    val safeMapW = mapWidth.takeIf { it > 0f } ?: DEFAULT_MAP_WIDTH
    val safeMapH = mapHeight.takeIf { it > 0f } ?: DEFAULT_MAP_HEIGHT
    val base = computeBaseViewportTransform(
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
        mapWidth = safeMapW,
        mapHeight = safeMapH,
        insetPx = insetPx
    )
    val scaledW = safeMapW * base.scale * userScale
    val scaledH = safeMapH * base.scale * userScale
    val maxPanX = ((scaledW - canvasWidth) / 2f + insetPx).coerceAtLeast(0f)
    val maxPanY = ((scaledH - canvasHeight) / 2f + insetPx).coerceAtLeast(0f)
    return Offset(
        x = pan.x.coerceIn(-maxPanX, maxPanX),
        y = pan.y.coerceIn(-maxPanY, maxPanY)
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

private fun airTargetAccentColor(
    type: AirTargetType,
    colors: TyshaExtendedColors
): Color = when (type) {
    AirTargetType.JET_UAV -> TARGET_JET_AFTERBURNER
    AirTargetType.UAV -> colors.alertTerracotta
    AirTargetType.MISSILE -> TARGET_MISSILE_FILL
    AirTargetType.BALLISTIC -> TARGET_BALLISTIC_FILL
    AirTargetType.KAB -> TARGET_KAB_FILL
    AirTargetType.RECON -> colors.clearSage
    AirTargetType.UNKNOWN -> colors.muted
}

private fun airTargetFillColor(type: AirTargetType): Color = when (type) {
    AirTargetType.JET_UAV,
    AirTargetType.UAV,
    AirTargetType.UNKNOWN -> TARGET_CREAM_FILL
    AirTargetType.MISSILE -> TARGET_MISSILE_FILL
    AirTargetType.BALLISTIC -> TARGET_BALLISTIC_FILL
    AirTargetType.KAB -> TARGET_KAB_FILL
    AirTargetType.RECON -> TARGET_RECON_FILL
}

private fun Density.buildAirTargetPaths(): Map<AirTargetType, Path> {
    val uavPath = Path().apply {
        val r = TARGET_UAV_RADIUS.toPx()
        moveTo(0f, -1.04f * r)
        lineTo(0.86f * r, 0.36f * r)
        lineTo(0.86f * r, 0.62f * r)
        lineTo(0.24f * r, 0.44f * r)
        lineTo(0.18f * r, 0.72f * r)
        lineTo(-0.18f * r, 0.72f * r)
        lineTo(-0.24f * r, 0.44f * r)
        lineTo(-0.86f * r, 0.62f * r)
        lineTo(-0.86f * r, 0.36f * r)
        close()
    }

    val missilePath = Path().apply {
        val r = TARGET_MISSILE_RADIUS.toPx()
        moveTo(0f, -1.10f * r)
        lineTo(0.18f * r, -0.60f * r)
        lineTo(0.18f * r, -0.14f * r)
        lineTo(0.72f * r, 0.16f * r)
        lineTo(0.66f * r, 0.32f * r)
        lineTo(0.17f * r, 0.16f * r)
        lineTo(0.16f * r, 0.56f * r)
        lineTo(0.44f * r, 0.84f * r)
        lineTo(0.13f * r, 0.78f * r)
        lineTo(0f, 0.90f * r)
        lineTo(-0.13f * r, 0.78f * r)
        lineTo(-0.44f * r, 0.84f * r)
        lineTo(-0.16f * r, 0.56f * r)
        lineTo(-0.17f * r, 0.16f * r)
        lineTo(-0.66f * r, 0.32f * r)
        lineTo(-0.72f * r, 0.16f * r)
        lineTo(-0.18f * r, -0.14f * r)
        lineTo(-0.18f * r, -0.60f * r)
        close()
    }

    val ballisticPath = Path().apply {
        val r = TARGET_BALLISTIC_RADIUS.toPx()
        moveTo(0f, -1.16f * r)
        lineTo(0.24f * r, -0.44f * r)
        lineTo(0.21f * r, 0.42f * r)
        lineTo(0.54f * r, 0.82f * r)
        lineTo(0.16f * r, 0.70f * r)
        lineTo(0f, 0.84f * r)
        lineTo(-0.16f * r, 0.70f * r)
        lineTo(-0.54f * r, 0.82f * r)
        lineTo(-0.21f * r, 0.42f * r)
        lineTo(-0.24f * r, -0.44f * r)
        close()
    }

    val kabPath = Path().apply {
        val r = TARGET_KAB_RADIUS.toPx()
        moveTo(0f, -0.96f * r)
        lineTo(0.25f * r, -0.58f * r)
        lineTo(0.23f * r, -0.16f * r)
        lineTo(0.84f * r, 0.04f * r)
        lineTo(0.80f * r, 0.24f * r)
        lineTo(0.21f * r, 0.14f * r)
        lineTo(0.18f * r, 0.56f * r)
        lineTo(0.42f * r, 0.78f * r)
        lineTo(0.12f * r, 0.70f * r)
        lineTo(0f, 0.78f * r)
        lineTo(-0.12f * r, 0.70f * r)
        lineTo(-0.42f * r, 0.78f * r)
        lineTo(-0.18f * r, 0.56f * r)
        lineTo(-0.21f * r, 0.14f * r)
        lineTo(-0.80f * r, 0.24f * r)
        lineTo(-0.84f * r, 0.04f * r)
        lineTo(-0.23f * r, -0.16f * r)
        lineTo(-0.25f * r, -0.58f * r)
        close()
    }

    val reconPath = Path().apply {
        val r = TARGET_RECON_RADIUS.toPx()
        moveTo(0f, -0.76f * r)
        lineTo(0.96f * r, 0.18f * r)
        lineTo(0.90f * r, 0.34f * r)
        lineTo(0.14f * r, -0.02f * r)
        lineTo(0.10f * r, 0.54f * r)
        lineTo(0f, 0.66f * r)
        lineTo(-0.10f * r, 0.54f * r)
        lineTo(-0.14f * r, -0.02f * r)
        lineTo(-0.90f * r, 0.34f * r)
        lineTo(-0.96f * r, 0.18f * r)
        close()
    }

    val unknownPath = Path().apply {
        val r = TARGET_UNKNOWN_RADIUS.toPx()
        moveTo(0f, -0.96f * r)
        lineTo(0.68f * r, 0.64f * r)
        lineTo(0f, 0.28f * r)
        lineTo(-0.68f * r, 0.64f * r)
        close()
    }

    return mapOf(
        AirTargetType.JET_UAV to uavPath,
        AirTargetType.UAV to uavPath,
        AirTargetType.MISSILE to missilePath,
        AirTargetType.BALLISTIC to ballisticPath,
        AirTargetType.KAB to kabPath,
        AirTargetType.RECON to reconPath,
        AirTargetType.UNKNOWN to unknownPath
    )
}

private fun normalizedLangCode(languageTag: String): String =
    languageTag.lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')

private fun AirTargetMarker.localizedLabel(languageTag: String): String {
    val preferred = when (normalizedLangCode(languageTag)) {
        "en" -> labelEn
        "ru" -> labelRu
        else -> labelUk
    }
    return preferred.ifBlank { labelUk.ifBlank { labelEn.ifBlank { labelRu } } }
}

private fun formatRelativeTargetAge(
    timestampMs: Long,
    nowMs: Long,
    languageTag: String
): String {
    if (timestampMs <= 0L) return ""
    val elapsedMs = (nowMs - timestampMs).coerceAtLeast(0L)
    val elapsedMinutes = elapsedMs / 60_000L
    val elapsedHours = elapsedMinutes / 60L
    return when (normalizedLangCode(languageTag)) {
        "en" -> when {
            elapsedMinutes < 1L -> "just now"
            elapsedMinutes < 60L -> "${elapsedMinutes}m ago"
            else -> "${elapsedHours}h ago"
        }

        "ru" -> when {
            elapsedMinutes < 1L -> "только что"
            elapsedMinutes < 60L -> "$elapsedMinutes мин назад"
            else -> "$elapsedHours ч назад"
        }

        else -> when {
            elapsedMinutes < 1L -> "щойно"
            elapsedMinutes < 60L -> "$elapsedMinutes хв тому"
            else -> "$elapsedHours год тому"
        }
    }
}

private fun resetZoomContentDescription(languageTag: String): String =
    when (normalizedLangCode(languageTag)) {
        "en" -> "Reset map zoom"
        "ru" -> "Сбросить масштаб карты"
        else -> "Скинути масштаб карти"
    }

private fun closeTooltipContentDescription(languageTag: String): String =
    when (normalizedLangCode(languageTag)) {
        "en" -> "Close target details"
        "ru" -> "Закрыть описание цели"
        else -> "Закрити деталі цілі"
    }

@Composable
fun UkraineMapCanvas(
    mapData: MapPolygonData?,
    statuses: Map<String, RegionAlertStatus>,
    selectedRegionId: String?,
    watchedIds: Set<String>,
    onSelectRegion: (String) -> Unit,
    modifier: Modifier = Modifier,
    targets: List<AirTargetMarker> = emptyList(),
    showTargets: Boolean = true,
    selectedTargetId: String? = null,
    onSelectTarget: (AirTargetMarker?) -> Unit = {},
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

    val density = LocalDensity.current
    val preparedTargetPaths = remember(density) {
        with(density) { buildAirTargetPaths() }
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

    val selectedTarget = remember(showTargets, targets, selectedTargetId) {
        if (showTargets && selectedTargetId != null) {
            targets.firstOrNull { it.id == selectedTargetId }
        } else {
            null
        }
    }

    var tooltipNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(selectedTarget != null) {
        if (selectedTarget != null) {
            tooltipNowMs = System.currentTimeMillis()
            while (true) {
                delay(TOOLTIP_AGE_TICK_MS)
                tooltipNowMs = System.currentTimeMillis()
            }
        }
    }

    val hasAlertedCity = remember(mapData.cities, statuses) {
        mapData.cities.any { city ->
            val state = statuses[city.id]?.state ?: AlertState.CLEAR
            state != AlertState.CLEAR
        }
    }

    val shouldAnimatePulse = hasAlertedCity || selectedTarget != null
    val pulseProgress: Float = if (shouldAnimatePulse) {
        val infiniteTransition = rememberInfiniteTransition(label = "tysha_map_pulse")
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

    var userScale by remember { mutableFloatStateOf(MIN_MAP_ZOOM) }
    var userPan by remember { mutableStateOf(Offset.Zero) }
    val coroutineScope = rememberCoroutineScope()
    var resetZoomJob by remember { mutableStateOf<Job?>(null) }

    val currentMapData by rememberUpdatedState(mapData)
    val currentTargets by rememberUpdatedState(targets)
    val currentShowTargets by rememberUpdatedState(showTargets)
    val currentOnSelectRegion by rememberUpdatedState(onSelectRegion)
    val currentOnSelectTarget by rememberUpdatedState(onSelectTarget)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(16.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = mapDescription }
                .pointerInput(safeMapWidth, safeMapHeight) {
                    val insetPx = MAP_CANVAS_INSET.toPx()
                    awaitEachGesture {
                        var zoomAccum = 1f
                        var panAccum = Offset.Zero
                        var pastTouchSlop = false
                        val touchSlop = viewConfiguration.touchSlop

                        awaitFirstDown(requireUnconsumed = false)
                        resetZoomJob?.cancel()

                        do {
                            val event = awaitPointerEvent()
                            val canceled = event.changes.any { it.isConsumed }
                            if (!canceled) {
                                val pressedCount = event.changes.count { it.pressed }
                                val isZoomedIn = userScale > MIN_MAP_ZOOM + 0.001f
                                if (pressedCount >= 2 || isZoomedIn || pastTouchSlop) {
                                    val rawZoomChange = event.calculateZoom()
                                    val zoomChange = if (rawZoomChange.isFinite() && rawZoomChange > 0f) {
                                        rawZoomChange
                                    } else {
                                        1f
                                    }
                                    val rawPanChange = event.calculatePan()
                                    val panChange = if (rawPanChange.x.isFinite() && rawPanChange.y.isFinite()) {
                                        rawPanChange
                                    } else {
                                        Offset.Zero
                                    }

                                    if (!pastTouchSlop) {
                                        zoomAccum *= zoomChange
                                        panAccum += panChange
                                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                        val zoomMotion = abs(1f - zoomAccum) * centroidSize
                                        val panMotion = panAccum.getDistance()
                                        if (zoomMotion > touchSlop || panMotion > touchSlop) {
                                            pastTouchSlop = true
                                        }
                                    }

                                    if (pastTouchSlop) {
                                        val rawCentroid = event.calculateCentroid(useCurrent = false)
                                        val canvasW = size.width.toFloat()
                                        val canvasH = size.height.toFloat()
                                        val centerX = canvasW / 2f
                                        val centerY = canvasH / 2f
                                        val centroid = if (rawCentroid == Offset.Unspecified) {
                                            Offset(centerX, centerY)
                                        } else {
                                            rawCentroid
                                        }

                                        if (zoomChange != 1f || panChange != Offset.Zero) {
                                            val oldScale = userScale
                                            val newScale = (oldScale * zoomChange).coerceIn(
                                                MIN_MAP_ZOOM,
                                                MAX_MAP_ZOOM
                                            )
                                            val zoomRatio = newScale / oldScale
                                            val unclampedPan = Offset(
                                                x = (centroid.x - centerX) * (1f - zoomRatio) +
                                                    userPan.x * zoomRatio + panChange.x,
                                                y = (centroid.y - centerY) * (1f - zoomRatio) +
                                                    userPan.y * zoomRatio + panChange.y
                                            )
                                            if (newScale <= MIN_MAP_ZOOM + 0.001f) {
                                                userScale = MIN_MAP_ZOOM
                                                userPan = Offset.Zero
                                            } else {
                                                userScale = newScale
                                                userPan = clampMapPan(
                                                    pan = unclampedPan,
                                                    userScale = newScale,
                                                    canvasWidth = canvasW,
                                                    canvasHeight = canvasH,
                                                    mapWidth = safeMapWidth,
                                                    mapHeight = safeMapHeight,
                                                    insetPx = insetPx
                                                )
                                            }
                                        }

                                        event.changes.forEach { change ->
                                            if (change.positionChanged()) {
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                            }
                        } while (!canceled && event.changes.any { it.pressed })
                    }
                }
                .pointerInput(safeMapWidth, safeMapHeight) {
                    detectTapGestures { tapOffset ->
                        val insetPx = MAP_CANVAS_INSET.toPx()
                        val transform = computeViewportTransform(
                            canvasWidth = size.width.toFloat(),
                            canvasHeight = size.height.toFloat(),
                            mapWidth = safeMapWidth,
                            mapHeight = safeMapHeight,
                            insetPx = insetPx,
                            userScale = userScale,
                            userPan = userPan
                        )
                        if (transform.scale <= 0f) return@detectTapGestures

                        val mapX = transform.toMapX(tapOffset.x)
                        val mapY = transform.toMapY(tapOffset.y)

                        if (currentShowTargets && currentTargets.isNotEmpty()) {
                            val targetHitRadius = TARGET_HIT_RADIUS_MAP_UNITS / userScale
                            val maxDistSq = targetHitRadius * targetHitRadius
                            var nearestTarget: AirTargetMarker? = null
                            var nearestDistSq = Float.MAX_VALUE
                            for (target in currentTargets) {
                                val dx = mapX - target.mapX
                                val dy = mapY - target.mapY
                                val distSq = dx * dx + dy * dy
                                if (distSq <= maxDistSq && distSq < nearestDistSq) {
                                    nearestDistSq = distSq
                                    nearestTarget = target
                                }
                            }
                            if (nearestTarget != null) {
                                currentOnSelectTarget(nearestTarget)
                                return@detectTapGestures
                            }
                        }

                        currentOnSelectTarget(null)

                        val minCityRadiusMapUnits = (MIN_CITY_TOUCH_RADIUS.toPx() / transform.scale)
                            .coerceAtMost(MAX_CITY_HIT_RADIUS_MAP_UNITS / userScale)
                        val cityHitRadius = maxOf(
                            UkraineMapLoader.CITY_HIT_RADIUS / userScale,
                            minCityRadiusMapUnits
                        )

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
                insetPx = insetPx,
                userScale = userScale,
                userPan = userPan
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
            val markerMarginPx = 28.dp.toPx()
            for (region in preparedRegions) {
                if (region.id !in watchedIds || region.id in cityIds) continue
                val center = Offset(
                    x = transform.toCanvasX(region.cx),
                    y = transform.toCanvasY(region.cy)
                )
                if (
                    center.x < -markerMarginPx || center.x > size.width + markerMarginPx ||
                    center.y < -markerMarginPx || center.y > size.height + markerMarginPx
                ) {
                    continue
                }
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

            // Pass 6: Rotated directional air-target markers from @kpszsu reports
            if (showTargets && targets.isNotEmpty()) {
                val baseTargetScale = 1f + (userScale - MIN_MAP_ZOOM) * 0.08f
                var deferredSelected: AirTargetMarker? = null
                for (target in targets) {
                    if (target.id == selectedTargetId) {
                        deferredSelected = target
                        continue
                    }
                    drawAirTargetMarker(
                        target = target,
                        targetPaths = preparedTargetPaths,
                        isSelected = false,
                        pulseProgress = 0f,
                        iconScale = baseTargetScale,
                        transform = transform,
                        colors = tyshaColors
                    )
                }
                if (deferredSelected != null) {
                    drawAirTargetMarker(
                        target = deferredSelected,
                        targetPaths = preparedTargetPaths,
                        isSelected = true,
                        pulseProgress = pulseProgress,
                        iconScale = baseTargetScale * 1.12f,
                        transform = transform,
                        colors = tyshaColors
                    )
                }
            }
        }

        // Compact floating "1×" reset-zoom chip in top-left when zoomed in
        AnimatedVisibility(
            visible = userScale > RESET_ZOOM_CHIP_THRESHOLD,
            enter = fadeIn(animationSpec = tween(durationMillis = 160)),
            exit = fadeOut(animationSpec = tween(durationMillis = 140)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            val resetCd = remember(languageTag) { resetZoomContentDescription(languageTag) }
            Surface(
                onClick = {
                    resetZoomJob?.cancel()
                    val startScale = userScale
                    val startPan = userPan
                    resetZoomJob = coroutineScope.launch {
                        animate(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 220)
                        ) { fraction, _ ->
                            userScale = startScale + (MIN_MAP_ZOOM - startScale) * fraction
                            userPan = Offset(
                                x = startPan.x * (1f - fraction),
                                y = startPan.y * (1f - fraction)
                            )
                        }
                        userScale = MIN_MAP_ZOOM
                        userPan = Offset.Zero
                    }
                },
                shape = RoundedCornerShape(50),
                color = tyshaColors.cardBg.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, tyshaColors.hairline),
                shadowElevation = 2.dp,
                modifier = Modifier.semantics { contentDescription = resetCd }
            ) {
                Text(
                    text = "1×",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tyshaColors.ink,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Floating dark/ink tooltip card for the currently selected air target
        if (selectedTarget != null) {
            AirTargetTooltipOverlay(
                target = selectedTarget,
                mapWidth = safeMapWidth,
                mapHeight = safeMapHeight,
                userScale = userScale,
                userPan = userPan,
                languageTag = languageTag,
                nowMs = tooltipNowMs,
                colors = tyshaColors,
                onDismiss = { onSelectTarget(null) }
            )
        }
    }
}

@Composable
private fun AirTargetTooltipOverlay(
    target: AirTargetMarker,
    mapWidth: Float,
    mapHeight: Float,
    userScale: Float,
    userPan: Offset,
    languageTag: String,
    nowMs: Long,
    colors: TyshaExtendedColors,
    onDismiss: () -> Unit
) {
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            AirTargetTooltipCard(
                target = target,
                languageTag = languageTag,
                nowMs = nowMs,
                colors = colors,
                onDismiss = onDismiss
            )
        }
    ) { measurables, constraints ->
        val boxW = constraints.maxWidth
        val boxH = constraints.maxHeight
        val marginPx = 8.dp.roundToPx()
        val clearancePx = 22.dp.roundToPx()
        val maxTipW = minOf(268.dp.roundToPx(), (boxW - marginPx * 2).coerceAtLeast(0))
        val maxTipH = (boxH - marginPx * 2).coerceAtLeast(0)

        val placeable = measurables.first().measure(
            constraints.copy(
                minWidth = 0,
                minHeight = 0,
                maxWidth = maxTipW,
                maxHeight = maxTipH
            )
        )

        val insetPx = MAP_CANVAS_INSET.toPx()
        val transform = computeViewportTransform(
            canvasWidth = boxW.toFloat(),
            canvasHeight = boxH.toFloat(),
            mapWidth = mapWidth,
            mapHeight = mapHeight,
            insetPx = insetPx,
            userScale = userScale,
            userPan = userPan
        )
        val markerX = transform.toCanvasX(target.mapX)
        val markerY = transform.toCanvasY(target.mapY)

        val tipW = placeable.width
        val tipH = placeable.height
        val maxX = (boxW - tipW - marginPx).coerceAtLeast(marginPx)
        val maxY = (boxH - tipH - marginPx).coerceAtLeast(marginPx)

        val clampedX = (markerX - tipW / 2f).roundToInt().coerceIn(marginPx, maxX)
        val aboveY = (markerY - clearancePx - tipH).roundToInt()
        val belowY = (markerY + clearancePx).roundToInt()
        val desiredY = when {
            aboveY >= marginPx -> aboveY
            belowY <= maxY -> belowY
            markerY < boxH * 0.5f -> maxY
            else -> marginPx
        }
        val clampedY = desiredY.coerceIn(marginPx, maxY)

        layout(boxW, boxH) {
            placeable.placeRelative(clampedX, clampedY)
        }
    }
}

@Composable
private fun AirTargetTooltipCard(
    target: AirTargetMarker,
    languageTag: String,
    nowMs: Long,
    colors: TyshaExtendedColors,
    onDismiss: () -> Unit
) {
    val containerColor = if (colors.isDark) {
        Color(0xFF1A1512).copy(alpha = 0.95f)
    } else {
        Color(0xFF2B231F).copy(alpha = 0.94f)
    }
    val borderColor = if (colors.isDark) {
        Color(0xFF6B5C52).copy(alpha = 0.85f)
    } else {
        Color(0xFF5A4C43).copy(alpha = 0.72f)
    }
    val titleColor = Color(0xFFFFFCF8)
    val bodyColor = Color(0xFFE5DACD)
    val metaColor = Color(0xFFC2B2A4)
    val sourceChipBg = if (colors.isDark) Color(0xFF332924) else Color(0xFF3F342E)
    val sourceChipText = Color(0xFFECD5AA)
    val accentDotColor = airTargetAccentColor(target.type, colors)

    val title = remember(target, languageTag) { target.localizedLabel(languageTag) }
    val relativeAge = remember(target.timestampMs, nowMs, languageTag) {
        formatRelativeTargetAge(
            timestampMs = target.timestampMs,
            nowMs = nowMs,
            languageTag = languageTag
        )
    }
    val closeCd = remember(languageTag) { closeTooltipContentDescription(languageTag) }
    val sourceTag = target.sourceChannel.ifBlank { "@kpszsu" }
    val rawPreview = target.rawText.trim()

    Surface(
        onClick = onDismiss,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentDotColor)
                )

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (relativeAge.isNotEmpty()) {
                        Text(
                            text = "· $relativeAge",
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = closeCd,
                    tint = metaColor,
                    modifier = Modifier.size(15.dp)
                )
            }

            if (rawPreview.isNotEmpty()) {
                Text(
                    text = rawPreview,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    ),
                    color = bodyColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (target.placeLabel.isNotBlank()) {
                    Text(
                        text = target.placeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                Text(
                    text = sourceTag,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = sourceChipText,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(sourceChipBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

private fun DrawScope.drawAirTargetMarker(
    target: AirTargetMarker,
    targetPaths: Map<AirTargetType, Path>,
    isSelected: Boolean,
    pulseProgress: Float,
    iconScale: Float,
    transform: MapViewportTransform,
    colors: TyshaExtendedColors
) {
    val center = Offset(
        x = transform.toCanvasX(target.mapX),
        y = transform.toCanvasY(target.mapY)
    )
    val cullMarginPx = 36.dp.toPx()
    if (
        center.x < -cullMarginPx || center.x > size.width + cullMarginPx ||
        center.y < -cullMarginPx || center.y > size.height + cullMarginPx
    ) {
        return
    }

    val path = targetPaths[target.type] ?: return
    val accentColor = airTargetAccentColor(target.type, colors)
    val fillColor = airTargetFillColor(target.type)

    // Soft pulsing highlight halo & crisp selection ring for selected target
    if (isSelected) {
        val baseRingRadius = 15.dp.toPx() * iconScale
        val pulseRadius = baseRingRadius + pulseProgress * 9.dp.toPx()
        val pulseAlpha = ((1f - pulseProgress) * 0.44f).coerceIn(0f, 1f)
        drawCircle(
            color = accentColor.copy(alpha = pulseAlpha * 0.40f),
            radius = pulseRadius,
            center = center
        )
        drawCircle(
            color = accentColor.copy(alpha = pulseAlpha),
            radius = pulseRadius,
            center = center,
            style = Stroke(width = 1.8.dp.toPx())
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.22f),
            radius = baseRingRadius,
            center = center
        )
        drawCircle(
            color = colors.cardBg.copy(alpha = 0.88f),
            radius = baseRingRadius,
            center = center,
            style = Stroke(width = 3.2.dp.toPx())
        )
        drawCircle(
            color = colors.ink,
            radius = baseRingRadius,
            center = center,
            style = Stroke(width = 1.8.dp.toPx())
        )
    }

    // Subtle downward drop halo for legibility on both light pastel & dark night land
    val shadowOffsetY = 1.4.dp.toPx()
    val shadowAlpha = if (colors.isDark) 0.44f else 0.22f
    val shadowStroke = Stroke(
        width = 2.6.dp.toPx() / iconScale,
        join = StrokeJoin.Round,
        cap = StrokeCap.Round
    )
    withTransform({
        translate(left = center.x, top = center.y + shadowOffsetY)
        rotate(degrees = target.bearingDeg, pivot = Offset.Zero)
        scale(scaleX = iconScale, scaleY = iconScale, pivot = Offset.Zero)
    }) {
        drawPath(
            path = path,
            color = TARGET_DROP_SHADOW.copy(alpha = shadowAlpha)
        )
        drawPath(
            path = path,
            color = TARGET_DROP_SHADOW.copy(alpha = shadowAlpha * 0.8f),
            style = shadowStroke
        )
    }

    val outlineStroke = Stroke(
        width = 1.8.dp.toPx() / iconScale,
        join = StrokeJoin.Round,
        cap = StrokeCap.Round
    )
    val needsLightSeparationHalo = target.type == AirTargetType.MISSILE ||
        target.type == AirTargetType.BALLISTIC ||
        target.type == AirTargetType.KAB

    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = target.bearingDeg, pivot = Offset.Zero)
        scale(scaleX = iconScale, scaleY = iconScale, pivot = Offset.Zero)
    }) {
        if (needsLightSeparationHalo) {
            drawPath(
                path = path,
                color = TARGET_CREAM_FILL.copy(alpha = if (colors.isDark) 0.72f else 0.88f),
                style = Stroke(
                    width = 3.2.dp.toPx() / iconScale,
                    join = StrokeJoin.Round,
                    cap = StrokeCap.Round
                )
            )
        }

        drawPath(path = path, color = fillColor)
        drawPath(
            path = path,
            color = TARGET_INK_STROKE,
            style = outlineStroke
        )

        // Tail accent dot for high-speed jet UAV & ballistic targets
        when (target.type) {
            AirTargetType.JET_UAV -> {
                val tailCenter = Offset(0f, TARGET_UAV_RADIUS.toPx() * 0.82f)
                drawCircle(
                    color = TARGET_JET_AFTERBURNER_GLOW.copy(alpha = 0.55f),
                    radius = 3.8.dp.toPx() / iconScale,
                    center = tailCenter
                )
                drawCircle(
                    color = TARGET_JET_AFTERBURNER,
                    radius = 2.2.dp.toPx() / iconScale,
                    center = tailCenter
                )
                drawCircle(
                    color = TARGET_CREAM_FILL,
                    radius = 0.9.dp.toPx() / iconScale,
                    center = tailCenter
                )
            }

            AirTargetType.BALLISTIC -> {
                val tailCenter = Offset(0f, TARGET_BALLISTIC_RADIUS.toPx() * 0.90f)
                drawCircle(
                    color = TARGET_JET_AFTERBURNER_GLOW.copy(alpha = 0.52f),
                    radius = 3.4.dp.toPx() / iconScale,
                    center = tailCenter
                )
                drawCircle(
                    color = TARGET_CREAM_FILL,
                    radius = 1.4.dp.toPx() / iconScale,
                    center = tailCenter
                )
            }

            AirTargetType.UAV,
            AirTargetType.MISSILE,
            AirTargetType.KAB,
            AirTargetType.RECON,
            AirTargetType.UNKNOWN -> Unit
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
    val visibleMarginPx = 16.dp.toPx()
    val pinVisible = center.x in -visibleMarginPx..(size.width + visibleMarginPx) &&
        center.y in -visibleMarginPx..(size.height + visibleMarginPx)
    if (!pinVisible) return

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
