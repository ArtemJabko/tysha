package ua.rienquunreve.tysha.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.rienquunreve.tysha.domain.model.ThemeMode

object TyshaPalette {
    // Light warm pastel paper palette
    val LightBg = Color(0xFFFAF5EB)
    val LightSurface = Color(0xFFF2E8D9)
    val LightCard = Color(0xFFFFFCF8)
    val LightInk = Color(0xFF493E39)
    val LightMuted = Color(0xFF74655C)
    val LightLine = Color(0xFFE6DBCA)
    val LightOutline = Color(0xFFB5A495)
    val LightPeach = Color(0xFFEDB39A)
    val LightTerracotta = Color(0xFFB77A60)
    val LightTerracottaDeep = Color(0xFFAC765D)
    val LightTerracottaSoft = Color(0xFFF6E2D8)
    val LightSage = Color(0xFF9CA77E)
    val LightSageDeep = Color(0xFF5D664D)
    val LightSageSoft = Color(0xFFE7ECDC)
    val LightTape = Color(0xFFECD5AA)
    val LightAmber = Color(0xFFC2913E)
    val LightAmberSoft = Color(0xFFF5E9CF)
    val LightMapLand = Color(0xFFEBE1D1)
    val LightMapLandSelected = Color(0xFFE1D2BC)
    val LightMapBorder = Color(0xFFCBBCA8)

    // Night warm espresso paper palette
    val NightBg = Color(0xFF1E1916)
    val NightSurface = Color(0xFF27201C)
    val NightCard = Color(0xFF2F2722)
    val NightInk = Color(0xFFF3E9DC)
    val NightMuted = Color(0xFFBBA99B)
    val NightLine = Color(0xFF3A302A)
    val NightOutline = Color(0xFF7D6D62)
    val NightPeach = Color(0xFFEDB39A)
    val NightTerracotta = Color(0xFFD39A7E)
    val NightTerracottaSoft = Color(0xFF3E2921)
    val NightTerracottaInk = Color(0xFFF3D4C5)
    val NightSage = Color(0xFFA9B58B)
    val NightSageSoft = Color(0xFF2B3124)
    val NightSageInk = Color(0xFFD6E0BD)
    val NightTape = Color(0xFFD9BC82)
    val NightAmberSoft = Color(0xFF3B3120)
    val NightAmberInk = Color(0xFFF2E2BE)
    val NightMapLand = Color(0xFF332A24)
    val NightMapLandSelected = Color(0xFF42372F)
    val NightMapBorder = Color(0xFF564A41)
}

@Immutable
data class TyshaExtendedColors(
    val clearSage: Color,
    val clearSageSoft: Color,
    val clearSageInk: Color,
    val alertTerracotta: Color,
    val alertTerracottaSoft: Color,
    val alertTerracottaInk: Color,
    val partialAmber: Color,
    val partialAmberSoft: Color,
    val partialAmberInk: Color,
    val mapLandLight: Color,
    val mapLandSelected: Color,
    val mapBorder: Color,
    val cardBg: Color,
    val softSurface: Color,
    val hairline: Color,
    val ink: Color,
    val muted: Color,
    val peach: Color,
    val isDark: Boolean
)

val LightTyshaExtendedColors = TyshaExtendedColors(
    clearSage = TyshaPalette.LightSage,
    clearSageSoft = TyshaPalette.LightSageSoft,
    clearSageInk = TyshaPalette.LightSageDeep,
    alertTerracotta = TyshaPalette.LightTerracotta,
    alertTerracottaSoft = TyshaPalette.LightTerracottaSoft,
    alertTerracottaInk = TyshaPalette.LightTerracottaDeep,
    partialAmber = TyshaPalette.LightAmber,
    partialAmberSoft = TyshaPalette.LightAmberSoft,
    partialAmberInk = Color(0xFF8A621E),
    mapLandLight = TyshaPalette.LightMapLand,
    mapLandSelected = TyshaPalette.LightMapLandSelected,
    mapBorder = TyshaPalette.LightMapBorder,
    cardBg = TyshaPalette.LightCard,
    softSurface = TyshaPalette.LightSurface,
    hairline = TyshaPalette.LightLine,
    ink = TyshaPalette.LightInk,
    muted = TyshaPalette.LightMuted,
    peach = TyshaPalette.LightPeach,
    isDark = false
)

val NightTyshaExtendedColors = TyshaExtendedColors(
    clearSage = TyshaPalette.NightSage,
    clearSageSoft = TyshaPalette.NightSageSoft,
    clearSageInk = TyshaPalette.NightSageInk,
    alertTerracotta = TyshaPalette.NightTerracotta,
    alertTerracottaSoft = TyshaPalette.NightTerracottaSoft,
    alertTerracottaInk = TyshaPalette.NightTerracottaInk,
    partialAmber = TyshaPalette.NightTape,
    partialAmberSoft = TyshaPalette.NightAmberSoft,
    partialAmberInk = TyshaPalette.NightAmberInk,
    mapLandLight = TyshaPalette.NightMapLand,
    mapLandSelected = TyshaPalette.NightMapLandSelected,
    mapBorder = TyshaPalette.NightMapBorder,
    cardBg = TyshaPalette.NightCard,
    softSurface = TyshaPalette.NightSurface,
    hairline = TyshaPalette.NightLine,
    ink = TyshaPalette.NightInk,
    muted = TyshaPalette.NightMuted,
    peach = TyshaPalette.NightPeach,
    isDark = true
)

