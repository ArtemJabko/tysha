package ua.rienquunreve.tysha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.domain.map.MapPolygonData
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.AlertsSnapshot
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.ThreatType
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.threats.AirTargetMarker
import ua.rienquunreve.tysha.ui.components.UkraineMapCanvas
import ua.rienquunreve.tysha.ui.components.tyshaMapRegionFillColor
import ua.rienquunreve.tysha.ui.theme.TyshaExtendedColors
import ua.rienquunreve.tysha.ui.theme.TyshaTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val CLOCK_TICK_INTERVAL_MS = 30_000L
private val CLOCK_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private data class StatePalette(
    val container: Color,
    val content: Color,
    val accent: Color,
    val icon: ImageVector
)

private fun statePaletteFor(
    colors: TyshaExtendedColors,
    state: AlertState
): StatePalette = when (state) {
    AlertState.CLEAR -> StatePalette(
        container = colors.clearSageSoft,
        content = colors.clearSageInk,
        accent = colors.clearSage,
        icon = Icons.Rounded.CheckCircle
    )

    AlertState.PARTIAL -> StatePalette(
        container = colors.partialAmberSoft,
        content = colors.partialAmberInk,
        accent = colors.partialAmber,
        icon = Icons.Rounded.WarningAmber
    )

    AlertState.ACTIVE -> StatePalette(
        container = colors.alertTerracottaSoft,
        content = colors.alertTerracottaInk,
        accent = colors.alertTerracotta,
        icon = Icons.Rounded.NotificationsActive
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapDashboardScreen(
    mapData: MapPolygonData?,
    snapshot: AlertsSnapshot?,
    selectedRegionId: String,
    watchedRegionIds: Set<String>,
    isRefreshing: Boolean,
    quietNightActive: Boolean,
    onSelectRegion: (String) -> Unit,
    onToggleWatch: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    primaryRegionId: String = UkraineRegions.DEFAULT_REGION_ID,
    primaryDistrict: String = "",
    targets: List<AirTargetMarker> = emptyList(),
    showTargets: Boolean = true,
    selectedTargetId: String? = null,
    onToggleTargets: () -> Unit = {},
    onSelectTarget: (AirTargetMarker?) -> Unit = {},
    onOpenHistory: () -> Unit = {}
) {
    val tyshaColors = TyshaTheme.colors
    val pullToRefreshState = rememberPullToRefreshState()

    var tickNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_INTERVAL_MS)
            tickNowMs = System.currentTimeMillis()
        }
    }
    val referenceNowMs = if (snapshot != null) {
        maxOf(tickNowMs, snapshot.fetchedAtMs)
    } else {
        tickNowMs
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

    val resolvedSelectedId = remember(selectedRegionId) {
        if (UkraineRegions.findById(selectedRegionId) != null) {
            selectedRegionId
        } else {
            UkraineRegions.DEFAULT_REGION_ID
        }
    }
    val selectedRegion = remember(resolvedSelectedId) {
        UkraineRegions.findById(resolvedSelectedId) ?: UkraineRegions.all.first()
    }
    val selectedStatus = snapshot?.statusFor(resolvedSelectedId)
        ?: RegionAlertStatus(regionId = resolvedSelectedId, state = AlertState.CLEAR)

    val watchedRegions = remember(watchedRegionIds, snapshot, languageTag) {
        watchedRegionIds
            .mapNotNull(UkraineRegions::findById)
            .sortedWith(
                compareBy<UaRegion>(
                    { regionStatePriority(snapshot?.statusFor(it.id)?.state ?: AlertState.CLEAR) },
                    { it.localizedName(languageTag).lowercase(Locale.getDefault()) }
                )
            )
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullToRefreshState,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = tyshaColors.cardBg,
                color = tyshaColors.alertTerracotta
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "status_summary_pill") {
                StatusSummaryPill(
                    selectedRegion = selectedRegion,
                    selectedStatus = selectedStatus,
                    snapshot = snapshot,
                    primaryRegionId = primaryRegionId,
                    primaryDistrict = primaryDistrict,
                    languageTag = languageTag,
                    referenceNowMs = referenceNowMs,
                    isRefreshing = isRefreshing,
                    quietNightActive = quietNightActive,
                    onRefresh = onRefresh
                )
            }

            item(key = "ukraine_map_card") {
                UkraineMapCard(
                    mapData = mapData,
                    snapshot = snapshot,
                    selectedRegionId = resolvedSelectedId,
                    watchedRegionIds = watchedRegionIds,
                    onSelectRegion = onSelectRegion,
                    targets = targets,
                    showTargets = showTargets,
                    selectedTargetId = selectedTargetId,
                    onToggleTargets = onToggleTargets,
                    onSelectTarget = onSelectTarget,
                    onOpenHistory = onOpenHistory,
                    languageTag = languageTag
                )
            }

            item(key = "selected_region_detail") {
                SelectedRegionDetailCard(
                    region = selectedRegion,
                    status = selectedStatus,
                    isWatched = resolvedSelectedId in watchedRegionIds,
                    hasSnapshot = snapshot != null,
                    languageTag = languageTag,
                    referenceNowMs = referenceNowMs,
                    onToggleWatch = { onToggleWatch(resolvedSelectedId) }
                )
            }

            item(key = "my_regions_header") {
                MyRegionsSectionHeader(count = watchedRegions.size)
            }

            if (watchedRegions.isEmpty()) {
                item(key = "my_regions_empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = tyshaColors.softSurface,
                        border = BorderStroke(1.dp, tyshaColors.hairline)
                    ) {
                        Text(
                            text = stringResource(R.string.tysha_my_regions_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tyshaColors.muted,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                }
            } else {
                items(
                    items = watchedRegions,
                    key = { region -> "watched_${region.id}" }
                ) { region ->
                    val status = snapshot?.statusFor(region.id)
                        ?: RegionAlertStatus(regionId = region.id, state = AlertState.CLEAR)
                    WatchedRegionQuickCard(
                        region = region,
                        status = status,
                        isSelected = region.id == resolvedSelectedId,
                        languageTag = languageTag,
                        referenceNowMs = referenceNowMs,
                        onSelect = { onSelectRegion(region.id) },
                        onToggleWatch = { onToggleWatch(region.id) }
                    )
                }
            }

            item(key = "source_attribution_footer") {
                SourceAttributionFooter(snapshot = snapshot)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusSummaryPill(
    selectedRegion: UaRegion,
    selectedStatus: RegionAlertStatus,
    snapshot: AlertsSnapshot?,
    primaryRegionId: String,
    primaryDistrict: String,
    languageTag: String,
    referenceNowMs: Long,
    isRefreshing: Boolean,
    quietNightActive: Boolean,
    onRefresh: () -> Unit
) {
    val tyshaColors = TyshaTheme.colors
    val palette = statePaletteFor(tyshaColors, selectedStatus.state)
    val baseRegionName = selectedRegion.localizedName(languageTag)
    val regionName = if (selectedRegion.id == primaryRegionId && primaryDistrict.isNotBlank()) {
        "$baseRegionName · $primaryDistrict"
    } else {
        baseRegionName
    }
    val durationText = formatElapsedDurationOrNull(
        changedAtMs = selectedStatus.changedAtMs,
        referenceNowMs = referenceNowMs
    )

    val headlineText = when {
        snapshot == null -> stringResource(R.string.tysha_status_loading)
        selectedStatus.state == AlertState.CLEAR ->
            stringResource(R.string.tysha_status_calm_in_region, regionName)

        selectedStatus.state == AlertState.PARTIAL -> if (durationText != null) {
            stringResource(R.string.tysha_status_partial_duration, durationText)
        } else {
            stringResource(R.string.tysha_status_partial_in_region, regionName)
        }

        else -> if (durationText != null) {
            stringResource(R.string.tysha_status_alert_duration, durationText)
        } else {
            stringResource(R.string.tysha_status_alert_in_region, regionName)
        }
    }

    val alertedCount = snapshot?.alertedCount ?: 0
    val totalRegions = UkraineRegions.all.size

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tyshaColors.cardBg.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = palette.icon,
                    contentDescription = null,
                    tint = palette.content,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headlineText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.content,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (snapshot != null && selectedStatus.state != AlertState.CLEAR) {
                        SummaryMetaChip(
                            text = regionName,
                            containerColor = tyshaColors.cardBg.copy(alpha = 0.72f),
                            contentColor = palette.content
                        )
                    }

                    SummaryMetaChip(
                        text = stringResource(
                            R.string.tysha_regions_alerted_count,
                            alertedCount,
                            totalRegions
                        ),
                        containerColor = tyshaColors.cardBg.copy(alpha = 0.72f),
                        contentColor = tyshaColors.ink
                    )

                    if (quietNightActive) {
                        SummaryMetaChip(
                            text = stringResource(R.string.tysha_quiet_night_badge),
                            containerColor = tyshaColors.softSurface.copy(alpha = 0.90f),
                            contentColor = tyshaColors.ink,
                            leadingIcon = Icons.Rounded.Bedtime
                        )
                    }
                }
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.content
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.tysha_refresh_cd),
                        tint = palette.content
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetaChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    leadingIcon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UkraineMapCard(
    mapData: MapPolygonData?,
    snapshot: AlertsSnapshot?,
    selectedRegionId: String,
    watchedRegionIds: Set<String>,
    onSelectRegion: (String) -> Unit,
    targets: List<AirTargetMarker> = emptyList(),
    showTargets: Boolean = true,
    selectedTargetId: String? = null,
    onToggleTargets: () -> Unit = {},
    onSelectTarget: (AirTargetMarker?) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    languageTag: String = "uk"
) {
    val tyshaColors = TyshaTheme.colors
    val lang = languageTag.lowercase(Locale.ROOT)
    val historyLabel = when {
        lang.startsWith("en") -> "History"
        lang.startsWith("ru") -> "История"
        else -> "Історія"
    }
    val targetsNote = when {
        lang.startsWith("en") -> "Approximate air-target directions from public Air Force reports (@kpszsu) · pinch to zoom"
        lang.startsWith("ru") -> "Ориентировочные направления целей по открытым сводкам ВС ВСУ (@kpszsu) · зум двумя пальцами"
        else -> "Орієнтовні напрямки цілей за відкритими зведеннями ПС ЗСУ (@kpszsu) · зум двома пальцями"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = tyshaColors.cardBg,
        border = BorderStroke(1.dp, tyshaColors.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tysha_map_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tyshaColors.ink
                    )
                    val fetchedAt = snapshot?.fetchedAtMs?.takeIf { it > 0L }
                    if (fetchedAt != null) {
                        Text(
                            text = stringResource(
                                R.string.tysha_updated_at,
                                formatClockTime(fetchedAt)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = tyshaColors.muted
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onOpenHistory,
                        shape = RoundedCornerShape(12.dp),
                        color = tyshaColors.softSurface,
                        border = BorderStroke(1.dp, tyshaColors.hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = historyLabel,
                                tint = tyshaColors.ink,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = historyLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = tyshaColors.ink
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleTargets,
                        shape = RoundedCornerShape(12.dp),
                        color = if (showTargets) tyshaColors.alertTerracottaSoft else tyshaColors.softSurface,
                        border = BorderStroke(
                            1.dp,
                            if (showTargets) tyshaColors.alertTerracotta else tyshaColors.hairline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TrackChanges,
                                contentDescription = "@kpszsu",
                                tint = if (showTargets) tyshaColors.alertTerracottaInk else tyshaColors.muted,
                                modifier = Modifier.size(16.dp)
                            )
                            if (targets.isNotEmpty()) {
                                Text(
                                    text = targets.size.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (showTargets) tyshaColors.alertTerracottaInk else tyshaColors.muted
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            UkraineMapCanvas(
                mapData = mapData,
                statuses = snapshot?.statuses.orEmpty(),
                selectedRegionId = selectedRegionId,
                watchedIds = watchedRegionIds,
                onSelectRegion = onSelectRegion,
                targets = targets,
                showTargets = showTargets,
                selectedTargetId = selectedTargetId,
                onSelectTarget = onSelectTarget,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = tyshaColors.hairline)
            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapLegendItem(
                    swatchColor = tyshaMapRegionFillColor(tyshaColors, AlertState.CLEAR),
                    borderColor = tyshaColors.mapBorder,
                    label = stringResource(R.string.tysha_legend_clear)
                )
                MapLegendItem(
                    swatchColor = tyshaMapRegionFillColor(tyshaColors, AlertState.PARTIAL),
                    borderColor = tyshaColors.mapBorder,
                    label = stringResource(R.string.tysha_legend_partial)
                )
                MapLegendItem(
                    swatchColor = tyshaMapRegionFillColor(tyshaColors, AlertState.ACTIVE),
                    borderColor = tyshaColors.mapBorder,
                    label = stringResource(R.string.tysha_legend_active)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = targetsNote,
                style = MaterialTheme.typography.bodySmall,
                color = tyshaColors.muted
            )
        }
    }
}

@Composable
private fun MapLegendItem(
    swatchColor: Color,
    borderColor: Color,
    label: String
) {
    val tyshaColors = TyshaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(swatchColor)
                .border(
                    width = 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(4.dp)
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tyshaColors.ink
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedRegionDetailCard(
    region: UaRegion,
    status: RegionAlertStatus,
    isWatched: Boolean,
    hasSnapshot: Boolean,
    languageTag: String,
    referenceNowMs: Long,
    onToggleWatch: () -> Unit
) {
    val tyshaColors = TyshaTheme.colors
    val palette = statePaletteFor(tyshaColors, status.state)
    val regionName = region.localizedName(languageTag)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = tyshaColors.cardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (status.state == AlertState.CLEAR) {
                tyshaColors.hairline
            } else {
                palette.accent.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tysha_selected_region_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = tyshaColors.muted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = regionName,
                        style = MaterialTheme.typography.titleLarge,
                        color = tyshaColors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                WatchTogglePill(
                    isWatched = isWatched,
                    regionName = regionName,
                    onClick = onToggleWatch
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailBadge(
                    text = alertStateLabel(status.state),
                    containerColor = palette.container,
                    contentColor = palette.content,
                    leadingDotColor = palette.accent
                )

                if (status.state != AlertState.CLEAR) {
                    DetailBadge(
                        text = threatTypeLabel(status.threatType),
                        containerColor = tyshaColors.softSurface,
                        contentColor = tyshaColors.ink
                    )
                }
            }

            val changedAtMs = status.changedAtMs?.takeIf { it > 0L }
            val durationText = formatElapsedDurationOrNull(
                changedAtMs = changedAtMs,
                referenceNowMs = referenceNowMs
            )
            val timeLineText = when {
                !hasSnapshot -> stringResource(R.string.tysha_status_loading)
                changedAtMs != null && durationText != null -> {
                    val clockTime = formatClockTime(changedAtMs)
                    if (status.state == AlertState.CLEAR) {
                        stringResource(R.string.tysha_calm_since_duration, durationText, clockTime)
                    } else {
                        stringResource(R.string.tysha_alert_since_duration, durationText, clockTime)
                    }
                }

                else -> stringResource(R.string.tysha_time_unknown)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = tyshaColors.muted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = timeLineText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tyshaColors.muted
                )
            }

            if (status.details.isNotBlank() && status.state != AlertState.CLEAR) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tyshaColors.softSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = palette.content,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = status.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = tyshaColors.ink
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchTogglePill(
    isWatched: Boolean,
    regionName: String,
    onClick: () -> Unit
) {
    val tyshaColors = TyshaTheme.colors
    val containerColor = if (isWatched) {
        tyshaColors.partialAmberSoft
    } else {
        tyshaColors.softSurface
    }
    val contentColor = if (isWatched) {
        tyshaColors.partialAmberInk
    } else {
        tyshaColors.ink
    }
    val borderColor = if (isWatched) {
        tyshaColors.partialAmber.copy(alpha = 0.45f)
    } else {
        tyshaColors.hairline
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isWatched) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = stringResource(R.string.tysha_toggle_watch_cd, regionName),
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(
                    if (isWatched) R.string.tysha_watching_action else R.string.tysha_watch_action
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = contentColor
            )
        }
    }
}

@Composable
private fun DetailBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    leadingDotColor: Color? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor
        )
    }
}

@Composable
private fun MyRegionsSectionHeader(count: Int) {
    val tyshaColors = TyshaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.tysha_my_regions_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tyshaColors.ink
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(tyshaColors.softSurface)
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = tyshaColors.muted
            )
        }
    }
}

@Composable
private fun WatchedRegionQuickCard(
    region: UaRegion,
    status: RegionAlertStatus,
    isSelected: Boolean,
    languageTag: String,
    referenceNowMs: Long,
    onSelect: () -> Unit,
    onToggleWatch: () -> Unit
) {
    val tyshaColors = TyshaTheme.colors
    val palette = statePaletteFor(tyshaColors, status.state)
    val regionName = region.localizedName(languageTag)
    val durationText = formatElapsedDurationOrNull(
        changedAtMs = status.changedAtMs,
        referenceNowMs = referenceNowMs
    )

    val subtitleText = when (status.state) {
        AlertState.CLEAR -> if (durationText != null) {
            stringResource(R.string.tysha_region_clear_duration, durationText)
        } else {
            stringResource(R.string.tysha_alert_state_clear)
        }

        AlertState.PARTIAL -> if (durationText != null) {
            stringResource(R.string.tysha_status_partial_duration, durationText)
        } else {
            stringResource(R.string.tysha_alert_state_partial)
        }

        AlertState.ACTIVE -> if (durationText != null) {
            stringResource(R.string.tysha_status_alert_duration, durationText)
        } else {
            stringResource(R.string.tysha_alert_state_active)
        }
    }

    val cardBorder = if (isSelected) {
        BorderStroke(1.5.dp, tyshaColors.ink.copy(alpha = 0.72f))
    } else if (status.state != AlertState.CLEAR) {
        BorderStroke(1.dp, palette.accent.copy(alpha = 0.40f))
    } else {
        BorderStroke(1.dp, tyshaColors.hairline)
    }

    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = tyshaColors.cardBg,
        border = cardBorder
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 11.dp, end = 6.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.container),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = regionName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tyshaColors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.state == AlertState.CLEAR) tyshaColors.muted else palette.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (status.details.isNotBlank() && status.state != AlertState.CLEAR) {
                    Text(
                        text = status.details,
                        style = MaterialTheme.typography.labelSmall,
                        color = tyshaColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onToggleWatch) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = stringResource(R.string.tysha_toggle_watch_cd, regionName),
                    tint = tyshaColors.partialAmber
                )
            }
        }
    }
}

