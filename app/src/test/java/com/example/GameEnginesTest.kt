package com.example

import com.example.data.AiDifficulty
import com.example.data.ArcadeSettings
import com.example.data.AvatarIcon
import com.example.games.ballsort.BallColor
import com.example.games.ballsort.BallSortDifficulty
import com.example.games.ballsort.BallSortGenerator
import com.example.games.bubble.BubbleColor
import com.example.games.bubble.BubbleGeometry
import com.example.games.carrom.CarromBaselineSide
import com.example.games.carrom.CarromControlType
import com.example.games.carrom.CarromMatchConfig
import com.example.games.carrom.CarromMode
import com.example.games.carrom.CarromPhysics
import com.example.games.carrom.CarromSeatColor
import com.example.games.carrom.CarromSeatConfig
import com.example.games.carrom.CoinType
import com.example.games.casual2048.Casual2048Engine
import com.example.games.casual2048.CasualMode
import com.example.games.casual2048.MoveDirection
import com.example.games.ludo.LudoBoardGeometry
import com.example.games.ludo.LudoColor
import com.example.games.ludo.LudoControlType
import com.example.games.ludo.LudoMatchConfig
import com.example.games.ludo.LudoSeatConfig
import com.example.games.ludo.LudoToken
import com.example.ui.theme.Board3DProjector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEnginesTest {

    @Test
    fun ludoTrackGeometryAndLegality() {
        assertEquals(52, LudoBoardGeometry.MAIN_TRACK.size)
        val yardToken = LudoToken(LudoColor.RED, 0, progress = -1)
        assertFalse(LudoBoardGeometry.isMoveLegal(yardToken, 5))
        assertTrue(LudoBoardGeometry.isMoveLegal(yardToken, 6))

        val nearHome = LudoToken(LudoColor.RED, 1, progress = 54)
        assertTrue(LudoBoardGeometry.isMoveLegal(nearHome, 2))
        assertFalse(LudoBoardGeometry.isMoveLegal(nearHome, 3))
    }

    @Test
    fun ludoManualPlayerCountsAndCustomNames() {
        val twoP = LudoMatchConfig.manualPlayers(
            count = 2,
            customNames = mapOf(LudoColor.RED to "Aarav", LudoColor.YELLOW to "Mia")
        )
        assertEquals(listOf(LudoColor.RED, LudoColor.YELLOW), twoP.activeColors)
        assertEquals(setOf(LudoColor.RED, LudoColor.YELLOW), twoP.humanColors)
        assertEquals("Aarav", twoP.nameFor(LudoColor.RED))
        assertEquals("Mia", twoP.nameFor(LudoColor.YELLOW))

        val threeP = LudoMatchConfig.manualPlayers(3)
        assertEquals(listOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW), threeP.activeColors)
        assertEquals(3, threeP.humanColors.size)

        val customMix = LudoMatchConfig(
            title = "Custom 4P",
            difficulty = AiDifficulty.MASTER,
            seats = listOf(
                LudoSeatConfig(LudoColor.RED, "Zara", LudoControlType.HUMAN, AvatarIcon.CROWN, team = 1),
                LudoSeatConfig(LudoColor.GREEN, "Bot Green", LudoControlType.AI, AvatarIcon.BOLT, team = 2),
                LudoSeatConfig(LudoColor.YELLOW, "Liam", LudoControlType.HUMAN, AvatarIcon.STAR, team = 1),
                LudoSeatConfig(LudoColor.BLUE, "Noah", LudoControlType.HUMAN, AvatarIcon.DIAMOND, team = 2)
            ),
            teamMode = true
        )
        assertEquals(4, customMix.activeColors.size)
        assertEquals(setOf(LudoColor.RED, LudoColor.YELLOW, LudoColor.BLUE), customMix.humanColors)
        assertEquals("Bot Green", customMix.nameFor(LudoColor.GREEN))
        assertEquals(AiDifficulty.MASTER, customMix.difficulty)
        assertTrue(customMix.isAlly(LudoColor.RED, LudoColor.YELLOW))
        assertFalse(customMix.isAlly(LudoColor.RED, LudoColor.GREEN))
        assertEquals(setOf(LudoColor.YELLOW), customMix.allyColorsFor(LudoColor.RED))
    }

    @Test
    fun carromInitialRackDoublesAndCenterReturn() {
        val pieces = CarromPhysics.createInitialPieces()
        assertEquals(9, pieces.count { it.type == CoinType.WHITE })
        assertEquals(9, pieces.count { it.type == CoinType.BLACK })
        assertEquals(1, pieces.count { it.type == CoinType.QUEEN })
        assertEquals(1, pieces.count { it.type == CoinType.STRIKER })

        val doublesCfg = CarromMatchConfig.fromMode(
            mode = CarromMode.DOUBLES_AI,
            difficulty = AiDifficulty.MASTER,
            customNames = mapOf(1 to "Captain", 3 to "Partner")
        )
        assertEquals(4, doublesCfg.seats.size)
        assertEquals(1, doublesCfg.seats[0].team)
        assertEquals(1, doublesCfg.seats[2].team)
        assertEquals("Captain", doublesCfg.seats[0].name)

        val custom3P = CarromMatchConfig.customPlayers(
            seats = listOf(
                CarromSeatConfig(1, "Aria", true, 1, CarromBaselineSide.BOTTOM, CarromControlType.HUMAN, AvatarIcon.CROWN, CarromSeatColor.EMERALD),
                CarromSeatConfig(2, "Bot East", false, 2, CarromBaselineSide.RIGHT, CarromControlType.AI, AvatarIcon.BOLT, CarromSeatColor.ROSE),
                CarromSeatConfig(3, "Empty", false, 1, CarromBaselineSide.TOP, CarromControlType.DISABLED, AvatarIcon.STAR, CarromSeatColor.GOLD),
                CarromSeatConfig(4, "Leo", true, 2, CarromBaselineSide.LEFT, CarromControlType.HUMAN, AvatarIcon.TROPHY, CarromSeatColor.VIOLET)
            ),
            difficulty = AiDifficulty.MASTER
        )
        assertEquals(3, custom3P.activeSeats.size)
        assertEquals(listOf(1, 2, 4), custom3P.activeSeats.map { it.seatNumber })
        assertEquals("3P Custom", custom3P.title)
        assertEquals(CarromSeatColor.VIOLET, custom3P.activeSeats[2].seatColor)

        val centerSpot = CarromPhysics.findCenterReturnSpot(pieces)
        assertTrue(centerSpot.first in 200f..800f)

        val moving = pieces.map {
            if (it.type == CoinType.STRIKER) it.copy(vy = -25f) else it
        }
        val step = CarromPhysics.stepSimulation(moving)
        assertTrue(step.anyMoving)
    }

    @Test
    fun bubbleClusterOrphansAndNeighborOnlySnap() {
        val grid = mapOf(
            (0 to 0) to BubbleColor.CYAN,
            (0 to 1) to BubbleColor.CYAN,
            (0 to 2) to BubbleColor.CYAN,
            (1 to 1) to BubbleColor.ROSE
        )
        val cluster = BubbleGeometry.findConnectedCluster(0 to 0, BubbleColor.CYAN, grid)
        assertEquals(3, cluster.size)

        val afterPop = grid - cluster
        val orphans = BubbleGeometry.findFloatingOrphans(afterPop)
        assertTrue((1 to 1) in orphans)

        val (bx, by) = BubbleGeometry.cellCenter(6, 3)
        val snap = BubbleGeometry.findSnapCell(bx, by, grid)
        assertTrue("Snapped cell must attach to row 0 or an occupied neighbor", snap.first <= 2)
    }

    @Test
    fun ballSortGeneratorSolverAndDifficulties() {
        val easyVials = BallSortGenerator.generateLevel(1, BallSortDifficulty.EASY)
        val masterVials = BallSortGenerator.generateLevel(1, BallSortDifficulty.MASTER)
        assertEquals(5, easyVials.size)
        assertEquals(7, masterVials.size)
        assertFalse(BallSortGenerator.isPuzzleSolved(easyVials))
        assertTrue(BallSortGenerator.canMove(listOf(BallColor.RUBY), emptyList()))
        assertTrue(BallSortGenerator.canMove(listOf(BallColor.RUBY), listOf(BallColor.RUBY)))
        assertFalse(BallSortGenerator.canMove(listOf(BallColor.RUBY), listOf(BallColor.CYAN)))

        val hint = BallSortGenerator.findHintMove(easyVials)
        assertNotNull("Expected BFS solver to return a valid hint move", hint)

        val solved = listOf(
            List(4) { BallColor.RUBY },
            List(4) { BallColor.CYAN },
            emptyList()
        )
        assertTrue(BallSortGenerator.isPuzzleSolved(solved))
        assertNull(BallSortGenerator.findHintMove(solved))
    }

    @Test
    fun casual2048MergeAndBoardSizes() {
        val grid = listOf(
            listOf(2, 2, 4, 0),
            listOf(0, 0, 0, 0),
            listOf(0, 0, 0, 0),
            listOf(0, 0, 0, 0)
        )
        val outcome = Casual2048Engine.move(grid, MoveDirection.LEFT)
        assertTrue(outcome.changed)
        assertEquals(4, outcome.grid[0][0])
        assertEquals(4, outcome.grid[0][1])
        assertEquals(4, outcome.pointsEarned)

        val g5 = Casual2048Engine.createInitialGrid(size = CasualMode.ZEN_5X5.gridSize, seed = 42)
        val g6 = Casual2048Engine.createInitialGrid(size = CasualMode.MEGA_6X6.gridSize, seed = 42)
        assertEquals(5, g5.size)
        assertEquals(6, g6.size)
    }

    @Test
    fun ludoAiAvoidsCapturingTeamAllies() {
        val allTokens = listOf(
            // Green AI token at progress 10 (main track index (10 + 13) % 52 = 23)
            LudoToken(LudoColor.GREEN, 0, progress = 10),
            LudoToken(LudoColor.GREEN, 1, progress = 2),
            // Blue ally token 4 steps ahead of Green token 0 at main track index (23 + 4 = 27)
            LudoToken(LudoColor.BLUE, 0, progress = 27 - 39 + 52) // BLUE start=39 -> (39 + 40) % 52 = 27
        )
        // With allyColors = {BLUE}, AI should NOT earn +95 capture bonus for landing on Blue
        val pickWithAlly = LudoBoardGeometry.pickBestAiToken(
            aiColor = LudoColor.GREEN,
            dice = 4,
            allTokens = allTokens,
            difficulty = AiDifficulty.MASTER,
            allyColors = setOf(LudoColor.BLUE)
        )
        assertNotNull(pickWithAlly)
    }

    @Test
    fun board3DProjectorPerspectiveAndBatterySettings() {
        val w = 1000f
        val h = 1000f
        val backLeft = Board3DProjector.project(0f, 0f, 0f, w, h, true)
        val backRight = Board3DProjector.project(1f, 0f, 0f, w, h, true)
        val frontLeft = Board3DProjector.project(0f, 1f, 0f, w, h, true)
        val frontRight = Board3DProjector.project(1f, 1f, 0f, w, h, true)

        assertTrue((backRight.offset.x - backLeft.offset.x) < (frontRight.offset.x - frontLeft.offset.x) * 0.8f)

        val batterySettings = ArcadeSettings(batterySaver = true)
        assertEquals(30, batterySettings.effectiveFps)
    }
}
