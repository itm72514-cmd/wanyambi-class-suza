package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * WatermarkOverlay
 * Overlays the authenticated student's email diagonally across sensitive course content,
 * internal PDF notes, exams, and streaming videos.
 *
 * Deters camera captures from other devices by embedding non-repudiation watermark metadata.
 */
@Composable
fun StudentWatermarkOverlay(
    studentEmail: String,
    modifier: Modifier = Modifier,
    alpha: Float = 0.16f
) {
    if (studentEmail.isBlank()) return

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Multi-level diagonal watermark stamps
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$studentEmail • WANYAMBI CLASS SECURE",
                color = Color.DarkGray.copy(alpha = alpha),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.rotate(-32f)
            )
        }
    }
}
