package com.barq.companion.compose

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.platform.LocalDensity
import com.barq.companion.core.Animal
import com.barq.companion.core.CompanionMode
import com.barq.companion.core.CompanionState
import com.barq.companion.core.Eyes
import com.barq.companion.core.Mood
import com.barq.companion.core.Poses
import com.barq.companion.core.Prop
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Calm, articulated vector-drawn companion pet that reads [CompanionState] and [Pose].
 * Each animal has an animated body, paws/wings/gills, tail wag, ear twitches, and mood props.
 *
 * Two sizes: below [SMALL_PX] every detail is simplified and lines are made a little bolder, so the pet still reads
 * at 40-64 dp (badges, launcher, the Now card) instead of turning into fog.
 */
private const val SMALL_PX = 96f

@Composable
fun CompanionPet(
    state: CompanionState,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    onTap: (() -> Unit)? = null,
    /** What the pet is holding: a laptop to study on, a glass of water, a phone reminder, or nothing. */
    prop: Prop = Prop.NONE,
) {
    val pose = remember(state.mood, state.mode) { Poses.of(state.mood, state.mode) }
    val lowStim = state.mode == CompanionMode.LOW_STIM
    val small = with(LocalDensity.current) { size.toPx() < SMALL_PX }
    val infinite = rememberInfiniteTransition(label = "companion_life")

    val breath by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = pose.breathPeriodMs / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    // Continuous 0..2*PI phase for smooth tail sways, ear twitches, wing flutters, and floating cues.
    val lifePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    lowStim -> 7_000
                    state.mood == Mood.HAPPY || state.mood == Mood.CELEBRATING || state.mood == Mood.RESTING -> 1_100
                    state.mood == Mood.SLEEPING -> 4_500
                    else -> 2_600
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "lifePhase",
    )

    val bounceOffset by infinite.animateFloat(
        initialValue = 0f,
        targetValue = if (pose.bounce) -0.09f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 340, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bounce",
    )

    val stretchFactor by animateFloatAsState(
        targetValue = if (state.mood == Mood.STRETCHING && !lowStim) 1f else 0f,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "stretch",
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
        val cx = w * 0.5f
        val groundY = h * 0.88f
        val r = minOf(w, h) * 0.25f
        // below this the whiskers and tails would only be mud; keep the face, drop the filigree
        val fine = minOf(w, h) >= SMALL_PX
        val sway = if (lowStim) 0f else sin(lifePhase)
        val bodyCenterY = groundY - r * 0.65f + h * bounceOffset
        val headCenterY = bodyCenterY - r * (0.85f - 0.16f * stretchFactor) + (breath - 1f) * r * 0.5f

        // Soft ground shadow so the pet feels anchored
        drawOval(
            color = Color.Black.copy(alpha = 0.12f),
            topLeft = Offset(cx - r * 1.15f, groundY - r * 0.14f),
            size = Size(r * 2.3f, r * 0.28f),
        )

        // Tail / back appendages move behind the body
        if (fine) drawBackAppendage(state.animal, state.mood, cx, bodyCenterY, r, sway, stretchFactor)

        // Articulated body + paws
        drawSeatedBody(state.animal, state.mood, cx, bodyCenterY, r, breath, sway, stretchFactor, lowStim)

        // Head + ears + face with gentle head tilt & ear twitch
        val headTilt = pose.headTiltDeg + if (lowStim) 0f else sway * 2.2f
        rotate(degrees = headTilt, pivot = Offset(cx, headCenterY)) {
            drawHeadAndEars(state.animal, state.mood, cx, headCenterY, r * breath, sway, lowStim)
            drawEyes(state.animal, effectiveEyes, cx, headCenterY, r * breath, detailed = fine)
            drawMouthAndCheeks(state.animal, effectiveEyes, cx, headCenterY, r * breath, sway)
        }

        // Mood props & particles: study notebook when WORKING, Zzz when SLEEPING, hearts/sparkles when HAPPY/CELEBRATING
        if (state.mood == Mood.WORKING && prop == Prop.NONE) {
            drawStudyBook(cx - r * 1.15f, groundY - r * 0.22f, r * 0.55f)
        }
        if (state.mood == Mood.SLEEPING && !lowStim && fine) {
            drawSleepZzz(cx + r * 0.95f, headCenterY - r * 0.9f, r, sway)
        }
        if (pose.sparkles) {
            drawHeartsAndSparkles(cx, headCenterY, r, Color(state.animal.accentHex), sway)
        }

        // What the pet is doing: a laptop it types on, a glass of water it sips, a phone it holds up.
        if (!lowStim || prop != Prop.NONE) {
            when (prop) {
                Prop.LAPTOP -> drawLaptop(cx, groundY - r * 0.12f, r, lifePhase, small)
                Prop.WATER -> drawWater(cx + r * 0.95f, groundY - r * 0.55f, r, lifePhase, breath, small)
                Prop.PHONE_REMINDER -> drawPhoneReminder(cx - r * 0.95f, groundY - r * 0.7f, r, lifePhase, small)
                Prop.NONE -> Unit
            }
        }
    }
}

