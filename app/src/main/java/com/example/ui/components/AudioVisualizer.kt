package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalStudioColors
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun AudioVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val outlineColor = studio.cardBorder

    val infiniteTransition = rememberInfiniteTransition(label = "wave_phase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 1400 else 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (studio.isLight) MaterialTheme.colorScheme.surface else studio.subtleSurface,
        border = BorderStroke(1.dp, studio.cardBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                val centerY = height / 2f

                drawLine(
                    color = outlineColor.copy(alpha = 0.45f),
                    start = Offset(0f, centerY),
                    end = Offset(width, centerY),
                    strokeWidth = 1.5f
                )

                data class WaveSpec(val amp: Float, val freq: Float, val speedDir: Float, val colorAlpha: Float, val useSecondary: Boolean)
                val waves = listOf(
                    WaveSpec(18f, 0.016f, 1f, 0.72f, false),
                    WaveSpec(12f, 0.024f, -1f, 0.50f, false),
                    WaveSpec(7f, 0.033f, 2f, 0.42f, true),
                    WaveSpec(4f, 0.011f, -1f, 0.22f, false)
                )

                val ampScale = if (isPlaying) 1.55f else 0.18f
                val path = Path()
                val step = 6

                for (wave in waves) {
                    path.reset()
                    var x = 0f
                    while (x <= width) {
                        val envelope = sin((x / width) * PI).toFloat()
                        val rawY = sin(x * wave.freq + phase * wave.speedDir)
                        val y = centerY + rawY * wave.amp * ampScale * envelope
                        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                        x += step
                    }
                    val base = if (wave.useSecondary) secondaryColor else primaryColor
                    drawPath(
                        path = path,
                        color = base.copy(alpha = wave.colorAlpha),
                        style = Stroke(width = if (isPlaying) 3.5f else 2f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(
                            if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            CircleShape
                        )
                )
                Text(
                    text = if (isPlaying) "REPRODUCIENDO VOZ" else "MODO DE ESPERA",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
