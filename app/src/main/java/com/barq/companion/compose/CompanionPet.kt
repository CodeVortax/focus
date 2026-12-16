package com.barq.companion.compose

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.barq.companion.core.Animal
import com.barq.companion.core.CompanionState
import com.barq.companion.core.Eyes
import com.barq.companion.core.Mood
import com.barq.companion.core.Pose
import com.barq.companion.core.Poses
import kotlinx.coroutines.delay

/**
 * Calm, vector-drawn companion pet that reads [CompanionState] and [Pose].
 * No external image assets required; tapping it invokes [onTap].
 */
@Composable
fun CompanionPet(
    state: CompanionState,
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    onTap: (() -> Unit)? = null,
) {
    val pose = remember(state.mood, state.mode) { Poses.of(state.mood, state.mode) }
    val infinite = rememberInfiniteTransition(label = "companion_idle")

    val breath by infinite.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = pose.breathPeriodMs / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    val bounceOffset by infinite.animateFloat(
        initialValue = 0f,
        targetValue = if (pose.bounce) -0.08f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bounce",
    )

    var blinking by remember { mutableStateOf(false) }
    LaunchedEffect(pose.blinkEveryMs) {
        val interval = pose.blinkEveryMs
        if (interval == null) {
            blinking = false
        } else {
            while (true) {
                delay(interval.toLong())
                blinking = true
                delay(140L)
                blinking = false
            }
        }
    }

    val effectiveEyes = if (blinking && pose.eyes != Eyes.CLOSED) Eyes.CLOSED else pose.eyes
    val interaction = remember { MutableInteractionSource() }
    val tapModifier = if (onTap != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = onTap,
        )
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(tapModifier)
            .semantics {
                contentDescription = "${state.animal.displayName}, ${state.mood.name.lowercase()}"
            },
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.54f + h * bounceOffset
        val r = minOf(w, h) * 0.34f * breath

        rotate(degrees = pose.headTiltDeg, pivot = Offset(cx, cy)) {
            drawAnimalBody(state.animal, state.mood, cx, cy, r)
            drawEyes(state.animal, effectiveEyes, cx, cy, r)
            drawMouthAndCheeks(state.animal, effectiveEyes, cx, cy, r)
        }

        if (pose.sparkles) {
            drawSparkles(cx, cy, r, Color(state.animal.accentHex))
        }
    }
}

