package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadow
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape

/**
 * 三星 Now brief 的 22dp 圆角卡片，表面使用 Miuix glass 的模糊、着色和边缘高光。
 */
@Composable
fun HyperBriefGlassCard(
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = HyperBriefDimensions.CardCornerRadius,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    shadow: GlassShadow? = GlassShadows.Low,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val shape = remember(cornerRadius) { GlassShape(cornerRadius) }
    val fallbackColor = if (isDark) HyperBriefColors.GlassCardTintDark else HyperBriefColors.GlassCardTintLight
    val fallbackStroke = if (isDark) HyperBriefColors.GlassCardStrokeDark else HyperBriefColors.GlassCardStrokeLight

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(
                backdrop = backdrop,
                shape = shape,
                style = GlassDefaults.style(isDark),
                material = GlassMaterials.puredThinGlass(isDark),
                stroke = GlassEdgeStrokes.forTheme(
                    isDark = isDark,
                    light = GlassEdgeStrokes.SmallLight,
                    dark = GlassEdgeStrokes.SmallDark,
                ),
                shadow = shadow,
                shading = false,
                fallback = Modifier
                    .clip(shape)
                    .background(fallbackColor)
                    .border(0.5.dp, fallbackStroke, shape),
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/**
 * 卡片内部的小型玻璃胶囊：用于徽标、次级按钮和列表中的交互控件。
 */
@Composable
fun GlassPill(
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = HyperBriefDimensions.NestedBoxCornerRadius,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    tint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val shape = remember(cornerRadius) { GlassShape(cornerRadius) }
    val fallbackColor = if (isDark) Color(0x33FFFFFF) else Color(0x1F000000)
    val fallbackStroke = if (isDark) HyperBriefColors.GlassCardStrokeDark else HyperBriefColors.GlassCardStrokeLight

    Box(
        modifier = modifier
            .glassPanel(
                backdrop = backdrop,
                shape = shape,
                style = GlassDefaults.style(isDark),
                material = GlassMaterials.puredThinGlass(isDark),
                stroke = GlassEdgeStrokes.forTheme(
                    isDark = isDark,
                    light = GlassEdgeStrokes.SmallLight,
                    dark = GlassEdgeStrokes.SmallDark,
                ),
                shadow = null,
                shading = false,
                fallback = Modifier
                    .clip(shape)
                    .background(fallbackColor)
                    .border(0.5.dp, fallbackStroke, shape),
            )
            .then(if (tint != null) Modifier.background(tint, shape) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        content = content,
    )
}
