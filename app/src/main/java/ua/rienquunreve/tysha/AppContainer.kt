package ua.rienquunreve.tysha

import android.content.Context
import okhttp3.OkHttpClient
import ua.rienquunreve.tysha.BuildConfig
import ua.rienquunreve.tysha.data.db.AlertsDao
import ua.rienquunreve.tysha.data.db.TyshaDatabase
import ua.rienquunreve.tysha.data.prefs.SettingsRepository
import ua.rienquunreve.tysha.data.provider.AlertsInUaProvider
import ua.rienquunreve.tysha.data.provider.DemoAlertsProvider
import ua.rienquunreve.tysha.data.provider.KpszsuFeedProvider
import ua.rienquunreve.tysha.data.provider.UbillingAlertsProvider
import ua.rienquunreve.tysha.data.repo.AlertsRepository
import ua.rienquunreve.tysha.domain.map.MapPolygonData
import ua.rienquunreve.tysha.domain.map.UkraineMapLoader
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val database: TyshaDatabase by lazy {
        TyshaDatabase.build(appContext)
    }

    val alertsDao: AlertsDao by lazy {
        database.alertsDao()
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }

    val ubillingProvider: UbillingAlertsProvider by lazy {
        UbillingAlertsProvider(client = httpClient)
    }

    val alertsInUaProvider: AlertsInUaProvider by lazy {
        AlertsInUaProvider(
            client = httpClient,
            tokenProvider = { BuildConfig.ALERTS_IN_UA_TOKEN }
        )
    }

    val demoProvider: DemoAlertsProvider by lazy {
        DemoAlertsProvider()
    }

    val kpszsuProvider: KpszsuFeedProvider by lazy {
        KpszsuFeedProvider(client = httpClient)
    }

    val alertsRepository: AlertsRepository by lazy {
        AlertsRepository(
            dao = alertsDao,
            settingsRepository = settingsRepository,
            ubillingProvider = ubillingProvider,
            alertsInUaProvider = alertsInUaProvider,
            kpszsuProvider = kpszsuProvider,
            demoProvider = demoProvider
        )
    }

    val mapData: MapPolygonData by lazy {
        UkraineMapLoader.loadFromAssets(appContext)
    }
}
