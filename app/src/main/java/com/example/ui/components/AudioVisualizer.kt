package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SpotifyGreenLight

@Composable
fun AudioVisualizer(
    frequencies: FloatArray,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 60.dp,
    barCount: Int = 16
) {
    val barBrush = Brush.verticalGradient(
        colors = listOf(
            SpotifyGreenLight,
            SpotifyGreen,
            AccentCyan,
            AccentPurple
        )
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val totalWidth = size.width
        val canvasHeight = size.height
        val spacing = 4.dp.toPx()
        val availableWidth = totalWidth - (spacing * (barCount - 1))
        val barWidth = (availableWidth / barCount).coerceAtLeast(2.dp.toPx())

        for (i in 0 until barCount) {
            val rawValue = if (i < frequencies.size && isPlaying) frequencies[i] else 0.08f
            val barHeight = (canvasHeight * rawValue.coerceIn(0.08f, 0.95f))

            val x = i * (barWidth + spacing)
            val y = canvasHeight - barHeight

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }
    }
}
