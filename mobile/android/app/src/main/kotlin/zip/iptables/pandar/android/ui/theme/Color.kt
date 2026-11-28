package zip.iptables.pandar.android.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Semantic operational colors (always paired with icon + label, never color alone).
// Kept top-level for backwards references; dark-aware screens read LocalPandarStatusColors.
val CriticalColor = Color(0xFFB3261E)
val CriticalContainer = Color(0xFFF9DEDC)
val WarningColor = Color(0xFF8A4B08)
val WarningContainer = Color(0xFFFCE9C8)
val SuccessColor = Color(0xFF146C3E)
val SuccessContainer = Color(0xFFD4F1DF)
val InfoColor = Color(0xFF3A4754)
val InfoContainer = Color(0xFFE3E8EE)

@Immutable
data class PandarStatusColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val critical: Color,
    val criticalContainer: Color,
    val info: Color,
    val infoContainer: Color,
)

val LightStatusColors = PandarStatusColors(
    success = SuccessColor,
    successContainer = SuccessContainer,
    warning = WarningColor,
    warningContainer = WarningContainer,
    critical = CriticalColor,
    criticalContainer = CriticalContainer,
    info = InfoColor,
    infoContainer = InfoContainer,
)

val DarkStatusColors = PandarStatusColors(
    success = Color(0xFF82DFAA),
    successContainer = Color(0xFF173C29),
    warning = Color(0xFFF7C77B),
    warningContainer = Color(0xFF452F0C),
    critical = Color(0xFFF2B8B5),
    criticalContainer = Color(0xFF581B18),
    info = Color(0xFFC3CDD6),
    infoContainer = Color(0xFF2A3138),
)

val LocalPandarStatusColors = staticCompositionLocalOf { LightStatusColors }

// Material Design 3 Neutral-Slate Color Scheme (Light) matching design/pandar-android/android.css
val PandarLightColors = lightColorScheme(
    primary = Color(0xFF1F2933),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE5EE),
    onPrimaryContainer = Color(0xFF0E1B26),
    secondary = Color(0xFF51606E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE4EC),
    onSecondaryContainer = Color(0xFF14212C),
    tertiary = Color(0xFF2C6473),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD5EBF2),
    onTertiaryContainer = Color(0xFF0A252D),
    background = Color(0xFFF7F9FB),
    onBackground = Color(0xFF181C20),
    surface = Color(0xFFF7F9FB),
    onSurface = Color(0xFF181C20),
    surfaceVariant = Color(0xFFE3E8EE),
    onSurfaceVariant = Color(0xFF464E56),
    surfaceDim = Color(0xFFECEFF3),
    surfaceBright = Color(0xFFF7F9FB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F4F7),
    surfaceContainer = Color(0xFFEAEFF4),
    surfaceContainerHigh = Color(0xFFE3E8EE),
    surfaceContainerHighest = Color(0xFFDCE2E9),
    outline = Color(0xFF767E86),
    outlineVariant = Color(0xFFCFD6DD),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

// Material Design 3 Neutral-Slate Color Scheme (Dark)
val PandarDarkColors = darkColorScheme(
    primary = Color(0xFFC4D4E4),
    onPrimary = Color(0xFF10202D),
    primaryContainer = Color(0xFF2B3B49),
    onPrimaryContainer = Color(0xFFDFEAF4),
    secondary = Color(0xFFB9C7D4),
    onSecondary = Color(0xFF1D2B36),
    secondaryContainer = Color(0xFF313E4A),
    onSecondaryContainer = Color(0xFFD8E3EE),
    tertiary = Color(0xFF8FD0E3),
    onTertiary = Color(0xFF0A252D),
    tertiaryContainer = Color(0xFF194450),
    onTertiaryContainer = Color(0xFFCCEBF5),
    background = Color(0xFF111417),
    onBackground = Color(0xFFE3E6EA),
    surface = Color(0xFF111417),
    onSurface = Color(0xFFE3E6EA),
    surfaceVariant = Color(0xFF262B31),
    onSurfaceVariant = Color(0xFFA6B0B9),
    surfaceDim = Color(0xFF0E1113),
    surfaceBright = Color(0xFF2F353C),
    surfaceContainerLowest = Color(0xFF0C0F12),
    surfaceContainerLow = Color(0xFF181C20),
    surfaceContainer = Color(0xFF1E2227),
    surfaceContainerHigh = Color(0xFF262B31),
    surfaceContainerHighest = Color(0xFF2F353C),
    outline = Color(0xFF79838C),
    outlineVariant = Color(0xFF383F46),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)
