package dev.valorous.bolognawifimap.android.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.valorous.bolognawifimap.shared.model.ViewType

object BolognaColors {
    val RossoBologna = Color(0xFFA6192E)

    // Light view accents (matching m3e.scss)
    val AreasLight = Color(0xFF1E88E5)
    val AreasContainerLight = Color(0xFFD6EAFF)
    val AreasOnContainerLight = Color(0xFF083B72)

    val CrowdingLight = Color(0xFFFB8C00)
    val CrowdingContainerLight = Color(0xFFFFE0B2)
    val CrowdingOnContainerLight = Color(0xFF663000)

    val AttendanceLight = Color(0xFFE53935)
    val AttendanceContainerLight = Color(0xFFFFCDD2)
    val AttendanceOnContainerLight = Color(0xFF6E0F10)

    val MovementsLight = Color(0xFF673AB7)
    val MovementsContainerLight = Color(0xFFDFD3F8)
    val MovementsOnContainerLight = Color(0xFF2E1065)

    val MediansLight = Color(0xFF9C27B0)
    val MediansContainerLight = Color(0xFFF1CCF7)
    val MediansOnContainerLight = Color(0xFF4A0D57)

    // Dark view accents
    val AreasDark = Color(0xFF64B5F6)
    val AreasContainerDark = Color(0xFF123C69)
    val AreasOnContainerDark = Color(0xFFCCE6FF)

    val CrowdingDark = Color(0xFFFFB74D)
    val CrowdingContainerDark = Color(0xFF5C3300)
    val CrowdingOnContainerDark = Color(0xFFFFE2BC)

    val AttendanceDark = Color(0xFFEF6C6A)
    val AttendanceContainerDark = Color(0xFF631618)
    val AttendanceOnContainerDark = Color(0xFFFFD8D9)

    val MovementsDark = Color(0xFFB39DDB)
    val MovementsContainerDark = Color(0xFF381F6E)
    val MovementsOnContainerDark = Color(0xFFE8DDFF)

    val MediansDark = Color(0xFFCE93D8)
    val MediansContainerDark = Color(0xFF4D1959)
    val MediansOnContainerDark = Color(0xFFF8D8FF)

    val FromBadge = Color(0xFF10B981)
    val ToBadge = Color(0xFFEF4444)

    fun accentFor(view: ViewType, dark: Boolean): Color = when (view) {
        ViewType.Areas -> if (dark) AreasDark else AreasLight
        ViewType.Crowding -> if (dark) CrowdingDark else CrowdingLight
        ViewType.Attendance -> if (dark) AttendanceDark else AttendanceLight
        ViewType.Movements -> if (dark) MovementsDark else MovementsLight
        ViewType.Medians -> if (dark) MediansDark else MediansLight
    }

    fun containerFor(view: ViewType, dark: Boolean): Color = when (view) {
        ViewType.Areas -> if (dark) AreasContainerDark else AreasContainerLight
        ViewType.Crowding -> if (dark) CrowdingContainerDark else CrowdingContainerLight
        ViewType.Attendance -> if (dark) AttendanceContainerDark else AttendanceContainerLight
        ViewType.Movements -> if (dark) MovementsContainerDark else MovementsContainerLight
        ViewType.Medians -> if (dark) MediansContainerDark else MediansContainerLight
    }

    fun onContainerFor(view: ViewType, dark: Boolean): Color = when (view) {
        ViewType.Areas -> if (dark) AreasOnContainerDark else AreasOnContainerLight
        ViewType.Crowding -> if (dark) CrowdingOnContainerDark else CrowdingOnContainerLight
        ViewType.Attendance -> if (dark) AttendanceOnContainerDark else AttendanceOnContainerLight
        ViewType.Movements -> if (dark) MovementsOnContainerDark else MovementsOnContainerLight
        ViewType.Medians -> if (dark) MediansOnContainerDark else MediansOnContainerLight
    }
}

private fun buildLightScheme(view: ViewType): ColorScheme = lightColorScheme(
    primary = BolognaColors.accentFor(view, dark = false),
    onPrimary = Color.White,
    primaryContainer = BolognaColors.containerFor(view, dark = false),
    onPrimaryContainer = BolognaColors.onContainerFor(view, dark = false),
    secondary = Color(0xFF535F70),
    secondaryContainer = Color(0xFFE2E8F4),
    onSecondaryContainer = Color(0xFF1B2432),
    surface = Color(0xFFF8F9FC),
    onSurface = Color(0xFF181C22),
    onSurfaceVariant = Color(0xFF444B57),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F5FA),
    surfaceContainer = Color(0xFFEFF2F8),
    surfaceContainerHigh = Color(0xFFE6EAF2),
    surfaceContainerHighest = Color(0xFFDCE1EC),
    outline = Color(0xFF737B89),
    outlineVariant = Color(0x66737B89),
)

private fun buildDarkScheme(view: ViewType): ColorScheme {
    val onPrimary = when (view) {
        ViewType.Crowding -> Color(0xFF4A2200)
        ViewType.Attendance -> Color(0xFF520A0C)
        ViewType.Movements -> Color(0xFF240C54)
        ViewType.Medians -> Color(0xFF3D0748)
        ViewType.Areas -> Color(0xFF00315D)
    }
    return darkColorScheme(
        primary = BolognaColors.accentFor(view, dark = true),
        onPrimary = onPrimary,
        primaryContainer = BolognaColors.containerFor(view, dark = true),
        onPrimaryContainer = BolognaColors.onContainerFor(view, dark = true),
        secondary = Color(0xFFBBC7DB),
        secondaryContainer = Color(0xFF2D3443),
        onSecondaryContainer = Color(0xFFDCE3F2),
        surface = Color(0xFF111318),
        onSurface = Color(0xFFE4E7EF),
        onSurfaceVariant = Color(0xFFA8B0C0),
        surfaceContainerLowest = Color(0xFF0C0E13),
        surfaceContainerLow = Color(0xFF181B22),
        surfaceContainer = Color(0xFF1D212A),
        surfaceContainerHigh = Color(0xFF262B36),
        surfaceContainerHighest = Color(0xFF313744),
        outline = Color(0xFF8B93A3),
        outlineVariant = Color(0x5CA8B0C0),
    )
}

@Composable
fun BolognaWiFiMapTheme(
    darkTheme: Boolean,
    activeView: ViewType,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) buildDarkScheme(activeView) else buildLightScheme(activeView),
        content = content,
    )
}
