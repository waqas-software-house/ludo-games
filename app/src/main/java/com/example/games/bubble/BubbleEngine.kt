package com.example.games.bubble

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class BubbleColor(
    val primary: Color,
    val highlight: Color,
    val rgb: Triple<Float, Float, Float>
) {
    CYAN(Color(0xFF06B6D4), Color(0xFFA5F3FC), Triple(0.05f, 0.74f, 0.86f)),
    ROSE(Color(0xFFF43F5E), Color(0xFFFECDD3), Triple(0.95f, 0.25f, 0.39f)),
    EMERALD(Color(0xFF10B981), Color(0xFFA7F3D0), Triple(0.08f, 0.74f, 0.52f)),
    AMBER(Color(0xFFF59E0B), Color(0xFFFDE68A), Triple(0.96f, 0.64f, 0.06f)),
    VIOLET(Color(0xFFA855F7), Color(0xFFE9D5FF), Triple(0.68f, 0.34f, 0.97f)),
    BLUE(Color(0xFF3B82F6), Color(0xFFBFDBFE), Triple(0.24f, 0.52f, 0.96f))
}

enum class BubblePowerUp(val label: String, val desc: String) {
    NONE("Standard", "Match 3+ bubbles of the same color"),
    BOMB("Royal Bomb", "Blasts a 2-ring sphere radius on impact"),
    RAINBOW("Prism Wild", "Matches and pops neighboring clusters of any color"),
    LASER("Cyber Beam", "Vaporizes all bubbles along the projected aim path")
}

data class BubbleCell(
    val row: Int,
    val col: Int,
    val color: BubbleColor
)

object BubbleGeometry {
    const val ARENA_W = 1000f
    const val ARENA_H = 1320f
    const val COLS_EVEN = 11
    const val COLS_ODD = 10
    const val MAX_ROWS = 13
    const val DANGER_ROW = 11
    val BUBBLE_RADIUS = ARENA_W / (COLS_EVEN * 2f) // ~45.45f
    val ROW_HEIGHT = BUBBLE_RADIUS * sqrt(3f)
    const val LAUNCHER_X = ARENA_W / 2f
    const val LAUNCHER_Y = ARENA_H - 95f

    fun colsForRow(row: Int): Int = if (row % 2 == 0) COLS_EVEN else COLS_ODD

    fun cellCenter(row: Int, col: Int): Pair<Float, Float> {
        val xOffset = if (row % 2 == 0) BUBBLE_RADIUS else BUBBLE_RADIUS * 2f
        val x = xOffset + col * (BUBBLE_RADIUS * 2f)
        val y = BUBBLE_RADIUS + row * ROW_HEIGHT
        return x to y
    }

    fun generateLevelGrid(level: Int, seed: Int? = null): Map<Pair<Int, Int>, BubbleColor> {
        val rng = if (seed != null) Random(seed + level * 97) else Random.Default
        val colorCount = (4 + (level - 1) / 2).coerceAtMost(BubbleColor.entries.size)
        val palette = BubbleColor.entries.take(colorCount)
        val rows = (5 + (level - 1).coerceAtMost(4))
        val grid = mutableMapOf<Pair<Int, Int>, BubbleColor>()
        for (r in 0 until rows) {
            val cols = colsForRow(r)
            for (c in 0 until cols) {
                val keep = r < 3 || rng.nextFloat() > 0.14f
                if (keep) {
                    val leftNeighbor = grid[r to (c - 1)]
                    val color = if (leftNeighbor != null && rng.nextFloat() < 0.36f) {
                        leftNeighbor
                    } else {
                        palette[rng.nextInt(palette.size)]
                    }
                    grid[r to c] = color
                }
            }
        }
        return grid
    }

    fun neighbors(row: Int, col: Int): List<Pair<Int, Int>> {
        val even = row % 2 == 0
        val deltas = if (even) {
            listOf(
                0 to -1, 0 to 1,
                -1 to -1, -1 to 0,
                1 to -1, 1 to 0
            )
        } else {
            listOf(
                0 to -1, 0 to 1,
                -1 to 0, -1 to 1,
                1 to 0, 1 to 1
            )
        }
        return deltas.mapNotNull { (dr, dc) ->
            val nr = row + dr
            val nc = col + dc
            if (nr in 0..MAX_ROWS && nc in 0 until colsForRow(nr)) nr to nc else null
        }
    }

    /**
     * Neighbor-aware hex snap: restricts candidates to ceiling row 0 or empty neighbors of
     * existing occupied bubbles so projectiles never anchor into disconnected floating pockets.
     */
    fun findSnapCell(
        x: Float,
        y: Float,
        grid: Map<Pair<Int, Int>, BubbleColor>
    ): Pair<Int, Int> {
        val candidates = LinkedHashSet<Pair<Int, Int>>()
        for (c in 0 until colsForRow(0)) {
            val cell = 0 to c
            if (!grid.containsKey(cell)) candidates.add(cell)
        }
        grid.keys.forEach { (r, c) ->
            neighbors(r, c).forEach { n ->
                if (!grid.containsKey(n)) candidates.add(n)
            }
        }

        val searchCells = if (candidates.isNotEmpty()) {
            candidates.toList()
        } else {
            buildList {
                for (r in 0..MAX_ROWS) {
                    for (c in 0 until colsForRow(r)) {
                        val cell = r to c
                        if (!grid.containsKey(cell)) add(cell)
                    }
                }
            }
        }

        var bestCell = 0 to 0
        var bestDist = Float.MAX_VALUE
        for ((r, c) in searchCells) {
            val (cx, cy) = cellCenter(r, c)
            val d = hypot(x - cx, y - cy)
            if (d < bestDist) {
                bestDist = d
                bestCell = r to c
            }
        }
        return bestCell
    }

