package com.barq.companion.core

/**
 * What the pet is doing, as a plain value the brain and any look can read.
 * A look can draw it (a laptop it types on, a glass of water) or ignore it.
 */
enum class Prop {
    NONE,
    /** Sitting at a small laptop, typing along beside you. */
    LAPTOP,
    /** Holding a glass of water: a reminder to drink. */
    WATER,
    /** Holding a phone with a small alert: "check the timetable / timer". */
    PHONE_REMINDER,
}

/**
 * Health-ish reminders the app can hand to the companion. Not habits, not streaks: one gentle gesture, then back to
 * whatever it was doing.
 */
enum class Reminder {
    WATER,
    STRETCH,
    EYES_REST,
    TIMETABLE,
}

/** The prop that fits a reminder, or [Prop.NONE]. */
fun reminderProp(r: Reminder): Prop = when (r) {
    Reminder.WATER -> Prop.WATER
    Reminder.TIMETABLE -> Prop.PHONE_REMINDER
    Reminder.STRETCH, Reminder.EYES_REST -> Prop.NONE
}
