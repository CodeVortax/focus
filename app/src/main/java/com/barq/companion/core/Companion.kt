package com.barq.companion.core

/** How the companion feels right now. Looks (Compose, Lottie, sprites) only read this. */
enum class Mood {
    IDLE,
    WORKING,
    HAPPY,
    SLEEPY,
    SLEEPING,
    CELEBRATING,
    STRETCHING,
    CURIOUS,
    /** Sipped / rested in answer to a gentle reminder: a short, pleased moment. */
    RESTING,
}

/** Everything the app can tell the companion. Time is passed separately, so the brain stays pure. */
sealed interface Event {
    /** The person pets it. */
    data object Tap : Event

    /** A study or work block started. The companion works beside you, quietly. */
    data object WorkStarted : Event

    /** A gentle reminder arrived (water, stretch, eyes, timetable). Answered with [ReminderDone] or just fades. */
    data class Reminded(val reminder: Reminder) : Event

    /** The person did the reminded thing. */
    data class ReminderDone(val reminder: Reminder) : Event

    /** The block was stopped or paused. */
    data object WorkStopped : Event

    /** The block was finished. A short, happy celebration. */
    data object BlockCompleted : Event

    /** A short break or stretch started. */
    data object BreakStarted : Event

    /** The person parked a distracting thought or checked a basic need. */
    data object ThoughtParked : Event

    /** A basic need (water, food, movement, sun, sleep) was checked off. */
    data object NeedChecked : Event

    /** Gently wake the companion if it fell asleep. */
    data object Wake : Event

    /** Switch the companion animal without resetting state. */
    data class AnimalSelected(val animal: Animal) : Event

    /** Switch the companion mode (Quiet, Body Double, Cozy Break, Low-Stim, Cheer). */
    data class ModeChanged(val mode: CompanionMode) : Event

    /** Low-energy mode switched on: the companion gets sleepy and gentle. */
    data object LowEnergyOn : Event

    data object LowEnergyOff : Event

    /** Call this now and then (for example every second) so timed moods can end. */
    data object Tick : Event
}

data class CompanionState(
    val mood: Mood = Mood.IDLE,
    val moodSinceMs: Long = 0L,
    val lastActivityMs: Long = 0L,
    val working: Boolean = false,
    val lowEnergy: Boolean = false,
    val animal: Animal = Animal.CAT,
    val mode: CompanionMode = CompanionMode.BODY_DOUBLE,
    /** How many times it has been petted. Only a counter; nothing is earned or lost. */
    val pets: Int = 0,
    /** Soft count of celebrated blocks or checked needs; never lost, never a streak. */
    val hearts: Int = 0,
    /** A harmless lifetime count of sips/rests answered. Never shown as a streak. */
    val rests: Int = 0,
)

data class BrainConfig(
    val happyMs: Long = 3_000,
    val celebrateMs: Long = 5_000,
    val stretchMs: Long = 4_000,
    val curiousMs: Long = 2_500,
    val restingMs: Long = 4_000,
    /** Falls asleep after this long with no activity (and not working). */
    val sleepAfterMs: Long = 300_000,
)

/**
 * The companion's brain: a pure function from (state, event, time) to a new state.
 * No Android, no clock, no randomness, so every behaviour can be unit-tested.
 * Calm by design: nothing here punishes, nags or counts streaks.
 */
class CompanionBrain(private val config: BrainConfig = BrainConfig()) {

    fun start(
        nowMs: Long,
        animal: Animal = Animal.CAT,
        mode: CompanionMode = CompanionMode.BODY_DOUBLE,
    ): CompanionState = CompanionState(
        moodSinceMs = nowMs,
        lastActivityMs = nowMs,
        animal = animal,
        mode = mode,
    )

