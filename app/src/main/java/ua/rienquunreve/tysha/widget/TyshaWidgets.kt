package ua.rienquunreve.tysha.widget

import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider as dayNightColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.CancellationException
import ua.rienquunreve.tysha.AppContainer
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.TyshaApp
import ua.rienquunreve.tysha.data.prefs.AppSettings
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.AlertsSnapshot
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.ThemeMode
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.stats.AlertStatsCalculator
import ua.rienquunreve.tysha.ui.theme.LightTyshaExtendedColors
import ua.rienquunreve.tysha.ui.theme.NightTyshaExtendedColors
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MAIN_ACTIVITY_CLASS_NAME = "ua.rienquunreve.tysha.MainActivity"
private const val MILLIS_PER_MINUTE = 60_000L
private const val MEDIUM_MAX_REGIONS = 3
private val WIDGET_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

class TyshaSmallWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetData(context)
        val displayContext = resolveDisplayContext(context)
        val colors = resolveWidgetColors(context, data.settings)
        val openAppAction = openMainActivityAction(context)
        val model = buildSmallWidgetModel(displayContext, data)

        provideContent {
            TyshaSmallWidgetContent(
                model = model,
                colors = colors,
                openAppAction = openAppAction
            )
        }
    }
}

class TyshaSmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TyshaSmallWidget()
}

class TyshaMediumWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetData(context)
        val displayContext = resolveDisplayContext(context)
        val colors = resolveWidgetColors(context, data.settings)
        val openAppAction = openMainActivityAction(context)
        val model = buildMediumWidgetModel(displayContext, data)

        provideContent {
            TyshaMediumWidgetContent(
                model = model,
                colors = colors,
                openAppAction = openAppAction
            )
        }
    }
}

class TyshaMediumWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TyshaMediumWidget()
}

object TyshaWidgetUpdater {
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        try {
            TyshaSmallWidget().updateAll(appContext)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Ignore transient launcher/widget provider errors
        }
        try {
            TyshaMediumWidget().updateAll(appContext)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Ignore transient launcher/widget provider errors
        }
    }
}

private data class WidgetData(
    val settings: AppSettings,
    val snapshot: AlertsSnapshot?,
    val nowMs: Long
)

private data class SmallWidgetModel(
    val appName: String,
    val iconDescription: String,
    val regionName: String,
    val state: AlertState?,
    val statusLabel: String,
    val timeLabel: String,
    val isDemoMode: Boolean,
    val demoBadge: String
)

private data class MediumRegionRowModel(
    val regionName: String,
    val state: AlertState?,
    val statusLabel: String,
    val isPrimary: Boolean
)

private data class MediumWidgetModel(
    val appName: String,
    val iconDescription: String,
    val isDemoMode: Boolean,
    val demoBadge: String,
    val nationwideLabel: String,
    val hasNationwideAlerts: Boolean,
    val hasSnapshot: Boolean,
    val regions: List<MediumRegionRowModel>,
    val footerLeft: String,
    val footerRight: String
)

private data class WidgetColors(
    val cardBg: ColorProvider,
    val rowBg: ColorProvider,
    val ink: ColorProvider,
    val muted: ColorProvider,
    val clearDot: ColorProvider,
    val clearSoft: ColorProvider,
    val clearInk: ColorProvider,
    val partialDot: ColorProvider,
    val partialSoft: ColorProvider,
    val partialInk: ColorProvider,
    val activeDot: ColorProvider,
    val activeSoft: ColorProvider,
    val activeInk: ColorProvider
) {
    fun dotFor(state: AlertState?): ColorProvider = when (state) {
        AlertState.CLEAR -> clearDot
        AlertState.PARTIAL -> partialDot
        AlertState.ACTIVE -> activeDot
        null -> muted
    }

    fun pillBgFor(state: AlertState?): ColorProvider = when (state) {
        AlertState.CLEAR -> clearSoft
        AlertState.PARTIAL -> partialSoft
        AlertState.ACTIVE -> activeSoft
        null -> rowBg
    }

    fun textFor(state: AlertState?): ColorProvider = when (state) {
        AlertState.CLEAR -> clearInk
        AlertState.PARTIAL -> partialInk
        AlertState.ACTIVE -> activeInk
        null -> muted
    }
}

