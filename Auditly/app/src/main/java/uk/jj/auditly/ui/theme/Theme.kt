// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import uk.jj.auditly.R
import uk.jj.auditly.data.ThemeMode
import uk.jj.auditly.data.UiSettings

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/** Colours Material does not have names for. */
@Immutable
data class AuditlyColors(
    val isDark: Boolean,
    val danger: Color,
    val warning: Color,
    val safe: Color,
    val info: Color,
    val glowA: Color,
    val glowB: Color,
    val heroTop: Color,
    val heroBottom: Color,
    val card: Color,
    val cardStroke: Color,
    val chip: Color,
    val muted: Color,
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF2EE6C5), onPrimary = Color(0xFF00241D),
    primaryContainer = Color(0xFF0F3B37), onPrimaryContainer = Color(0xFFB8FFF0),
    secondary = Color(0xFF38BDF8), onSecondary = Color(0xFF00243A),
    secondaryContainer = Color(0xFF12304A), onSecondaryContainer = Color(0xFFCDEBFF),
    tertiary = Color(0xFF8B7CFF), onTertiary = Color(0xFF16104A),
    background = Color(0xFF060A13), onBackground = Color(0xFFE8EEF8),
    surface = Color(0xFF060A13), onSurface = Color(0xFFE8EEF8),
    surfaceVariant = Color(0xFF121B2E), onSurfaceVariant = Color(0xFF93A0B8),
    surfaceContainerLowest = Color(0xFF04070E), surfaceContainerLow = Color(0xFF0A1120),
    surfaceContainer = Color(0xFF0D1526), surfaceContainerHigh = Color(0xFF131D33), surfaceContainerHighest = Color(0xFF19253E),
    outline = Color(0xFF2A3754), outlineVariant = Color(0xFF1B263C),
    error = Color(0xFFFF5D6C), onError = Color(0xFF3B0009),
    inverseSurface = Color(0xFFE8EEF8), inverseOnSurface = Color(0xFF0C1322), inversePrimary = Color(0xFF00927E),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF00927E), onPrimary = Color.White,
    primaryContainer = Color(0xFFCFF7EF), onPrimaryContainer = Color(0xFF00382F),
    secondary = Color(0xFF0284C7), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEFFC), onSecondaryContainer = Color(0xFF002A40),
    tertiary = Color(0xFF6A5AE0), onTertiary = Color.White,
    background = Color(0xFFF4F7FB), onBackground = Color(0xFF0B1220),
    surface = Color(0xFFF4F7FB), onSurface = Color(0xFF0B1220),
    surfaceVariant = Color(0xFFE8EDF5), onSurfaceVariant = Color(0xFF5A6478),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF9FBFE),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEFF3F9), surfaceContainerHighest = Color(0xFFE6ECF4),
    outline = Color(0xFFCBD4E2), outlineVariant = Color(0xFFE1E7F0),
    error = Color(0xFFD92D45), onError = Color.White,
)

private fun extras(dark: Boolean, s: ColorScheme) = if (dark) AuditlyColors(
    isDark = true, danger = Color(0xFFFF5D6C), warning = Color(0xFFFFB547), safe = Color(0xFF3DDC97), info = Color(0xFF38BDF8),
    glowA = s.primary, glowB = s.secondary, heroTop = Color(0xFF0E1C33), heroBottom = Color(0xFF081022),
    card = s.surfaceContainer, cardStroke = Color(0xFF1C2842), chip = Color(0xFF16223A), muted = s.onSurfaceVariant,
) else AuditlyColors(
    isDark = false, danger = Color(0xFFD92D45), warning = Color(0xFFC77700), safe = Color(0xFF138A5A), info = Color(0xFF0284C7),
    glowA = s.primary, glowB = s.secondary, heroTop = Color(0xFF0C2A3D), heroBottom = Color(0xFF071A2A),
    card = s.surfaceContainer, cardStroke = Color(0xFFE1E7F0), chip = Color(0xFFEAF0F7), muted = s.onSurfaceVariant,
)

val LocalAuditlyColors = staticCompositionLocalOf { extras(true, DarkScheme) }

object Auditly {
    val colors: AuditlyColors @Composable get() = LocalAuditlyColors.current
}

private val base = Typography()
private fun TextStyle.m(weight: FontWeight? = null) = copy(fontFamily = Manrope, fontWeight = weight ?: fontWeight)

val AuditlyTypography = Typography(
    displayLarge = base.displayLarge.m(FontWeight.ExtraBold),
    displayMedium = base.displayMedium.m(FontWeight.ExtraBold),
    displaySmall = base.displaySmall.m(FontWeight.Bold),
    headlineLarge = base.headlineLarge.m(FontWeight.Bold),
    headlineMedium = base.headlineMedium.m(FontWeight.Bold),
    headlineSmall = base.headlineSmall.m(FontWeight.Bold),
    titleLarge = base.titleLarge.m(FontWeight.Bold).copy(fontSize = 21.sp),
    titleMedium = base.titleMedium.m(FontWeight.SemiBold),
    titleSmall = base.titleSmall.m(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.m(FontWeight.Normal),
    bodyMedium = base.bodyMedium.m(FontWeight.Normal),
    bodySmall = base.bodySmall.m(FontWeight.Normal),
    labelLarge = base.labelLarge.m(FontWeight.SemiBold),
    labelMedium = base.labelMedium.m(FontWeight.SemiBold),
    labelSmall = base.labelSmall.m(FontWeight.SemiBold),
)

@Composable
fun AuditlyTheme(settings: UiSettings, forceDarkBars: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val scheme = when {
        settings.dynamicColour && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkScheme
        else -> LightScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark && !forceDarkBars
                isAppearanceLightNavigationBars = !dark && !forceDarkBars
            }
        }
    }
    CompositionLocalProvider(LocalAuditlyColors provides extras(dark, scheme)) {
        MaterialTheme(colorScheme = scheme, typography = AuditlyTypography) {
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
