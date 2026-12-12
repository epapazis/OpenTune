package org.opentune.ui.tuner

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.opentune.tuner.TuningStatus
import org.opentune.ui.theme.LocalTunerColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val RANGE_CENTS = 50f

/** Half of the dial's sweep, in degrees either side of straight up. */
private const val HALF_SWEEP_DEGREES = 65f

/**
 * Semicircular tuning dial. The needle swings left for flat and right for sharp, centres when in
 * tune, and fades to a dim centred needle when there is no reliable pitch ([cents] == null).
 *
 * The meter is purely visual; the numeric cents and the status words are shown next to it, so the
 * state is never conveyed by colour or position alone.
 */
@Composable
fun TuningMeter(
    cents: Float?,
    toleranceCents: Float,
    status: TuningStatus?,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTunerColors.current
    val needleColor = when (status) {
        TuningStatus.IN_TUNE -> colors.inTune
        TuningStatus.FLAT -> colors.flat
        TuningStatus.SHARP -> colors.sharp
        null -> colors.idle
    }
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant

    val target = (cents ?: 0f).coerceIn(-RANGE_CENTS, RANGE_CENTS)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "needle",
    )
    val needleAlpha by animateFloatAsState(if (cents == null) 0.3f else 1f, label = "needleAlpha")

    Canvas(
        modifier = modifier
            .aspectRatio(2f)
            .semantics { contentDescription = description },
    ) {
        val radius = min(size.width / 2f, size.height) * 0.94f
        val center = Offset(size.width / 2f, size.height * 0.97f)
        val arcTopLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)
        val stroke = radius * 0.05f
        val startAngle = 270f - HALF_SWEEP_DEGREES

        // Track.
        drawArc(
            color = colors.meterTrack,
            startAngle = startAngle,
            sweepAngle = HALF_SWEEP_DEGREES * 2f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        // Green zone: the configured tolerance either side of perfect pitch.
        val zone = (toleranceCents / RANGE_CENTS).coerceIn(0f, 1f) * HALF_SWEEP_DEGREES
        drawArc(
            color = colors.inTune.copy(alpha = 0.85f),
            startAngle = 270f - zone,
            sweepAngle = zone * 2f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )

        // Ticks every 10 cents; longer at 0 and +-25 and +-50.
        for (c in -50..50 step 10) {
            val major = c == 0 || c % 25 == 0
            val angle = (270f + c / RANGE_CENTS * HALF_SWEEP_DEGREES) * (PI.toFloat() / 180f)
            val inner = radius * (if (major) 0.80f else 0.85f)
            val outer = radius * 0.91f
            drawLine(
                color = tickColor,
                start = Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner),
                end = Offset(center.x + cos(angle) * outer, center.y + sin(angle) * outer),
                strokeWidth = if (major) stroke * 0.55f else stroke * 0.3f,
                cap = StrokeCap.Round,
            )
        }

        // Needle.
        val needleAngle = (270f + animated / RANGE_CENTS * HALF_SWEEP_DEGREES) * (PI.toFloat() / 180f)
        val tip = Offset(center.x + cos(needleAngle) * radius * 0.78f, center.y + sin(needleAngle) * radius * 0.78f)
        drawLine(
            color = needleColor.copy(alpha = needleAlpha),
            start = center,
            end = tip,
            strokeWidth = stroke * 0.9f,
            cap = StrokeCap.Round,
        )
        drawCircle(color = needleColor.copy(alpha = needleAlpha), radius = stroke * 1.4f, center = center)
    }
}
