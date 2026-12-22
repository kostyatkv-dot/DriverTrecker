package ua.worktime.tracker.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import ua.worktime.tracker.data.DayMark

/** Фірмові кольори додатку: жовтий і графіт. */
val Yellow = Color(0xFFFFC20E)
val Ink = Color(0xFF1A1C1F)

/** Кольори темної картки таймера (однакові в обох темах). */
object Hero {
    val background = Color(0xFF1E2125)
    val track = Color(0xFF3A3F46)
    val text = Color(0xFFF7F7F5)
    val muted = Color(0xFFB4BAC2)
    val overtime = Color(0xFFFF8A3D)
}

private val Light = lightColorScheme(
    primary = Color(0xFF735600),
    onPrimary = Color.White,
    primaryContainer = Yellow,
    onPrimaryContainer = Ink,
    secondary = Color(0xFF4C525A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE08A),
    onSecondaryContainer = Ink,
    background = Color(0xFFF3F4F6),
    onBackground = Ink,
    surface = Color(0xFFF3F4F6),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE6E8EB),
    onSurfaceVariant = Color(0xFF565D66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE9EBEE),
    outline = Color(0xFF7C848E),
    outlineVariant = Color(0xFFD9DCE1),
    error = Color(0xFFB3261E),
    inverseSurface = Color(0xFF2A2E33),
    inverseOnSurface = Color(0xFFF1F2F4),
    inversePrimary = Yellow,
)

private val Dark = darkColorScheme(
    primary = Yellow,
    onPrimary = Ink,
    primaryContainer = Yellow,
    onPrimaryContainer = Ink,
    secondary = Color(0xFFC3C8CF),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF5A4708),
    onSecondaryContainer = Color(0xFFFFE9AE),
    background = Color(0xFF121417),
    onBackground = Color(0xFFECEDEF),
    surface = Color(0xFF121417),
    onSurface = Color(0xFFECEDEF),
    surfaceVariant = Color(0xFF2C3036),
    onSurfaceVariant = Color(0xFFB0B7C0),
    surfaceContainerLowest = Color(0xFF0E1012),
    surfaceContainerLow = Color(0xFF1C1F23),
    surfaceContainer = Color(0xFF1C1F23),
    surfaceContainerHigh = Color(0xFF24282D),
    surfaceContainerHighest = Color(0xFF2C3036),
    outline = Color(0xFF858D97),
    outlineVariant = Color(0xFF363B42),
    inverseSurface = Color(0xFFECEDEF),
    inverseOnSurface = Ink,
    inversePrimary = Color(0xFF735600),
)

private val LocalDark = staticCompositionLocalOf { false }

@Composable
private fun pick(light: Long, dark: Long) = if (LocalDark.current) Color(dark) else Color(light)

val OvertimeColor: Color @Composable get() = pick(0xFFB84300, 0xFFFF9A5A)
val HolidayColor: Color @Composable get() = pick(0xFF2F5FB3, 0xFF9CBCFF)

@Composable
fun markColor(m: DayMark): Color = when (m) {
    DayMark.VACATION -> pick(0xFF1F7A4D, 0xFF62CF98)
    DayMark.SICK -> pick(0xFFA8323E, 0xFFFF9296)
    DayMark.OFF -> pick(0xFF4A6076, 0xFFA3B7CB)
}

@Composable
fun WorkTimeTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            shapes = Shapes(medium = RoundedCornerShape(18.dp)),
            content = content,
        )
    }
}