/** A tiny open laptop the pet types on: the lid glows, one paw taps, and lines of "work" appear now and then. */
private fun DrawScope.drawLaptop(cx: Float, y: Float, r: Float, phase: Float, small: Boolean) {
    val w = r * 1.5f
    val lidH = r * 0.78f
    val tap = (sin(phase * 3f) * 0.5f + 0.5f) * r * 0.05f
    // keyboard base
    drawRoundRect(
        color = Color(0xFF37474F),
        topLeft = Offset(cx - w * 0.62f, y - r * 0.1f),
        size = Size(w * 1.24f, r * 0.22f),
        cornerRadius = CornerRadius(r * 0.08f, r * 0.08f),
    )
    // lid
    drawRoundRect(
        color = Color(0xFF546E7A),
        topLeft = Offset(cx - w * 0.5f, y - lidH * 0.62f),
        size = Size(w, lidH * 0.62f),
        cornerRadius = CornerRadius(r * 0.1f, r * 0.1f),
    )
    // screen with a soft calm glow
    drawRoundRect(
        color = Color(0xFFB3E5FC),
        topLeft = Offset(cx - w * 0.42f, y - lidH * 0.55f),
        size = Size(w * 0.84f, lidH * 0.44f),
        cornerRadius = CornerRadius(r * 0.06f, r * 0.06f),
    )
    if (!small) {
        // two "lines of writing" that grow and shrink
        val grow = (sin(phase * 1.6f) * 0.5f + 0.5f)
        drawLine(Color(0xFF4FC3F7), Offset(cx - w * 0.34f, y - lidH * 0.42f), Offset(cx - w * 0.34f + w * 0.4f * grow, y - lidH * 0.42f), strokeWidth = r * 0.045f, cap = StrokeCap.Round)
        drawLine(Color(0xFF4FC3F7).copy(alpha = 0.7f), Offset(cx - w * 0.34f, y - lidH * 0.3f), Offset(cx - w * 0.34f + w * 0.26f * (1f - grow), y - lidH * 0.3f), strokeWidth = r * 0.045f, cap = StrokeCap.Round)
    }
    // a tapping paw on the keyboard
    drawOval(
        color = Color(0xFFF4A261),
        topLeft = Offset(cx + w * 0.08f, y - r * 0.14f + tap),
        size = Size(r * 0.34f, r * 0.22f),
    )
}

/** A glass of water with a gentle ripple; a few bubbles rise now and then. */
private fun DrawScope.drawWater(x: Float, y: Float, r: Float, phase: Float, breath: Float, small: Boolean) {
    val glassW = r * 0.6f
    val glassH = r * 0.78f
    drawRoundRect(
        color = Color.White.copy(alpha = 0.35f),
        topLeft = Offset(x - glassW / 2f, y),
        size = Size(glassW, glassH),
        cornerRadius = CornerRadius(r * 0.1f, r * 0.1f),
    )
    val level = glassH * (0.55f + 0.03f * (breath - 1f) * 10f).coerceIn(0.4f, 0.72f)
    val waterBlue = Color(0xFF64B5F6).copy(alpha = 0.85f)
    drawRoundRect(
        color = waterBlue,
        topLeft = Offset(x - glassW * 0.44f, y + glassH - level),
        size = Size(glassW * 0.88f, level * 0.9f),
        cornerRadius = CornerRadius(r * 0.08f, r * 0.08f),
    )
    // ripple on the surface
    val ripple = sin(phase * 2f) * r * 0.03f
    drawLine(
        color = Color.White.copy(alpha = 0.75f),
        start = Offset(x - glassW * 0.4f, y + glassH - level + ripple),
        end = Offset(x + glassW * 0.4f, y + glassH - level - ripple),
        strokeWidth = r * 0.04f,
        cap = StrokeCap.Round,
    )
    if (!small) {
        val b = (phase % (2f * PI.toFloat())) / (2f * PI.toFloat())
        drawCircle(Color.White.copy(alpha = 0.55f * (1f - b)), radius = r * 0.05f, center = Offset(x + glassW * 0.1f, y + glassH - level * b - r * 0.05f))
    }
}

