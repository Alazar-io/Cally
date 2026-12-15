package com.callscope.app.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callscope.app.presentation.theme.LocalSemanticCallColors

/**
 * Geometric CALLY emblem matching the adaptive launcher icon silhouette:
 * an open C arc framing a rising 3-bar call cadence signal.
 */
@Composable
fun CallyEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    onDarkBadge: Boolean = false,
    arcSweepFraction: Float = 1f,
    bar1Scale: Float = 1f,
    bar2Scale: Float = 1f,
    bar3Scale: Float = 1f,
) {
    val semantic = LocalSemanticCallColors.current
    val arcColor = if (onDarkBadge) Color(0xFFF8FAF9) else MaterialTheme.colorScheme.primary
    val midBarColor = if (onDarkBadge) Color(0xFF74C8A1) else semantic.incoming
    val peakBarColor = semantic.accentLime

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "CALLY logo mark" },
    ) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = w * 0.145f
        val arcDiameter = w * 0.72f
        val arcTopLeft = Offset(x = w * 0.09f, y = (h - arcDiameter) / 2f)

        val sweep = (270f * arcSweepFraction.coerceIn(0f, 1f))
        if (sweep > 0.5f) {
            drawArc(
                color = arcColor,
                startAngle = 45f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }

        val barWidth = w * 0.105f
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val baselineBottom = h * 0.655f

        val bar1H = h * 0.145f * bar1Scale.coerceIn(0f, 1.15f)
        val bar2H = h * 0.255f * bar2Scale.coerceIn(0f, 1.15f)
        val bar3H = h * 0.365f * bar3Scale.coerceIn(0f, 1.15f)

        if (bar1H > 0.5f) {
            drawRoundRect(
                color = midBarColor,
                topLeft = Offset(w * 0.38f, baselineBottom - bar1H),
                size = Size(barWidth, bar1H),
                cornerRadius = radius,
            )
        }
        if (bar2H > 0.5f) {
            drawRoundRect(
                color = midBarColor,
                topLeft = Offset(w * 0.56f, baselineBottom - bar2H),
                size = Size(barWidth, bar2H),
                cornerRadius = radius,
            )
        }
        if (bar3H > 0.5f) {
            drawRoundRect(
                color = peakBarColor,
                topLeft = Offset(w * 0.74f, baselineBottom - bar3H),
                size = Size(barWidth, bar3H),
                cornerRadius = radius,
            )
        }
    }
}

/**
 * Squircle app-badge treatment matching the launcher background (#0B3B2B / #061912) for headers and About cards.
 */
@Composable
fun CallyLauncherPreviewBadge(
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    arcSweepFraction: Float = 1f,
    bar1Scale: Float = 1f,
    bar2Scale: Float = 1f,
    bar3Scale: Float = 1f,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.27f))
            .background(Color(0xFF0B3B2B))
            .semantics { contentDescription = "CALLY app icon" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val curve = Path().apply {
                moveTo(w, 0f)
                lineTo(w, h)
                lineTo(w * 0.26f, h)
                cubicTo(w * 0.44f, h * 0.68f, w * 0.68f, h * 0.37f, w, 0f)
                close()
            }
            drawPath(path = curve, color = Color(0xFF061912).copy(alpha = 0.46f))
        }
        CallyEmblem(
            size = size * 0.64f,
            onDarkBadge = true,
            arcSweepFraction = arcSweepFraction,
            bar1Scale = bar1Scale,
            bar2Scale = bar2Scale,
            bar3Scale = bar3Scale,
            modifier = Modifier.padding(1.dp),
        )
    }
}

@Composable
fun CallyWordmarkHeader(
    modifier: Modifier = Modifier,
    showTagline: Boolean = false,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CallyEmblem(size = 26.dp)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "CALLY",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (showTagline) {
                Text(
                    text = "Your calls. Your patterns. Your insights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
