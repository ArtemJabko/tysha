package ua.rienquunreve.tysha.ui.screens

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.model.UkraineDistricts
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.ui.theme.TyshaTheme

/**
 * 2-step onboarding / location picker wizard for selecting the user's primary Ukrainian region
 * and optional district/raion.
 */
@Composable
fun TyshaOnboardingScreen(
    initialRegionId: String = "kyiv_city",
    initialDistrict: String = "",
    isEditMode: Boolean = false,
    onComplete: (regionId: String, districtName: String) -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val configuration = LocalConfiguration.current
    val languageTag = remember(configuration) {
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

    val safeInitialRegionId = remember(initialRegionId) {
        if (UkraineRegions.findById(initialRegionId) != null) {
            initialRegionId
        } else {
            UkraineRegions.DEFAULT_REGION_ID
        }
    }

    var currentStep by rememberSaveable { mutableIntStateOf(1) }
    var selectedRegionId by rememberSaveable { mutableStateOf(safeInitialRegionId) }
    var selectedDistrict by rememberSaveable { mutableStateOf(initialDistrict) }
    var regionQuery by rememberSaveable { mutableStateOf("") }
    var districtQuery by rememberSaveable { mutableStateOf("") }

    val selectedRegion = remember(selectedRegionId) {
        UkraineRegions.findById(selectedRegionId)
            ?: UkraineRegions.findById(UkraineRegions.DEFAULT_REGION_ID)!!
    }

    val availableDistricts = remember(selectedRegionId) {
        UkraineDistricts.forRegion(selectedRegionId)
    }

    val filteredRegions = remember(regionQuery, languageTag) {
        val needle = regionQuery.trim()
        if (needle.isEmpty()) {
            UkraineRegions.all
        } else {
            UkraineRegions.all.filter { region ->
                region.nameUk.contains(needle, ignoreCase = true) ||
                    region.nameEn.contains(needle, ignoreCase = true) ||
                    region.nameRu.contains(needle, ignoreCase = true)
            }
        }
    }

    val filteredDistricts = remember(availableDistricts, districtQuery) {
        val needle = districtQuery.trim()
        if (needle.isEmpty()) {
            availableDistricts
        } else {
            availableDistricts.filter { it.contains(needle, ignoreCase = true) }
        }
    }

    val wholeRegionLabel = tr(
        languageTag = languageTag,
        uk = "Вся область",
        en = "Whole region",
        ru = "Вся область"
    )
    val wholeRegionHint = tr(
        languageTag = languageTag,
        uk = "Відстежувати тривоги для всього регіону",
        en = "Track alerts across the entire region",
        ru = "Отслеживать тревоги для всего региона"
    )

    BackHandler(enabled = currentStep == 2 || (isEditMode && onCancel != null)) {
        if (currentStep == 2) {
            currentStep = 1
        } else if (isEditMode) {
            onCancel?.invoke()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OnboardingTopHeader(
                currentStep = currentStep,
                isEditMode = isEditMode,
                languageTag = languageTag,
                onBack = if (currentStep == 2) {
                    { currentStep = 1 }
                } else {
                    null
                },
                onCancel = if (isEditMode) onCancel else null
            )

            OnboardingStepIndicator(
                currentStep = currentStep,
                languageTag = languageTag
            )

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "onboarding_step_content"
            ) { step ->
                if (step == 1) {
                    RegionStepContent(
                        regions = filteredRegions,
                        selectedRegionId = selectedRegionId,
                        searchQuery = regionQuery,
                        onSearchQueryChange = { regionQuery = it },
                        onSelectRegion = { region ->
                            if (selectedRegionId != region.id) {
                                selectedRegionId = region.id
                                selectedDistrict = ""
                                districtQuery = ""
                            }
                        },
                        languageTag = languageTag
                    )
                } else {
                    DistrictStepContent(
                        regionName = selectedRegion.localizedName(languageTag),
                        districts = filteredDistricts,
                        selectedDistrict = selectedDistrict,
                        searchQuery = districtQuery,
                        onSearchQueryChange = { districtQuery = it },
                        onSelectDistrict = { selectedDistrict = it },
                        wholeRegionLabel = wholeRegionLabel,
                        wholeRegionHint = wholeRegionHint,
                        languageTag = languageTag
                    )
                }
            }

            OnboardingFooterButtons(
                currentStep = currentStep,
                isEditMode = isEditMode,
                languageTag = languageTag,
                onBack = { currentStep = 1 },
                onNext = {
                    if (selectedDistrict.isNotEmpty() && selectedDistrict !in availableDistricts) {
                        selectedDistrict = ""
                    }
                    currentStep = 2
                },
                onFinish = {
                    val sanitizedDistrict = if (selectedDistrict in availableDistricts) {
                        selectedDistrict
                    } else {
                        ""
                    }
                    onComplete(selectedRegionId, sanitizedDistrict)
                }
            )
        }
    }
}

