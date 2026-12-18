package com.bubbleblast.game.engine

import androidx.compose.ui.geometry.Offset
import com.bubbleblast.game.model.*
import kotlin.math.*
import kotlin.random.Random

data class BoardGeometry(
    val width: Float,
    val height: Float,
    val sidePad: Float,
    val topMargin: Float,
    val radius: Float,
    val rowHeight: Float,
    val launcherX: Float,
    val launcherY: Float,
    val ceilingY: Float,
    val dangerY: Float
)

data class AimTrajectory(
    val points: List<Offset>,
    val snapCell: Pair<Int, Int>?
)

data class ShotResult(
    val remainingGrid: List<GridBubble>,
    val removedBubbles: List<GridBubble>,
    val droppedBubbles: List<GridBubble>,
    val poppedCount: Int,
    val droppedCount: Int,
    val damagedCount: Int = 0,
    val blackholeTriggered: Boolean = false,
    val blackholeAbsorbedCount: Int = 0,
    val scoreDelta: Int
)

object BubbleEngine {
    const val COLS_EVEN = 9
    const val COLS_ODD = 8
    const val VISIBLE_ROWS = 10
    const val MAX_ROWS = 14
    const val DANGER_ROW = 11
    const val COLLISION_FACTOR = 1.48f

    fun maxColsForRow(row: Int, gridParity: Int = 0): Int = if ((row + gridParity) % 2 == 0) COLS_EVEN else COLS_ODD

    fun computeGeometry(width: Float, height: Float, ceilingOffsetRows: Int = 0): BoardGeometry {
        val safeW = maxOf(220f, width)
        val safeH = maxOf(360f, height)
        val sidePad = maxOf(14f, safeW * 0.03f)
        val radius = (safeW - sidePad * 2f) / (COLS_EVEN * 2f)
        val rowHeight = radius * sqrt(3f)
        val baseTop = maxOf(18f, safeH * 0.025f)
        val topMargin = baseTop + ceilingOffsetRows * rowHeight
        val launcherX = safeW / 2f
        val launcherY = safeH - radius * 2.2f
        val dangerY = topMargin + DANGER_ROW * rowHeight
        return BoardGeometry(
            width = safeW,
            height = safeH,
            sidePad = sidePad,
            topMargin = topMargin,
            radius = radius,
            rowHeight = rowHeight,
            launcherX = launcherX,
            launcherY = launcherY,
            ceilingY = topMargin,
            dangerY = dangerY
        )
    }

    fun cellCenter(
        row: Int,
        col: Int,
        geom: BoardGeometry,
        gridParity: Int = 0,
        slideOffsetRows: Float = 0f
    ): Pair<Float, Float> {
        val xOffset = if ((row + gridParity) % 2 == 0) geom.radius else geom.radius * 2f
        val x = geom.sidePad + xOffset + col * (geom.radius * 2f)
        val y = geom.topMargin + geom.radius + (row + slideOffsetRows) * geom.rowHeight
        return x to y
    }

    fun neighbors(row: Int, col: Int, gridParity: Int = 0): List<Pair<Int, Int>> {
        val isEven = (row + gridParity) % 2 == 0
        val raw = if (isEven) {
            listOf(
                row to col - 1, row to col + 1,
                row - 1 to col - 1, row - 1 to col,
                row + 1 to col - 1, row + 1 to col
            )
        } else {
            listOf(
                row to col - 1, row to col + 1,
                row - 1 to col, row - 1 to col + 1,
                row + 1 to col, row + 1 to col + 1
            )
        }
        return raw.filter { (r, c) -> r in 0 until MAX_ROWS && c in 0 until maxColsForRow(r, gridParity) }
    }

    fun pickNextColor(grid: List<GridBubble>, fallbackColors: List<BubbleColor>): BubbleColor {
        val activeColors = grid
            .filter {
                it.kind != BubbleKind.STONE &&
                    it.kind != BubbleKind.BOSS_CORE &&
                    it.kind != BubbleKind.BLACKHOLE
            }
            .map { it.color }
            .distinct()
        val pool = if (activeColors.isNotEmpty()) activeColors else fallbackColors
        return pool[Random.nextInt(pool.size)]
    }

