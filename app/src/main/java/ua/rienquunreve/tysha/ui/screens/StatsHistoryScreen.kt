package ua.rienquunreve.tysha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.DailyAlertMinutes
import ua.rienquunreve.tysha.domain.model.SleepAlertStats
import ua.rienquunreve.tysha.domain.model.ThreatType
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.stats.AlertStatsCalculator
import ua.rienquunreve.tysha.ui.TyshaUiState
import ua.rienquunreve.tysha.ui.theme.TyshaTheme
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM")
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val LIGHT_NIGHT_OVERLAY_BAR = Color(0xFF8C4E37)

@Composable
fun StatsHistoryScreen(
    uiState: TyshaUiState,
    onSelectRegion: (String) -> Unit,
    onSelectPeriodDays: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TyshaTheme.colors
    val configuration = LocalConfiguration.current
    val languageTag = remember(configuration) {
        val locales = configuration.locales
        if (!locales.isEmpty) locales[0].language else "uk"
    }
    val nowMs = remember(uiState.snapshot?.fetchedAtMs, uiState.recentHistory) {
        System.currentTimeMillis()
    }

    val filterRegions = remember(uiState.watchedRegions, uiState.selectedRegion) {
        if (uiState.watchedRegions.any { it.id == uiState.selectedRegion.id }) {
            uiState.watchedRegions
        } else {
            uiState.watchedRegions + uiState.selectedRegion
        }
    }

    var selectedDayIndex by remember(uiState.selectedRegionId, uiState.statsPeriodDays) {
        mutableStateOf<Int?>(null)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            StatsHeader(
                regionName = uiState.selectedRegion.localizedName(languageTag),
                isDemoMode = uiState.settings.demoMode
            )
        }

        item(key = "period_toggle") {
            PeriodToggleBar(
                selectedPeriodDays = uiState.statsPeriodDays,
                onSelectPeriodDays = onSelectPeriodDays
            )
        }

        item(key = "region_chips") {
            RegionFilterRow(
                regions = filterRegions,
                selectedRegionId = uiState.selectedRegionId,
                primaryRegionId = uiState.settings.primaryRegionId,
                languageTag = languageTag,
                onSelectRegion = onSelectRegion
            )
        }

        item(key = "hero_sleep_card") {
            HeroSleepAlertCard(
                stats = uiState.stats,
                nightStartHour = uiState.settings.nightStartHour,
                nightEndHour = uiState.settings.nightEndHour
            )
        }

        item(key = "daily_chart_card") {
            DailyAlertsChartCard(
                stats = uiState.stats,
                selectedDayIndex = selectedDayIndex,
                onSelectDayIndex = { selectedDayIndex = it }
            )
        }

        item(key = "history_section_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.tysha_stats_history_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink
                )
                if (uiState.recentHistory.isNotEmpty()) {
                    Surface(
                        color = colors.softSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.hairline)
                    ) {
                        Text(
                            text = uiState.recentHistory.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        if (uiState.recentHistory.isEmpty()) {
            item(key = "history_empty") {
                EmptyHistoryCard()
            }
        } else {
            items(
                items = uiState.recentHistory,
                key = { event -> "${event.id}_${event.regionId}_${event.startedAtMs}" }
            ) { event ->
                AlertHistoryRowCard(
                    event = event,
                    nowMs = nowMs,
                    nightStartHour = uiState.settings.nightStartHour,
                    nightEndHour = uiState.settings.nightEndHour
                )
            }
        }
    }
}

@Composable
private fun StatsHeader(
    regionName: String,
    isDemoMode: Boolean
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.tysha_stats_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.ink
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = regionName,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isDemoMode) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = colors.partialAmberSoft,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.partialAmber.copy(alpha = 0.45f))
            ) {
                Text(
                    text = stringResource(R.string.tysha_demo_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.partialAmberInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun PeriodToggleBar(
    selectedPeriodDays: Int,
    onSelectPeriodDays: (Int) -> Unit
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.softSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PeriodOptionButton(
                label = stringResource(R.string.tysha_stats_period_7d),
                isSelected = selectedPeriodDays <= TyshaUiState.PERIOD_WEEK_DAYS,
                onClick = { onSelectPeriodDays(TyshaUiState.PERIOD_WEEK_DAYS) },
                modifier = Modifier.weight(1f)
            )
            PeriodOptionButton(
                label = stringResource(R.string.tysha_stats_period_30d),
                isSelected = selectedPeriodDays > TyshaUiState.PERIOD_WEEK_DAYS,
                onClick = { onSelectPeriodDays(TyshaUiState.PERIOD_MONTH_DAYS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PeriodOptionButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .semantics {
                role = Role.Tab
                selected = isSelected
            }
            .clickable(onClick = onClick),
        color = if (isSelected) colors.cardBg else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        border = if (isSelected) BorderStroke(1.dp, colors.hairline) else null
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected) colors.ink else colors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 12.dp)
        )
    }
}

@Composable
private fun RegionFilterRow(
    regions: List<UaRegion>,
    selectedRegionId: String,
    primaryRegionId: String,
    languageTag: String,
    onSelectRegion: (String) -> Unit
) {
    val colors = TyshaTheme.colors
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items = regions, key = { it.id }) { region ->
            val isSelected = region.id == selectedRegionId
            val isPrimary = region.id == primaryRegionId
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                    }
                    .clickable { onSelectRegion(region.id) },
                color = if (isSelected) colors.alertTerracottaSoft else colors.cardBg,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) colors.alertTerracotta else colors.hairline
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isPrimary) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = if (isSelected) colors.alertTerracottaInk else colors.partialAmber,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = region.localizedName(languageTag),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) colors.ink else colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSleepAlertCard(
    stats: SleepAlertStats,
    nightStartHour: Int,
    nightEndHour: Int
) {
    val colors = TyshaTheme.colors
    val startLabel = formatHourClock(nightStartHour)
    val endLabel = formatHourClock(nightEndHour)
    val nightSharePercent = if (stats.totalAlertMinutes > 0) {
        ((stats.nightAlertMinutes.toFloat() / stats.totalAlertMinutes.toFloat()) * 100f)
            .toInt()
            .coerceIn(0, 100)
    } else {
        0
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (stats.nightAlertMinutes > 0) colors.alertTerracottaSoft
                            else colors.clearSageSoft
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NightsStay,
                        contentDescription = null,
                        tint = if (stats.nightAlertMinutes > 0) {
                            colors.alertTerracottaInk
                        } else {
                            colors.clearSageInk
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            R.string.tysha_stats_sleep_card_title,
                            startLabel,
                            endLabel
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink
                    )
                    Text(
                        text = stringResource(R.string.tysha_stats_sleep_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = formatDurationMinutes(stats.nightAlertMinutes),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (stats.nightAlertMinutes > 0) {
                        colors.alertTerracottaInk
                    } else {
                        colors.clearSageInk
                    }
                )
                Text(
                    text = if (stats.nightAlertMinutes > 0 && stats.totalAlertMinutes > 0) {
                        stringResource(R.string.tysha_stats_night_share, nightSharePercent)
                    } else {
                        stringResource(R.string.tysha_stats_calm_nights)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }

            HorizontalDivider(color = colors.hairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SleepMetricTile(
                    label = stringResource(R.string.tysha_stats_metric_total),
                    value = formatDurationMinutes(stats.totalAlertMinutes),
                    modifier = Modifier.weight(1f)
                )
                SleepMetricTile(
                    label = stringResource(R.string.tysha_stats_metric_count),
                    value = stats.alertCount.toString(),
                    modifier = Modifier.weight(0.78f)
                )
                SleepMetricTile(
                    label = stringResource(R.string.tysha_stats_metric_longest),
                    value = formatDurationMinutes(stats.longestMinutes),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SleepMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = modifier,
        color = colors.softSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DailyAlertsChartCard(
    stats: SleepAlertStats,
    selectedDayIndex: Int?,
    onSelectDayIndex: (Int?) -> Unit
) {
    val colors = TyshaTheme.colors
    val dailyMinutes = stats.dailyMinutes
    val totalBarColor = if (colors.isDark) {
        colors.alertTerracotta.copy(alpha = 0.36f)
    } else {
        colors.alertTerracotta.copy(alpha = 0.45f)
    }
    val nightBarColor = if (colors.isDark) {
        colors.alertTerracotta
    } else {
        LIGHT_NIGHT_OVERLAY_BAR
    }
    val gridLineColor = colors.hairline
    val emptyBarColor = colors.hairline
    val selectedHighlightColor = colors.alertTerracottaSoft.copy(alpha = 0.8f)

    val rawMax = remember(dailyMinutes) {
        dailyMinutes.maxOfOrNull { it.totalMinutes } ?: 0
    }
    val scaleMaxMinutes = remember(rawMax) { computeNiceChartCeiling(rawMax) }
    val selectedDay = selectedDayIndex?.let { dailyMinutes.getOrNull(it) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.tysha_stats_chart_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartLegendItem(
                        color = totalBarColor,
                        label = stringResource(R.string.tysha_stats_legend_total)
                    )
                    ChartLegendItem(
                        color = nightBarColor,
                        label = stringResource(R.string.tysha_stats_legend_night)
                    )
                }
            }

            if (selectedDay != null) {
                Surface(
                    color = colors.softSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.hairline)
                ) {
                    Text(
                        text = stringResource(
                            R.string.tysha_stats_chart_day_detail,
                            selectedDay.dayLabel,
                            formatDurationMinutes(selectedDay.totalMinutes),
                            formatDurationMinutes(selectedDay.nightMinutes)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.ink,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(44.dp)
                        .height(168.dp)
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = formatAxisDuration(scaleMaxMinutes),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        maxLines = 1
                    )
                    Text(
                        text = formatAxisDuration(scaleMaxMinutes / 2),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        maxLines = 1
                    )
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(168.dp)
                        .pointerInput(dailyMinutes, selectedDayIndex) {
                            detectTapGestures { offset ->
                                if (dailyMinutes.isNotEmpty() && size.width > 0) {
                                    val tappedIndex = ((offset.x / size.width.toFloat()) * dailyMinutes.size)
                                        .toInt()
                                        .coerceIn(0, dailyMinutes.lastIndex)
                                    onSelectDayIndex(if (selectedDayIndex == tappedIndex) null else tappedIndex)
                                }
                            }
                        }
                ) {
                    val topPad = 8.dp.toPx()
                    val bottomPad = 6.dp.toPx()
                    val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val baselineY = size.height - bottomPad
                    val midY = topPad + chartHeight / 2f
                    val gridStroke = 1.dp.toPx()

                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, topPad),
                        end = Offset(size.width, topPad),
                        strokeWidth = gridStroke
                    )
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = gridStroke
                    )
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = gridStroke
                    )

                    if (dailyMinutes.isEmpty()) return@Canvas

                    val count = dailyMinutes.size
                    val slotWidth = size.width / count.toFloat()
                    val barWidth = if (count <= 10) {
                        (slotWidth * 0.54f).coerceIn(10.dp.toPx(), 26.dp.toPx())
                    } else {
                        (slotWidth * 0.66f).coerceIn(3.dp.toPx(), 10.dp.toPx())
                    }
                    val cornerRadiusPx = (barWidth / 2f).coerceAtMost(6.dp.toPx())
                    val minBarHeightPx = 5.dp.toPx()
                    val emptyTickHeightPx = 3.dp.toPx()

                    dailyMinutes.forEachIndexed { index, day ->
                        val centerX = index * slotWidth + slotWidth / 2f
                        val leftX = centerX - barWidth / 2f

                        if (selectedDayIndex == index) {
                            val highlightWidth = (slotWidth * 0.86f).coerceAtLeast(barWidth + 4.dp.toPx())
                            drawRoundRect(
                                color = selectedHighlightColor,
                                topLeft = Offset(centerX - highlightWidth / 2f, topPad),
                                size = Size(highlightWidth, chartHeight),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }

                        if (day.totalMinutes <= 0) {
                            drawRoundRect(
                                color = emptyBarColor,
                                topLeft = Offset(leftX, baselineY - emptyTickHeightPx),
                                size = Size(barWidth, emptyTickHeightPx),
                                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                            )
                        } else {
                            val totalFraction = (day.totalMinutes.toFloat() / scaleMaxMinutes.toFloat())
                                .coerceIn(0f, 1f)
                            val totalHeight = (totalFraction * chartHeight).coerceAtLeast(minBarHeightPx)

                            drawRoundRect(
                                color = totalBarColor,
                                topLeft = Offset(leftX, baselineY - totalHeight),
                                size = Size(barWidth, totalHeight),
                                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                            )

                            val nightClamped = day.nightMinutes.coerceIn(0, day.totalMinutes)
                            if (nightClamped > 0) {
                                val nightFraction = (nightClamped.toFloat() / scaleMaxMinutes.toFloat())
                                    .coerceIn(0f, 1f)
                                val nightHeight = (nightFraction * chartHeight)
                                    .coerceIn(4.dp.toPx().coerceAtMost(totalHeight), totalHeight)
                                val nightCorner = if (nightHeight >= totalHeight * 0.92f) {
                                    cornerRadiusPx
                                } else {
                                    (cornerRadiusPx * 0.65f).coerceAtMost(nightHeight / 2f)
                                }
                                drawRoundRect(
                                    color = nightBarColor,
                                    topLeft = Offset(leftX, baselineY - nightHeight),
                                    size = Size(barWidth, nightHeight),
                                    cornerRadius = CornerRadius(nightCorner, nightCorner)
                                )
                            }
                        }
                    }
                }
            }

            if (dailyMinutes.isNotEmpty()) {
                ChartXAxisLabels(
                    dailyMinutes = dailyMinutes,
                    selectedDayIndex = selectedDayIndex
                )
            }

            if (stats.totalAlertMinutes == 0) {
                Text(
                    text = stringResource(R.string.tysha_stats_chart_all_clear),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.clearSageInk
                )
            }
        }
    }
}

