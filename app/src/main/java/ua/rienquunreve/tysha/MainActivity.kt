package ua.rienquunreve.tysha

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.rienquunreve.tysha.domain.model.ThemeMode
import ua.rienquunreve.tysha.notify.AlertsNotifier
import ua.rienquunreve.tysha.ui.TyshaAppRoot
import ua.rienquunreve.tysha.ui.TyshaViewModel
import ua.rienquunreve.tysha.ui.theme.TyshaTheme

class MainActivity : AppCompatActivity() {

    private val pendingRegionIdState = mutableStateOf<String?>(null)

    private lateinit var viewModel: TyshaViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = TyshaApp.from(this)
        val factory = TyshaViewModel.Factory(
            container = app.container,
            onPollScheduleChanged = { notificationsEnabled, intervalMinutes ->
                app.updateSyncSchedule(notificationsEnabled, intervalMinutes)
            },
            onSnapshotRefreshed = {
                app.refreshWidgetsAsync()
            }
        )
        viewModel = ViewModelProvider(this, factory)[TyshaViewModel::class.java]

        extractRegionFromIntent(intent)?.let { regionId ->
            pendingRegionIdState.value = regionId
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingRegionId by pendingRegionIdState

            val isDarkTheme = when (uiState.settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.NIGHT -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            DisposableEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                onDispose {}
            }

            LaunchedEffect(
                uiState.settings.themeMode,
                uiState.settings.dynamicColors,
                uiState.settings.primaryRegionId,
                uiState.settings.watchedRegionIds
            ) {
                app.refreshWidgetsAsync()
            }

            TyshaTheme(
                themeMode = uiState.settings.themeMode,
                dynamicColors = uiState.settings.dynamicColors
            ) {
                TyshaAppRoot(
                    uiState = uiState,
                    pendingRegionId = pendingRegionId,
                    onConsumePendingRegion = { pendingRegionIdState.value = null },
                    onSelectRegion = viewModel::selectRegion,
                    onToggleWatchedRegion = viewModel::toggleWatchedRegion,
                    onSetPrimaryRegion = viewModel::setPrimaryRegion,
                    onCompleteOnboarding = viewModel::completeOnboarding,
                    onToggleTargets = viewModel::toggleShowTargets,
                    onSelectTarget = viewModel::selectTarget,
                    onSelectHistoryRegionFilter = viewModel::setHistoryRegionFilter,
                    onRefresh = viewModel::refresh,
                    onSelectStatsPeriodDays = viewModel::setStatsPeriodDays,
                    onThemeModeChange = viewModel::setThemeMode,
                    onDynamicColorsChange = viewModel::setDynamicColors,
                    onNotificationsEnabledChange = viewModel::setNotificationsEnabled,
                    onQuietNightModeChange = viewModel::setQuietNightMode,
                    onNightHoursChange = viewModel::setNightHours,
                    onLoudForPrimaryAtNightChange = viewModel::setLoudForPrimaryAtNight,
                    onPollIntervalChange = viewModel::setPollInterval,
                    onAlertsInUaTokenChange = viewModel::setAlertsInUaToken,
                    onDemoModeChange = viewModel::setDemoMode,
                    onClearError = viewModel::clearError
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractRegionFromIntent(intent)?.let { regionId ->
            pendingRegionIdState.value = regionId
        }
    }

    private fun extractRegionFromIntent(intent: Intent?): String? =
        intent?.getStringExtra(AlertsNotifier.EXTRA_REGION_ID)?.takeIf { it.isNotBlank() }
}
