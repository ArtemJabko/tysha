package ua.rienquunreve.tysha.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.rienquunreve.tysha.AppContainer
import ua.rienquunreve.tysha.data.prefs.AppSettings
import ua.rienquunreve.tysha.data.prefs.SettingsRepository
import ua.rienquunreve.tysha.data.repo.AlertsRepository
import ua.rienquunreve.tysha.domain.map.MapPolygonData
import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.AlertsSnapshot
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.SleepAlertStats
import ua.rienquunreve.tysha.domain.model.ThemeMode
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.stats.AlertStatsCalculator
import ua.rienquunreve.tysha.domain.threats.AirForcePost
import ua.rienquunreve.tysha.domain.threats.AirTargetMarker
import ua.rienquunreve.tysha.domain.threats.KpszsuFeedResult
import java.util.concurrent.atomic.AtomicInteger

data class TyshaUiState(
    val mapData: MapPolygonData,
    val snapshot: AlertsSnapshot? = null,
    val settings: AppSettings = AppSettings(),
    val settingsLoaded: Boolean = false,
    val watchedRegions: List<UaRegion> = listOfNotNull(
        UkraineRegions.findById(UkraineRegions.DEFAULT_REGION_ID)
    ),
    val selectedRegionId: String = UkraineRegions.DEFAULT_REGION_ID,
    val statsPeriodDays: Int = DEFAULT_STATS_PERIOD_DAYS,
    val stats: SleepAlertStats = SleepAlertStats(
        totalAlertMinutes = 0,
        nightAlertMinutes = 0,
        alertCount = 0,
        longestMinutes = 0,
        dailyMinutes = emptyList()
    ),
    val recentHistory: List<AlertHistoryEvent> = emptyList(),
    val allHistoryEvents: List<AlertHistoryEvent> = emptyList(),
    val threats: KpszsuFeedResult? = null,
    val showTargets: Boolean = true,
    val selectedTargetId: String? = null,
    val historyRegionFilterId: String? = null,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
) {
    val activeTargets: List<AirTargetMarker>
        get() = threats?.activeTargets.orEmpty()

    val airForcePosts: List<AirForcePost>
        get() = threats?.recentPosts.orEmpty()
    val selectedRegion: UaRegion
        get() = UkraineRegions.findById(selectedRegionId)
            ?: UkraineRegions.findById(settings.primaryRegionId)
            ?: UkraineRegions.all.first()

    val primaryRegion: UaRegion
        get() = UkraineRegions.findById(settings.primaryRegionId)
            ?: UkraineRegions.all.first()

    val primaryDistrict: String
        get() = settings.primaryDistrict

    val selectedRegionStatus: RegionAlertStatus
        get() = snapshot?.statusFor(selectedRegionId)
            ?: RegionAlertStatus(regionId = selectedRegionId, state = AlertState.CLEAR)

    val primaryRegionStatus: RegionAlertStatus
        get() = snapshot?.statusFor(settings.primaryRegionId)
            ?: RegionAlertStatus(regionId = settings.primaryRegionId, state = AlertState.CLEAR)

    val isSelectedRegionWatched: Boolean
        get() = selectedRegionId in settings.watchedRegionIds

    val isSelectedRegionPrimary: Boolean
        get() = selectedRegionId == settings.primaryRegionId

    val isQuietNightActive: Boolean
        get() = settings.quietNightMode && AlertStatsCalculator.isQuietNightNow(
            nowMs = System.currentTimeMillis(),
            nightStartHour = settings.nightStartHour,
            nightEndHour = settings.nightEndHour
        )

    companion object {
        const val PERIOD_WEEK_DAYS = 7
        const val PERIOD_MONTH_DAYS = 30
        const val DEFAULT_STATS_PERIOD_DAYS = PERIOD_WEEK_DAYS
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TyshaViewModel(
    private val alertsRepository: AlertsRepository,
    private val settingsRepository: SettingsRepository,
    private val mapData: MapPolygonData,
    private val onPollScheduleChanged: ((notificationsEnabled: Boolean, intervalMinutes: Int) -> Unit)? = null,
    private val onSnapshotRefreshed: (() -> Unit)? = null,
    autoRefreshOnInit: Boolean = true
) : ViewModel() {

    private data class UiMetaState(
        val selectedRegionId: String,
        val statsPeriodDays: Int,
        val isRefreshing: Boolean,
        val errorMessage: String?,
        val showTargets: Boolean,
        val selectedTargetId: String?,
        val historyRegionFilterId: String?
    )

    private val _explicitSelectedRegionId = MutableStateFlow<String?>(null)
    private val _statsPeriodDays = MutableStateFlow(TyshaUiState.DEFAULT_STATS_PERIOD_DAYS)
    private val _isRefreshing = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _showTargets = MutableStateFlow(true)
    private val _selectedTargetId = MutableStateFlow<String?>(null)
    private val _historyRegionFilterId = MutableStateFlow<String?>(null)

    private val refreshCounter = AtomicInteger(0)
    private var refreshJob: Job? = null

    private val effectiveSelectedRegionIdFlow: Flow<String> = combine(
        _explicitSelectedRegionId,
        settingsRepository.settings.map { it.primaryRegionId }.distinctUntilChanged()
    ) { explicit, primary ->
        explicit?.takeIf { UkraineRegions.findById(it) != null } ?: primary
    }.distinctUntilChanged()

    private val statsAndHistoryFlow: Flow<Pair<SleepAlertStats, List<AlertHistoryEvent>>> =
        combine(effectiveSelectedRegionIdFlow, _statsPeriodDays) { regionId, periodDays ->
            regionId to periodDays
        }.flatMapLatest { (regionId, periodDays) ->
            alertsRepository.observeHistoryStats(regionId, periodDays)
                .mapLatest { stats ->
                    val history = try {
                        alertsRepository.loadRecentHistory(regionId, RECENT_HISTORY_LIMIT)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    stats to history
                }
        }

    private val metaFlow: Flow<UiMetaState> = combine(
        combine(
            effectiveSelectedRegionIdFlow,
            _statsPeriodDays,
            _isRefreshing,
            _errorMessage
        ) { selectedRegionId, periodDays, isRefreshing, errorMessage ->
            arrayOf<Any?>(selectedRegionId, periodDays, isRefreshing, errorMessage)
        },
        combine(_showTargets, _selectedTargetId, _historyRegionFilterId) { show, selTarget, histFilter ->
            Triple(show, selTarget, histFilter)
        }
    ) { base, extras ->
        UiMetaState(
            selectedRegionId = base[0] as String,
            statsPeriodDays = base[1] as Int,
            isRefreshing = base[2] as Boolean,
            errorMessage = base[3] as String?,
            showTargets = extras.first,
            selectedTargetId = extras.second,
            historyRegionFilterId = extras.third
        )
    }

    private val feedAndHistoryFlow: Flow<Pair<KpszsuFeedResult?, List<AlertHistoryEvent>>> = combine(
        alertsRepository.threatsFlow,
        alertsRepository.allHistoryFlow
    ) { threats, allHistory ->
        threats to allHistory
    }

    val uiState: StateFlow<TyshaUiState> = combine(
        alertsRepository.observeCachedSnapshot(),
        settingsRepository.settings,
        statsAndHistoryFlow,
        metaFlow,
        feedAndHistoryFlow
    ) { snapshot, settings, (stats, recentHistory), meta, (threats, allHistory) ->
        val validSelectedTargetId = meta.selectedTargetId?.takeIf { id ->
            threats?.activeTargets?.any { it.id == id } == true
        }
        TyshaUiState(
            mapData = mapData,
            snapshot = snapshot,
            settings = settings,
            settingsLoaded = true,
            watchedRegions = buildWatchedRegions(settings),
            selectedRegionId = meta.selectedRegionId,
            statsPeriodDays = meta.statsPeriodDays,
            stats = stats,
            recentHistory = recentHistory,
            allHistoryEvents = allHistory,
            threats = threats,
            showTargets = meta.showTargets,
            selectedTargetId = validSelectedTargetId,
            historyRegionFilterId = meta.historyRegionFilterId,
            isRefreshing = meta.isRefreshing,
            errorMessage = meta.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TyshaUiState(mapData = mapData)
    )

    init {
        if (autoRefreshOnInit) {
            refresh()
        }
    }

    fun selectRegion(regionId: String) {
        if (UkraineRegions.findById(regionId) == null) return
        _explicitSelectedRegionId.value = regionId
    }

    fun toggleWatchedRegion(regionId: String) {
        if (UkraineRegions.findById(regionId) == null) return
        viewModelScope.launch {
            settingsRepository.toggleWatchedRegion(regionId)
        }
    }

    fun setPrimaryRegion(regionId: String) {
        if (UkraineRegions.findById(regionId) == null) return
        _explicitSelectedRegionId.value = regionId
        viewModelScope.launch {
            settingsRepository.setPrimaryRegion(regionId)
        }
    }

    fun completeOnboarding(regionId: String, district: String) {
        if (UkraineRegions.findById(regionId) == null) return
        _explicitSelectedRegionId.value = regionId
        viewModelScope.launch {
            settingsRepository.completeOnboarding(regionId, district)
        }
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        launchRefresh(cancelExisting = false)
    }

    fun setStatsPeriodDays(days: Int) {
        _statsPeriodDays.value = days.coerceIn(1, MAX_STATS_PERIOD_DAYS)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setDynamicColors(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDynamicColors(enabled)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setNotificationsEnabled(enabled)
            val updated = settingsRepository.current()
            onPollScheduleChanged?.invoke(updated.notificationsEnabled, updated.pollIntervalMinutes)
        }
    }

    fun setQuietNightMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setQuietNightMode(enabled)
        }
    }

    fun setNightHours(startHour: Int, endHour: Int) {
        viewModelScope.launch {
            settingsRepository.setNightWindow(startHour, endHour)
        }
    }

    fun setLoudForPrimaryAtNight(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLoudForPrimaryAtNight(enabled)
        }
    }

    fun setPollInterval(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.setPollIntervalMinutes(minutes)
            val updated = settingsRepository.current()
            onPollScheduleChanged?.invoke(updated.notificationsEnabled, updated.pollIntervalMinutes)
        }
    }

    fun setAlertsInUaToken(token: String) {
        viewModelScope.launch {
            settingsRepository.setAlertsInUaToken(token)
            _errorMessage.value = null
            launchRefresh(cancelExisting = true)
        }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDemoMode(enabled)
            _errorMessage.value = null
            if (!enabled) {
                launchRefresh(cancelExisting = true)
            } else {
                onSnapshotRefreshed?.invoke()
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun toggleShowTargets() {
        val next = !_showTargets.value
        _showTargets.value = next
        if (!next) {
            _selectedTargetId.value = null
        }
    }

    fun selectTarget(target: AirTargetMarker?) {
        _selectedTargetId.value = target?.id
    }

    fun setHistoryRegionFilter(regionId: String?) {
        _historyRegionFilterId.value = regionId
    }

    private fun launchRefresh(cancelExisting: Boolean) {
        if (cancelExisting) {
            refreshJob?.cancel()
        }
        refreshJob = viewModelScope.launch {
            refreshCounter.incrementAndGet()
            _isRefreshing.value = true
            try {
                val currentSettings = settingsRepository.current()
                val result = alertsRepository.refresh(fallbackToCache = true)
                _errorMessage.value = result.errorMessage
                alertsRepository.refreshThreats(demoMode = currentSettings.demoMode)
                alertsRepository.syncRemoteHistoryIfAvailable(currentSettings.primaryRegionId)
                onSnapshotRefreshed?.invoke()
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: Throwable) {
                _errorMessage.value = error.message?.takeIf { it.isNotBlank() } ?: DEFAULT_ERROR_MESSAGE
            } finally {
                if (refreshCounter.decrementAndGet() <= 0) {
                    refreshCounter.set(0)
                    _isRefreshing.value = false
                }
            }
        }
    }

    private fun buildWatchedRegions(settings: AppSettings): List<UaRegion> {
        val watchedIds = settings.watchedRegionIds
        val primary = UkraineRegions.findById(settings.primaryRegionId)
        val others = UkraineRegions.all.filter { it.id in watchedIds && it.id != settings.primaryRegionId }
        return buildList {
            if (primary != null) add(primary)
            addAll(others)
        }.ifEmpty {
            listOfNotNull(UkraineRegions.findById(UkraineRegions.DEFAULT_REGION_ID))
        }
    }

    class Factory(
        private val container: AppContainer,
        private val onPollScheduleChanged: ((notificationsEnabled: Boolean, intervalMinutes: Int) -> Unit)? = null,
        private val onSnapshotRefreshed: (() -> Unit)? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(TyshaViewModel::class.java)) {
                return TyshaViewModel(
                    alertsRepository = container.alertsRepository,
                    settingsRepository = container.settingsRepository,
                    mapData = container.mapData,
                    onPollScheduleChanged = onPollScheduleChanged,
                    onSnapshotRefreshed = onSnapshotRefreshed
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    private companion object {
        const val RECENT_HISTORY_LIMIT = 50
        const val MAX_STATS_PERIOD_DAYS = 365
        const val DEFAULT_ERROR_MESSAGE = "Network error"
    }
}