private fun DrawScope.drawAnimalBody(
    animal: Animal,
    mood: Mood,
    cx: Float,
    cy: Float,
    r: Float,
) {
    val primary = Color(animal.primaryHex)
    val accent = Color(animal.accentHex)
    val darkInk = Color(0xFF2B2D42)

    when (animal) {
        Animal.CAT -> {
            // Tail
            drawArc(
                color = primary,
                startAngle = -20f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(cx + r * 0.45f, cy - r * 0.1f),
                size = Size(r * 0.9f, r * 0.9f),
                style = Stroke(width = r * 0.22f, cap = StrokeCap.Round),
            )
            // Ears
            drawTriangleEar(cx - r * 0.55f, cy - r * 0.55f, cx - r * 0.85f, cy - r * 1.18f, cx - r * 0.18f, cy - r * 0.86f, primary)
            drawTriangleEar(cx + r * 0.55f, cy - r * 0.55f, cx + r * 0.85f, cy - r * 1.18f, cx + r * 0.18f, cy - r * 0.86f, primary)
            drawTriangleEar(cx - r * 0.52f, cy - r * 0.65f, cx - r * 0.74f, cy - r * 1.04f, cx - r * 0.28f, cy - r * 0.84f, accent.copy(alpha = 0.75f))
            drawTriangleEar(cx + r * 0.52f, cy - r * 0.65f, cx + r * 0.74f, cy - r * 1.04f, cx + r * 0.28f, cy - r * 0.84f, accent.copy(alpha = 0.75f))
            // Round body/head
            drawOval(color = primary, topLeft = Offset(cx - r, cy - r * 0.9f), size = Size(r * 2f, r * 1.85f))
            // Whiskers
            val wStroke = Stroke(width = r * 0.05f, cap = StrokeCap.Round)
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx - r * 0.65f, cy + r * 0.08f), Offset(cx - r * 1.12f, cy + r * 0.02f), strokeWidth = wStroke.width)
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx - r * 0.65f, cy + r * 0.2f), Offset(cx - r * 1.1f, cy + r * 0.24f), strokeWidth = wStroke.width)
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx + r * 0.65f, cy + r * 0.08f), Offset(cx + r * 1.12f, cy + r * 0.02f), strokeWidth = wStroke.width)
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx + r * 0.65f, cy + r * 0.2f), Offset(cx + r * 1.1f, cy + r * 0.24f), strokeWidth = wStroke.width)
        }

        Animal.FOX -> {
            // Bushy tail
            drawOval(color = primary, topLeft = Offset(cx + r * 0.4f, cy + r * 0.05f), size = Size(r * 0.95f, r * 0.62f))
            drawCircle(color = accent, radius = r * 0.22f, center = Offset(cx + r * 1.18f, cy + r * 0.32f))
            // Tall ears
            drawTriangleEar(cx - r * 0.6f, cy - r * 0.5f, cx - r * 0.85f, cy - r * 1.3f, cx - r * 0.15f, cy - r * 0.88f, primary)
            drawTriangleEar(cx + r * 0.6f, cy - r * 0.5f, cx + r * 0.85f, cy - r * 1.3f, cx + r * 0.15f, cy - r * 0.88f, primary)
            drawTriangleEar(cx - r * 0.54f, cy - r * 0.65f, cx - r * 0.76f, cy - r * 1.14f, cx - r * 0.26f, cy - r * 0.85f, darkInk.copy(alpha = 0.7f))
            drawTriangleEar(cx + r * 0.54f, cy - r * 0.65f, cx + r * 0.76f, cy - r * 1.14f, cx + r * 0.26f, cy - r * 0.85f, darkInk.copy(alpha = 0.7f))
            // Head + cream lower cheeks
            drawOval(color = primary, topLeft = Offset(cx - r, cy - r * 0.88f), size = Size(r * 2f, r * 1.8f))
            drawOval(color = accent, topLeft = Offset(cx - r * 0.78f, cy + r * 0.02f), size = Size(r * 1.56f, r * 0.86f))
        }

        Animal.CAPYBARA -> {
            // Tiny side ears
            drawCircle(color = primary, radius = r * 0.22f, center = Offset(cx - r * 0.72f, cy - r * 0.72f))
            drawCircle(color = primary, radius = r * 0.22f, center = Offset(cx + r * 0.72f, cy - r * 0.72f))
            // Loaf body
            drawRoundRect(
                color = primary,
                topLeft = Offset(cx - r * 1.05f, cy - r * 0.8f),
                size = Size(r * 2.1f, r * 1.7f),
                cornerRadius = CornerRadius(r * 0.78f, r * 0.78f),
            )
            // Snout patch
            drawOval(color = accent.copy(alpha = 0.55f), topLeft = Offset(cx - r * 0.45f, cy - r * 0.05f), size = Size(r * 0.9f, r * 0.6f))
            // Little citrus on head when happy or celebrating!
            if (mood == Mood.HAPPY || mood == Mood.CELEBRATING) {
                drawCircle(color = Color(0xFFF77F00), radius = r * 0.24f, center = Offset(cx, cy - r * 0.98f))
                drawCircle(color = Color(0xFF52B788), radius = r * 0.08f, center = Offset(cx + r * 0.1f, cy - r * 1.2f))
            }
        }

        Animal.OWL -> {
            // Ear tufts
            drawTriangleEar(cx - r * 0.65f, cy - r * 0.62f, cx - r * 0.9f, cy - r * 1.12f, cx - r * 0.3f, cy - r * 0.84f, primary)
            drawTriangleEar(cx + r * 0.65f, cy - r * 0.62f, cx + r * 0.9f, cy - r * 1.12f, cx + r * 0.3f, cy - r * 0.84f, primary)
            // Body
            drawOval(color = primary, topLeft = Offset(cx - r * 0.95f, cy - r * 0.9f), size = Size(r * 1.9f, r * 1.85f))
            // Belly
            drawOval(color = accent, topLeft = Offset(cx - r * 0.62f, cy + r * 0.05f), size = Size(r * 1.24f, r * 0.82f))
            // Eye discs
            drawCircle(color = accent, radius = r * 0.36f, center = Offset(cx - r * 0.36f, cy - r * 0.2f))
            drawCircle(color = accent, radius = r * 0.36f, center = Offset(cx + r * 0.36f, cy - r * 0.2f))
            // Beak
            drawTriangleEar(cx - r * 0.12f, cy - r * 0.02f, cx + r * 0.12f, cy - r * 0.02f, cx, cy + r * 0.18f, Color(0xFFF4A261))
        }

        Animal.AXOLOTL -> {
            // 3 feathery gills on each side
            val gillStroke = Stroke(width = r * 0.16f, cap = StrokeCap.Round)
            for (i in -1..1) {
                val gy = cy - r * 0.18f + i * r * 0.26f
                drawLine(accent, Offset(cx - r * 0.82f, gy), Offset(cx - r * 1.28f, gy - r * 0.12f), strokeWidth = gillStroke.width, cap = StrokeCap.Round)
                drawLine(accent, Offset(cx + r * 0.82f, gy), Offset(cx + r * 1.28f, gy - r * 0.12f), strokeWidth = gillStroke.width, cap = StrokeCap.Round)
            }
            // Wide gentle head
            drawOval(color = primary, topLeft = Offset(cx - r * 1.02f, cy - r * 0.82f), size = Size(r * 2.04f, r * 1.66f))
        }

        Animal.FROG -> {
            // Eye bumps on top
            drawCircle(color = primary, radius = r * 0.34f, center = Offset(cx - r * 0.48f, cy - r * 0.72f))
            drawCircle(color = primary, radius = r * 0.34f, center = Offset(cx + r * 0.48f, cy - r * 0.72f))
            // Wide frog body
            drawOval(color = primary, topLeft = Offset(cx - r * 1.05f, cy - r * 0.65f), size = Size(r * 2.1f, r * 1.55f))
            // Soft belly
            drawOval(color = accent.copy(alpha = 0.7f), topLeft = Offset(cx - r * 0.68f, cy + r * 0.12f), size = Size(r * 1.36f, r * 0.72f))
        }
    }
}

