package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

@Composable
fun LyricsView(
    lyrics: String,
    currentPositionMs: Long,
    modifier: Modifier = Modifier
) {
    val lines = lyrics.lines().filter { it.isNotBlank() }
    val listState = rememberLazyListState()

    // Estimate current active line index based on line count and position
    val activeIndex = if (lines.isNotEmpty()) {
        val totalEstTime = 200_000L
        val ratio = (currentPositionMs.toFloat() / totalEstTime).coerceIn(0f, 1f)
        (ratio * lines.size).toInt().coerceIn(0, lines.size - 1)
    } else 0

    LaunchedEffect(activeIndex) {
        if (activeIndex in lines.indices) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceCard.copy(alpha = 0.8f))
            .padding(16.dp)
    ) {
        if (lines.isEmpty()) {
            Text(
                text = "Lirik belum tersedia untuk lagu ini.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextMuted,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = "LIRIK SINKRON",
                        style = MaterialTheme.typography.labelSmall,
                        color = SpotifyGreen,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }

                itemsIndexed(lines) { index, line ->
                    val isCurrent = index == activeIndex
                    val cleanLine = line.replace(Regex("^\\[\\d{2}:\\d{2}\\]\\s*"), "")

                    Text(
                        text = cleanLine,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = if (isCurrent) 22.sp else 18.sp,
                            lineHeight = 32.sp
                        ),
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCurrent) TextPrimary else TextMuted.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(100.dp))
                }
            }
        }
    }
}
