package com.barq.companion.core

/**
 * Available companion animals. Pure data; any renderer (Compose, Lottie, sprites)
 * can draw its own look for each animal.
 */
enum class Animal(
    val displayName: String,
    val vibe: String,
    val primaryHex: Long,
    val accentHex: Long,
    val cheekHex: Long,
) {
    CAT(
        displayName = "Cat",
        vibe = "Quiet purrs beside your desk",
        primaryHex = 0xFFF4A261,
        accentHex = 0xFFE76F51,
        cheekHex = 0xFFFFB5A7,
    ),
    FOX(
        displayName = "Fox",
        vibe = "Cozy tail, steady focus",
        primaryHex = 0xFFE07A5F,
        accentHex = 0xFFF2CC8F,
        cheekHex = 0xFFFFCAD4,
    ),
    CAPYBARA(
        displayName = "Capybara",
        vibe = "Unbothered and deeply chill",
        primaryHex = 0xFFA67C52,
        accentHex = 0xFFE9C46A,
        cheekHex = 0xFFF4A261,
    ),
    OWL(
        displayName = "Owl",
        vibe = "Calm night-owl study buddy",
        primaryHex = 0xFF8D99AE,
        accentHex = 0xFFEDF2F4,
        cheekHex = 0xFFFFB5A7,
    ),
    AXOLOTL(
        displayName = "Axolotl",
        vibe = "Gentle smile, zero pressure",
        primaryHex = 0xFFFF9EBB,
        accentHex = 0xFFFF5D8F,
        cheekHex = 0xFFFFCCD5,
    ),
    FROG(
        displayName = "Frog",
        vibe = "Soft pond-side breathing",
        primaryHex = 0xFF81B29A,
        accentHex = 0xFFF2CC8F,
        cheekHex = 0xFFFFB5A7,
    ),
}

/**
 * How the companion behaves beside you.
 */
enum class CompanionMode(
    val displayName: String,
    val description: String,
) {
    QUIET(
        displayName = "Quiet",
        description = "Sits calmly with minimal movement",
    ),
    BODY_DOUBLE(
        displayName = "Body Double",
        description = "Works alongside you to ease starting",
    ),
    COZY_BREAK(
        displayName = "Cozy Break",
        description = "Soft stretches and unhurried rest",
    ),
    LOW_STIM(
        displayName = "Low-Stim",
        description = "Extra-slow breathing, no bounce or blink",
    ),
    CHEER(
        displayName = "Cheer",
        description = "Warmer celebrations for low-motivation days",
    ),
}