/** A small phone held up with a "drink water" bell bouncing on it, for reminders. */
private fun DrawScope.drawPhoneReminder(x: Float, y: Float, r: Float, phase: Float, small: Boolean) {
    val w = r * 0.52f
    val h = r * 0.86f
    drawRoundRect(
        color = Color(0xFF2B2D42),
        topLeft = Offset(x - w / 2f, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(r * 0.1f, r * 0.1f),
    )
    drawRoundRect(
        color = Color(0xFFE1F5FE),
        topLeft = Offset(x - w * 0.4f, y + r * 0.1f),
        size = Size(w * 0.8f, h * 0.66f),
        cornerRadius = CornerRadius(r * 0.05f, r * 0.05f),
    )
    // a little drop of water in the middle of the screen
    drawCircle(Color(0xFF42A5F5), radius = r * 0.07f, center = Offset(x, y + h * 0.36f))
    if (!small) {
        val pop = 1f + 0.25f * (sin(phase * 4f) * 0.5f + 0.5f)
        val a = Color(0xFFFFB74D).copy(alpha = 0.9f)
        val by = y - r * 0.18f
        drawCircle(a, radius = r * 0.1f * pop, center = Offset(x + w * 0.42f, by))
        drawLine(a, Offset(x + w * 0.42f, by + r * 0.11f), Offset(x + w * 0.42f, by + r * 0.16f), strokeWidth = r * 0.05f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawBackAppendage(
    animal: Animal,
    mood: Mood,
    cx: Float,
    by: Float,
    r: Float,
    sway: Float,
    stretch: Float,
) {
    val primary = Color(animal.primaryHex)
    val accent = Color(animal.accentHex)
    val tailWag = when (mood) {
        Mood.HAPPY, Mood.CELEBRATING, Mood.RESTING -> sway * 22f
        Mood.SLEEPING -> sway * 3f
        else -> sway * 11f
    }

    when (animal) {
        Animal.CAT -> {
            rotate(degrees = tailWag, pivot = Offset(cx + r * 0.65f, by + r * 0.2f)) {
                val tailPath = Path().apply {
                    moveTo(cx + r * 0.65f, by + r * 0.2f)
                    cubicTo(
                        cx + r * 1.45f, by + r * 0.1f,
                        cx + r * 1.5f, by - r * 0.85f,
                        cx + r * 1.05f, by - r * 0.95f,
                    )
                }
                drawPath(
                    path = tailPath,
                    color = primary,
                    style = Stroke(width = r * 0.26f, cap = StrokeCap.Round),
                )
                drawCircle(color = accent.copy(alpha = 0.7f), radius = r * 0.11f, center = Offset(cx + r * 1.05f, by - r * 0.95f))
            }
        }

        Animal.FOX -> {
            rotate(degrees = tailWag, pivot = Offset(cx + r * 0.65f, by + r * 0.22f)) {
                drawOval(
                    color = primary,
                    topLeft = Offset(cx + r * 0.48f, by - r * 0.3f),
                    size = Size(r * 1.15f, r * 0.7f),
                )
                drawCircle(color = accent, radius = r * 0.24f, center = Offset(cx + r * 1.48f, by + r * 0.05f))
            }
        }

        Animal.AXOLOTL -> {
            rotate(degrees = tailWag * 0.8f, pivot = Offset(cx + r * 0.7f, by + r * 0.15f)) {
                drawOval(
                    color = accent.copy(alpha = 0.7f),
                    topLeft = Offset(cx + r * 0.6f, by - r * 0.15f),
                    size = Size(r * 0.95f, r * 0.45f),
                )
            }
        }

        Animal.FROG -> {
            // Cozy lily-pad under the frog
            drawOval(
                color = Color(0xFF52B788).copy(alpha = 0.45f),
                topLeft = Offset(cx - r * 1.45f, by + r * 0.25f),
                size = Size(r * 2.9f, r * 0.55f),
            )
        }

        Animal.OWL -> {
            // Subtle perch branch
            drawLine(
                color = Color(0xFF8D6E63),
                start = Offset(cx - r * 1.35f, by + r * 0.58f),
                end = Offset(cx + r * 1.35f, by + r * 0.58f),
                strokeWidth = r * 0.14f,
                cap = StrokeCap.Round,
            )
        }

        Animal.CAPYBARA -> {
            // Subtle warm pebble/grass tuft
            drawOval(
                color = Color(0xFF95D5B2).copy(alpha = 0.35f),
                topLeft = Offset(cx - r * 1.35f, by + r * 0.32f),
                size = Size(r * 2.7f, r * 0.42f),
            )
        }
    }
}

private fun DrawScope.drawSeatedBody(
    animal: Animal,
    mood: Mood,
    cx: Float,
    by: Float,
    r: Float,
    breath: Float,
    sway: Float,
    stretch: Float,
    lowStim: Boolean,
) {
    val primary = Color(animal.primaryHex)
    val accent = Color(animal.accentHex)
    val bodyW = r * (1.75f + 0.35f * stretch) * breath
    val bodyH = r * (1.35f - 0.22f * stretch) * breath

    // Main seated torso
    drawOval(
        color = primary,
        topLeft = Offset(cx - bodyW / 2f, by - bodyH / 2f),
        size = Size(bodyW, bodyH),
    )

    // Chest / belly patch
    drawOval(
        color = accent.copy(alpha = 0.65f),
        topLeft = Offset(cx - bodyW * 0.28f, by - bodyH * 0.22f),
        size = Size(bodyW * 0.56f, bodyH * 0.65f),
    )

    when (animal) {
        Animal.OWL -> {
            // Animated flapping wings!
            val flap = when {
                lowStim -> 0f
                mood == Mood.HAPPY || mood == Mood.CELEBRATING || mood == Mood.RESTING -> -26f + sway * 18f
                mood == Mood.STRETCHING -> -34f
                else -> sway * 4f
            }
            rotate(degrees = flap, pivot = Offset(cx - bodyW * 0.42f, by - bodyH * 0.2f)) {
                drawOval(
                    color = primary.copy(alpha = 0.9f),
                    topLeft = Offset(cx - bodyW * 0.62f, by - bodyH * 0.22f),
                    size = Size(r * 0.45f, r * 0.85f),
                )
            }
            rotate(degrees = -flap, pivot = Offset(cx + bodyW * 0.42f, by - bodyH * 0.2f)) {
                drawOval(
                    color = primary.copy(alpha = 0.9f),
                    topLeft = Offset(cx + bodyW * 0.17f, by - bodyH * 0.22f),
                    size = Size(r * 0.45f, r * 0.85f),
                )
            }
        }

        else -> {
            // Front paws: knead/wave when happy, stretch forward when stretching, rest calmly otherwise
            val pawWave = if (!lowStim && (mood == Mood.HAPPY || mood == Mood.CELEBRATING || mood == Mood.RESTING)) sway * r * 0.14f else 0f
            val pawOut = stretch * r * 0.45f
            val pawColor = if (animal == Animal.FOX) accent else primary
            drawOval(
                color = pawColor,
                topLeft = Offset(cx - r * 0.58f - pawOut, by + bodyH * 0.28f - pawWave),
                size = Size(r * 0.38f + pawOut * 0.4f, r * 0.26f),
            )
            drawOval(
                color = pawColor,
                topLeft = Offset(cx + r * 0.2f + pawOut * 0.6f, by + bodyH * 0.28f + pawWave),
                size = Size(r * 0.38f + pawOut * 0.4f, r * 0.26f),
            )
        }
    }
}

private fun DrawScope.drawHeadAndEars(
    animal: Animal,
    mood: Mood,
    cx: Float,
    cy: Float,
    r: Float,
    sway: Float,
    lowStim: Boolean,
) {
    val primary = Color(animal.primaryHex)
    val accent = Color(animal.accentHex)
    val darkInk = Color(0xFF2B2D42)
    val earTwitch = if (lowStim) 0f else sway * 5f

    when (animal) {
        Animal.CAT -> {
            rotate(degrees = earTwitch, pivot = Offset(cx - r * 0.45f, cy - r * 0.55f)) {
                drawTriangleEar(cx - r * 0.58f, cy - r * 0.45f, cx - r * 0.88f, cy - r * 1.15f, cx - r * 0.16f, cy - r * 0.78f, primary)
                drawTriangleEar(cx - r * 0.54f, cy - r * 0.55f, cx - r * 0.76f, cy - r * 1.0f, cx - r * 0.26f, cy - r * 0.76f, accent.copy(alpha = 0.75f))
            }
            rotate(degrees = -earTwitch, pivot = Offset(cx + r * 0.45f, cy - r * 0.55f)) {
                drawTriangleEar(cx + r * 0.58f, cy - r * 0.45f, cx + r * 0.88f, cy - r * 1.15f, cx + r * 0.16f, cy - r * 0.78f, primary)
                drawTriangleEar(cx + r * 0.54f, cy - r * 0.55f, cx + r * 0.76f, cy - r * 1.0f, cx + r * 0.26f, cy - r * 0.76f, accent.copy(alpha = 0.75f))
            }
            drawOval(color = primary, topLeft = Offset(cx - r * 0.94f, cy - r * 0.82f), size = Size(r * 1.88f, r * 1.6f))
            // Whiskers
            val wStroke = r * 0.045f
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx - r * 0.6f, cy + r * 0.05f), Offset(cx - r * 1.08f, cy - r * 0.02f), strokeWidth = wStroke, cap = StrokeCap.Round)
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx - r * 0.6f, cy + r * 0.16f), Offset(cx - r * 1.06f, cy + r * 0.2f), strokeWidth = wStroke, cap = StrokeCap.Round)
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx + r * 0.6f, cy + r * 0.05f), Offset(cx + r * 1.08f, cy - r * 0.02f), strokeWidth = wStroke, cap = StrokeCap.Round)
            drawLine(darkInk.copy(alpha = 0.45f), Offset(cx + r * 0.6f, cy + r * 0.16f), Offset(cx + r * 1.06f, cy + r * 0.2f), strokeWidth = wStroke, cap = StrokeCap.Round)
        }

        Animal.FOX -> {
            rotate(degrees = earTwitch, pivot = Offset(cx - r * 0.45f, cy - r * 0.55f)) {
                drawTriangleEar(cx - r * 0.62f, cy - r * 0.42f, cx - r * 0.9f, cy - r * 1.24f, cx - r * 0.15f, cy - r * 0.8f, primary)
                drawTriangleEar(cx - r * 0.56f, cy - r * 0.56f, cx - r * 0.78f, cy - r * 1.08f, cx - r * 0.25f, cy - r * 0.78f, darkInk.copy(alpha = 0.75f))
            }
            rotate(degrees = -earTwitch, pivot = Offset(cx + r * 0.45f, cy - r * 0.55f)) {
                drawTriangleEar(cx + r * 0.62f, cy - r * 0.42f, cx + r * 0.9f, cy - r * 1.24f, cx + r * 0.15f, cy - r * 0.8f, primary)
                drawTriangleEar(cx + r * 0.56f, cy - r * 0.56f, cx + r * 0.78f, cy - r * 1.08f, cx + r * 0.25f, cy - r * 0.78f, darkInk.copy(alpha = 0.75f))
            }
            drawOval(color = primary, topLeft = Offset(cx - r * 0.94f, cy - r * 0.8f), size = Size(r * 1.88f, r * 1.58f))
            drawOval(color = accent, topLeft = Offset(cx - r * 0.74f, cy - r * 0.02f), size = Size(r * 1.48f, r * 0.78f))
        }

        Animal.CAPYBARA -> {
            drawCircle(color = primary, radius = r * 0.2f, center = Offset(cx - r * 0.68f, cy - r * 0.64f + earTwitch * 0.4f))
            drawCircle(color = primary, radius = r * 0.2f, center = Offset(cx + r * 0.68f, cy - r * 0.64f - earTwitch * 0.4f))
            drawRoundRect(
                color = primary,
                topLeft = Offset(cx - r * 0.98f, cy - r * 0.74f),
                size = Size(r * 1.96f, r * 1.48f),
                cornerRadius = CornerRadius(r * 0.72f, r * 0.72f),
            )
            drawOval(color = accent.copy(alpha = 0.55f), topLeft = Offset(cx - r * 0.44f, cy - r * 0.04f), size = Size(r * 0.88f, r * 0.56f))
            if (mood == Mood.HAPPY || mood == Mood.CELEBRATING || mood == Mood.RESTING) {
                val citrusBob = if (lowStim) 0f else sway * r * 0.05f
                drawCircle(color = Color(0xFFF77F00), radius = r * 0.22f, center = Offset(cx, cy - r * 0.9f + citrusBob))
                drawCircle(color = Color(0xFF52B788), radius = r * 0.07f, center = Offset(cx + r * 0.09f, cy - r * 1.1f + citrusBob))
            }
        }

        Animal.OWL -> {
            drawTriangleEar(cx - r * 0.62f, cy - r * 0.54f, cx - r * 0.88f, cy - r * 1.06f, cx - r * 0.26f, cy - r * 0.76f, primary)
            drawTriangleEar(cx + r * 0.62f, cy - r * 0.54f, cx + r * 0.88f, cy - r * 1.06f, cx + r * 0.26f, cy - r * 0.76f, primary)
            drawOval(color = primary, topLeft = Offset(cx - r * 0.9f, cy - r * 0.8f), size = Size(r * 1.8f, r * 1.56f))
            drawCircle(color = accent, radius = r * 0.34f, center = Offset(cx - r * 0.34f, cy - r * 0.16f))
            drawCircle(color = accent, radius = r * 0.34f, center = Offset(cx + r * 0.34f, cy - r * 0.16f))
            drawTriangleEar(cx - r * 0.12f, cy - r * 0.02f, cx + r * 0.12f, cy - r * 0.02f, cx, cy + r * 0.16f, Color(0xFFF4A261))
        }

        Animal.AXOLOTL -> {
            val gillSway = if (lowStim) 0f else sway * r * 0.08f
            for (i in -1..1) {
                val gy = cy - r * 0.14f + i * r * 0.24f
                drawLine(accent, Offset(cx - r * 0.78f, gy), Offset(cx - r * 1.24f, gy - r * 0.1f + gillSway), strokeWidth = r * 0.14f, cap = StrokeCap.Round)
                drawLine(accent, Offset(cx + r * 0.78f, gy), Offset(cx + r * 1.24f, gy - r * 0.1f - gillSway), strokeWidth = r * 0.14f, cap = StrokeCap.Round)
            }
            drawOval(color = primary, topLeft = Offset(cx - r * 0.96f, cy - r * 0.76f), size = Size(r * 1.92f, r * 1.5f))
        }

        Animal.FROG -> {
            drawCircle(color = primary, radius = r * 0.32f, center = Offset(cx - r * 0.46f, cy - r * 0.64f))
            drawCircle(color = primary, radius = r * 0.32f, center = Offset(cx + r * 0.46f, cy - r * 0.64f))
            drawOval(color = primary, topLeft = Offset(cx - r * 0.98f, cy - r * 0.56f), size = Size(r * 1.96f, r * 1.36f))
        }
    }
}