@Composable
private fun TyshaSmallWidgetContent(
    model: SmallWidgetModel,
    colors: WidgetColors,
    openAppAction: Action
) {
    val dotColor = colors.dotFor(model.state)
    val pillBg = colors.pillBgFor(model.state)
    val pillTextColor = colors.textFor(model.state)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(colors.cardBg)
            .cornerRadius(22.dp)
            .padding(14.dp)
            .clickable(openAppAction)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_notif_tysha),
                contentDescription = model.iconDescription,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(dotColor),
                modifier = GlanceModifier.size(14.dp)
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
                text = model.appName,
                style = TextStyle(
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
            if (model.isDemoMode) {
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = "· ${model.demoBadge}",
                    style = TextStyle(
                        color = colors.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        Text(
            text = model.regionName,
            style = TextStyle(
                color = colors.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 2
        )

        Spacer(modifier = GlanceModifier.height(8.dp))

        Row(
            modifier = GlanceModifier
                .background(pillBg)
                .cornerRadius(12.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .size(8.dp)
                    .cornerRadius(4.dp)
                    .background(dotColor)
            ) {}
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = model.statusLabel,
                style = TextStyle(
                    color = pillTextColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        Text(
            text = model.timeLabel,
            style = TextStyle(
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun TyshaMediumWidgetContent(
    model: MediumWidgetModel,
    colors: WidgetColors,
    openAppAction: Action
) {
    val headerIconTint = when {
        !model.hasSnapshot -> colors.muted
        model.hasNationwideAlerts -> colors.activeDot
        else -> colors.clearDot
    }
    val nationwideBg = when {
        !model.hasSnapshot -> colors.rowBg
        model.hasNationwideAlerts -> colors.activeSoft
        else -> colors.clearSoft
    }
    val nationwideText = when {
        !model.hasSnapshot -> colors.muted
        model.hasNationwideAlerts -> colors.activeInk
        else -> colors.clearInk
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(colors.cardBg)
            .cornerRadius(22.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(openAppAction)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_notif_tysha),
                contentDescription = model.iconDescription,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(headerIconTint),
                modifier = GlanceModifier.size(15.dp)
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = model.appName,
                style = TextStyle(
                    color = colors.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (model.isDemoMode) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                Text(
                    text = model.demoBadge,
                    style = TextStyle(
                        color = colors.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .background(nationwideBg)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = model.nationwideLabel,
                    style = TextStyle(
                        color = nationwideText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        Column(modifier = GlanceModifier.fillMaxWidth()) {
            model.regions.forEachIndexed { index, row ->
                if (index > 0) {
                    Spacer(modifier = GlanceModifier.height(4.dp))
                }
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(colors.rowBg)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(8.dp)
                            .cornerRadius(4.dp)
                            .background(colors.dotFor(row.state))
                    ) {}
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = row.regionName,
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(
                            color = colors.ink,
                            fontSize = 12.sp,
                            fontWeight = if (row.isPrimary) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = row.statusLabel,
                        style = TextStyle(
                            color = colors.textFor(row.state),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (model.footerLeft.isNotEmpty()) {
                Text(
                    text = model.footerLeft,
                    style = TextStyle(
                        color = colors.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = model.footerRight,
                style = TextStyle(
                    color = colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1
            )
        }
    }
}

private suspend fun loadWidgetData(context: Context): WidgetData {
    val container = (context.applicationContext as? TyshaApp)?.container ?: AppContainer(context)
    val settings = try {
        container.settingsRepository.current()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        AppSettings()
    }
    val snapshot = try {
        container.alertsRepository.getCachedSnapshot()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }
    return WidgetData(
        settings = settings,
        snapshot = snapshot,
        nowMs = System.currentTimeMillis()
    )
}

private fun resolveDisplayContext(context: Context): Context {
    val appLocale = AppCompatDelegate.getApplicationLocales()
        .takeIf { !it.isEmpty }
        ?.get(0)
        ?: return context
    val locales = context.resources.configuration.locales
    val currentLocale = if (!locales.isEmpty) locales[0] else null
    if (currentLocale?.language == appLocale.language) return context
    val config = Configuration(context.resources.configuration)
    config.setLocale(appLocale)
    return context.createConfigurationContext(config)
}

private fun resolveLanguageTag(context: Context): String {
    val locales = context.resources.configuration.locales
    val locale = if (!locales.isEmpty) locales[0] else Locale.getDefault()
    return locale.language
}

private fun openMainActivityAction(context: Context): Action =
    actionStartActivity(
        ComponentName(context.packageName, MAIN_ACTIVITY_CLASS_NAME)
    )

private fun resolveWidgetColors(context: Context, settings: AppSettings): WidgetColors {
    val lightBase = LightTyshaExtendedColors
    val nightBase = NightTyshaExtendedColors

    val lightCard: Color
    val nightCard: Color
    val lightRow: Color
    val nightRow: Color
    val lightInk: Color
    val nightInk: Color
    val lightMuted: Color
    val nightMuted: Color

    if (settings.dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynLight = dynamicLightColorScheme(context)
        val dynDark = dynamicDarkColorScheme(context)
        lightCard = dynLight.surfaceContainerLowest
        nightCard = dynDark.surfaceContainerLowest
        lightRow = dynLight.surfaceVariant
        nightRow = dynDark.surfaceVariant
        lightInk = dynLight.onSurface
        nightInk = dynDark.onSurface
        lightMuted = dynLight.onSurfaceVariant
        nightMuted = dynDark.onSurfaceVariant
    } else {
        lightCard = lightBase.cardBg
        nightCard = nightBase.cardBg
        lightRow = lightBase.softSurface
        nightRow = nightBase.softSurface
        lightInk = lightBase.ink
        nightInk = nightBase.ink
        lightMuted = lightBase.muted
        nightMuted = nightBase.muted
    }

    val mode = settings.themeMode
    return WidgetColors(
        cardBg = adaptiveColor(mode, lightCard, nightCard),
        rowBg = adaptiveColor(mode, lightRow, nightRow),
        ink = adaptiveColor(mode, lightInk, nightInk),
        muted = adaptiveColor(mode, lightMuted, nightMuted),
        clearDot = adaptiveColor(mode, lightBase.clearSage, nightBase.clearSage),
        clearSoft = adaptiveColor(mode, lightBase.clearSageSoft, nightBase.clearSageSoft),
        clearInk = adaptiveColor(mode, lightBase.clearSageInk, nightBase.clearSageInk),
        partialDot = adaptiveColor(mode, lightBase.partialAmber, nightBase.partialAmber),
        partialSoft = adaptiveColor(mode, lightBase.partialAmberSoft, nightBase.partialAmberSoft),
        partialInk = adaptiveColor(mode, lightBase.partialAmberInk, nightBase.partialAmberInk),
        activeDot = adaptiveColor(mode, lightBase.alertTerracotta, nightBase.alertTerracotta),
        activeSoft = adaptiveColor(mode, lightBase.alertTerracottaSoft, nightBase.alertTerracottaSoft),
        activeInk = adaptiveColor(mode, lightBase.alertTerracottaInk, nightBase.alertTerracottaInk)
    )
}

private fun adaptiveColor(themeMode: ThemeMode, light: Color, night: Color): ColorProvider =
    when (themeMode) {
        ThemeMode.LIGHT -> ColorProvider(light)
        ThemeMode.NIGHT -> ColorProvider(night)
        ThemeMode.SYSTEM -> dayNightColorProvider(day = light, night = night)
    }

private fun buildSmallWidgetModel(context: Context, data: WidgetData): SmallWidgetModel {
    val languageTag = resolveLanguageTag(context)
    val primaryRegion = resolvePrimaryRegion(data.settings)
    val snapshot = data.snapshot
    val status: RegionAlertStatus? = snapshot?.statusFor(primaryRegion.id)

    val statusLabel = statusLabelFor(context, status?.state)
    val timeLabel = when {
        snapshot == null -> context.getString(R.string.widget_tap_to_update)
        status != null && status.state != AlertState.CLEAR &&
            status.changedAtMs != null && status.changedAtMs > 0L -> {
            formatElapsed(context, status.changedAtMs, data.nowMs)
        }
        else -> formatUpdatedAt(context, snapshot.fetchedAtMs)
    }

    return SmallWidgetModel(
        appName = context.getString(R.string.app_name),
        iconDescription = context.getString(R.string.widget_icon_description),
        regionName = primaryRegion.localizedName(languageTag),
        state = status?.state,
        statusLabel = statusLabel,
        timeLabel = timeLabel,
        isDemoMode = data.settings.demoMode,
        demoBadge = context.getString(R.string.widget_demo_badge)
    )
}

private fun buildMediumWidgetModel(context: Context, data: WidgetData): MediumWidgetModel {
    val languageTag = resolveLanguageTag(context)
    val primaryRegion = resolvePrimaryRegion(data.settings)
    val snapshot = data.snapshot

    val canonicalIndex = UkraineRegions.all
        .mapIndexed { index, region -> region.id to index }
        .toMap()

    val otherWatched = data.settings.watchedRegionIds
        .asSequence()
        .filter { it != primaryRegion.id }
        .mapNotNull { UkraineRegions.findById(it) }
        .sortedWith(
            compareByDescending<UaRegion> { region ->
                statePriority(snapshot?.statusFor(region.id)?.state)
            }.thenBy { region ->
                canonicalIndex[region.id] ?: Int.MAX_VALUE
            }
        )
        .toList()

    val orderedWatched = listOf(primaryRegion) + otherWatched
    val visibleRegions = orderedWatched.take(MEDIUM_MAX_REGIONS)
    val overflowCount = (orderedWatched.size - visibleRegions.size).coerceAtLeast(0)

    val rows = visibleRegions.map { region ->
        val state = snapshot?.statusFor(region.id)?.state
        MediumRegionRowModel(
            regionName = region.localizedName(languageTag),
            state = state,
            statusLabel = statusLabelFor(context, state),
            isPrimary = region.id == primaryRegion.id
        )
    }

    val alertedCount = snapshot?.alertedCount ?: 0
    val nationwideLabel = when {
        snapshot == null -> context.getString(R.string.widget_status_pending)
        alertedCount == 0 -> context.getString(R.string.widget_nationwide_quiet)
        else -> context.getString(R.string.widget_nationwide_alerts, alertedCount)
    }

    val footerLeft = when {
        overflowCount > 0 -> context.getString(R.string.widget_more_regions, overflowCount)
        snapshot != null -> context.getString(
            R.string.widget_nationwide_ratio,
            alertedCount,
            UkraineRegions.all.size
        )
        else -> ""
    }

    val footerRight = if (snapshot != null) {
        formatUpdatedAt(context, snapshot.fetchedAtMs)
    } else {
        context.getString(R.string.widget_tap_to_update)
    }

    return MediumWidgetModel(
        appName = context.getString(R.string.app_name),
        iconDescription = context.getString(R.string.widget_icon_description),
        isDemoMode = data.settings.demoMode,
        demoBadge = context.getString(R.string.widget_demo_badge),
        nationwideLabel = nationwideLabel,
        hasNationwideAlerts = alertedCount > 0,
        hasSnapshot = snapshot != null,
        regions = rows,
        footerLeft = footerLeft,
        footerRight = footerRight
    )
}

private fun resolvePrimaryRegion(settings: AppSettings): UaRegion =
    UkraineRegions.findById(settings.primaryRegionId)
        ?: UkraineRegions.findById(UkraineRegions.DEFAULT_REGION_ID)
        ?: UkraineRegions.all.first()

private fun statePriority(state: AlertState?): Int = when (state) {
    AlertState.ACTIVE -> 2
    AlertState.PARTIAL -> 1
    AlertState.CLEAR -> 0
    null -> 0
}

private fun statusLabelFor(context: Context, state: AlertState?): String = when (state) {
    AlertState.CLEAR -> context.getString(R.string.widget_status_quiet)
    AlertState.PARTIAL -> context.getString(R.string.widget_status_partial)
    AlertState.ACTIVE -> context.getString(R.string.widget_status_alert)
    null -> context.getString(R.string.widget_status_pending)
}

private fun formatElapsed(context: Context, startedAtMs: Long, nowMs: Long): String {
    val elapsedMinutes = ((nowMs - startedAtMs).coerceAtLeast(0L) / MILLIS_PER_MINUTE).toInt()
    return when {
        elapsedMinutes < 1 -> context.getString(R.string.widget_elapsed_just_now)
        elapsedMinutes < 60 -> context.getString(R.string.widget_elapsed_minutes, elapsedMinutes)
        else -> context.getString(
            R.string.widget_elapsed_hours_minutes,
            elapsedMinutes / 60,
            elapsedMinutes % 60
        )
    }
}

private fun formatUpdatedAt(context: Context, fetchedAtMs: Long): String {
    val timeText = Instant.ofEpochMilli(fetchedAtMs)
        .atZone(AlertStatsCalculator.KYIV_ZONE)
        .format(WIDGET_TIME_FORMATTER)
    return context.getString(R.string.widget_updated_at, timeText)
}