@Composable
private fun SourceAttributionFooter(snapshot: AlertsSnapshot?) {
    val tyshaColors = TyshaTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = tyshaColors.softSurface,
        border = BorderStroke(1.dp, tyshaColors.hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = tyshaColors.muted,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (snapshot != null && snapshot.sourceName.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.tysha_source_current, snapshot.sourceName),
                        style = MaterialTheme.typography.labelMedium,
                        color = tyshaColors.ink
                    )
                }
                Text(
                    text = stringResource(R.string.tysha_source_attribution),
                    style = MaterialTheme.typography.bodySmall,
                    color = tyshaColors.muted
                )
            }
        }
    }
}

@Composable
private fun alertStateLabel(state: AlertState): String = when (state) {
    AlertState.CLEAR -> stringResource(R.string.tysha_alert_state_clear)
    AlertState.PARTIAL -> stringResource(R.string.tysha_alert_state_partial)
    AlertState.ACTIVE -> stringResource(R.string.tysha_alert_state_active)
}

@Composable
private fun threatTypeLabel(threatType: ThreatType): String = when (threatType) {
    ThreatType.AIR_RAID -> stringResource(R.string.tysha_threat_air_raid)
    ThreatType.ARTILLERY -> stringResource(R.string.tysha_threat_artillery)
    ThreatType.URBAN_FIGHTS -> stringResource(R.string.tysha_threat_urban_fights)
    ThreatType.CHEMICAL -> stringResource(R.string.tysha_threat_chemical)
    ThreatType.NUCLEAR -> stringResource(R.string.tysha_threat_nuclear)
    ThreatType.UNKNOWN -> stringResource(R.string.tysha_threat_unknown)
}

@Composable
private fun formatElapsedDurationOrNull(
    changedAtMs: Long?,
    referenceNowMs: Long
): String? {
    val startMs = changedAtMs?.takeIf { it > 0L } ?: return null
    val elapsedMs = (referenceNowMs - startMs).coerceAtLeast(0L)
    if (elapsedMs < 60_000L) {
        return stringResource(R.string.tysha_duration_just_now)
    }
    val totalMinutes = (elapsedMs / 60_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> stringResource(R.string.tysha_duration_minutes, minutes)
        minutes == 0 -> stringResource(R.string.tysha_duration_hours, hours)
        else -> stringResource(R.string.tysha_duration_hours_minutes, hours, minutes)
    }
}

private fun formatClockTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(CLOCK_TIME_FORMATTER)

private fun regionStatePriority(state: AlertState): Int = when (state) {
    AlertState.ACTIVE -> 0
    AlertState.PARTIAL -> 1
    AlertState.CLEAR -> 2
}