private fun DrawScope.drawEyes(
    animal: Animal,
    eyes: Eyes,
    cx: Float,
    cy: Float,
    r: Float,
    detailed: Boolean = true,
) {
    val ink = Color(0xFF2B2D42)
    val eyeY = if (animal == Animal.FROG) cy - r * 0.6f else cy - r * 0.16f
    val eyeDx = if (animal == Animal.FROG) r * 0.46f else r * 0.34f
    val eyeR = r * 0.105f

    listOf(cx - eyeDx, cx + eyeDx).forEach { ex ->
        when (eyes) {
            Eyes.OPEN -> {
                drawCircle(color = ink, radius = eyeR, center = Offset(ex, eyeY))
                if (detailed) drawCircle(color = Color.White.copy(alpha = 0.9f), radius = eyeR * 0.35f, center = Offset(ex - eyeR * 0.25f, eyeY - eyeR * 0.25f))
            }
            Eyes.WIDE -> {
                drawCircle(color = ink, radius = eyeR * 1.28f, center = Offset(ex, eyeY))
                if (detailed) drawCircle(color = Color.White, radius = eyeR * 0.44f, center = Offset(ex - eyeR * 0.3f, eyeY - eyeR * 0.3f))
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
                    strokeWidth = r * 0.075f,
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
                    style = Stroke(width = r * 0.08f, cap = StrokeCap.Round),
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
    sway: Float,
) {
    val cheek = Color(animal.cheekHex).copy(alpha = 0.65f)
    val ink = Color(0xFF2B2D42)
    val cheekY = if (animal == Animal.FROG) cy - r * 0.08f else cy + r * 0.08f
    drawCircle(color = cheek, radius = r * 0.13f, center = Offset(cx - r * 0.54f, cheekY))
    drawCircle(color = cheek, radius = r * 0.13f, center = Offset(cx + r * 0.54f, cheekY))

    if (animal != Animal.OWL) {
        val mouthY = if (animal == Animal.FROG) cy - r * 0.06f else cy + r * 0.12f
        val sweep = if (eyes == Eyes.HAPPY_ARCS) 160f else 120f
        drawArc(
            color = ink,
            startAngle = (180f - sweep) / 2f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(cx - r * 0.16f, mouthY - r * 0.05f),
            size = Size(r * 0.32f, r * 0.22f),
            style = Stroke(width = r * 0.06f, cap = StrokeCap.Round),
        )
    }
    if (animal == Animal.CAT || animal == Animal.FOX) {
        // Cute tiny nose
        drawOval(
            color = ink.copy(alpha = 0.75f),
            topLeft = Offset(cx - r * 0.07f, cy - r * 0.02f),
            size = Size(r * 0.14f, r * 0.09f),
        )
    }
}

private fun DrawScope.drawStudyBook(x: Float, y: Float, size: Float) {
    drawRoundRect(
        color = Color(0xFFFDF0D5),
        topLeft = Offset(x, y),
        size = Size(size, size * 0.68f),
        cornerRadius = CornerRadius(size * 0.12f, size * 0.12f),
    )
    drawLine(
        color = Color(0xFF8D99AE),
        start = Offset(x + size * 0.5f, y + size * 0.08f),
        end = Offset(x + size * 0.5f, y + size * 0.6f),
        strokeWidth = size * 0.06f,
    )
}

private fun DrawScope.drawSleepZzz(x: Float, y: Float, r: Float, sway: Float) {
    val c = Color.White.copy(alpha = 0.8f)
    val dy = sway * r * 0.1f
    val s = r * 0.18f
    drawLine(c, Offset(x, y + dy), Offset(x + s, y + dy), strokeWidth = r * 0.05f, cap = StrokeCap.Round)
    drawLine(c, Offset(x + s, y + dy), Offset(x, y + s + dy), strokeWidth = r * 0.05f, cap = StrokeCap.Round)
    drawLine(c, Offset(x, y + s + dy), Offset(x + s, y + s + dy), strokeWidth = r * 0.05f, cap = StrokeCap.Round)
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

private fun DrawScope.drawHeartsAndSparkles(cx: Float, cy: Float, r: Float, color: Color, sway: Float) {
    val floatY = sway * r * 0.1f
    val points = listOf(
        Offset(cx - r * 1.15f, cy - r * 0.85f + floatY),
        Offset(cx + r * 1.15f, cy - r * 0.8f - floatY),
        Offset(cx + r * 0.88f, cy - r * 1.25f + floatY),
    )
    points.forEach { p ->
        val s = r * 0.11f
        drawLine(color, Offset(p.x - s, p.y), Offset(p.x + s, p.y), strokeWidth = r * 0.048f, cap = StrokeCap.Round)
        drawLine(color, Offset(p.x, p.y - s), Offset(p.x, p.y + s), strokeWidth = r * 0.048f, cap = StrokeCap.Round)
    }
}
