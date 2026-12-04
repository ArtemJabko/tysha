package ua.rienquunreve.tysha.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.domain.model.ThemeMode
import ua.rienquunreve.tysha.domain.threats.AirTargetMarker
import ua.rienquunreve.tysha.ui.screens.AlertHistoryScreen
import ua.rienquunreve.tysha.ui.screens.MapDashboardScreen
import ua.rienquunreve.tysha.ui.screens.SettingsScreen
import ua.rienquunreve.tysha.ui.screens.StatsHistoryScreen
import ua.rienquunreve.tysha.ui.screens.TyshaOnboardingScreen
import ua.rienquunreve.tysha.ui.theme.TyshaTheme

private const val RESUME_STALE_REFRESH_MS = 120_000L

private enum class TyshaTab(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    MAP(
        route = "map",
        labelRes = R.string.tysha_nav_map,
        selectedIcon = Icons.Rounded.Map,
        unselectedIcon = Icons.Outlined.Map
    ),
    STATS(
        route = "stats",
        labelRes = R.string.tysha_nav_stats,
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.tysha_nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
}

@Composable
fun TyshaAppRoot(
    uiState: TyshaUiState,
    pendingRegionId: String?,
    onConsumePendingRegion: () -> Unit,
    onSelectRegion: (String) -> Unit,
    onToggleWatchedRegion: (String) -> Unit,
    onSetPrimaryRegion: (String) -> Unit = {},
    onRefresh: () -> Unit,
    onSelectStatsPeriodDays: (Int) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorsChange: (Boolean) -> Unit,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onQuietNightModeChange: (Boolean) -> Unit,
    onNightHoursChange: (Int, Int) -> Unit,
    onLoudForPrimaryAtNightChange: (Boolean) -> Unit,
    onPollIntervalChange: (Int) -> Unit,
    onAlertsInUaTokenChange: (String) -> Unit = {},
    onDemoModeChange: (Boolean) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
    onCompleteOnboarding: (String, String) -> Unit = { _, _ -> },
    onToggleTargets: () -> Unit = {},
    onSelectTarget: (AirTargetMarker?) -> Unit = {},
    onSelectHistoryRegionFilter: (String?) -> Unit = {}
) {
    val colors = TyshaTheme.colors
    var showLocationPicker by rememberSaveable { mutableStateOf(false) }
    var showHistoryOverlay by rememberSaveable { mutableStateOf(false) }

    if (!uiState.settingsLoaded) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }

    if (!uiState.settings.onboardingCompleted) {
        TyshaOnboardingScreen(
            initialRegionId = uiState.settings.primaryRegionId,
            initialDistrict = uiState.settings.primaryDistrict,
            isEditMode = false,
            onComplete = { regionId, district ->
                onCompleteOnboarding(regionId, district)
                showLocationPicker = false
            }
        )
        return
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val retryLabel = stringResource(R.string.tysha_action_retry)
    val fallbackErrorLabel = stringResource(R.string.tysha_error_refresh_failed)

    // Handle deep-link region focus when opened from an alert notification
    LaunchedEffect(pendingRegionId) {
        val regionId = pendingRegionId ?: return@LaunchedEffect
        onSelectRegion(regionId)
        val currentRoute = navController.currentDestination?.route
        if (currentRoute != null && currentRoute != TyshaTab.MAP.route) {
            navController.navigate(TyshaTab.MAP.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
        onConsumePendingRegion()
    }

    // Refresh stale snapshot gracefully when returning to foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    val snapshotFetchedAtMs = uiState.snapshot?.fetchedAtMs
    val demoMode = uiState.settings.demoMode
    DisposableEffect(lifecycleOwner, snapshotFetchedAtMs, demoMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !demoMode) {
                val ageMs = if (snapshotFetchedAtMs != null) {
                    System.currentTimeMillis() - snapshotFetchedAtMs
                } else {
                    Long.MAX_VALUE
                }
                if (ageMs >= RESUME_STALE_REFRESH_MS) {
                    onRefresh()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Calm snackbar for transient refresh errors
    LaunchedEffect(uiState.errorMessage) {
        val error = uiState.errorMessage ?: return@LaunchedEffect
        val displayMessage = if (error.isBlank() || error == "Network error") {
            fallbackErrorLabel
        } else {
            error
        }
        val result = snackbarHostState.showSnackbar(
            message = displayMessage,
            actionLabel = retryLabel,
            duration = SnackbarDuration.Short
        )
        onClearError()
        if (result == SnackbarResult.ActionPerformed) {
            onRefresh()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = colors.ink,
                    contentColor = colors.cardBg,
                    actionColor = colors.peach
                )
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = colors.hairline)
                NavigationBar(
                    containerColor = colors.cardBg,
                    contentColor = colors.ink,
                    tonalElevation = 0.dp
                ) {
                    TyshaTab.entries.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == tab.route
                        } == true
                        val label = stringResource(tab.labelRes)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = label
                                )
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.alertTerracottaInk,
                                selectedTextColor = colors.ink,
                                indicatorColor = colors.alertTerracottaSoft,
                                unselectedIconColor = colors.muted,
                                unselectedTextColor = colors.muted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TyshaTab.MAP.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(durationMillis = 180)) },
            exitTransition = { fadeOut(animationSpec = tween(durationMillis = 140)) },
            popEnterTransition = { fadeIn(animationSpec = tween(durationMillis = 180)) },
            popExitTransition = { fadeOut(animationSpec = tween(durationMillis = 140)) }
        ) {
            composable(route = TyshaTab.MAP.route) {
                MapDashboardScreen(
                    mapData = uiState.mapData,
                    snapshot = uiState.snapshot,
                    selectedRegionId = uiState.selectedRegionId,
                    watchedRegionIds = uiState.settings.watchedRegionIds,
                    isRefreshing = uiState.isRefreshing,
                    quietNightActive = uiState.isQuietNightActive,
                    onSelectRegion = onSelectRegion,
                    onToggleWatch = onToggleWatchedRegion,
                    onRefresh = onRefresh,
                    primaryRegionId = uiState.settings.primaryRegionId,
                    primaryDistrict = uiState.primaryDistrict,
                    targets = uiState.activeTargets,
                    showTargets = uiState.showTargets,
                    selectedTargetId = uiState.selectedTargetId,
                    onToggleTargets = onToggleTargets,
                    onSelectTarget = onSelectTarget,
                    onOpenHistory = { showHistoryOverlay = true }
                )
            }

            composable(route = TyshaTab.STATS.route) {
                StatsHistoryScreen(
                    uiState = uiState,
                    onSelectRegion = onSelectRegion,
                    onSelectPeriodDays = onSelectStatsPeriodDays
                )
            }

            composable(route = TyshaTab.SETTINGS.route) {
                SettingsScreen(
                    uiState = uiState,
                    onThemeModeChange = onThemeModeChange,
                    onDynamicColorsChange = onDynamicColorsChange,
                    onToggleWatchedRegion = onToggleWatchedRegion,
                    onChangeRegionAndDistrict = { showLocationPicker = true },
                    onNotificationsEnabledChange = onNotificationsEnabledChange,
                    onQuietNightModeChange = onQuietNightModeChange,
                    onNightHoursChange = onNightHoursChange,
                    onLoudForPrimaryAtNightChange = onLoudForPrimaryAtNightChange,
                    onPollIntervalChange = onPollIntervalChange,
                    onDemoModeChange = onDemoModeChange
                )
            }
        }
    }

        if (showHistoryOverlay) {
            AlertHistoryScreen(
                historyEvents = uiState.allHistoryEvents,
                airForcePosts = uiState.airForcePosts,
                watchedRegionIds = uiState.settings.watchedRegionIds,
                selectedRegionFilterId = uiState.historyRegionFilterId,
                isRefreshing = uiState.isRefreshing,
                onSelectRegionFilter = onSelectHistoryRegionFilter,
                onRefresh = onRefresh,
                onBack = { showHistoryOverlay = false }
            )
        }

        if (showLocationPicker) {
            TyshaOnboardingScreen(
                initialRegionId = uiState.settings.primaryRegionId,
                initialDistrict = uiState.settings.primaryDistrict,
                isEditMode = true,
                onComplete = { regionId, district ->
                    onCompleteOnboarding(regionId, district)
                    showLocationPicker = false
                },
                onCancel = { showLocationPicker = false }
            )
        }
    }
}
