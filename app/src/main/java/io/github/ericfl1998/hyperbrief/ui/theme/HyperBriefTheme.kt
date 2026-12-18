package io.github.ericfl1998.hyperbrief.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 三星 Now brief 的配色与尺寸，玻璃控件继续沿用 Miuix glass 材质。
 */
object HyperBriefColors {
    // Official System Accent Colors
    val EmeraldGreen = Color(0xFF32B567)
    val RingOrange = Color(0xFFFF6724)
    val RingLime = Color(0xFF28D066)
    val RingSky = Color(0xFF00B2FE)
    val SleepDeepPurple = Color(0xFF8A60FF)
    val SleepLightBlue = Color(0xFF33A1FD)
    val SleepRemCyan = Color(0xFF00E5C9)

    // Samsung Now brief rounded_widget_background tokens
    val GlassCardTintLight = Color(0x61FFFFFF)
    val GlassCardTintDark = Color(0x80262626)
    val GlassCardStrokeLight = Color(0x4DFFFFFF)
    val GlassCardStrokeDark = Color(0x12FFFFFF)

    // Soft Glass and nested surfaces
    val NestedBoxBackground = Color(0x14000000)

    // Adaptive text colors (Samsung #010102 / #FCFCFF)
    val TextPrimary: Color
        @Composable
        get() = if (isSystemInDarkTheme()) Color(0xFFFCFCFF) else Color(0xFF010102)

    val TextSecondary: Color
        @Composable
        get() = if (isSystemInDarkTheme()) Color(0xFFB7B7BB) else Color(0xFF636368)

    val TextTertiary: Color
        @Composable
        get() = if (isSystemInDarkTheme()) Color(0xFF8E8E93) else Color(0xFF848487)
}

object HyperBriefDimensions {
    // Samsung rounded_widget_background_radius
    val CardCornerRadius: Dp = 22.dp
    val NestedBoxCornerRadius: Dp = 16.dp
    val BadgeCornerRadius: Dp = 12.dp

    // Samsung full_view_contents_margin_horizontal / widget_margin_top
    val CardHorizontalMargin: Dp = 8.dp
    val CardVerticalGap: Dp = 8.dp

    // Samsung full_view_margin_horizontal / full_view_margin_top
    val HeaderHorizontalPadding: Dp = 24.dp
    val HeaderTopPadding: Dp = 20.dp

    // Samsung card dimensions
    val WeatherCardHeight: Dp = 120.dp
    val CalendarCardHeight: Dp = 260.dp
    val SleepContentMinHeight: Dp = 97.dp
    val MusicArtworkSize: Dp = 110.dp

    val CardShape = RoundedCornerShape(CardCornerRadius)
    val NestedBoxShape = RoundedCornerShape(NestedBoxCornerRadius)
    val BadgeShape = RoundedCornerShape(BadgeCornerRadius)
}

@Composable
fun HyperBriefTheme(
    controller: ThemeController = remember {
        ThemeController(
            colorSchemeMode = ColorSchemeMode.System,
            keyColor = HyperBriefColors.EmeraldGreen
        )
    },
    content: @Composable () -> Unit
) {
    MiuixTheme(
        controller = controller,
        content = content
    )
}
