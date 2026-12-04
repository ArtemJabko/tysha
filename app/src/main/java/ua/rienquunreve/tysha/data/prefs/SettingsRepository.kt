package ua.rienquunreve.tysha.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ua.rienquunreve.tysha.BuildConfig
import ua.rienquunreve.tysha.domain.model.ThemeMode
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

private val Context.tyshaSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tysha_settings"
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColors: Boolean = false,
    val watchedRegionIds: Set<String> = setOf(UkraineRegions.DEFAULT_REGION_ID),
    val primaryRegionId: String = UkraineRegions.DEFAULT_REGION_ID,
    val primaryDistrict: String = "",
    val onboardingCompleted: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val quietNightMode: Boolean = true,
    val nightStartHour: Int = 23,
    val nightEndHour: Int = 7,
    val loudForPrimaryAtNight: Boolean = false,
    val demoMode: Boolean = false,
    val alertsInUaToken: String = BuildConfig.ALERTS_IN_UA_TOKEN.trim(),
    val pollIntervalMinutes: Int = 15
)

class SettingsRepository(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.tyshaSettingsDataStore)

    private val cachedTokenRef = AtomicReference<String?>(BuildConfig.ALERTS_IN_UA_TOKEN.trim())

    val settings: Flow<AppSettings> = dataStore.data
        .catch { cause ->
            if (cause is IOException) {
                emit(emptyPreferences())
            } else {
                throw cause
            }
        }
        .map { prefs ->
            val mapped = prefs.toAppSettings()
            cachedTokenRef.set(mapped.alertsInUaToken)
            mapped
        }

    suspend fun current(): AppSettings = settings.first()

    fun peekCachedToken(): String? = cachedTokenRef.get()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setDynamicColors(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.DYNAMIC_COLORS] = enabled
        }
    }

    suspend fun setPrimaryRegion(regionId: String) {
        val validId = regionId.takeIf { UkraineRegions.findById(it) != null }
            ?: UkraineRegions.DEFAULT_REGION_ID
        dataStore.edit { prefs ->
            val previousPrimary = prefs[Keys.PRIMARY_REGION_ID]
            val currentWatched = prefs[Keys.WATCHED_REGION_IDS].orEmpty()
                .filter { UkraineRegions.findById(it) != null }
                .toMutableSet()
            currentWatched.add(validId)
            prefs[Keys.PRIMARY_REGION_ID] = validId
            if (previousPrimary != validId) {
                prefs[Keys.PRIMARY_DISTRICT] = ""
            }
            prefs[Keys.WATCHED_REGION_IDS] = currentWatched
        }
    }

    suspend fun completeOnboarding(regionId: String, district: String) {
        val validId = regionId.takeIf { UkraineRegions.findById(it) != null }
            ?: UkraineRegions.DEFAULT_REGION_ID
        val cleanedDistrict = district.trim()
        dataStore.edit { prefs ->
            val currentWatched = prefs[Keys.WATCHED_REGION_IDS].orEmpty()
                .filter { UkraineRegions.findById(it) != null }
                .toMutableSet()
            currentWatched.add(validId)
            prefs[Keys.PRIMARY_REGION_ID] = validId
            prefs[Keys.PRIMARY_DISTRICT] = cleanedDistrict
            prefs[Keys.WATCHED_REGION_IDS] = currentWatched
            prefs[Keys.ONBOARDING_COMPLETED] = true
        }
    }

    suspend fun setWatchedRegions(regionIds: Set<String>) {
        val validIds = regionIds.filter { UkraineRegions.findById(it) != null }.toSet()
            .ifEmpty { setOf(UkraineRegions.DEFAULT_REGION_ID) }
        dataStore.edit { prefs ->
            val currentPrimary = prefs[Keys.PRIMARY_REGION_ID] ?: UkraineRegions.DEFAULT_REGION_ID
            val nextPrimary = if (currentPrimary in validIds) currentPrimary else validIds.first()
            prefs[Keys.WATCHED_REGION_IDS] = validIds
            prefs[Keys.PRIMARY_REGION_ID] = nextPrimary
        }
    }

    suspend fun toggleWatchedRegion(regionId: String) {
        if (UkraineRegions.findById(regionId) == null) return
        dataStore.edit { prefs ->
            val currentPrimary = prefs[Keys.PRIMARY_REGION_ID] ?: UkraineRegions.DEFAULT_REGION_ID
            val currentWatched = (prefs[Keys.WATCHED_REGION_IDS] ?: setOf(currentPrimary))
                .filter { UkraineRegions.findById(it) != null }
                .toMutableSet()
            if (currentWatched.isEmpty()) {
                currentWatched.add(currentPrimary)
            }

            if (regionId in currentWatched) {
                if (currentWatched.size > 1) {
                    currentWatched.remove(regionId)
                    if (currentPrimary == regionId) {
                        prefs[Keys.PRIMARY_REGION_ID] = currentWatched.first()
                    }
                }
            } else {
                currentWatched.add(regionId)
            }
            prefs[Keys.WATCHED_REGION_IDS] = currentWatched
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setQuietNightMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.QUIET_NIGHT_MODE] = enabled
        }
    }

    suspend fun setNightWindow(startHour: Int, endHour: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.NIGHT_START_HOUR] = startHour.coerceIn(0, 23)
            prefs[Keys.NIGHT_END_HOUR] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun setLoudForPrimaryAtNight(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.LOUD_FOR_PRIMARY_AT_NIGHT] = enabled
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.DEMO_MODE] = enabled
        }
    }

    suspend fun setAlertsInUaToken(token: String) {
        val cleaned = token.trim()
        cachedTokenRef.set(cleaned)
        dataStore.edit { prefs ->
            prefs[Keys.ALERTS_IN_UA_TOKEN] = cleaned
        }
    }

    suspend fun setPollIntervalMinutes(minutes: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.POLL_INTERVAL_MINUTES] = minutes.coerceIn(MIN_POLL_INTERVAL_MINUTES, MAX_POLL_INTERVAL_MINUTES)
        }
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toAppSettings())
            writeAll(prefs, updated)
            cachedTokenRef.set(updated.alertsInUaToken)
        }
    }

    private fun writeAll(prefs: MutablePreferences, value: AppSettings) {
        val primary = value.primaryRegionId.takeIf { UkraineRegions.findById(it) != null }
            ?: UkraineRegions.DEFAULT_REGION_ID
        val watched = value.watchedRegionIds.filter { UkraineRegions.findById(it) != null }.toSet() + primary
        prefs[Keys.THEME_MODE] = value.themeMode.name
        prefs[Keys.DYNAMIC_COLORS] = value.dynamicColors
        prefs[Keys.WATCHED_REGION_IDS] = watched
        prefs[Keys.PRIMARY_REGION_ID] = primary
        prefs[Keys.PRIMARY_DISTRICT] = value.primaryDistrict.trim()
        prefs[Keys.ONBOARDING_COMPLETED] = value.onboardingCompleted
        prefs[Keys.NOTIFICATIONS_ENABLED] = value.notificationsEnabled
        prefs[Keys.QUIET_NIGHT_MODE] = value.quietNightMode
        prefs[Keys.NIGHT_START_HOUR] = value.nightStartHour.coerceIn(0, 23)
        prefs[Keys.NIGHT_END_HOUR] = value.nightEndHour.coerceIn(0, 23)
        prefs[Keys.LOUD_FOR_PRIMARY_AT_NIGHT] = value.loudForPrimaryAtNight
        prefs[Keys.DEMO_MODE] = value.demoMode
        prefs[Keys.ALERTS_IN_UA_TOKEN] = value.alertsInUaToken.trim()
        prefs[Keys.POLL_INTERVAL_MINUTES] = value.pollIntervalMinutes
            .coerceIn(MIN_POLL_INTERVAL_MINUTES, MAX_POLL_INTERVAL_MINUTES)
    }

    private fun Preferences.toAppSettings(): AppSettings {
        val theme = this[Keys.THEME_MODE]?.let { raw ->
            ThemeMode.entries.firstOrNull { it.name == raw }
        } ?: ThemeMode.SYSTEM

        val primary = this[Keys.PRIMARY_REGION_ID]?.takeIf { UkraineRegions.findById(it) != null }
            ?: UkraineRegions.DEFAULT_REGION_ID

        val rawWatched = this[Keys.WATCHED_REGION_IDS].orEmpty()
            .filter { UkraineRegions.findById(it) != null }
            .toSet()
        val watched = if (rawWatched.isEmpty()) setOf(primary) else rawWatched + primary

        return AppSettings(
            themeMode = theme,
            dynamicColors = this[Keys.DYNAMIC_COLORS] ?: false,
            watchedRegionIds = watched,
            primaryRegionId = primary,
            primaryDistrict = this[Keys.PRIMARY_DISTRICT].orEmpty().trim(),
            onboardingCompleted = this[Keys.ONBOARDING_COMPLETED] ?: false,
            notificationsEnabled = this[Keys.NOTIFICATIONS_ENABLED] ?: true,
            quietNightMode = this[Keys.QUIET_NIGHT_MODE] ?: true,
            nightStartHour = (this[Keys.NIGHT_START_HOUR] ?: 23).coerceIn(0, 23),
            nightEndHour = (this[Keys.NIGHT_END_HOUR] ?: 7).coerceIn(0, 23),
            loudForPrimaryAtNight = this[Keys.LOUD_FOR_PRIMARY_AT_NIGHT] ?: false,
            demoMode = this[Keys.DEMO_MODE] ?: false,
            alertsInUaToken = BuildConfig.ALERTS_IN_UA_TOKEN.trim(),
            pollIntervalMinutes = (this[Keys.POLL_INTERVAL_MINUTES] ?: 15)
                .coerceIn(MIN_POLL_INTERVAL_MINUTES, MAX_POLL_INTERVAL_MINUTES)
        )
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val WATCHED_REGION_IDS = stringSetPreferencesKey("watched_region_ids")
        val PRIMARY_REGION_ID = stringPreferencesKey("primary_region_id")
        val PRIMARY_DISTRICT = stringPreferencesKey("primary_district")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val QUIET_NIGHT_MODE = booleanPreferencesKey("quiet_night_mode")
        val NIGHT_START_HOUR = intPreferencesKey("night_start_hour")
        val NIGHT_END_HOUR = intPreferencesKey("night_end_hour")
        val LOUD_FOR_PRIMARY_AT_NIGHT = booleanPreferencesKey("loud_for_primary_at_night")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val ALERTS_IN_UA_TOKEN = stringPreferencesKey("alerts_in_ua_token")
        val POLL_INTERVAL_MINUTES = intPreferencesKey("poll_interval_minutes")
    }

    companion object {
        const val MIN_POLL_INTERVAL_MINUTES = 15
        const val MAX_POLL_INTERVAL_MINUTES = 60
    }
}
