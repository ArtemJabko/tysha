package ua.rienquunreve.tysha.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import ua.rienquunreve.tysha.BuildConfig
import ua.rienquunreve.tysha.R
import ua.rienquunreve.tysha.domain.model.ThemeMode
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.ui.TyshaUiState
import ua.rienquunreve.tysha.ui.theme.TyshaTheme
import java.util.Locale

private const val WEBSITE_URL = "https://rienquunreve.com"
private const val GITHUB_URL = "https://github.com/ArtemJabko/tysha"
private const val WEBSITE_DISPLAY = "rienquunreve.com"
private const val GITHUB_DISPLAY = "github.com/ArtemJabko/tysha"

private enum class NightHourTarget {
    START,
    END
}

@Composable
fun SettingsScreen(
    uiState: TyshaUiState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorsChange: (Boolean) -> Unit,
    onToggleWatchedRegion: (String) -> Unit,
    onChangeRegionAndDistrict: () -> Unit,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onQuietNightModeChange: (Boolean) -> Unit,
    onNightHoursChange: (Int, Int) -> Unit,
    onLoudForPrimaryAtNightChange: (Boolean) -> Unit,
    onPollIntervalChange: (Int) -> Unit,
    onDemoModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TyshaTheme.colors
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val uriHandler = LocalUriHandler.current
    val settings = uiState.settings

    val activeLanguageTag = remember(configuration) {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val rawTag = if (!appLocales.isEmpty) {
            appLocales[0]?.language
        } else {
            val sysLocales = configuration.locales
            if (!sysLocales.isEmpty) sysLocales[0].language else "uk"
        }
        when (rawTag?.lowercase()) {
            "en" -> "en"
            "ru" -> "ru"
            else -> "uk"
        }
    }

    var showWatchedDialog by remember { mutableStateOf(false) }
    var nightHourPickerTarget by remember { mutableStateOf<NightHourTarget?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onNotificationsEnabledChange(granted)
    }

    val openUrlSafely: (String) -> Unit = { url ->
        runCatching { uriHandler.openUri(url) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "settings_header") {
            Text(
                text = stringResource(R.string.tysha_settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.ink
            )
        }

        // 1. Appearance & Language
        item(key = "section_appearance") {
            SettingsSectionCard(
                title = stringResource(R.string.tysha_settings_section_appearance)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.tysha_settings_theme_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.ink
                    )
                    SegmentedChoiceRow(
                        options = listOf(
                            ThemeMode.SYSTEM to stringResource(R.string.tysha_settings_theme_system),
                            ThemeMode.LIGHT to stringResource(R.string.tysha_settings_theme_light),
                            ThemeMode.NIGHT to stringResource(R.string.tysha_settings_theme_night)
                        ),
                        selected = settings.themeMode,
                        onSelect = onThemeModeChange
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(color = colors.hairline)
                    SettingsToggleRow(
                        title = stringResource(R.string.tysha_settings_dynamic_colors_title),
                        subtitle = stringResource(R.string.tysha_settings_dynamic_colors_desc),
                        checked = settings.dynamicColors,
                        onCheckedChange = onDynamicColorsChange
                    )
                }

                HorizontalDivider(color = colors.hairline)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.tysha_settings_language_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.ink
                    )
                    SegmentedChoiceRow(
                        options = listOf(
                            "uk" to stringResource(R.string.tysha_settings_lang_uk),
                            "en" to stringResource(R.string.tysha_settings_lang_en),
                            "ru" to stringResource(R.string.tysha_settings_lang_ru)
                        ),
                        selected = activeLanguageTag,
                        onSelect = { tag ->
                            AppCompatDelegate.setApplicationLocales(
                                LocaleListCompat.forLanguageTags(tag)
                            )
                        }
                    )
                }
            }
        }

        // 2. Regions
        item(key = "section_regions") {
            val primaryRegionName = uiState.primaryRegion.localizedName(activeLanguageTag)
            val regionAndDistrictSummary = if (settings.primaryDistrict.isNotBlank()) {
                "$primaryRegionName · ${settings.primaryDistrict}"
            } else {
                primaryRegionName
            }

            SettingsSectionCard(
                title = stringResource(R.string.tysha_settings_section_regions)
            ) {
                Surface(
                    onClick = onChangeRegionAndDistrict,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.softSurface,
                    border = BorderStroke(1.dp, colors.hairline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.alertTerracottaSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = colors.alertTerracottaInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = localizedRegionAndDistrictTitle(activeLanguageTag),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink
                            )
                            Text(
                                text = regionAndDistrictSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.cardBg,
                            border = BorderStroke(1.dp, colors.hairline)
                        ) {
                            Text(
                                text = localizedChangeActionLabel(activeLanguageTag),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.alertTerracottaInk,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.hairline)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsNavRow(
                        title = stringResource(R.string.tysha_settings_watched_regions_title),
                        subtitle = stringResource(
                            R.string.tysha_settings_watched_count,
                            uiState.watchedRegions.size
                        ),
                        onClick = { showWatchedDialog = true }
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(items = uiState.watchedRegions, key = { it.id }) { region ->
                            val isPrimary = region.id == settings.primaryRegionId
                            Surface(
                                color = if (isPrimary) colors.alertTerracottaSoft else colors.softSurface,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isPrimary) {
                                        colors.alertTerracotta.copy(alpha = 0.55f)
                                    } else {
                                        colors.hairline
                                    }
                                )
                            ) {
                                Text(
                                    text = region.localizedName(activeLanguageTag),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.ink,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Notifications & Quiet Night
        item(key = "section_notifications") {
            SettingsSectionCard(
                title = stringResource(R.string.tysha_settings_section_notifications)
            ) {
                SettingsToggleRow(
                    title = stringResource(R.string.tysha_settings_notifications_title),
                    subtitle = stringResource(R.string.tysha_settings_notifications_desc),
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { enable ->
                        if (
                            enable &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onNotificationsEnabledChange(enable)
                        }
                    }
                )

                HorizontalDivider(color = colors.hairline)

                SettingsToggleRow(
                    title = stringResource(R.string.tysha_settings_quiet_night_title),
                    subtitle = stringResource(R.string.tysha_settings_quiet_night_desc),
                    checked = settings.quietNightMode,
                    onCheckedChange = onQuietNightModeChange
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NightHourChipButton(
                        label = stringResource(R.string.tysha_settings_night_start),
                        hour = settings.nightStartHour,
                        onClick = { nightHourPickerTarget = NightHourTarget.START },
                        modifier = Modifier.weight(1f)
                    )
                    NightHourChipButton(
                        label = stringResource(R.string.tysha_settings_night_end),
                        hour = settings.nightEndHour,
                        onClick = { nightHourPickerTarget = NightHourTarget.END },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = colors.hairline)

                SettingsToggleRow(
                    title = stringResource(R.string.tysha_settings_loud_primary_title),
                    subtitle = stringResource(
                        R.string.tysha_settings_loud_primary_desc,
                        uiState.primaryRegion.localizedName(activeLanguageTag)
                    ),
                    checked = settings.loudForPrimaryAtNight,
                    enabled = settings.notificationsEnabled && settings.quietNightMode,
                    onCheckedChange = onLoudForPrimaryAtNightChange
                )

                HorizontalDivider(color = colors.hairline)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.tysha_settings_poll_interval_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink
                        )
                    }
                    SegmentedChoiceRow(
                        options = listOf(
                            15 to stringResource(R.string.tysha_settings_interval_15m),
                            30 to stringResource(R.string.tysha_settings_interval_30m),
                            60 to stringResource(R.string.tysha_settings_interval_60m)
                        ),
                        selected = normalizePollInterval(settings.pollIntervalMinutes),
                        onSelect = onPollIntervalChange
                    )
                }
            }
        }

        // 4. Data Source & Demo Mode
        item(key = "section_data_source") {
            val hasBuildToken = BuildConfig.ALERTS_IN_UA_TOKEN.isNotBlank()
            val activeSourceName = when {
                settings.demoMode -> stringResource(R.string.tysha_settings_source_demo)
                hasBuildToken -> localizedAiuOfficialSourceLabel(activeLanguageTag)
                else -> stringResource(R.string.tysha_settings_source_ubilling)
            }

            SettingsSectionCard(
                title = stringResource(R.string.tysha_settings_section_data_source)
            ) {
                Surface(
                    color = when {
                        settings.demoMode -> colors.partialAmberSoft
                        hasBuildToken -> colors.clearSageSoft
                        else -> colors.softSurface
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.hairline)
                ) {
                    Text(
                        text = stringResource(
                            R.string.tysha_settings_source_active_label,
                            activeSourceName
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = when {
                            settings.demoMode -> colors.partialAmberInk
                            hasBuildToken -> colors.clearSageInk
                            else -> colors.ink
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                HorizontalDivider(color = colors.hairline)

                SettingsToggleRow(
                    title = stringResource(R.string.tysha_settings_demo_mode_title),
                    subtitle = stringResource(R.string.tysha_settings_demo_mode_desc),
                    checked = settings.demoMode,
                    leadingIcon = Icons.Rounded.Science,
                    onCheckedChange = onDemoModeChange
                )
            }
        }

        // 5. About
        item(key = "section_about") {
            SettingsSectionCard(
                title = stringResource(R.string.tysha_settings_section_about)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "${localizedAppTitle(activeLanguageTag)} v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink
                    )
                    Text(
                        text = stringResource(R.string.tysha_about_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }

                HorizontalDivider(color = colors.hairline)

                AboutLinkRow(
                    label = stringResource(R.string.tysha_about_website_label),
                    displayUrl = WEBSITE_DISPLAY,
                    onClick = { openUrlSafely(WEBSITE_URL) }
                )

                HorizontalDivider(color = colors.hairline)

                AboutLinkRow(
                    label = stringResource(R.string.tysha_about_github_label),
                    displayUrl = GITHUB_DISPLAY,
                    onClick = { openUrlSafely(GITHUB_URL) }
                )
            }
        }
    }

    if (showWatchedDialog) {
        WatchedRegionsDialog(
            watchedRegionIds = settings.watchedRegionIds,
            primaryRegionId = settings.primaryRegionId,
            languageTag = activeLanguageTag,
            onToggleRegion = onToggleWatchedRegion,
            onDismiss = { showWatchedDialog = false }
        )
    }

    nightHourPickerTarget?.let { target ->
        val currentHour = when (target) {
            NightHourTarget.START -> settings.nightStartHour
            NightHourTarget.END -> settings.nightEndHour
        }
        NightHourPickerDialog(
            selectedHour = currentHour,
            onSelectHour = { pickedHour ->
                when (target) {
                    NightHourTarget.START -> onNightHoursChange(pickedHour, settings.nightEndHour)
                    NightHourTarget.END -> onNightHoursChange(settings.nightStartHour, pickedHour)
                }
                nightHourPickerTarget = null
            },
            onDismiss = { nightHourPickerTarget = null }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.muted
            )
            content()
        }
    }
}

@Composable
private fun <T> SegmentedChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.softSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .semantics {
                            role = Role.RadioButton
                            this.selected = isSelected
                        }
                        .clickable { onSelect(value) },
                    color = if (isSelected) colors.cardBg else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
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
                            .padding(horizontal = 8.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.softSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.cardBg,
                checkedTrackColor = colors.alertTerracotta,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.softSurface,
                uncheckedBorderColor = colors.hairline
            )
        )
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = TyshaTheme.colors.muted
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = leadingTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun NightHourChipButton(
    label: String,
    hour: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TyshaTheme.colors
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = colors.softSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted
                )
                Text(
                    text = formatSettingsHour(hour),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink
                )
            }
            Icon(
                imageVector = Icons.Rounded.NightsStay,
                contentDescription = null,
                tint = colors.alertTerracottaInk,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AboutLinkRow(
    label: String,
    displayUrl: String,
    onClick: () -> Unit
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted
            )
            Text(
                text = displayUrl,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.alertTerracottaInk
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun WatchedRegionsDialog(
    watchedRegionIds: Set<String>,
    primaryRegionId: String,
    languageTag: String,
    onToggleRegion: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TyshaTheme.colors
    var searchQuery by remember { mutableStateOf("") }

    val filteredRegions = remember(searchQuery) {
        val query = searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            UkraineRegions.all
        } else {
            UkraineRegions.all.filter { region -> matchesRegionQuery(region, query) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBg,
        titleContentColor = colors.ink,
        textContentColor = colors.ink,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.tysha_settings_watched_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RegionSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it }
                )
                if (watchedRegionIds.size <= 1) {
                    Text(
                        text = stringResource(R.string.tysha_settings_watched_min_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    items(items = filteredRegions, key = { it.id }) { region ->
                        val isWatched = region.id in watchedRegionIds
                        val isPrimary = region.id == primaryRegionId
                        val canToggle = !(isWatched && watchedRegionIds.size <= 1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = canToggle) { onToggleRegion(region.id) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = isWatched,
                                onCheckedChange = if (canToggle) {
                                    { onToggleRegion(region.id) }
                                } else {
                                    null
                                },
                                enabled = canToggle,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.alertTerracotta,
                                    uncheckedColor = colors.muted,
                                    checkmarkColor = colors.cardBg
                                )
                            )
                            Text(
                                text = region.localizedName(languageTag),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isWatched) FontWeight.Medium else FontWeight.Normal,
                                color = colors.ink,
                                modifier = Modifier.weight(1f)
                            )
                            if (isPrimary) {
                                Surface(
                                    color = colors.partialAmberSoft,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.tysha_settings_primary_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.partialAmberInk,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.tysha_action_done),
                    color = colors.alertTerracottaInk,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

@Composable
private fun RegionSearchField(
    query: String,
    onQueryChange: (String) -> Unit
) {
    val colors = TyshaTheme.colors
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = {
            Text(text = stringResource(R.string.tysha_settings_search_region_placeholder))
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(18.dp)
            )
        },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.alertTerracotta,
            unfocusedBorderColor = colors.hairline,
            cursorColor = colors.alertTerracotta,
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            focusedContainerColor = colors.softSurface.copy(alpha = 0.5f),
            unfocusedContainerColor = colors.softSurface.copy(alpha = 0.5f)
        )
    )
}

@Composable
private fun NightHourPickerDialog(
    selectedHour: Int,
    onSelectHour: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TyshaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBg,
        titleContentColor = colors.ink,
        textContentColor = colors.ink,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.tysha_settings_pick_hour_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (row in 0 until 6) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 4) {
                            val hour = row * 4 + col
                            val isSelected = hour == selectedHour
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectHour(hour) },
                                color = if (isSelected) colors.alertTerracotta else colors.softSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) colors.alertTerracotta else colors.hairline
                                )
                            ) {
                                Text(
                                    text = formatSettingsHour(hour),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) colors.cardBg else colors.ink,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.tysha_action_cancel),
                    color = colors.muted
                )
            }
        }
    )
}