@Composable
private fun ChartLegendItem(
    color: Color,
    label: String
) {
    val colors = TyshaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted
        )
    }
}

@Composable
private fun ChartXAxisLabels(
    dailyMinutes: List<DailyAlertMinutes>,
    selectedDayIndex: Int?
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp),
        horizontalArrangement = if (dailyMinutes.size <= 7) {
            Arrangement.SpaceEvenly
        } else {
            Arrangement.SpaceBetween
        }
    ) {
        if (dailyMinutes.size <= 7) {
            dailyMinutes.forEachIndexed { index, day ->
                val isSelected = selectedDayIndex == index
                Text(
                    text = day.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) colors.ink else colors.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            val labelIndices = remember(dailyMinutes.size) {
                val last = dailyMinutes.lastIndex
                val step = (last / 4).coerceAtLeast(1)
                buildList {
                    add(0)
                    var cursor = step
                    while (cursor < last - step / 2) {
                        add(cursor)
                        cursor += step
                    }
                    add(last)
                }.distinct()
            }
            labelIndices.forEach { index ->
                val day = dailyMinutes[index]
                Text(
                    text = day.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selectedDayIndex == index) colors.ink else colors.muted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyHistoryCard() {
    val colors = TyshaTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.clearSageSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colors.clearSageInk,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = stringResource(R.string.tysha_stats_history_empty_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink
                )
                Text(
                    text = stringResource(R.string.tysha_stats_history_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }
        }
    }
}

@Composable
private fun AlertHistoryRowCard(
    event: AlertHistoryEvent,
    nowMs: Long,
    nightStartHour: Int,
    nightEndHour: Int
) {
    val colors = TyshaTheme.colors
    val isOngoing = event.endedAtMs == null
    val effectiveEndMs = event.endedAtMs ?: nowMs
    val durationMinutes = ((effectiveEndMs - event.startedAtMs).coerceAtLeast(0L) / 60_000L).toInt()

    val startZdt = remember(event.startedAtMs) {
        Instant.ofEpochMilli(event.startedAtMs).atZone(AlertStatsCalculator.KYIV_ZONE)
    }
    val dateLabel = remember(startZdt) { startZdt.format(DAY_MONTH_FORMATTER) }
    val startTimeLabel = remember(startZdt) { startZdt.format(TIME_FORMATTER) }
    val ongoingLabel = stringResource(R.string.tysha_stats_ongoing)
    val endTimeLabel = remember(event.endedAtMs, ongoingLabel) {
        if (event.endedAtMs != null) {
            Instant.ofEpochMilli(event.endedAtMs)
                .atZone(AlertStatsCalculator.KYIV_ZONE)
                .format(TIME_FORMATTER)
        } else {
            ongoingLabel
        }
    }

    val isNightAlert = remember(event.startedAtMs, effectiveEndMs, nightStartHour, nightEndHour) {
        AlertStatsCalculator.nightOverlapMinutes(
            startMs = event.startedAtMs,
            endMs = effectiveEndMs,
            nightStartHour = nightStartHour,
            nightEndHour = nightEndHour
        ) > 0
    }

    val durationText = formatDurationMinutes(durationMinutes)
    val summaryLine = "$dateLabel · $startTimeLabel–$endTimeLabel · $durationText"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isOngoing) colors.alertTerracotta else colors.hairline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isOngoing -> colors.alertTerracotta
                            isNightAlert -> if (colors.isDark) colors.alertTerracotta else LIGHT_NIGHT_OVERLAY_BAR
                            else -> colors.partialAmber
                        }
                    )
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.ink
                )
                Text(
                    text = threatTypeLabel(event.threatType),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }
            if (isNightAlert) {
                Surface(
                    color = colors.alertTerracottaSoft,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NightsStay,
                            contentDescription = null,
                            tint = colors.alertTerracottaInk,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.tysha_stats_night_tag),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.alertTerracottaInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun formatDurationMinutes(totalMinutes: Int): String {
    val safeMinutes = totalMinutes.coerceAtLeast(0)
    val hours = safeMinutes / 60
    val minutes = safeMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> stringResource(R.string.tysha_duration_hours_minutes, hours, minutes)
        hours > 0 -> stringResource(R.string.tysha_duration_hours, hours)
        else -> stringResource(R.string.tysha_duration_minutes, minutes)
    }
}

