package com.bubbleblast.game.model

import androidx.compose.ui.graphics.Color

enum class BubbleColor(
    val displayName: String,
    val core: Color,
    val mid: Color,
    val dark: Color
) {
    RED("Ruby Apple", Color(0xFFFF8A8A), Color(0xFFE11D2E), Color(0xFF8F0A1A)),
    BLUE("Cobalt Berry", Color(0xFF8FD8FF), Color(0xFF2563EB), Color(0xFF0B2A8F)),
    GREEN("Forest Melon", Color(0xFFC4F57A), Color(0xFF4CC417), Color(0xFF1B7A0E)),
    YELLOW("Amber Banana", Color(0xFFFFF59A), Color(0xFFFFC107), Color(0xFFE08A00)),
    PURPLE("Imperial Grape", Color(0xFFDDB0FF), Color(0xFF9333EA), Color(0xFF4C1D95)),
    PINK("Magenta Berry", Color(0xFFFFB0DA), Color(0xFFFF3FA4), Color(0xFFB5127A))
}

enum class BubbleKind {
    NORMAL,
    ICE,
    STONE,
    STAR,
    NITRO,
    LOCKED,
    CHAMELEON,
    FLYING,
    DOUBLE,
    BLACKHOLE,
    BOSS_CORE
}

enum class PowerUpType(
    val label: String,
    val cost: Int,
    val accent: Color
) {
    RAINBOW("Rainbow", 80, Color(0xFFE879F9)),
    BOMB("Bomb", 100, Color(0xFFFB7185)),
    LIGHTNING("Zap", 110, Color(0xFF38BDF8)),
    FIRE("Fire", 90, Color(0xFFFB923C)),
    EXTRA_SHOTS("+5 Shots", 70, Color(0xFF34D399))
}

enum class LevelObjective(val label: String) {
    CLEAR_ALL("Clear All Bubbles"),
    RESCUE_STARS("Rescue All Stars"),
    TARGET_SCORE("Reach Target Score"),
    SHATTER_CORES("Shatter Boss Cores")
}

enum class GameOverReason(val title: String, val message: String) {
    OUT_OF_SHOTS("Out of Shots!", "You ran out of bubbles before completing the goal."),
    DANGER_LINE("Danger Line Crossed!", "The bubbles dropped too close to your launcher.")
}

data class GridBubble(
    val id: String,
    val row: Int,
    val col: Int,
    val color: BubbleColor,
    val altColor: BubbleColor? = null,
    val kind: BubbleKind = BubbleKind.NORMAL,
    val iceHp: Int = 0,
    val dir: Int = 1
)

data class ActiveProjectile(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: BubbleColor,
    val powerUp: PowerUpType?
)

data class FallingBubble(
    val id: String,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: BubbleColor,
    val kind: BubbleKind
)

data class PopParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val radius: Float,
    val life: Float,
    val maxLife: Float
)

data class LevelDef(
    val id: Int,
    val name: String,
    val objective: LevelObjective,
    val shots: Int,
    val targetScore: Int,
    val coinReward: Int,
    val descentInterval: Int,
    val colors: List<BubbleColor>,
    val grid: List<GridBubble>
)
