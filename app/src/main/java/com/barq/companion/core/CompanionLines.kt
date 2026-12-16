package com.barq.companion.core

/**
 * Calm, zero-guilt companion lines. Deterministic (no randomness), so UI and tests stay predictable.
 */
object CompanionLines {
    fun lineFor(state: CompanionState): String = when (state.mood) {
        Mood.IDLE -> when (state.mode) {
            CompanionMode.BODY_DOUBLE -> "Right here beside you whenever you're ready."
            CompanionMode.QUIET -> "Sitting quietly with you."
            CompanionMode.COZY_BREAK -> "No rush. Take a soft breath."
            CompanionMode.LOW_STIM -> "Calm and steady."
            CompanionMode.CHEER -> "Even two minutes counts today!"
        }
        Mood.WORKING -> when (state.animal) {
            Animal.CAT -> "Purring quietly while you focus."
            Animal.FOX -> "Curled up beside your desk."
            Animal.CAPYBARA -> "Unbothered, steady, right beside you."
            Animal.OWL -> "Keeping quiet watch on this block."
            Animal.AXOLOTL -> "Floating calmly alongside you."
            Animal.FROG -> "Steady pond-side focus."
        }
        Mood.HAPPY -> when (state.animal) {
            Animal.CAT -> "Soft purr."
            Animal.FOX -> "Happy tail swish."
            Animal.CAPYBARA -> "Contented little blink."
            Animal.OWL -> "Gentle feather fluff."
            Animal.AXOLOTL -> "Tiny bubble smile."
            Animal.FROG -> "Cozy little ribbit."
        }
        Mood.SLEEPY -> "Low-energy is okay. Small steps count."
        Mood.SLEEPING -> "Resting peacefully. Tap anytime to wake."
        Mood.CELEBRATING -> if (state.mode == CompanionMode.CHEER) {
            "You showed up and finished! Proud of you."
        } else {
            "Block done. Take a breath."
        }
        Mood.STRETCHING -> "Big stretch. Unclench your shoulders."
        Mood.CURIOUS -> "Parked that thought. Back to this."
        Mood.RESTING -> when (state.animal) {
            Animal.CAT -> "Purr. That sip counted."
            Animal.FOX -> "Tail swish. Good little break."
            Animal.CAPYBARA -> "Unbothered and hydrated."
            Animal.OWL -> "Wise move. Rest the eyes."
            Animal.AXOLOTL -> "Bubble of approval."
            Animal.FROG -> "Ribbit. Nicely done."
        }
    }
}