    fun reduce(s: CompanionState, e: Event, nowMs: Long): CompanionState = when (e) {
        Event.Tap -> s.copy(
            mood = Mood.HAPPY,
            moodSinceMs = nowMs,
            lastActivityMs = nowMs,
            pets = s.pets + 1,
        )
        Event.WorkStarted -> settle(s.copy(working = true, lastActivityMs = nowMs), nowMs)
        Event.WorkStopped -> settle(s.copy(working = false, lastActivityMs = nowMs), nowMs)
        Event.BlockCompleted -> s.copy(
            working = false,
            mood = Mood.CELEBRATING,
            moodSinceMs = nowMs,
            lastActivityMs = nowMs,
            hearts = s.hearts + 1,
        )
        Event.BreakStarted -> s.copy(
            working = false,
            mood = Mood.STRETCHING,
            moodSinceMs = nowMs,
            lastActivityMs = nowMs,
        )
        Event.ThoughtParked -> s.copy(
            mood = Mood.CURIOUS,
            moodSinceMs = nowMs,
            lastActivityMs = nowMs,
        )
        is Event.Reminded -> s.copy(
            mood = if (s.mood == Mood.SLEEPING) Mood.CURIOUS else s.mood,
            moodSinceMs = if (s.mood == Mood.SLEEPING) nowMs else s.moodSinceMs,
            lastActivityMs = nowMs,
        )
        is Event.ReminderDone -> s.copy(
            mood = Mood.RESTING,
            moodSinceMs = nowMs,
            lastActivityMs = nowMs,
            rests = s.rests + 1,
        )
        Event.NeedChecked -> s.copy(
            mood = Mood.HAPPY,
            moodSinceMs = nowMs,
            lastActivityMs = nowMs,
            hearts = s.hearts + 1,
        )
        Event.Wake -> setMood(s.copy(lastActivityMs = nowMs), base(s), nowMs)
        is Event.AnimalSelected -> s.copy(animal = e.animal, lastActivityMs = nowMs)
        is Event.ModeChanged -> settle(s.copy(mode = e.mode, lastActivityMs = nowMs), nowMs)
        Event.LowEnergyOn -> settle(s.copy(lowEnergy = true, lastActivityMs = nowMs), nowMs)
        Event.LowEnergyOff -> settle(s.copy(lowEnergy = false, lastActivityMs = nowMs), nowMs)
        Event.Tick -> tick(s, nowMs)
    }

    /** The mood it returns to when nothing special is happening. */
    private fun base(s: CompanionState): Mood = when {
        s.working -> Mood.WORKING
        s.mode == CompanionMode.COZY_BREAK -> Mood.SLEEPY
        s.lowEnergy -> Mood.SLEEPY
        else -> Mood.IDLE
    }

    private fun setMood(s: CompanionState, m: Mood, nowMs: Long): CompanionState =
        if (s.mood == m) s else s.copy(mood = m, moodSinceMs = nowMs)

    private fun isTransient(mood: Mood): Boolean =
        mood == Mood.HAPPY || mood == Mood.CELEBRATING || mood == Mood.STRETCHING || mood == Mood.CURIOUS || mood == Mood.RESTING

    /** After a flag changed: switch to the base mood, unless a short moment is still playing. */
    private fun settle(s: CompanionState, nowMs: Long): CompanionState =
        if (isTransient(s.mood)) s else setMood(s, base(s), nowMs)

    private fun tick(s: CompanionState, nowMs: Long): CompanionState {
        val age = nowMs - s.moodSinceMs
        return when (s.mood) {
            Mood.HAPPY -> if (age >= config.happyMs) setMood(s, base(s), nowMs) else s
            Mood.CELEBRATING -> if (age >= config.celebrateMs) setMood(s, base(s), nowMs) else s
            Mood.STRETCHING -> if (age >= config.stretchMs) setMood(s, base(s), nowMs) else s
            Mood.CURIOUS -> if (age >= config.curiousMs) setMood(s, base(s), nowMs) else s
            Mood.RESTING -> if (age >= config.restingMs) setMood(s, base(s), nowMs) else s
            Mood.IDLE, Mood.SLEEPY ->
                if (!s.working && nowMs - s.lastActivityMs >= config.sleepAfterMs) setMood(s, Mood.SLEEPING, nowMs) else s
            Mood.WORKING, Mood.SLEEPING -> s
        }
    }
}
