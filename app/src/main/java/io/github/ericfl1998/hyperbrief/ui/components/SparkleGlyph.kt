package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.cos
import kotlin.math.sin

/**
 * 三星 Now brief 的四角星 AI 图标。
 */
@Composable
fun SparkleGlyph(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF7AB8FF),
) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = size.minDimension * 0.46f
        val inner = outer * 0.28f

        fun starPath(offsetX: Float, offsetY: Float, scale: Float): Path {
            val path = Path()
            val c = Offset(center.x + offsetX, center.y + offsetY)
            for (i in 0 until 8) {
                val angle = (-90f + i * 45f) * (Math.PI / 180f).toFloat()
                val radius = if (i % 2 == 0) outer * scale else inner * scale
                val x = c.x + cos(angle) * radius
                val y = c.y + sin(angle) * radius
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            return path
        }

        val brush = Brush.linearGradient(
            colors = listOf(Color(0xFF79C7FF), color, Color(0xFFC69CFF)),
            start = Offset(0f, 0f),
            end = Offset(size.width, size.height),
        )
        drawPath(path = starPath(0f, 0f, 1f), brush = brush)
        drawPath(
            path = starPath(size.width * 0.28f, -size.height * 0.24f, 0.34f),
            color = Color(0xFFFFD36E),
        )
    }
}