@Composable
private fun formatAxisDuration(minutes: Int): String {
    val safeMinutes = minutes.coerceAtLeast(0)
    return if (safeMinutes >= 60 && safeMinutes % 60 == 0) {
        stringResource(R.string.tysha_duration_hours, safeMinutes / 60)
    } else if (safeMinutes >= 60) {
        stringResource(R.string.tysha_duration_hours_minutes, safeMinutes / 60, safeMinutes % 60)
    } else {
        stringResource(R.string.tysha_duration_minutes, safeMinutes)
    }
}

@Composable
private fun threatTypeLabel(type: ThreatType): String = when (type) {
    ThreatType.AIR_RAID -> stringResource(R.string.tysha_threat_air_raid)
    ThreatType.ARTILLERY -> stringResource(R.string.tysha_threat_artillery)
    ThreatType.URBAN_FIGHTS -> stringResource(R.string.tysha_threat_urban_fights)
    ThreatType.CHEMICAL -> stringResource(R.string.tysha_threat_chemical)
    ThreatType.NUCLEAR -> stringResource(R.string.tysha_threat_nuclear)
    ThreatType.UNKNOWN -> stringResource(R.string.tysha_threat_unknown)
}

private fun formatHourClock(hour: Int): String =
    String.format(Locale.US, "%02d:00", hour.coerceIn(0, 23))

private fun computeNiceChartCeiling(rawMaxMinutes: Int): Int = when {
    rawMaxMinutes <= 60 -> 60
    rawMaxMinutes <= 120 -> 120
    rawMaxMinutes <= 180 -> 180
    rawMaxMinutes <= 240 -> 240
    rawMaxMinutes <= 360 -> 360
    rawMaxMinutes <= 480 -> 480
    else -> ((rawMaxMinutes + 59) / 60) * 60
}