    fun findNearestSnapCell(
        px: Float,
        py: Float,
        grid: List<GridBubble>,
        hitBubble: GridBubble?,
        geom: BoardGeometry,
        gridParity: Int = 0
    ): Pair<Int, Int> {
        val occupied = grid.map { it.row to it.col }.toSet()
        val candidates = mutableListOf<Pair<Int, Int>>()

        if (hitBubble != null) {
            neighbors(hitBubble.row, hitBubble.col, gridParity)
                .filter { it !in occupied }
                .forEach { candidates.add(it) }
        } else {
            for (c in 0 until maxColsForRow(0, gridParity)) {
                if ((0 to c) !in occupied) candidates.add(0 to c)
            }
        }

        if (candidates.isEmpty()) {
            for (r in 0 until MAX_ROWS) {
                for (c in 0 until maxColsForRow(r, gridParity)) {
                    if ((r to c) !in occupied) candidates.add(r to c)
                }
            }
        }

        if (candidates.isEmpty()) return 0 to 0

        var best = candidates.first()
        var bestDist = Float.MAX_VALUE
        for (cell in candidates) {
            val (cx, cy) = cellCenter(cell.first, cell.second, geom, gridParity)
            val distSq = (cx - px) * (cx - px) + (cy - py) * (cy - py)
            if (distSq < bestDist) {
                bestDist = distSq
                best = cell
            }
        }
        return best
    }

    fun computeAimTrajectory(
        angle: Float,
        grid: List<GridBubble>,
        geom: BoardGeometry,
        allowWallBounce: Boolean,
        gridParity: Int = 0
    ): AimTrajectory {
        val points = mutableListOf(Offset(geom.launcherX, geom.launcherY))
        var x = geom.launcherX
        var y = geom.launcherY
        var vx = cos(angle)
        var vy = sin(angle)
        if (vy > -0.15f) vy = -0.15f

        val step = maxOf(5f, geom.radius * 0.22f)
        val leftWall = geom.sidePad + geom.radius
        val rightWall = geom.width - geom.sidePad - geom.radius
        val maxSteps = if (allowWallBounce) 220 else 48
        var bounces = 0
        val maxBounces = if (allowWallBounce) 2 else 0
        var hitBubble: GridBubble? = null
        var hitCeiling = false

        for (i in 0 until maxSteps) {
            x += vx * step
            y += vy * step

            if (x <= leftWall) {
                if (bounces >= maxBounces) {
                    x = leftWall
                    points.add(Offset(x, y))
                    break
                }
                x = leftWall + (leftWall - x)
                vx = abs(vx)
                bounces++
            } else if (x >= rightWall) {
                if (bounces >= maxBounces) {
                    x = rightWall
                    points.add(Offset(x, y))
                    break
                }
                x = rightWall - (x - rightWall)
                vx = -abs(vx)
                bounces++
            }

            if (y - geom.radius <= geom.ceilingY) {
                y = geom.ceilingY + geom.radius
                points.add(Offset(x, y))
                hitCeiling = true
                break
            }

            val collided = grid.firstOrNull { b ->
                val (bx, by) = cellCenter(b.row, b.col, geom, gridParity)
                hypot(bx - x, by - y) <= geom.radius * COLLISION_FACTOR
            }
            if (collided != null) {
                points.add(Offset(x, y))
                hitBubble = collided
                break
            }

            if (i % 2 == 0) {
                points.add(Offset(x, y))
            }
        }

        val snapCell = if (hitBubble != null || hitCeiling) {
            findNearestSnapCell(x, y, grid, hitBubble, geom, gridParity)
        } else {
            null
        }
        return AimTrajectory(points = points, snapCell = snapCell)
    }

