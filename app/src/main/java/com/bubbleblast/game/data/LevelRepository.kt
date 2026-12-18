package com.bubbleblast.game.data

import com.bubbleblast.game.engine.BubbleEngine
import com.bubbleblast.game.model.*
import kotlin.random.Random

object LevelRepository {
    const val TOTAL_LEVELS = 2500
    val levels: List<LevelDef> = (1..TOTAL_LEVELS).map { generateLevel(it) }

    fun getLevel(id: Int): LevelDef = levels[(id - 1).coerceIn(0, levels.lastIndex)]

    private fun generateLevel(id: Int): LevelDef {
        val rng = Random(id * 7919 + 104729)
        val colorCount = when {
            id < 8 -> 3
            id < 35 -> 4
            id < 120 -> 5
            else -> 6
        }
        val colors = BubbleColor.entries.take(colorCount)
        val isBoss = id % 10 == 0
        val objective = when {
            isBoss -> LevelObjective.SHATTER_CORES
            id % 3 == 2 -> LevelObjective.RESCUE_STARS
            id % 5 == 0 -> LevelObjective.TARGET_SCORE
            else -> LevelObjective.CLEAR_ALL
        }
        // Deep 12 to 24 layer towers (upper layers swipe smoothly into view as lower layers pop)
        val rows = minOf(24, 10 + id / 55)
        val lowerStart = maxOf(4, rows - 8)
        val pattern = id % 7
        val grid = mutableListOf<GridBubble>()

        for (r in 0 until rows) {
            val cols = BubbleEngine.maxColsForRow(r, 0)
            var streakColor = colors[rng.nextInt(colors.size)]
            var streak = 0
            for (c in 0 until cols) {
                val center = (cols - 1) / 2f
                val distFromCenter = kotlin.math.abs(c - center)
                val skip = if (r >= lowerStart) {
                    when (pattern) {
                        1 -> r >= lowerStart + 1 && (c == 0 || c == cols - 1) && r % 2 == 1
                        2 -> r >= lowerStart + 2 && distFromCenter < minOf(2.1f, (r - lowerStart) * 0.55f)
                        3 -> r <= rows - 2 && (c == 2 || c == cols - 3)
                        4 -> (r + c) % 4 == 0 && r < rows - 1
                        5 -> r >= rows - 2 && distFromCenter < 1.8f
                        6 -> c == cols / 2 && r < rows - 2
                        else -> false
                    }
                } else {
                    false
                }
                if (skip) continue

                val switchChance = if (id > 60) 0.68f else 0.55f
                val switchRoll = rng.nextFloat()
                if (streak <= 0 || switchRoll < switchChance) {
                    streakColor = colors[rng.nextInt(colors.size)]
                    streak = if (id > 80) 1 else 1 + rng.nextInt(2)
                }
                streak--

                val isBossSpot = isBoss && (r == 2 || r == rows / 2 || r == rows - 4) && (c == 2 || c == cols - 3 || c == cols / 2)
                val roll = rng.nextFloat()
                val challengeKind = when {
                    id % 20 == 0 && r >= 2 && roll < 0.28f -> BubbleKind.BLACKHOLE
                    id % 15 == 0 && r >= 2 && roll < 0.34f -> BubbleKind.DOUBLE
                    id % 18 == 0 && r >= 2 && roll < 0.32f -> BubbleKind.STONE
                    id % 12 == 0 && r >= 2 && roll < 0.30f -> BubbleKind.LOCKED
                    else -> null
                }
                val kind = when {
                    isBossSpot -> BubbleKind.BOSS_CORE
                    (objective == LevelObjective.RESCUE_STARS && r in 1..(rows - 3) && (r + c) % 7 == 2) -> BubbleKind.STAR
                    challengeKind != null -> challengeKind
                    (r >= 3 && r <= rows - 2 && id >= 4 && roll < 0.045f) -> BubbleKind.BLACKHOLE
                    (r >= 2 && id >= 4 && roll < 0.10f) -> BubbleKind.NITRO
                    (r >= 2 && id >= 3 && roll < 0.21f) -> BubbleKind.LOCKED
                    (r >= 2 && id >= 3 && roll < 0.32f) -> BubbleKind.DOUBLE
                    (r >= 2 && id >= 6 && objective != LevelObjective.CLEAR_ALL && roll < 0.39f) -> BubbleKind.STONE
                    (r >= 2 && id >= 5 && roll < 0.48f) -> BubbleKind.CHAMELEON
                    (r >= 1 && id >= 2 && roll < 0.60f) -> BubbleKind.ICE
                    else -> BubbleKind.NORMAL
                }
                val hp = when (kind) {
                    BubbleKind.BOSS_CORE -> if (id >= 250) 4 else 3
                    BubbleKind.ICE, BubbleKind.LOCKED, BubbleKind.DOUBLE -> 2
                    else -> 0
                }
                val altColor = if (kind == BubbleKind.DOUBLE || kind == BubbleKind.CHAMELEON) {
                    colors[(colors.indexOf(streakColor) + 1 + rng.nextInt(maxOf(1, colors.size - 1))) % colors.size]
                } else {
                    null
                }
                grid.add(
                    GridBubble(
                        id = "L${id}_${r}_${c}",
                        row = r,
                        col = c,
                        color = streakColor,
                        altColor = altColor,
                        kind = kind,
                        iceHp = hp
                    )
                )
            }
        }

        // Convert 1-2 lower-row gap neighbors into Winged Flying bubbles
        if (id >= 5) {
            val occupiedSet = grid.map { it.row to it.col }.toSet()
            val flyIndices = grid.indices.filter { idx ->
                val cell = grid[idx]
                if (cell.row < lowerStart || cell.kind != BubbleKind.NORMAL) return@filter false
                val maxC = BubbleEngine.maxColsForRow(cell.row, 0)
                (cell.col > 0 && (cell.row to cell.col - 1) !in occupiedSet) ||
                    (cell.col + 1 < maxC && (cell.row to cell.col + 1) !in occupiedSet)
            }
            val targetFly = minOf(2, flyIndices.size)
            for (k in 0 until targetFly) {
                val gi = flyIndices[(k * flyIndices.size) / targetFly]
                grid[gi] = grid[gi].copy(kind = BubbleKind.FLYING, iceHp = 0, dir = if (k % 2 == 0) 1 else -1)
            }
        }

        if (objective == LevelObjective.RESCUE_STARS && grid.none { it.kind == BubbleKind.STAR } && grid.isNotEmpty()) {
            val idx = grid.size / 4
            grid[idx] = grid[idx].copy(kind = BubbleKind.STAR, iceHp = 0)
        }
        if (isBoss && grid.none { it.kind == BubbleKind.BOSS_CORE } && grid.isNotEmpty()) {
            val idx = grid.size / 3
            grid[idx] = grid[idx].copy(kind = BubbleKind.BOSS_CORE, iceHp = 3)
        }

        // Tight tough challenge: faster ceiling pressure & lean 18-26 shot budgets
        val descentInterval = when {
            id >= 900 -> 2
            id >= 180 -> 3
            else -> 4
        }
        val shotPressure = (id / 220).coerceIn(0, 5)
        val proShots = maxOf(14, minOf(26, (24 - id / 180 - shotPressure) + if (isBoss) 2 else 0))

        return LevelDef(
            id = id,
            name = if (isBoss) "Boss Stage $id" else "Stage $id",
            objective = objective,
            shots = proShots,
            targetScore = 2600 + id * 42 + (id / 100) * 300,
            coinReward = 10 + minOf(18, id / 120) + if (isBoss) 3 else 0,
            descentInterval = descentInterval,
            colors = colors,
            grid = grid
        )
    }
}
