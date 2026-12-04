package ua.rienquunreve.tysha.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.ThreatType
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.stats.AlertStatsCalculator
import ua.rienquunreve.tysha.domain.threats.AirForcePost
import ua.rienquunreve.tysha.domain.threats.AirTargetType
import ua.rienquunreve.tysha.ui.theme.TyshaTheme
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HISTORY_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun AlertHistoryScreen(
    historyEvents: List<AlertHistoryEvent>,
    airForcePosts: List<AirForcePost>,
    watchedRegionIds: Set<String>,
    selectedRegionFilterId: String?, // null = all
    isRefreshing: Boolean,
    onSelectRegionFilter: (String?) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = TyshaTheme.colors
    val configuration = LocalConfiguration.current
    val lang = remember(configuration) {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val rawTag = if (!appLocales.isEmpty) {
            appLocales[0]?.language
        } else {
            val sysLocales = configuration.locales
            if (!sysLocales.isEmpty) sysLocales[0].language else "uk"
        }
        when (rawTag?.lowercase()?.substringBefore('-')?.substringBefore('_')) {
            "en" -> "en"
            "ru" -> "ru"
            else -> "uk"
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val nowMs = remember(historyEvents, airForcePosts, isRefreshing) {
        System.currentTimeMillis()
    }

    val filterRegions = remember(watchedRegionIds, selectedRegionFilterId) {
        val watched = UkraineRegions.all.filter { it.id in watchedRegionIds }
        if (selectedRegionFilterId != null && watched.none { it.id == selectedRegionFilterId }) {
            val extra = UkraineRegions.byId[selectedRegionFilterId]
            if (extra != null) watched + extra else watched
        } else {
            watched
        }
    }

    val filteredEvents = remember(historyEvents, selectedRegionFilterId) {
        val base = if (selectedRegionFilterId == null) {
            historyEvents
        } else {
            historyEvents.filter { it.regionId == selectedRegionFilterId }
        }
        base.sortedByDescending { it.startedAtMs }
    }

    val groupedEvents = remember(filteredEvents) {
        filteredEvents.groupBy { event ->
            Instant.ofEpochMilli(event.startedAtMs)
                .atZone(AlertStatsCalculator.KYIV_ZONE)
                .toLocalDate()
        }
    }

    val sortedPosts = remember(airForcePosts) {
        airForcePosts.sortedByDescending { it.timestampMs }
    }

    val todayKyiv = remember(nowMs) {
        Instant.ofEpochMilli(nowMs)
            .atZone(AlertStatsCalculator.KYIV_ZONE)
            .toLocalDate()
    }

    val dayMonthFormatter = remember(lang) {
        val locale = when (lang) {
            "en" -> Locale.ENGLISH
            "ru" -> Locale.forLanguageTag("ru-RU")
            else -> Locale.forLanguageTag("uk-UA")
        }
        DateTimeFormatter.ofPattern("dd MMMM", locale)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        AlertHistoryTopBar(
            title = tr(lang, "Історія тривог", "Alert history", "История тревог"),
            isRefreshing = isRefreshing,
            lang = lang,
            onRefresh = onRefresh,
            onBack = onBack
        )

        SegmentedFeedTabs(
            selectedTab = selectedTab,
            lang = lang,
            onSelectTab = { selectedTab = it },
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "region_filter_chips") {
                    HistoryRegionFilterRow(
                        regions = filterRegions,
                        selectedRegionFilterId = selectedRegionFilterId,
                        lang = lang,
                        onSelectRegionFilter = onSelectRegionFilter
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                if (filteredEvents.isEmpty()) {
                    item(key = "alerts_empty_state") {
                        EmptyAlertsHistoryCard(
                            hasRegionFilter = selectedRegionFilterId != null,
                            lang = lang
                        )
                    }
                } else {
                    groupedEvents.forEach { (date, dayEvents) ->
                        item(key = "day_header_$date") {
                            DaySectionHeader(
                                label = formatDaySectionLabel(
                                    date = date,
                                    today = todayKyiv,
                                    formatter = dayMonthFormatter,
                                    lang = lang
                                ),
                                count = dayEvents.size
                            )
                        }

                        items(
                            items = dayEvents,
                            key = { event -> "${event.id}_${event.regionId}_${event.startedAtMs}" }
                        ) { event ->
                            AlertHistoryEventCard(
                                event = event,
                                nowMs = nowMs,
                                lang = lang
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (sortedPosts.isEmpty()) {
                    item(key = "feed_empty_state") {
                        EmptyAirForceFeedCard(lang = lang)
                    }
                } else {
                    items(
                        items = sortedPosts,
                        key = { post -> "${post.id}_${post.timestampMs}" }
                    ) { post ->
                        AirForcePostCard(
                            post = post,
                            nowMs = nowMs,
                            lang = lang
                        )
                    }
                }

                item(key = "feed_attribution_footer") {
                    Text(
                        text = tr(
                            lang,
                            "Відкриті повідомлення Повітряних сил ЗСУ (@kpszsu)",
                            "Public updates from the Air Force of Ukraine (@kpszsu)",
                            "Открытые сообщения Воздушных сил ВСУ (@kpszsu)"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertHistoryTopBar(
    title: String,
    isRefreshing: Boolean,
    lang: String,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colors.softSurface,
            border = BorderStroke(1.dp, colors.hairline)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = tr(lang, "Назад", "Back", "Назад"),
                    tint = colors.ink,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Surface(
            shape = CircleShape,
            color = colors.softSurface,
            border = BorderStroke(1.dp, colors.hairline)
        ) {
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.size(40.dp)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.alertTerracottaInk
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = tr(lang, "Оновити", "Refresh", "Обновить"),
                        tint = colors.ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentedFeedTabs(
    selectedTab: Int,
    lang: String,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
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
            SegmentedTabButton(
                label = tr(lang, "Історія тривог", "Alerts", "История тревог"),
                isSelected = selectedTab == 0,
                onClick = { onSelectTab(0) },
                modifier = Modifier.weight(1f)
            )
            SegmentedTabButton(
                label = tr(lang, "Зведення ПС ЗСУ", "Air Force feed", "Сводки ВС ВСУ"),
                isSelected = selectedTab == 1,
                onClick = { onSelectTab(1) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SegmentedTabButton(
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 12.dp)
        )
    }
}

@Composable
private fun HistoryRegionFilterRow(
    regions: List<UaRegion>,
    selectedRegionFilterId: String?,
    lang: String,
    onSelectRegionFilter: (String?) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "filter_all") {
            RegionFilterPill(
                label = tr(lang, "Усі", "All", "Все"),
                isSelected = selectedRegionFilterId == null,
                onClick = { onSelectRegionFilter(null) }
            )
        }
        items(items = regions, key = { it.id }) { region ->
            RegionFilterPill(
                label = region.localizedName(lang),
                isSelected = selectedRegionFilterId == region.id,
                onClick = { onSelectRegionFilter(region.id) }
            )
        }
    }
}

@Composable
private fun RegionFilterPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .semantics {
                role = Role.Tab
                selected = isSelected
            }
            .clickable(onClick = onClick),
        color = if (isSelected) colors.alertTerracottaSoft else colors.cardBg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) colors.alertTerracotta else colors.hairline
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected) colors.ink else colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun DaySectionHeader(
    label: String,
    count: Int
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink
        )
        Surface(
            color = colors.softSurface,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, colors.hairline)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertHistoryEventCard(
    event: AlertHistoryEvent,
    nowMs: Long,
    lang: String
) {
    val colors = TyshaTheme.colors
    val isOngoing = event.endedAtMs == null
    val effectiveEndMs = event.endedAtMs ?: nowMs
    val durationMinutes = ((effectiveEndMs - event.startedAtMs).coerceAtLeast(0L) / 60_000L).toInt()

    val regionName = remember(event.regionId, lang) {
        UkraineRegions.byId[event.regionId]?.localizedName(lang) ?: event.regionId
    }

    val startTimeLabel = remember(event.startedAtMs) {
        Instant.ofEpochMilli(event.startedAtMs)
            .atZone(AlertStatsCalculator.KYIV_ZONE)
            .format(HISTORY_TIME_FORMATTER)
    }
    val endTimeLabel = remember(event.endedAtMs, lang) {
        if (event.endedAtMs != null) {
            Instant.ofEpochMilli(event.endedAtMs)
                .atZone(AlertStatsCalculator.KYIV_ZONE)
                .format(HISTORY_TIME_FORMATTER)
        } else {
            tr(lang, "Триває...", "Ongoing...", "Идёт...")
        }
    }

    val isNightAlert = remember(event.startedAtMs, effectiveEndMs) {
        AlertStatsCalculator.nightOverlapMinutes(
            startMs = event.startedAtMs,
            endMs = effectiveEndMs
        ) > 0
    }

    val durationText = formatDuration(durationMinutes, lang)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isOngoing) colors.alertTerracotta else colors.hairline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isOngoing -> colors.alertTerracotta
                                isNightAlert -> colors.alertTerracotta.copy(alpha = 0.78f)
                                else -> colors.partialAmber
                            }
                        )
                )

                Text(
                    text = regionName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (isNightAlert) {
                    Surface(
                        color = colors.alertTerracottaSoft,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = tr(lang, "Нічна 🌙", "Night 🌙", "Ночная 🌙"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.alertTerracottaInk,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (isOngoing) colors.alertTerracottaInk else colors.muted,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "$startTimeLabel – $endTimeLabel · $durationText",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isOngoing) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isOngoing) colors.alertTerracottaInk else colors.ink
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = colors.softSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.hairline)
                ) {
                    Text(
                        text = threatTypeLabel(event.threatType, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                if (isOngoing) {
                    Surface(
                        color = colors.alertTerracottaSoft,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.alertTerracotta.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = tr(lang, "Активна зараз", "Active now", "Активна сейчас"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.alertTerracottaInk,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAlertsHistoryCard(
    hasRegionFilter: Boolean,
    lang: String
) {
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
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (hasRegionFilter) {
                        tr(
                            lang,
                            "Для обраного регіону тривог поки немає",
                            "No alerts recorded for this region",
                            "Для выбранного региона тревог пока нет"
                        )
                    } else {
                        tr(
                            lang,
                            "Історія тривог поки порожня",
                            "No alert history yet",
                            "История тревог пока пуста"
                        )
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink
                )
                Text(
                    text = tr(
                        lang,
                        "Тривоги записуються автоматично з часом та зберігаються в архіві 30 днів за відповідного налаштування.",
                        "Alerts are logged automatically over time and archived for 30 days when configured.",
                        "Тревоги записываются автоматически со временем и хранятся в архиве 30 дней при соответствующей настройке."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AirForcePostCard(
    post: AirForcePost,
    nowMs: Long,
    lang: String
) {
    val colors = TyshaTheme.colors
    val relativeTime = remember(post.timestampMs, nowMs, lang) {
        formatRelativeTime(post.timestampMs, nowMs, lang)
    }
    val place = remember(post.placeLabel) {
        post.placeLabel.trim().takeIf { it.isNotEmpty() }
    }

    val (chipBg, chipFg, chipBorder) = when (post.detectedType) {
        AirTargetType.JET_UAV,
        AirTargetType.MISSILE,
        AirTargetType.BALLISTIC -> Triple(
            colors.alertTerracottaSoft,
            colors.alertTerracottaInk,
            colors.alertTerracotta.copy(alpha = 0.35f)
        )
        AirTargetType.UAV,
        AirTargetType.KAB -> Triple(
            colors.partialAmberSoft,
            colors.partialAmberInk,
            colors.partialAmber.copy(alpha = 0.35f)
        )
        AirTargetType.RECON -> Triple(
            colors.clearSageSoft,
            colors.clearSageInk,
            colors.clearSage.copy(alpha = 0.35f)
        )
        AirTargetType.UNKNOWN -> Triple(
            colors.softSurface,
            colors.muted,
            colors.hairline
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = chipBg,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, chipBorder)
                    ) {
                        Text(
                            text = airTargetTypeLabel(post.detectedType, lang),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = chipFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    if (place != null) {
                        Surface(
                            color = colors.softSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.hairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = colors.muted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = place,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Text(
                text = post.text.trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink
            )
        }
    }
}

@Composable
private fun EmptyAirForceFeedCard(lang: String) {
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
                    .background(colors.softSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = tr(
                        lang,
                        "Повідомлень поки немає",
                        "No Air Force updates yet",
                        "Сообщений пока нет"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink
                )
                Text(
                    text = tr(
                        lang,
                        "Натисніть оновлення вгорі, щоб завантажити останні відкриті зведення @kpszsu.",
                        "Tap refresh above to fetch the latest public @kpszsu updates.",
                        "Нажмите обновление вверху, чтобы загрузить последние открытые сводки @kpszsu."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }
        }
    }
}

private fun formatDaySectionLabel(
    date: LocalDate,
    today: LocalDate,
    formatter: DateTimeFormatter,
    lang: String
): String = when (date) {
    today -> tr(lang, "Сьогодні", "Today", "Сегодня")
    today.minusDays(1) -> tr(lang, "Вчора", "Yesterday", "Вчера")
    else -> date.format(formatter)
}

private fun formatDuration(totalMinutes: Int, lang: String): String {
    val safeMinutes = totalMinutes.coerceAtLeast(0)
    val hours = safeMinutes / 60
    val minutes = safeMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> tr(
            lang,
            "$hours год $minutes хв",
            "$hours h $minutes min",
            "$hours ч $minutes мин"
        )
        hours > 0 -> tr(lang, "$hours год", "$hours h", "$hours ч")
        else -> tr(lang, "$minutes хв", "$minutes min", "$minutes мин")
    }
}

private fun formatRelativeTime(timestampMs: Long, nowMs: Long, lang: String): String {
    val diffMinutes = ((nowMs - timestampMs).coerceAtLeast(0L) / 60_000L).toInt()
    if (diffMinutes < 1) {
        return tr(lang, "Щойно", "Just now", "Только что")
    }
    if (diffMinutes < 60) {
        return tr(lang, "$diffMinutes хв тому", "$diffMinutes min ago", "$diffMinutes мин назад")
    }
    val diffHours = diffMinutes / 60
    if (diffHours < 24) {
        return tr(lang, "$diffHours год тому", "$diffHours h ago", "$diffHours ч назад")
    }
    val diffDays = diffHours / 24
    return tr(lang, "$diffDays дн тому", "$diffDays d ago", "$diffDays дн назад")
}

private fun threatTypeLabel(type: ThreatType, lang: String): String = when (type) {
    ThreatType.AIR_RAID -> tr(lang, "Повітряна тривога", "Air raid", "Воздушная тревога")
    ThreatType.ARTILLERY -> tr(lang, "Артобстріл", "Artillery", "Артобстрел")
    ThreatType.URBAN_FIGHTS -> tr(lang, "Вуличні бої", "Urban combat", "Уличные бои")
    ThreatType.CHEMICAL -> tr(lang, "Хімічна загроза", "Chemical threat", "Химическая угроза")
    ThreatType.NUCLEAR -> tr(lang, "Радіаційна загроза", "Radiation threat", "Радиационная угроза")
    ThreatType.UNKNOWN -> tr(lang, "Тривога", "Alert", "Тревога")
}

private fun airTargetTypeLabel(type: AirTargetType, lang: String): String = when (type) {
    AirTargetType.JET_UAV -> tr(lang, "Реактивний БпЛА", "Jet UAV", "Реактивный БпЛА")
    AirTargetType.UAV -> tr(lang, "БпЛА", "UAV", "БпЛА")
    AirTargetType.MISSILE -> tr(lang, "Ракета", "Missile", "Ракета")
    AirTargetType.BALLISTIC -> tr(lang, "Балістика", "Ballistic", "Баллистика")
    AirTargetType.KAB -> tr(lang, "КАБ", "Guided bomb", "КАБ")
    AirTargetType.RECON -> tr(lang, "Розвідка", "Recon UAV", "Разведка")
    AirTargetType.UNKNOWN -> tr(lang, "Повідомлення", "Notice", "Сообщение")
}

private fun tr(lang: String, uk: String, en: String, ru: String): String = when (lang) {
    "en" -> en
    "ru" -> ru
    else -> uk
}