    fun resolveShot(
        placedRow: Int,
        placedCol: Int,
        color: BubbleColor,
        powerUp: PowerUpType?,
        grid: List<GridBubble>,
        geom: BoardGeometry,
        combo: Int,
        gridParity: Int = 0,
        hitBubbleId: String? = null
    ): ShotResult {
        val working = grid.toMutableList()
        val removed = mutableListOf<GridBubble>()
        var damagedCount = 0
        var blackholeTriggered = false
        val (px, py) = cellCenter(placedRow, placedCol, geom, gridParity)

        fun removeMatching(predicate: (GridBubble) -> Boolean) {
            val nextList = mutableListOf<GridBubble>()
            for (b in working) {
                if (predicate(b)) {
                    if (b.kind == BubbleKind.DOUBLE && b.iceHp > 1) {
                        nextList.add(b.copy(kind = BubbleKind.NORMAL, color = b.altColor ?: b.color, altColor = null, iceHp = 0))
                        damagedCount++
                    } else if (b.kind == BubbleKind.BOSS_CORE && b.iceHp > 2) {
                        nextList.add(b.copy(iceHp = b.iceHp - 2))
                        damagedCount++
                    } else {
                        removed.add(b)
                    }
                } else {
                    nextList.add(b)
                }
            }
            working.clear()
            working.addAll(nextList)
        }

        fun detonateNitroChains(initialRemoved: List<GridBubble>) {
            val blastQueue = ArrayDeque<GridBubble>()
            initialRemoved.filter { it.kind == BubbleKind.NITRO }.forEach { blastQueue.add(it) }
            while (blastQueue.isNotEmpty()) {
                val nitro = blastQueue.removeFirst()
                val (nx, ny) = cellCenter(nitro.row, nitro.col, geom, gridParity)
                val nitroRadius = geom.radius * 2f * 2.15f
                val nextList = mutableListOf<GridBubble>()
                for (b in working) {
                    val (bx, by) = cellCenter(b.row, b.col, geom, gridParity)
                    if (hypot(bx - nx, by - ny) <= nitroRadius) {
                        if (b.kind == BubbleKind.DOUBLE && b.iceHp > 1) {
                            nextList.add(b.copy(kind = BubbleKind.NORMAL, color = b.altColor ?: b.color, altColor = null, iceHp = 0))
                            damagedCount++
                        } else if (b.kind == BubbleKind.BOSS_CORE && b.iceHp > 2) {
                            nextList.add(b.copy(iceHp = b.iceHp - 2))
                            damagedCount++
                        } else {
                            removed.add(b)
                            if (b.kind == BubbleKind.NITRO) {
                                blastQueue.add(b)
                            }
                        }
                    } else {
                        nextList.add(b)
                    }
                }
                working.clear()
                working.addAll(nextList)
            }
        }

        // Blackhole absorption: normal shots hitting a blackhole get absorbed; on 2nd ball it blasts surrounding bubbles!
        if (powerUp == null && hitBubbleId != null) {
            val bhIdx = working.indexOfFirst { it.id == hitBubbleId && it.kind == BubbleKind.BLACKHOLE }
            if (bhIdx >= 0) {
                val bh = working[bhIdx]
                val nextAbsorbed = bh.iceHp + 1
                if (nextAbsorbed < 2) {
                    working[bhIdx] = bh.copy(iceHp = nextAbsorbed)
                    return ShotResult(
                        remainingGrid = working,
                        removedBubbles = emptyList(),
                        droppedBubbles = emptyList(),
                        poppedCount = 0,
                        droppedCount = 0,
                        damagedCount = 1,
                        blackholeTriggered = false,
                        blackholeAbsorbedCount = nextAbsorbed,
                        scoreDelta = 120
                    )
                } else {
                    val (bx, by) = cellCenter(bh.row, bh.col, geom, gridParity)
                    working.removeAt(bhIdx)
                    removed.add(bh)
                    damagedCount++
                    blackholeTriggered = true
                    val bhRadius = geom.radius * 2f * 2.55f
                    removeMatching { b ->
                        val (ox, oy) = cellCenter(b.row, b.col, geom, gridParity)
                        hypot(ox - bx, oy - by) <= bhRadius
                    }
                    detonateNitroChains(removed.toList())
                }
            }
        }

        if (!blackholeTriggered) {
            when (powerUp) {
                PowerUpType.BOMB -> {
                    val blastRadius = geom.radius * 2f * 2.35f
                    removeMatching { b ->
                        val (bx, by) = cellCenter(b.row, b.col, geom, gridParity)
                        hypot(bx - px, by - py) <= blastRadius
                    }
                    detonateNitroChains(removed.toList())
                }
                PowerUpType.LIGHTNING -> {
                    removeMatching { it.row == placedRow }
                    detonateNitroChains(removed.toList())
                }
                PowerUpType.FIRE -> {
                    val fireRadius = geom.radius * 2f * 1.75f
                    removeMatching { b ->
                        val (bx, by) = cellCenter(b.row, b.col, geom, gridParity)
                        hypot(bx - px, by - py) <= fireRadius
                    }
                    detonateNitroChains(removed.toList())
                }
                PowerUpType.RAINBOW -> {
                    val map = working.associateBy { it.row to it.col }
                    val targetColor = neighbors(placedRow, placedCol, gridParity)
                        .mapNotNull { pos ->
                            map[pos]?.takeIf {
                                it.kind != BubbleKind.STONE &&
                                    it.kind != BubbleKind.BLACKHOLE &&
                                    it.kind != BubbleKind.BOSS_CORE
                            }?.color
                        }
                        .distinct()
                        .maxByOrNull { candidateColor ->
                            collectCluster(placedRow, placedCol, candidateColor, map, gridParity).size
                        }
                    if (targetColor != null) {
                        val clusterIds = collectCluster(placedRow, placedCol, targetColor, map, gridParity).map { it.id }.toSet()
                        removeMatching { it.id in clusterIds }
                        detonateNitroChains(removed.toList())
                    }
                }
                else -> {
                    val newBubble = GridBubble(
                        id = "b_${System.nanoTime()}",
                        row = placedRow,
                        col = placedCol,
                        color = color
                    )
                    working.add(newBubble)
                    val map = working.associateBy { it.row to it.col }
                    val cluster = collectCluster(placedRow, placedCol, color, map, gridParity)

                    if (cluster.size >= 3) {
                        val clusterIds = cluster.map { it.id }.toSet()
                        val matchedCells = cluster.map { it.row to it.col }.toSet()
                        val nextList = mutableListOf<GridBubble>()
                        val justRemoved = mutableListOf<GridBubble>()

                        for (b in working) {
                            if (b.id in clusterIds) {
                                if (b.kind == BubbleKind.DOUBLE && b.iceHp > 1) {
                                    nextList.add(b.copy(kind = BubbleKind.NORMAL, color = b.altColor ?: b.color, altColor = null, iceHp = 0))
                                    damagedCount++
                                } else if (b.kind == BubbleKind.ICE && b.iceHp > 1) {
                                    nextList.add(b.copy(kind = BubbleKind.NORMAL, iceHp = 0))
                                    damagedCount++
                                } else {
                                    justRemoved.add(b)
                                }
                            } else if ((b.kind == BubbleKind.LOCKED || b.kind == BubbleKind.ICE) &&
                                neighbors(b.row, b.col, gridParity).any { it in matchedCells }
                            ) {
                                nextList.add(b.copy(kind = BubbleKind.NORMAL, iceHp = 0))
                                damagedCount++
                            } else if (b.kind == BubbleKind.BOSS_CORE &&
                                neighbors(b.row, b.col, gridParity).any { it in matchedCells }
                            ) {
                                if (b.iceHp > 1) {
                                    nextList.add(b.copy(iceHp = b.iceHp - 1))
                                    damagedCount++
                                } else {
                                    justRemoved.add(b)
                                }
                            } else {
                                nextList.add(b)
                            }
                        }

                        working.clear()
                        working.addAll(nextList)
                        removed.addAll(justRemoved)
                        detonateNitroChains(justRemoved)
                    }
                }
            }
        }

        // Drop all disconnected floating bubbles not anchored to row 0
        val mapAfter = working.associateBy { it.row to it.col }
        val anchored = mutableSetOf<String>()
        val queue = ArrayDeque<GridBubble>()
        working.filter { it.row == 0 }.forEach {
            anchored.add(it.id)
            queue.add(it)
        }
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (nb in neighbors(cur.row, cur.col, gridParity)) {
                val b = mapAfter[nb]
                if (b != null && b.id !in anchored) {
                    anchored.add(b.id)
                    queue.add(b)
                }
            }
        }

