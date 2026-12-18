package com.example.games.casual2048

import kotlin.random.Random

enum class MoveDirection { UP, DOWN, LEFT, RIGHT }

enum class CasualMode(val label: String, val gridSize: Int) {
    CLASSIC_4X4("4×4 Classic", 4),
    ZEN_5X5("5×5 Zen", 5),
    MEGA_6X6("6×6 Mega", 6)
}

object Casual2048Engine {
    fun createInitialGrid(size: Int, seed: Int? = null): List<List<Int>> {
        val rng = if (seed != null) Random(seed + size * 53) else Random.Default
        var grid = List(size) { List(size) { 0 } }
        grid = spawnTile(grid, rng).first
        grid = spawnTile(grid, rng).first
        return grid
    }

    fun spawnTile(
        grid: List<List<Int>>,
        rng: Random = Random.Default
    ): Pair<List<List<Int>>, Pair<Int, Int>?> {
        val empty = mutableListOf<Pair<Int, Int>>()
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                if (grid[r][c] == 0) empty.add(r to c)
            }
        }
        if (empty.isEmpty()) return grid to null
        val (r, c) = empty[rng.nextInt(empty.size)]
        val value = if (rng.nextFloat() < 0.9f) 2 else 4
        val updated = grid.mapIndexed { ri, row ->
            if (ri == r) row.mapIndexed { ci, cell -> if (ci == c) value else cell }
            else row
        }
        return updated to (r to c)
    }

    data class MoveOutcome(
        val grid: List<List<Int>>,
        val pointsEarned: Int,
        val changed: Boolean,
        val maxMergedValue: Int,
        val spawnedCoord: Pair<Int, Int>? = null
    )

    fun move(
        grid: List<List<Int>>,
        direction: MoveDirection,
        rng: Random = Random.Default
    ): MoveOutcome {
        val size = grid.size
        var points = 0
        var maxMerged = 0

        fun slideLine(line: List<Int>): List<Int> {
            val nonZero = line.filter { it != 0 }
            val result = mutableListOf<Int>()
            var i = 0
            while (i < nonZero.size) {
                if (i + 1 < nonZero.size && nonZero[i] == nonZero[i + 1]) {
                    val merged = nonZero[i] * 2
                    result.add(merged)
                    points += merged
                    if (merged > maxMerged) maxMerged = merged
                    i += 2
                } else {
                    result.add(nonZero[i])
                    i += 1
                }
            }
            while (result.size < size) result.add(0)
            return result
        }

        val mutable = grid.map { it.toMutableList() }.toMutableList()

        when (direction) {
            MoveDirection.LEFT -> {
                for (r in 0 until size) {
                    mutable[r] = slideLine(grid[r]).toMutableList()
                }
            }
            MoveDirection.RIGHT -> {
                for (r in 0 until size) {
                    mutable[r] = slideLine(grid[r].reversed()).reversed().toMutableList()
                }
            }
            MoveDirection.UP -> {
                for (c in 0 until size) {
                    val col = (0 until size).map { r -> grid[r][c] }
                    val slid = slideLine(col)
                    for (r in 0 until size) mutable[r][c] = slid[r]
                }
            }
            MoveDirection.DOWN -> {
                for (c in 0 until size) {
                    val col = (0 until size).map { r -> grid[r][c] }.reversed()
                    val slid = slideLine(col).reversed()
                    for (r in 0 until size) mutable[r][c] = slid[r]
                }
            }
        }

        val newGrid = mutable.map { it.toList() }
        val changed = newGrid != grid
        return if (changed) {
            val (finalGrid, spawned) = spawnTile(newGrid, rng)
            MoveOutcome(finalGrid, points, true, maxMerged, spawned)
        } else {
            MoveOutcome(newGrid, points, false, maxMerged, null)
        }
    }

    fun hasAnyMoves(grid: List<List<Int>>): Boolean {
        val size = grid.size
        for (r in 0 until size) {
            for (c in 0 until size) {
                val v = grid[r][c]
                if (v == 0) return true
                if (r + 1 < size && grid[r + 1][c] == v) return true
                if (c + 1 < size && grid[r][c + 1] == v) return true
            }
        }
        return false
    }
}
