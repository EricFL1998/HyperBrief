package com.xiaomi.nowbrief.ui.theme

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
 * HyperMaterial 柔光玻璃与官方配色规范
 */
object NowBriefColors {
    // Official System Accent Colors
    val EmeraldGreen = Color(0xFF32B567)
    val RingOrange = Color(0xFFFF6724)
    val RingLime = Color(0xFF28D066)
    val RingSky = Color(0xFF00B2FE)
    val SleepDeepPurple = Color(0xFF8A60FF)
    val SleepLightBlue = Color(0xFF33A1FD)
    val SleepRemCyan = Color(0xFF00E5C9)

    // Soft Glass and Card Materials
    val CardBackground = Color(0xF5FFFFFF)
    val CardBackgroundDark = Color(0xE6242426)
    val GlassStroke = Color(0x59FFFFFF) // rgba(255, 255, 255, 0.35)
    val GlassStrokeDark = Color(0x33FFFFFF)
    val NestedBoxBackground = Color(0x0A000000)
    val NestedBoxBackgroundDark = Color(0x1AFFFFFF)

    // Adaptive Text colors
    val TextPrimary: Color
        @Composable
        get() = if (isSystemInDarkTheme()) Color(0xF2FFFFFF) else Color(0xE6000000)

    val TextSecondary: Color
        @Composable
        get() = if (isSystemInDarkTheme()) Color(0xB3FFFFFF) else Color(0x99000000)

    val TextTertiary: Color
        @Composable
        get() = if (isSystemInDarkTheme()) Color(0x80FFFFFF) else Color(0x66000000)
}

object NowBriefDimensions {
    val CardCornerRadius: Dp = 26.dp
    val NestedBoxCornerRadius: Dp = 16.dp
    val BadgeCornerRadius: Dp = 10.dp

    val CardShape = RoundedCornerShape(CardCornerRadius)
    val NestedBoxShape = RoundedCornerShape(NestedBoxCornerRadius)
    val BadgeShape = RoundedCornerShape(BadgeCornerRadius)
}

@Composable
fun NowBriefTheme(
    controller: ThemeController = remember {
        ThemeController(
            colorSchemeMode = ColorSchemeMode.System,
            keyColor = NowBriefColors.EmeraldGreen
        )
    },
    content: @Composable () -> Unit
) {
    MiuixTheme(
        controller = controller,
        content = content
    )
}
