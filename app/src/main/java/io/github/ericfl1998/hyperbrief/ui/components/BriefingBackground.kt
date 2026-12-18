package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop

private data class AmbientPalette(
    val top: Color,
    val middle: Color,
    val bottom: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val accentGlow: Color,
)

/**
 * 三星 Now brief 会根据早晨 / 下午 / 夜晚切换整屏背景。
 * 这里用同色系的多层光斑绘制可被 Miuix glass 采样的不透明背景。
 */
@Composable
fun BriefingBackground(
    backdrop: LayerBackdrop,
    timeSlot: TimeSlot,
    modifier: Modifier = Modifier
) {
    val dark = isSystemInDarkTheme()
    val palette = remember(timeSlot, dark) { ambientPalette(timeSlot, dark) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .layerBackdrop(backdrop)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.top, palette.middle, palette.bottom)
                )
            )

            drawGlow(
                center = Offset(size.width * 0.12f, size.height * 0.08f),
                radius = size.width * 0.72f,
                color = palette.primaryGlow,
            )
            drawGlow(
                center = Offset(size.width * 0.94f, size.height * 0.28f),
                radius = size.width * 0.65f,
                color = palette.secondaryGlow,
            )
            drawGlow(
                center = Offset(size.width * 0.28f, size.height * 0.72f),
                radius = size.width * 0.7f,
                color = palette.accentGlow,
            )
            drawGlow(
                center = Offset(size.width * 0.85f, size.height * 0.92f),
                radius = size.width * 0.66f,
                color = palette.primaryGlow,
            )

            // 细小光点让玻璃折射和边缘高光更明显
            val dots = listOf(
                0.12f to 0.22f,
                0.82f to 0.12f,
                0.68f to 0.46f,
                0.18f to 0.58f,
                0.9f to 0.68f,
                0.42f to 0.84f,
            )
            dots.forEachIndexed { index, (x, y) ->
                drawCircle(
                    color = Color.White.copy(alpha = if (dark) 0.10f else 0.22f),
                    radius = if (index % 2 == 0) 3.5f else 2.2f,
                    center = Offset(size.width * x, size.height * y),
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlow(
    center: Offset,
    radius: Float,
    color: Color,
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color, color.copy(alpha = 0f)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun ambientPalette(timeSlot: TimeSlot, dark: Boolean): AmbientPalette {
    return when (timeSlot) {
        TimeSlot.MORNING -> if (dark) {
            AmbientPalette(
                top = Color(0xFF0B1020),
                middle = Color(0xFF141B31),
                bottom = Color(0xFF241C31),
                primaryGlow = Color(0x55FF9C5B),
                secondaryGlow = Color(0x485F8FFF),
                accentGlow = Color(0x3DA56BFF),
            )
        } else {
            AmbientPalette(
                top = Color(0xFFDCEAFF),
                middle = Color(0xFFF4EEF7),
                bottom = Color(0xFFFFF0DF),
                primaryGlow = Color(0x66FFB36B),
                secondaryGlow = Color(0x5578B4FF),
                accentGlow = Color(0x44C7A6FF),
            )
        }

        TimeSlot.AFTERNOON -> if (dark) {
            AmbientPalette(
                top = Color(0xFF141018),
                middle = Color(0xFF211B26),
                bottom = Color(0xFF2C211C),
                primaryGlow = Color(0x55FFB25C),
                secondaryGlow = Color(0x446F9BFF),
                accentGlow = Color(0x44FF7B61),
            )
        } else {
            AmbientPalette(
                top = Color(0xFFD9E9FF),
                middle = Color(0xFFF6EFE6),
                bottom = Color(0xFFFFE2BE),
                primaryGlow = Color(0x66FFC15E),
                secondaryGlow = Color(0x556EA8FF),
                accentGlow = Color(0x44FF8C71),
            )
        }

        TimeSlot.NIGHT -> if (dark) {
            AmbientPalette(
                top = Color(0xFF090D1A),
                middle = Color(0xFF12172C),
                bottom = Color(0xFF1D1938),
                primaryGlow = Color(0x4D8B7CFF),
                secondaryGlow = Color(0x3D5E9CFF),
                accentGlow = Color(0x3DFF8D7A),
            )
        } else {
            AmbientPalette(
                top = Color(0xFFDDE4FF),
                middle = Color(0xFFF0E7F6),
                bottom = Color(0xFFFFE8DE),
                primaryGlow = Color(0x558B7CFF),
                secondaryGlow = Color(0x4D6FB6FF),
                accentGlow = Color(0x44FF9D7A),
            )
        }
    }
}
