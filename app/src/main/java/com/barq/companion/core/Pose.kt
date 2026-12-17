package com.barq.companion.core

enum class Eyes { OPEN, HALF, CLOSED, HAPPY_ARCS, WIDE }

/**
 * What a look should show for a mood, as plain numbers. A Compose drawing, a Lottie file and a
 * sprite sheet can all read the same Pose, so the look can be swapped without touching the brain.
 */
data class Pose(
    val eyes: Eyes,
    /** One slow in-and-out of breathing, in milliseconds. Longer means calmer. */
    val breathPeriodMs: Int,
    /** A small hop. Only for the short happy moments. */
    val bounce: Boolean,
    /** How often it blinks, or null for never. */
    val blinkEveryMs: Int?,
    /** Gentle side-to-side sway or head tilt. */
    val headTiltDeg: Float = 0f,
    /** Show subtle sparkles/hearts around the companion. */
    val sparkles: Boolean = false,
)

object Poses {
    fun of(mood: Mood): Pose = when (mood) {
        Mood.IDLE -> Pose(Eyes.OPEN, breathPeriodMs = 4_000, bounce = false, blinkEveryMs = 5_000)
        Mood.WORKING -> Pose(Eyes.OPEN, breathPeriodMs = 5_000, bounce = false, blinkEveryMs = 7_000)
        Mood.HAPPY -> Pose(Eyes.HAPPY_ARCS, breathPeriodMs = 1_500, bounce = true, blinkEveryMs = null, sparkles = true)
        Mood.SLEEPY -> Pose(Eyes.HALF, breathPeriodMs = 6_000, bounce = false, blinkEveryMs = 3_000)
        Mood.SLEEPING -> Pose(Eyes.CLOSED, breathPeriodMs = 7_000, bounce = false, blinkEveryMs = null)
        Mood.CELEBRATING -> Pose(Eyes.HAPPY_ARCS, breathPeriodMs = 1_200, bounce = true, blinkEveryMs = null, sparkles = true)
        Mood.STRETCHING -> Pose(Eyes.HAPPY_ARCS, breathPeriodMs = 3_200, bounce = false, blinkEveryMs = null, headTiltDeg = -6f)
        Mood.CURIOUS -> Pose(Eyes.WIDE, breathPeriodMs = 3_000, bounce = false, blinkEveryMs = 4_000, headTiltDeg = 8f)
        Mood.RESTING -> Pose(Eyes.HAPPY_ARCS, breathPeriodMs = 3_400, bounce = false, blinkEveryMs = null, sparkles = true)
    }

    /** Mode-aware pose: Low-Stim slows breathing and removes bounce/blink/sparkles. */
    fun of(mood: Mood, mode: CompanionMode): Pose {
        val base = of(mood)
        return when (mode) {
            CompanionMode.LOW_STIM -> base.copy(
                breathPeriodMs = maxOf(base.breathPeriodMs, 6_500),
                bounce = false,
                blinkEveryMs = null,
                headTiltDeg = 0f,
                sparkles = false,
            )
            CompanionMode.QUIET -> base.copy(
                bounce = false,
                sparkles = mood == Mood.CELEBRATING,
            )
            CompanionMode.COZY_BREAK -> base.copy(
                breathPeriodMs = maxOf(base.breathPeriodMs, 5_000),
            )
            CompanionMode.BODY_DOUBLE -> base
            CompanionMode.CHEER -> base.copy(
                sparkles = base.sparkles || mood == Mood.WORKING,
            )
        }
    }
}