val LocalTyshaColors = staticCompositionLocalOf { LightTyshaExtendedColors }

private val TyshaLightColorScheme: ColorScheme = lightColorScheme(
    primary = TyshaPalette.LightTerracotta,
    onPrimary = TyshaPalette.LightCard,
    primaryContainer = TyshaPalette.LightTerracottaSoft,
    onPrimaryContainer = TyshaPalette.LightInk,
    secondary = TyshaPalette.LightSageDeep,
    onSecondary = TyshaPalette.LightCard,
    secondaryContainer = TyshaPalette.LightSageSoft,
    onSecondaryContainer = TyshaPalette.LightSageDeep,
    tertiary = TyshaPalette.LightAmber,
    onTertiary = TyshaPalette.LightCard,
    tertiaryContainer = TyshaPalette.LightTape,
    onTertiaryContainer = TyshaPalette.LightInk,
    background = TyshaPalette.LightBg,
    onBackground = TyshaPalette.LightInk,
    surface = TyshaPalette.LightBg,
    onSurface = TyshaPalette.LightInk,
    surfaceVariant = TyshaPalette.LightSurface,
    onSurfaceVariant = TyshaPalette.LightMuted,
    surfaceContainerLowest = TyshaPalette.LightCard,
    surfaceContainerLow = Color(0xFFF7F0E4),
    surfaceContainer = TyshaPalette.LightSurface,
    surfaceContainerHigh = Color(0xFFECE0CE),
    surfaceContainerHighest = TyshaPalette.LightLine,
    outline = TyshaPalette.LightOutline,
    outlineVariant = TyshaPalette.LightLine,
    error = TyshaPalette.LightTerracottaDeep,
    onError = TyshaPalette.LightCard,
    errorContainer = TyshaPalette.LightTerracottaSoft,
    onErrorContainer = TyshaPalette.LightInk
)

private val TyshaNightColorScheme: ColorScheme = darkColorScheme(
    primary = TyshaPalette.NightTerracotta,
    onPrimary = TyshaPalette.NightBg,
    primaryContainer = TyshaPalette.NightTerracottaSoft,
    onPrimaryContainer = TyshaPalette.NightInk,
    secondary = TyshaPalette.NightSage,
    onSecondary = TyshaPalette.NightBg,
    secondaryContainer = TyshaPalette.NightSageSoft,
    onSecondaryContainer = TyshaPalette.NightSageInk,
    tertiary = TyshaPalette.NightTape,
    onTertiary = TyshaPalette.NightBg,
    tertiaryContainer = TyshaPalette.NightAmberSoft,
    onTertiaryContainer = TyshaPalette.NightAmberInk,
    background = TyshaPalette.NightBg,
    onBackground = TyshaPalette.NightInk,
    surface = TyshaPalette.NightBg,
    onSurface = TyshaPalette.NightInk,
    surfaceVariant = TyshaPalette.NightSurface,
    onSurfaceVariant = TyshaPalette.NightMuted,
    surfaceContainerLowest = Color(0xFF191412),
    surfaceContainerLow = TyshaPalette.NightSurface,
    surfaceContainer = TyshaPalette.NightCard,
    surfaceContainerHigh = Color(0xFF362D27),
    surfaceContainerHighest = TyshaPalette.NightLine,
    outline = TyshaPalette.NightOutline,
    outlineVariant = TyshaPalette.NightLine,
    error = TyshaPalette.NightTerracotta,
    onError = TyshaPalette.NightBg,
    errorContainer = TyshaPalette.NightTerracottaSoft,
    onErrorContainer = TyshaPalette.NightTerracottaInk
)

val TyshaTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

val TyshaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object TyshaTheme {
    val colors: TyshaExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalTyshaColors.current
}

@Composable
fun TyshaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColors: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.NIGHT -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val useDynamic = dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> TyshaNightColorScheme
        else -> TyshaLightColorScheme
    }

    val baseExtended = if (darkTheme) NightTyshaExtendedColors else LightTyshaExtendedColors
    val extendedColors = if (useDynamic) {
        baseExtended.copy(
            cardBg = colorScheme.surfaceContainerLowest,
            softSurface = colorScheme.surfaceVariant,
            hairline = colorScheme.outlineVariant,
            ink = colorScheme.onSurface,
            muted = colorScheme.onSurfaceVariant,
            mapLandLight = colorScheme.surfaceContainerHigh,
            mapLandSelected = colorScheme.surfaceContainerHighest,
            mapBorder = colorScheme.outline
        )
    } else {
        baseExtended
    }

    CompositionLocalProvider(LocalTyshaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TyshaTypography,
            shapes = TyshaShapes,
            content = content
        )
    }
}
