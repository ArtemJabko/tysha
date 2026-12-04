package ua.rienquunreve.tysha.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.data.prefs.AppSettings
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.ThreatType
import ua.rienquunreve.tysha.domain.model.UaRegion
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicBoolean

class AlertsNotifier(
    context: Context,
    @DrawableRes private val alertSmallIconRes: Int = android.R.drawable.ic_dialog_alert,
    @DrawableRes private val calmSmallIconRes: Int = android.R.drawable.ic_dialog_info
) {
    private val appContext: Context = context.applicationContext
    private val channelsInitialized = AtomicBoolean(false)

    fun createChannels() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return

        val normalChannel = NotificationChannel(
            CHANNEL_ALERTS_NORMAL,
            appContext.getString(R.string.notif_channel_alerts_normal_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = appContext.getString(R.string.notif_channel_alerts_normal_desc)
            enableVibration(true)
            enableLights(true)
            lightColor = COLOR_ALERT_TERRACOTTA
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val quietNightChannel = NotificationChannel(
            CHANNEL_ALERTS_QUIET_NIGHT,
            appContext.getString(R.string.notif_channel_alerts_quiet_night_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = appContext.getString(R.string.notif_channel_alerts_quiet_night_desc)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val allClearChannel = NotificationChannel(
            CHANNEL_ALERTS_ALL_CLEAR,
            appContext.getString(R.string.notif_channel_alerts_all_clear_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = appContext.getString(R.string.notif_channel_alerts_all_clear_desc)
            enableVibration(false)
            enableLights(true)
            lightColor = COLOR_CLEAR_SAGE
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(
            listOf(normalChannel, quietNightChannel, allClearChannel)
        )
        channelsInitialized.set(true)
    }

    fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    fun notifyTransition(
        region: UaRegion,
        newState: AlertState,
        threatType: ThreatType,
        settings: AppSettings,
        currentHour: Int = LocalTime.now().hour
    ) {
        if (!settings.notificationsEnabled) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val notificationManager = NotificationManagerCompat.from(appContext)
        if (!notificationManager.areNotificationsEnabled()) return

        if (channelsInitialized.compareAndSet(false, true)) {
            createChannels()
        }

        val channelId = resolveChannelId(
            regionId = region.id,
            newState = newState,
            settings = settings,
            currentHour = currentHour
        )
        val isQuietNight = channelId == CHANNEL_ALERTS_QUIET_NIGHT

        val regionName = region.localizedName(resolveLanguageTag())
        val title = formatTitle(regionName = regionName, newState = newState)
        val body = formatBody(newState = newState, threatType = threatType)
        val notificationId = notificationIdForRegion(region)

        val accentColor = when (newState) {
            AlertState.ACTIVE -> COLOR_ALERT_TERRACOTTA
            AlertState.PARTIAL -> COLOR_PARTIAL_AMBER
            AlertState.CLEAR -> COLOR_CLEAR_SAGE
        }

        val smallIcon = if (newState == AlertState.CLEAR || isQuietNight) {
            calmSmallIconRes
        } else {
            alertSmallIconRes
        }

        val priority = when (channelId) {
            CHANNEL_ALERTS_NORMAL -> NotificationCompat.PRIORITY_HIGH
            CHANNEL_ALERTS_QUIET_NIGHT -> NotificationCompat.PRIORITY_LOW
            else -> NotificationCompat.PRIORITY_DEFAULT
        }

        val category = if (channelId == CHANNEL_ALERTS_NORMAL) {
            NotificationCompat.CATEGORY_ALARM
        } else {
            NotificationCompat.CATEGORY_STATUS
        }

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(accentColor)
            .setPriority(priority)
            .setCategory(category)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())

        if (isQuietNight) {
            builder
                .setSilent(true)
                .setSubText(appContext.getString(R.string.notif_subtext_quiet_night))
        }

        createLaunchPendingIntent(regionId = region.id, requestCode = notificationId)?.let { intent ->
            builder.setContentIntent(intent)
        }

        try {
            notificationManager.notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission may be revoked concurrently on Android 13+
        }
    }

    fun cancelForRegion(region: UaRegion) {
        NotificationManagerCompat.from(appContext).cancel(notificationIdForRegion(region))
    }

    fun cancelAll() {
        NotificationManagerCompat.from(appContext).cancelAll()
    }

    private fun resolveLanguageTag(): String {
        val locales = appContext.resources.configuration.locales
        return if (!locales.isEmpty) {
            locales[0].toLanguageTag()
        } else {
            "uk"
        }
    }

    private fun formatTitle(regionName: String, newState: AlertState): String {
        val resId = when (newState) {
            AlertState.ACTIVE -> R.string.notif_title_alert_active
            AlertState.PARTIAL -> R.string.notif_title_alert_partial
            AlertState.CLEAR -> R.string.notif_title_all_clear
        }
        return appContext.getString(resId, regionName)
    }

    private fun formatBody(newState: AlertState, threatType: ThreatType): String {
        if (newState == AlertState.CLEAR) {
            return appContext.getString(R.string.notif_body_all_clear)
        }
        val resId = when (threatType) {
            ThreatType.AIR_RAID -> R.string.notif_threat_air_raid
            ThreatType.ARTILLERY -> R.string.notif_threat_artillery
            ThreatType.URBAN_FIGHTS -> R.string.notif_threat_urban_fights
            ThreatType.CHEMICAL -> R.string.notif_threat_chemical
            ThreatType.NUCLEAR -> R.string.notif_threat_nuclear
            ThreatType.UNKNOWN -> R.string.notif_threat_unknown
        }
        return appContext.getString(resId)
    }

    private fun createLaunchPendingIntent(regionId: String, requestCode: Int): PendingIntent? {
        val launchIntent = appContext.packageManager
            .getLaunchIntentForPackage(appContext.packageName)
            ?: return null

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        launchIntent.putExtra(EXTRA_REGION_ID, regionId)

        return PendingIntent.getActivity(
            appContext,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ALERTS_NORMAL = "alerts_normal"
        const val CHANNEL_ALERTS_QUIET_NIGHT = "alerts_quiet_night"
        const val CHANNEL_ALERTS_ALL_CLEAR = "alerts_all_clear"

        const val EXTRA_REGION_ID = "ua.rienquunreve.tysha.extra.REGION_ID"

        private const val NOTIFICATION_ID_BASE = 2000
        private const val COLOR_ALERT_TERRACOTTA = 0xFFB77A60.toInt()
        private const val COLOR_PARTIAL_AMBER = 0xFFC2913E.toInt()
        private const val COLOR_CLEAR_SAGE = 0xFF5D664D.toInt()

        fun isInQuietNightWindow(hour: Int, startHour: Int, endHour: Int): Boolean {
            val normalizedHour = normalizeHour(hour)
            val normalizedStart = normalizeHour(startHour)
            val normalizedEnd = normalizeHour(endHour)
            if (normalizedStart == normalizedEnd) return false

            return if (normalizedStart < normalizedEnd) {
                normalizedHour in normalizedStart until normalizedEnd
            } else {
                normalizedHour >= normalizedStart || normalizedHour < normalizedEnd
            }
        }

        fun shouldUseQuietNightChannel(
            regionId: String,
            settings: AppSettings,
            currentHour: Int
        ): Boolean =
            settings.quietNightMode &&
                isInQuietNightWindow(
                    hour = currentHour,
                    startHour = settings.nightStartHour,
                    endHour = settings.nightEndHour
                ) &&
                !(settings.loudForPrimaryAtNight && regionId == settings.primaryRegionId)

        fun resolveChannelId(
            regionId: String,
            newState: AlertState,
            settings: AppSettings,
            currentHour: Int
        ): String {
            if (shouldUseQuietNightChannel(regionId, settings, currentHour)) {
                return CHANNEL_ALERTS_QUIET_NIGHT
            }
            return when (newState) {
                AlertState.CLEAR -> CHANNEL_ALERTS_ALL_CLEAR
                AlertState.PARTIAL, AlertState.ACTIVE -> CHANNEL_ALERTS_NORMAL
            }
        }

        fun notificationIdForRegion(region: UaRegion): Int =
            if (region.aiuUid > 0) {
                NOTIFICATION_ID_BASE + region.aiuUid
            } else {
                NOTIFICATION_ID_BASE + (region.id.hashCode() and 0x7FFF)
            }

        private fun normalizeHour(hour: Int): Int = ((hour % 24) + 24) % 24
    }
}