private fun DrawScope.drawEyes(
    animal: Animal,
    eyes: Eyes,
    cx: Float,
    cy: Float,
    r: Float,
) {
    val ink = Color(0xFF2B2D42)
    val eyeY = if (animal == Animal.FROG) cy - r * 0.68f else cy - r * 0.18f
    val eyeDx = if (animal == Animal.FROG) r * 0.48f else r * 0.36f
    val eyeR = r * 0.11f

    listOf(cx - eyeDx, cx + eyeDx).forEach { ex ->
        when (eyes) {
            Eyes.OPEN -> {
                drawCircle(color = ink, radius = eyeR, center = Offset(ex, eyeY))
                drawCircle(color = Color.White.copy(alpha = 0.85f), radius = eyeR * 0.34f, center = Offset(ex - eyeR * 0.25f, eyeY - eyeR * 0.25f))
            }
            Eyes.WIDE -> {
                drawCircle(color = ink, radius = eyeR * 1.28f, center = Offset(ex, eyeY))
                drawCircle(color = Color.White, radius = eyeR * 0.44f, center = Offset(ex - eyeR * 0.3f, eyeY - eyeR * 0.3f))
            }
            Eyes.HALF -> {
                drawArc(
                    color = ink,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(ex - eyeR, eyeY - eyeR * 0.6f),
                    size = Size(eyeR * 2f, eyeR * 1.6f),
                )
            }
            Eyes.CLOSED -> {
                drawLine(
                    color = ink,
                    start = Offset(ex - eyeR * 1.1f, eyeY),
                    end = Offset(ex + eyeR * 1.1f, eyeY),
                    strokeWidth = r * 0.08f,
                    cap = StrokeCap.Round,
                )
            }
            Eyes.HAPPY_ARCS -> {
                drawArc(
                    color = ink,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(ex - eyeR * 1.1f, eyeY - eyeR * 0.8f),
                    size = Size(eyeR * 2.2f, eyeR * 1.8f),
                    style = Stroke(width = r * 0.085f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

private fun DrawScope.drawMouthAndCheeks(
    animal: Animal,
    eyes: Eyes,
    cx: Float,
    cy: Float,
    r: Float,
) {
    val cheek = Color(animal.cheekHex).copy(alpha = 0.65f)
    val ink = Color(0xFF2B2D42)
    val cheekY = if (animal == Animal.FROG) cy - r * 0.1f else cy + r * 0.08f
    drawCircle(color = cheek, radius = r * 0.14f, center = Offset(cx - r * 0.56f, cheekY))
    drawCircle(color = cheek, radius = r * 0.14f, center = Offset(cx + r * 0.56f, cheekY))

    if (animal != Animal.OWL) {
        val mouthY = if (animal == Animal.FROG) cy - r * 0.08f else cy + r * 0.12f
        val sweep = if (eyes == Eyes.HAPPY_ARCS) 160f else 120f
        drawArc(
            color = ink,
            startAngle = (180f - sweep) / 2f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(cx - r * 0.18f, mouthY - r * 0.06f),
            size = Size(r * 0.36f, r * 0.24f),
            style = Stroke(width = r * 0.065f, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawTriangleEar(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    x3: Float,
    y3: Float,
    color: Color,
) {
    val path = Path().apply {
        moveTo(x1, y1)
        lineTo(x2, y2)
        lineTo(x3, y3)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawSparkles(cx: Float, cy: Float, r: Float, color: Color) {
    val points = listOf(
        Offset(cx - r * 1.15f, cy - r * 0.9f),
        Offset(cx + r * 1.12f, cy - r * 0.85f),
        Offset(cx + r * 0.95f, cy - r * 1.2f),
    )
    points.forEach { p ->
        val s = r * 0.12f
        drawLine(color, Offset(p.x - s, p.y), Offset(p.x + s, p.y), strokeWidth = r * 0.05f, cap = StrokeCap.Round)
        drawLine(color, Offset(p.x, p.y - s), Offset(p.x, p.y + s), strokeWidth = r * 0.05f, cap = StrokeCap.Round)
    }
}