private fun matchesRegionQuery(region: UaRegion, normalizedQuery: String): Boolean =
    region.nameUk.lowercase().contains(normalizedQuery) ||
        region.nameEn.lowercase().contains(normalizedQuery) ||
        region.nameRu.lowercase().contains(normalizedQuery)

private fun normalizePollInterval(minutes: Int): Int = when {
    minutes <= 22 -> 15
    minutes <= 45 -> 30
    else -> 60
}

private fun formatSettingsHour(hour: Int): String =
    String.format(Locale.US, "%02d:00", hour.coerceIn(0, 23))

private fun localizedRegionAndDistrictTitle(languageTag: String): String = when (languageTag) {
    "en" -> "My region & district"
    "ru" -> "Мой регион и район"
    else -> "Мій регіон і район"
}

private fun localizedChangeActionLabel(languageTag: String): String = when (languageTag) {
    "en" -> "Change"
    "ru" -> "Изменить"
    else -> "Змінити"
}

private fun localizedAiuOfficialSourceLabel(languageTag: String): String = when (languageTag) {
    "en" -> "alerts.in.ua (official API)"
    "ru" -> "alerts.in.ua (официальный API)"
    else -> "alerts.in.ua (офіційний API)"
}

private fun localizedAppTitle(languageTag: String): String = when (languageTag) {
    "en" -> "Tysha"
    else -> "Тиша"
}