        val dropped = working.filter { it.id !in anchored }
        val remaining = working.filter { it.id in anchored }

        val poppedCount = removed.size
        val droppedCount = dropped.size
        val comboBonus = if (poppedCount + droppedCount > 0) combo * 60 else 0
        val nitroBonus = removed.count { it.kind == BubbleKind.NITRO } * 120
        val starBonus = (removed + dropped).count { it.kind == BubbleKind.STAR } * 200
        val bossBonus = (removed + dropped).count { it.kind == BubbleKind.BOSS_CORE } * 300
        val bhBonus = if (blackholeTriggered) 280 else 0
        val scoreDelta = poppedCount * 100 + droppedCount * 150 + damagedCount * 75 + comboBonus + nitroBonus + starBonus + bossBonus + bhBonus

        return ShotResult(
            remainingGrid = remaining,
            removedBubbles = removed,
            droppedBubbles = dropped,
            poppedCount = poppedCount,
            droppedCount = droppedCount,
            damagedCount = damagedCount,
            blackholeTriggered = blackholeTriggered,
            scoreDelta = scoreDelta
        )
    }

    fun advanceDynamicBubbles(bubbles: List<GridBubble>, gridParity: Int = 0): List<GridBubble> {
        val occupied = bubbles.associateBy { it.row to it.col }.toMutableMap()
        return bubbles.map { b ->
            when (b.kind) {
                BubbleKind.CHAMELEON -> {
                    val alt = b.altColor
                    if (alt != null) b.copy(color = alt, altColor = b.color) else b
                }
                BubbleKind.FLYING -> {
                    val maxCols = maxColsForRow(b.row, gridParity)
                    var dir = if (b.dir == -1) -1 else 1
                    var targetCol = b.col + dir
                    fun isValidStep(c: Int): Boolean {
                        if (c < 0 || c >= maxCols) return false
                        if (occupied.containsKey(b.row to c)) return false
                        if (b.row == 0) return true
                        return neighbors(b.row, c, gridParity).any { nb ->
                            val occ = occupied[nb]
                            occ != null && occ.id != b.id
                        }
                    }
                    if (!isValidStep(targetCol)) {
                        dir = -dir
                        targetCol = b.col + dir
                    }
                    if (isValidStep(targetCol)) {
                        occupied.remove(b.row to b.col)
                        val moved = b.copy(col = targetCol, dir = dir)
                        occupied[b.row to targetCol] = moved
                        moved
                    } else {
                        b.copy(dir = dir)
                    }
                }
                else -> b
            }
        }
    }

    private fun collectCluster(
        startRow: Int,
        startCol: Int,
        color: BubbleColor,
        map: Map<Pair<Int, Int>, GridBubble>,
        gridParity: Int = 0
    ): List<GridBubble> {
        val visited = mutableSetOf<Pair<Int, Int>>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        val result = mutableListOf<GridBubble>()
        queue.add(startRow to startCol)

        while (queue.isNotEmpty()) {
            val pos = queue.removeFirst()
            if (!visited.add(pos)) continue
            val b = map[pos]
            if (b != null) {
                if (b.kind == BubbleKind.STONE ||
                    b.kind == BubbleKind.BLACKHOLE ||
                    b.kind == BubbleKind.BOSS_CORE ||
                    b.color != color
                ) continue
                result.add(b)
            }
            for (nb in neighbors(pos.first, pos.second, gridParity)) {
                if (nb !in visited) {
                    val nbBubble = map[nb]
                    if (nbBubble != null &&
                        nbBubble.kind != BubbleKind.STONE &&
                        nbBubble.kind != BubbleKind.BLACKHOLE &&
                        nbBubble.kind != BubbleKind.BOSS_CORE &&
                        nbBubble.color == color
                    ) {
                        queue.add(nb)
                    }
                }
            }
        }
        return result
    }
}