@Composable
private fun OnboardingTopHeader(
    currentStep: Int,
    isEditMode: Boolean,
    languageTag: String,
    onBack: (() -> Unit)?,
    onCancel: (() -> Unit)?
) {
    val colors = TyshaTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (onBack != null) {
                    Surface(
                        shape = CircleShape,
                        color = colors.softSurface,
                        border = BorderStroke(1.dp, colors.hairline)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr(languageTag, "Назад", "Back", "Назад"),
                                tint = colors.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.alertTerracottaSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = colors.alertTerracottaInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEditMode) {
                            tr(
                                languageTag = languageTag,
                                uk = "Зміна локації",
                                en = "Change location",
                                ru = "Смена локации"
                            )
                        } else {
                            tr(
                                languageTag = languageTag,
                                uk = "Ласкаво просимо до Тиші",
                                en = "Welcome to Tysha",
                                ru = "Добро пожаловать в Тишу"
                            )
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (currentStep == 1) {
                            tr(
                                languageTag = languageTag,
                                uk = "Оберіть свою область або місто",
                                en = "Choose your oblast or city",
                                ru = "Выберите свою область или город"
                            )
                        } else {
                            tr(
                                languageTag = languageTag,
                                uk = "Уточніть район або оберіть весь регіон",
                                en = "Specify a district or choose the whole region",
                                ru = "Уточните район или выберите весь регион"
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted
                    )
                }
            }

            if (onCancel != null) {
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr(languageTag, "Закрити", "Close", "Закрыть"),
                        tint = colors.muted
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepIndicator(
    currentStep: Int,
    languageTag: String
) {
    val colors = TyshaTheme.colors
    val stepOneColor by animateColorAsState(
        targetValue = if (currentStep >= 1) colors.alertTerracotta else colors.hairline,
        label = "step_one_bar"
    )
    val stepTwoColor by animateColorAsState(
        targetValue = if (currentStep >= 2) colors.alertTerracotta else colors.hairline,
        label = "step_two_bar"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (currentStep == 1) {
                    tr(
                        languageTag = languageTag,
                        uk = "Крок 1 з 2 • Регіон",
                        en = "Step 1 of 2 • Region",
                        ru = "Шаг 1 из 2 • Регион"
                    )
                } else {
                    tr(
                        languageTag = languageTag,
                        uk = "Крок 2 з 2 • Район",
                        en = "Step 2 of 2 • District",
                        ru = "Шаг 2 из 2 • Район"
                    )
                },
                style = MaterialTheme.typography.labelMedium,
                color = colors.alertTerracottaInk
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(stepOneColor)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(stepTwoColor)
            )
        }
    }
}

@Composable
private fun RegionStepContent(
    regions: List<UaRegion>,
    selectedRegionId: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectRegion: (UaRegion) -> Unit,
    languageTag: String
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OnboardingSearchField(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = tr(
                languageTag = languageTag,
                uk = "Пошук області чи міста…",
                en = "Search oblast or city…",
                ru = "Поиск области или города…"
            ),
            clearDescription = tr(languageTag, "Очистити", "Clear", "Очистить")
        )

        if (regions.isEmpty()) {
            EmptySearchState(
                message = tr(
                    languageTag = languageTag,
                    uk = "Нічого не знайдено за вашим запитом",
                    en = "No matching regions found",
                    ru = "Ничего не найдено по вашему запросу"
                )
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(items = regions, key = { it.id }) { region ->
                    val isSelected = region.id == selectedRegionId
                    SelectableOptionCard(
                        title = region.localizedName(languageTag),
                        subtitle = null,
                        selected = isSelected,
                        onClick = { onSelectRegion(region) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DistrictStepContent(
    regionName: String,
    districts: List<String>,
    selectedDistrict: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectDistrict: (String) -> Unit,
    wholeRegionLabel: String,
    wholeRegionHint: String,
    languageTag: String
) {
    val colors = TyshaTheme.colors
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.clearSageSoft,
            border = BorderStroke(1.dp, colors.clearSage.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = colors.clearSageInk,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = regionName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.clearSageInk,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OnboardingSearchField(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = tr(
                languageTag = languageTag,
                uk = "Пошук району…",
                en = "Search district…",
                ru = "Поиск района…"
            ),
            clearDescription = tr(languageTag, "Очистити", "Clear", "Очистить")
        )

        val showWholeRegionOption = searchQuery.isBlank() ||
            wholeRegionLabel.contains(searchQuery.trim(), ignoreCase = true)

        if (!showWholeRegionOption && districts.isEmpty()) {
            EmptySearchState(
                message = tr(
                    languageTag = languageTag,
                    uk = "Район не знайдено",
                    en = "No matching districts found",
                    ru = "Район не найден"
                )
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                if (showWholeRegionOption) {
                    item(key = "__whole_region__") {
                        SelectableOptionCard(
                            title = wholeRegionLabel,
                            subtitle = wholeRegionHint,
                            selected = selectedDistrict.isEmpty(),
                            onClick = { onSelectDistrict("") }
                        )
                    }
                }
                items(items = districts, key = { it }) { district ->
                    SelectableOptionCard(
                        title = district,
                        subtitle = null,
                        selected = selectedDistrict == district,
                        onClick = { onSelectDistrict(district) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearDescription: String
) {
    val colors = TyshaTheme.colors
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.muted
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = clearDescription,
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.cardBg,
            unfocusedContainerColor = colors.cardBg,
            focusedBorderColor = colors.alertTerracotta,
            unfocusedBorderColor = colors.hairline,
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            cursorColor = colors.alertTerracotta
        )
    )
}

@Composable
private fun SelectableOptionCard(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = TyshaTheme.colors
    val containerColor = if (selected) colors.alertTerracottaSoft else colors.cardBg
    val borderColor = if (selected) colors.alertTerracotta else colors.hairline

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .semantics {
                this.role = Role.RadioButton
                this.selected = selected
            }
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = colors.alertTerracotta,
                    unselectedColor = colors.muted
                )
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) colors.alertTerracottaInk else colors.ink
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.alertTerracottaInk,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptySearchState(message: String) {
    val colors = TyshaTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted
        )
    }
}

@Composable
private fun OnboardingFooterButtons(
    currentStep: Int,
    isEditMode: Boolean,
    languageTag: String,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit
) {
    val colors = TyshaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (currentStep == 2) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.hairline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.cardBg,
                    contentColor = colors.ink
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tr(languageTag, "Назад", "Back", "Назад"),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Button(
            onClick = if (currentStep == 1) onNext else onFinish,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.alertTerracotta,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .weight(if (currentStep == 2) 1.4f else 1f)
                .height(52.dp)
        ) {
            Text(
                text = if (currentStep == 1) {
                    tr(languageTag, "Далі", "Next", "Далее")
                } else if (isEditMode) {
                    tr(languageTag, "Зберегти", "Save", "Сохранить")
                } else {
                    tr(languageTag, "Готово", "Finish", "Готово")
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (currentStep == 1) {
                    Icons.AutoMirrored.Rounded.ArrowForward
                } else {
                    Icons.Rounded.Check
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun tr(
    languageTag: String,
    uk: String,
    en: String,
    ru: String
): String = when (languageTag.lowercase().substringBefore('-').substringBefore('_')) {
    "en" -> en
    "ru" -> ru
    else -> uk
}
