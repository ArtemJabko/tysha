package ua.rienquunreve.tysha.sync

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import ua.rienquunreve.tysha.AppContainer
import ua.rienquunreve.tysha.TyshaApp
import ua.rienquunreve.tysha.data.prefs.SettingsRepository
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.notify.AlertsNotifier
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class AlertsSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? TyshaApp)?.container
            ?: AppContainer(applicationContext)

        val refreshResult = try {
            container.alertsRepository.refresh(fallbackToCache = false)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure()
            }
        }

        val settings = container.settingsRepository.current()
        if (settings.notificationsEnabled && refreshResult.transitions.isNotEmpty()) {
            val notifier = notifierFactory?.invoke(applicationContext)
                ?: AlertsNotifier(applicationContext)
            notifier.createChannels()

            val currentHour = LocalTime.now().hour
            for (transition in refreshResult.transitions) {
                if (transition.regionId !in settings.watchedRegionIds) continue
                val region = UkraineRegions.findById(transition.regionId) ?: continue
                notifier.notifyTransition(
                    region = region,
                    newState = transition.newState,
                    threatType = transition.threatType,
                    settings = settings,
                    currentHour = currentHour
                )
            }
        }

        updateGlanceWidgets(applicationContext)
        return Result.success()
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "tysha_alerts_periodic_sync"
        const val UNIQUE_ONE_TIME_WORK_NAME = "tysha_alerts_immediate_sync"
        const val WORK_TAG = "tysha_alerts_sync"
        const val MIN_INTERVAL_MINUTES = 15L

        private const val MAX_RETRY_ATTEMPTS = 3
        private const val BACKOFF_DELAY_SECONDS = 30L

        @Volatile
        var widgetUpdater: (suspend (Context) -> Unit)? = null

        @Volatile
        var notifierFactory: ((Context) -> AlertsNotifier)? = null

        fun schedule(
            context: Context,
            intervalMinutes: Int = SettingsRepository.MIN_POLL_INTERVAL_MINUTES
        ) {
            val safeIntervalMinutes = intervalMinutes
                .toLong()
                .coerceAtLeast(MIN_INTERVAL_MINUTES)

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<AlertsSyncWorker>(
                repeatInterval = safeIntervalMinutes,
                repeatIntervalTimeUnit = TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_DELAY_SECONDS,
                    TimeUnit.SECONDS
                )
                .addTag(WORK_TAG)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<AlertsSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_DELAY_SECONDS,
                    TimeUnit.SECONDS
                )
                .addTag(WORK_TAG)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
            workManager.cancelUniqueWork(UNIQUE_ONE_TIME_WORK_NAME)
        }

        suspend fun updateGlanceWidgets(context: Context) {
            val appContext = context.applicationContext
            val customUpdater = widgetUpdater
            if (customUpdater != null) {
                try {
                    customUpdater(appContext)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Non-fatal widget error should not fail alert sync
                }
                return
            }

            val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return
            val providers = try {
                appWidgetManager.getInstalledProvidersForPackage(appContext.packageName, null)
                    .orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }

            for (providerInfo in providers) {
                val component = providerInfo.provider ?: continue
                val widgetIds = appWidgetManager.getAppWidgetIds(component)
                if (widgetIds.isEmpty()) continue

                val updatedDirectly = tryUpdateGlanceReceiver(appContext, component.className)
                if (!updatedDirectly) {
                    sendAppWidgetUpdateBroadcast(appContext, component, widgetIds)
                }
            }
        }

        private suspend fun tryUpdateGlanceReceiver(
            context: Context,
            className: String
        ): Boolean {
            return try {
                val clazz = Class.forName(className)
                if (!GlanceAppWidgetReceiver::class.java.isAssignableFrom(clazz)) {
                    return false
                }
                val receiver = clazz.getDeclaredConstructor().newInstance() as? GlanceAppWidgetReceiver
                    ?: return false
                val glanceWidget = receiver.glanceAppWidget
                val glanceIds = GlanceAppWidgetManager(context).getGlanceIds(glanceWidget.javaClass)
                if (glanceIds.isEmpty()) {
                    return false
                }
                for (glanceId in glanceIds) {
                    glanceWidget.update(context, glanceId)
                }
                true
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                false
            }
        }

        private fun sendAppWidgetUpdateBroadcast(
            context: Context,
            component: ComponentName,
            widgetIds: IntArray
        ) {
            try {
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
                    this.component = component
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds)
                }
                context.sendBroadcast(intent)
            } catch (_: Throwable) {
                // Non-fatal broadcast error should not fail alert sync
            }
        }
    }
}