    fun findConnectedCluster(
        start: Pair<Int, Int>,
        targetColor: BubbleColor,
        grid: Map<Pair<Int, Int>, BubbleColor>
    ): Set<Pair<Int, Int>> {
        val visited = mutableSetOf<Pair<Int, Int>>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        if (grid[start] == targetColor) {
            queue.add(start)
            visited.add(start)
        }
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            for (n in neighbors(curr.first, curr.second)) {
                if (n !in visited && grid[n] == targetColor) {
                    visited.add(n)
                    queue.add(n)
                }
            }
        }
        return visited
    }

    fun findBombBlastCells(
        center: Pair<Int, Int>,
        grid: Map<Pair<Int, Int>, BubbleColor>
    ): Set<Pair<Int, Int>> {
        val (cx, cy) = cellCenter(center.first, center.second)
        val radiusLimit = BUBBLE_RADIUS * 4.25f
        val blasted = mutableSetOf<Pair<Int, Int>>()
        blasted.add(center)
        grid.keys.forEach { pos ->
            val (px, py) = cellCenter(pos.first, pos.second)
            if (hypot(px - cx, py - cy) <= radiusLimit) {
                blasted.add(pos)
            }
        }
        return blasted
    }

    fun findPrismMatches(
        snapCell: Pair<Int, Int>,
        grid: Map<Pair<Int, Int>, BubbleColor>
    ): Set<Pair<Int, Int>> {
        val neighborCells = neighbors(snapCell.first, snapCell.second).filter { grid.containsKey(it) }
        if (neighborCells.isEmpty()) return emptySet()

        val colorClusters = mutableMapOf<BubbleColor, MutableSet<Pair<Int, Int>>>()
        neighborCells.forEach { nCell ->
            val c = grid[nCell] ?: return@forEach
            val cluster = findConnectedCluster(nCell, c, grid)
            colorClusters.getOrPut(c) { mutableSetOf() }.addAll(cluster)
        }

        // Pop all neighboring clusters with >= 2 bubbles, or at minimum the largest adjacent cluster
        val bigClusters = colorClusters.values.filter { it.size >= 2 }.flatten().toSet()
        val chosen = if (bigClusters.isNotEmpty()) {
            bigClusters
        } else {
            colorClusters.values.maxByOrNull { it.size } ?: emptySet()
        }
        return chosen + snapCell
    }

    fun findLaserLineCells(
        angleRad: Float,
        grid: Map<Pair<Int, Int>, BubbleColor>
    ): Set<Pair<Int, Int>> {
        val hitCells = mutableSetOf<Pair<Int, Int>>()
        var x = LAUNCHER_X
        var y = LAUNCHER_Y
        var dx = sin(angleRad) * 14f
        var dy = -cos(angleRad) * 14f
        val radiusSq = (BUBBLE_RADIUS * 1.45f) * (BUBBLE_RADIUS * 1.45f)

        for (step in 0 until 130) {
            x += dx
            y += dy
            if (x <= BUBBLE_RADIUS) {
                x = BUBBLE_RADIUS
                dx = abs(dx)
            } else if (x >= ARENA_W - BUBBLE_RADIUS) {
                x = ARENA_W - BUBBLE_RADIUS
                dx = -abs(dx)
            }
            if (y <= BUBBLE_RADIUS * 0.5f) break
            grid.keys.forEach { pos ->
                val (cx, cy) = cellCenter(pos.first, pos.second)
                val ddx = x - cx
                val ddy = y - cy
                if (ddx * ddx + ddy * ddy <= radiusSq) {
                    hitCells.add(pos)
                }
            }
        }
        return hitCells
    }

    fun findFloatingOrphans(grid: Map<Pair<Int, Int>, BubbleColor>): Set<Pair<Int, Int>> {
        val anchored = mutableSetOf<Pair<Int, Int>>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        for (c in 0 until colsForRow(0)) {
            val pos = 0 to c
            if (grid.containsKey(pos)) {
                anchored.add(pos)
                queue.add(pos)
            }
        }
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            for (n in neighbors(curr.first, curr.second)) {
                if (n !in anchored && grid.containsKey(n)) {
                    anchored.add(n)
                    queue.add(n)
                }
            }
        }
        return grid.keys.filter { it !in anchored }.toSet()
    }

    fun computeAimPath(
        angleRad: Float,
        grid: Map<Pair<Int, Int>, BubbleColor>,
        penetrate: Boolean = false
    ): List<Pair<Float, Float>> {
        val pts = mutableListOf(LAUNCHER_X to LAUNCHER_Y)
        var x = LAUNCHER_X
        var y = LAUNCHER_Y
        var dx = sin(angleRad) * 16f
        var dy = -cos(angleRad) * 16f

        for (step in 0 until 95) {
            x += dx
            y += dy
            if (x <= BUBBLE_RADIUS) {
                x = BUBBLE_RADIUS
                dx = abs(dx)
                pts.add(x to y)
            } else if (x >= ARENA_W - BUBBLE_RADIUS) {
                x = ARENA_W - BUBBLE_RADIUS
                dx = -abs(dx)
                pts.add(x to y)
            }
            if (y <= BUBBLE_RADIUS) {
                pts.add(x to BUBBLE_RADIUS)
                break
            }
            if (!penetrate) {
                val hit = grid.keys.any { (r, c) ->
                    val (cx, cy) = cellCenter(r, c)
                    hypot(x - cx, y - cy) <= BUBBLE_RADIUS * 1.85f
                }
                if (hit) {
                    pts.add(x to y)
                    break
                }
            }
        }
        if (pts.size == 1 || pts.last() != (x to y)) pts.add(x to y)
        return pts
    }
}
