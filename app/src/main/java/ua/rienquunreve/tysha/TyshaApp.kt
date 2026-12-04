package ua.rienquunreve.tysha

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ua.rienquunreve.tysha.data.prefs.SettingsRepository
import ua.rienquunreve.tysha.notify.AlertsNotifier
import ua.rienquunreve.tysha.sync.AlertsSyncWorker
import ua.rienquunreve.tysha.widget.TyshaWidgetUpdater

class TyshaApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        AlertsSyncWorker.notifierFactory = { ctx ->
            AlertsNotifier(
                context = ctx,
                alertSmallIconRes = R.drawable.ic_notif_tysha,
                calmSmallIconRes = R.drawable.ic_notif_tysha
            )
        }
        AlertsSyncWorker.widgetUpdater = { ctx ->
            TyshaWidgetUpdater.updateAll(ctx)
        }

        AlertsNotifier(
            context = this,
            alertSmallIconRes = R.drawable.ic_notif_tysha,
            calmSmallIconRes = R.drawable.ic_notif_tysha
        ).createChannels()

        appScope.launch {
            val settings = runCatching { container.settingsRepository.current() }.getOrNull()
            if (settings == null || settings.notificationsEnabled) {
                AlertsSyncWorker.schedule(
                    context = this@TyshaApp,
                    intervalMinutes = settings?.pollIntervalMinutes
                        ?: SettingsRepository.MIN_POLL_INTERVAL_MINUTES
                )
            } else {
                AlertsSyncWorker.cancel(this@TyshaApp)
            }
        }
    }

    fun updateSyncSchedule(notificationsEnabled: Boolean, intervalMinutes: Int) {
        if (notificationsEnabled) {
            AlertsSyncWorker.schedule(this, intervalMinutes)
        } else {
            AlertsSyncWorker.cancel(this)
        }
    }

    fun refreshWidgetsAsync() {
        appScope.launch {
            TyshaWidgetUpdater.updateAll(this@TyshaApp)
        }
    }

    companion object {
        fun from(context: Context): TyshaApp = context.applicationContext as TyshaApp
    }
}
