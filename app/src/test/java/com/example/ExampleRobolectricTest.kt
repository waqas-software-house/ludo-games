package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SoundFxManager
import com.example.data.AchievementId
import com.example.data.AiDifficulty
import com.example.data.ArcadeSettings
import com.example.data.AvatarIcon
import com.example.data.BoardTheme
import com.example.data.GameKey
import com.example.data.GraphicsQuality
import com.example.data.LocalArcadeStore
import com.example.data.MatchOutcome
import com.example.data.MatchRecoverySnapshot
import com.example.data.TargetFps
import com.example.games.carrom.CarromBaselineSide
import com.example.games.carrom.CarromControlType
import com.example.games.carrom.CarromMatchConfig
import com.example.games.carrom.CarromSeatColor
import com.example.games.carrom.CarromSeatConfig
import com.example.games.carrom.CarromSetupDialog
import com.example.games.carrom.CarromViewModel
import com.example.games.ludo.LudoColor
import com.example.games.ludo.LudoControlType
import com.example.games.ludo.LudoCustomPlayersDialog
import com.example.games.ludo.LudoMatchConfig
import com.example.games.ludo.LudoMode
import com.example.games.ludo.LudoSeatConfig
import com.example.games.ludo.LudoToken
import com.example.games.ludo.LudoViewModel
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `local arcade store settings recovery tournament and achievements`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalArcadeStore(context)

        val customSettings = ArcadeSettings(
            darkTheme = false,
            boardTheme = BoardTheme.EMERALD,
            graphicsQuality = GraphicsQuality.MEDIUM,
            targetFps = TargetFps.FPS_30,
            batterySaver = true
        )
        store.updateSettings(customSettings)
        val reloaded = LocalArcadeStore(context)
        assertFalse(reloaded.settings.value.darkTheme)
        assertEquals(BoardTheme.EMERALD, reloaded.settings.value.boardTheme)
        assertEquals(GraphicsQuality.MEDIUM, reloaded.settings.value.graphicsQuality)
        assertEquals(30, reloaded.settings.value.effectiveFps)

        val snap = MatchRecoverySnapshot(
            gameKey = GameKey.LUDO,
            modeLabel = "3P Custom",
            summary = "Turn: Ruby",
            payloadJson = "{\"dice\":6}",
            savedAtMs = 123456L
        )
        store.saveRecoverySnapshot(snap)
        assertNotNull(LocalArcadeStore(context).recoverySnapshots.value[GameKey.LUDO])
        store.clearRecoverySnapshot(GameKey.LUDO)
        assertNull(LocalArcadeStore(context).recoverySnapshots.value[GameKey.LUDO])

        val unlocked = store.recordMatchResult(
            gameKey = GameKey.LUDO,
            modeLabel = "4P Royal AI",
            score = 220L,
            outcome = MatchOutcome.WIN,
            levelReached = 1L,
            durationSeconds = 45L
        )
        assertTrue(AchievementId.FIRST_VICTORY in unlocked)
        assertTrue(AchievementId.LUDO_MONARCH in unlocked)

        store.createTournament(GameKey.CARROM, AiDifficulty.NORMAL, "Royale")
        assertNotNull(store.tournamentState.value)
        store.recordTournamentPlayerMatchResult(playerWon = true, playerScore = 150)
        store.recordTournamentPlayerMatchResult(playerWon = true, playerScore = 200)
        assertEquals("Royale", store.tournamentState.value?.championName)
    }

    @Test
    fun `ludo viewmodel enforces manual human control and preserves team config on recovery`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundFx = SoundFxManager().apply {
            soundEnabled = false
            hapticsEnabled = false
        }
        val vm = LudoViewModel()

        val customCfg = LudoMatchConfig(
            title = "3P Teams",
            difficulty = AiDifficulty.MASTER,
            teamMode = true,
            seats = listOf(
                LudoSeatConfig(LudoColor.RED, "Zara", LudoControlType.HUMAN, AvatarIcon.CROWN, team = 1),
                LudoSeatConfig(LudoColor.GREEN, "Bot Emerald", LudoControlType.AI, AvatarIcon.BOLT, team = 2),
                LudoSeatConfig(LudoColor.YELLOW, "Aria", LudoControlType.HUMAN, AvatarIcon.STAR, team = 1),
                LudoSeatConfig(LudoColor.BLUE, "Off", LudoControlType.OFF, AvatarIcon.DIAMOND, team = 2)
            )
        )
        vm.startCustomGame(customCfg)
        assertTrue(vm.state.value.isCurrentHuman)
        assertEquals(3, vm.state.value.activeColors.size)

        // Calling triggerAiTurnIfNeeded on a HUMAN seat must NEVER roll or move
        vm.triggerAiTurnIfNeeded(soundFx) { _, _, _ -> }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(700))
        assertFalse("AI must never roll for a human seat", vm.state.value.hasRolled)
        assertFalse(vm.state.value.isRolling)

        // Verify recovery snapshot preserves teamMode, avatars, teams, and manual rolled state (no auto-move!)
        val payload = JSONObject().apply {
            put("mode", LudoMode.PASS_AND_PLAY.name)
            put("title", "3P Teams")
            put("difficulty", "master")
            put("teamMode", true)
            put("turnIndex", 0)
            put("dice", 3)
            put("hasRolled", true)
            put("sixes", 0)
            put("turnCount", 4)
            put("seats", JSONArray().apply {
                customCfg.seats.forEach { s ->
                    put(JSONObject().apply {
                        put("c", s.color.name)
                        put("n", s.name)
                        put("k", s.control.name)
                        put("a", s.avatar.id)
                        put("t", s.team)
                    })
                }
            })
            put("tokens", JSONArray().apply {
                listOf(
                    LudoToken(LudoColor.RED, 0, progress = 5),
                    LudoToken(LudoColor.RED, 1, progress = -1),
                    LudoToken(LudoColor.RED, 2, progress = -1),
                    LudoToken(LudoColor.RED, 3, progress = -1)
                ).forEach { t ->
                    put(JSONObject().apply {
                        put("c", t.color.name)
                        put("i", t.index)
                        put("p", t.progress)
                    })
                }
            })
        }
        val restored = vm.restoreFromRecovery(
            MatchRecoverySnapshot(GameKey.LUDO, "3P Teams", "Summary", payload.toString(), 1000L)
        )
        assertTrue(restored)
        assertTrue(vm.state.value.matchConfig.teamMode)
        assertEquals(setOf(0), vm.state.value.legalTokenIndices)
        assertEquals(AvatarIcon.CROWN, vm.state.value.currentSeat?.avatar)

        // Even with 1 legal token, human waits for manual selection and round-trips recovery cleanly
        val rebuilt = vm.buildRecoverySnapshot()
        assertNotNull(rebuilt)
        assertTrue(rebuilt!!.payloadJson.contains("\"teamMode\":true"))
    }

    @Test
    fun `carrom viewmodel skips disabled seats guards human turns and recovers custom setup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundFx = SoundFxManager().apply {
            soundEnabled = false
            hapticsEnabled = false
        }
        val vm = CarromViewModel()

        val custom3P = CarromMatchConfig.customPlayers(
            seats = listOf(
                CarromSeatConfig(1, "Karan", true, 1, CarromBaselineSide.BOTTOM, CarromControlType.HUMAN, AvatarIcon.CROWN, CarromSeatColor.EMERALD),
                CarromSeatConfig(2, "Bot East", false, 2, CarromBaselineSide.RIGHT, CarromControlType.AI, AvatarIcon.BOLT, CarromSeatColor.ROSE),
                CarromSeatConfig(3, "Inactive", false, 1, CarromBaselineSide.TOP, CarromControlType.DISABLED, AvatarIcon.STAR, CarromSeatColor.GOLD),
                CarromSeatConfig(4, "Maya", true, 2, CarromBaselineSide.LEFT, CarromControlType.HUMAN, AvatarIcon.TROPHY, CarromSeatColor.VIOLET)
            ),
            difficulty = AiDifficulty.MASTER
        )
        vm.startCustomGame(custom3P)
        assertEquals(3, vm.state.value.activeSeats.size)
        assertEquals("Karan", vm.state.value.activeSeat.name)
        assertTrue(vm.state.value.isHumanTurn)

        // AI trigger on HUMAN seat must do nothing
        vm.triggerAiTurnIfNeeded(soundFx) { _, _, _ -> }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(900))
        assertFalse("AI must never shoot for a human Carrom player", vm.state.value.isShooting)
        assertEquals(0, vm.state.value.turnCount)

        // Human can slide striker manually and shoot
        vm.setStrikerPos(340f)
        assertEquals(340f, vm.state.value.strikerPos, 0.01f)
        vm.fireStraightWithPower(500f, 500f, soundFx) { _, _, _ -> }
        assertEquals(1, vm.state.value.turnCount)

        // Recovery preserves 3-seat setup, avatars, and striker colors
        val snap = JSONObject(vm.state.value.let { st ->
            JSONObject().apply {
                put("mode", st.mode.name)
                put("title", st.matchConfig.title)
                put("diff", st.matchConfig.difficulty.id)
                put("seatIdx", 2)
                put("t1", 20)
                put("t2", 10)
                put("qo", 0)
                put("qp", 0)
                put("turns", 3)
                put("seats", JSONArray().apply {
                    st.matchConfig.seats.forEach { seat ->
                        put(JSONObject().apply {
                            put("s", seat.seatNumber)
                            put("n", seat.name)
                            put("h", seat.effectiveIsHuman)
                            put("ctrl", seat.control.name)
                            put("tm", seat.team)
                            put("sd", seat.side.name)
                            put("av", seat.avatar.id)
                            put("col", seat.seatColor.id)
                        })
                    }
                })
                put("pieces", JSONArray())
            }.toString()
        })
        val ok = vm.restoreFromRecovery(
            MatchRecoverySnapshot(GameKey.CARROM, "3P Custom", "Score", snap.toString(), 2000L)
        )
        assertTrue(ok)
        assertEquals(3, vm.state.value.activeSeats.size)
        assertEquals("Maya", vm.state.value.activeSeat.name)
        assertEquals(CarromSeatColor.VIOLET, vm.state.value.activeSeat.seatColor)
        assertEquals(AvatarIcon.TROPHY, vm.state.value.activeSeat.avatar)
    }

    @Test
    fun `ludo and carrom 3d player studio dialogs allow custom seat configuration`() {
        var confirmedLudo: LudoMatchConfig? = null
        composeTestRule.setContent {
            MaterialTheme {
                LudoCustomPlayersDialog(
                    initialConfig = LudoMatchConfig.manualPlayers(3),
                    settings = ArcadeSettings(),
                    onDismiss = {},
                    onConfirm = { confirmedLudo = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ludo_3d_player_showcase").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ludo_team_toggle").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("ludo_seat_ctrl_0").performClick()
        composeTestRule.onNodeWithTag("ludo_custom_start_button").performClick()
        composeTestRule.waitForIdle()
        val ludoRes = requireNotNull(confirmedLudo)
        assertTrue(ludoRes.teamMode)
        assertEquals(3, ludoRes.activeColors.size)
    }

    @Test
    fun `carrom 3d player studio dialog configures custom 3p match`() {
        var confirmedCarrom: CarromMatchConfig? = null
        composeTestRule.setContent {
            MaterialTheme {
                CarromSetupDialog(
                    initialConfig = CarromMatchConfig.fromMode(com.example.games.carrom.CarromMode.PASS_AND_PLAY),
                    settings = ArcadeSettings(),
                    onDismiss = {},
                    onConfirm = { confirmedCarrom = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("carrom_3d_player_showcase").assertIsDisplayed()
        composeTestRule.onNodeWithTag("carrom_count_3").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("carrom_seat_ctrl_2").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("carrom_start_custom_button").performClick()
        composeTestRule.waitForIdle()
        val carromRes = requireNotNull(confirmedCarrom)
        assertEquals(3, carromRes.activeSeats.size)
        assertEquals(CarromControlType.AI, carromRes.activeSeats[1].control)
    }

    @Test
    fun `camera controller supports continuous 360 orbit and shortest wraparound`() {
        val cam = com.example.engine3d.Camera3DController(com.example.engine3d.CameraPreset.CINEMATIC_3D)
        cam.setViewport(1080, 1920)
        repeat(4) { cam.orbitBy(100f, 0f) }
        repeat(40) { cam.stepAndUpdateMatrices(0.05f) }
        assertTrue("Expected continuous 360+ orbit, got yaw=${cam.yawDeg}", cam.yawDeg > 350f)

        val beforeYaw = cam.yawDeg
        cam.applyPreset(com.example.engine3d.CameraPreset.TOP_DOWN)
        repeat(40) { cam.stepAndUpdateMatrices(0.05f) }
        val delta = kotlin.math.abs(cam.yawDeg - beforeYaw)
        assertTrue("Expected shortest modular wraparound, delta=$delta", delta < 60f)
    }

    @Test
    fun `ludo and carrom manual player counts enforce pass and play while seat 0 ai executes turns`() {
        val soundFx = SoundFxManager().apply {
            soundEnabled = false
            hapticsEnabled = false
        }
        val ludoVm = LudoViewModel()
        for (count in 2..4) {
            ludoVm.startManualPlayers(count)
            assertEquals(count, ludoVm.state.value.activeColors.size)
            assertEquals(count, ludoVm.state.value.matchConfig.humanColors.size)
            assertTrue(ludoVm.state.value.isCurrentHuman)
            ludoVm.triggerAiTurnIfNeeded(soundFx) { _, _, _ -> }
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
            assertFalse("AI must never roll during ${count}P Manual", ludoVm.state.value.hasRolled)
        }

        // Now configure Seat 0 as AI in Ludo and confirm AI completes its turn without freezing
        val aiFirstLudo = LudoMatchConfig(
            title = "2P Bot Showcase",
            seats = listOf(
                LudoSeatConfig(LudoColor.RED, "Bot Ruby", LudoControlType.AI),
                LudoSeatConfig(LudoColor.GREEN, "Off", LudoControlType.OFF),
                LudoSeatConfig(LudoColor.YELLOW, "Aria", LudoControlType.HUMAN),
                LudoSeatConfig(LudoColor.BLUE, "Off", LudoControlType.OFF)
            )
        )
        ludoVm.startCustomGame(aiFirstLudo)
        assertFalse(ludoVm.state.value.isCurrentHuman)
        ludoVm.triggerAiTurnIfNeeded(soundFx) { _, _, _ -> }
        // Advance looper in increments so multi-stage delays (roll + move + turn handoff) resolve
        repeat(6) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        }
        assertTrue(
            "Expected Seat 0 Ludo AI turn to roll/advance, turnCount=${ludoVm.state.value.turnCount}, dice=${ludoVm.state.value.diceValue}",
            ludoVm.state.value.turnCount > 0 || ludoVm.state.value.hasRolled
        )

        // Carrom 2/3/4P Manual Pass & Play + Seat 0 AI check
        val carromVm = CarromViewModel()
        for (count in 2..4) {
            carromVm.startManualPlayers(count)
            assertEquals(count, carromVm.state.value.activeSeats.size)
            assertTrue(carromVm.state.value.activeSeats.all { it.effectiveIsHuman })
        }

        val aiFirstCarrom = CarromMatchConfig.customPlayers(
            seats = listOf(
                CarromSeatConfig(1, "Bot South", false, 1, CarromBaselineSide.BOTTOM, CarromControlType.AI),
                CarromSeatConfig(2, "Human North", true, 2, CarromBaselineSide.TOP, CarromControlType.HUMAN),
                CarromSeatConfig(3, "Off", false, 1, CarromBaselineSide.RIGHT, CarromControlType.DISABLED),
                CarromSeatConfig(4, "Off", false, 2, CarromBaselineSide.LEFT, CarromControlType.DISABLED)
            )
        )
        carromVm.startCustomGame(aiFirstCarrom)
        assertFalse(carromVm.state.value.isHumanTurn)
        carromVm.triggerAiTurnIfNeeded(soundFx) { _, _, _ -> }
        repeat(4) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        }
        assertTrue("Expected Seat 0 Carrom AI to execute a shot", carromVm.state.value.turnCount > 0)
    }

    @Test
    fun `hub shows pregame manual options and separate resume vs new game without overriding`() {
        var launched: com.example.ui.hub.GameLaunchOptions? = null
        val savedLudo = MatchRecoverySnapshot(
            gameKey = GameKey.LUDO,
            modeLabel = "4P Royal AI",
            summary = "Turn 7 • Ruby",
            payloadJson = "{}",
            savedAtMs = 99999L
        )
        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.hub.ArcadeHubScreen(
                    environmentMode = com.example.data.PlayEnvironmentMode.OFFLINE,
                    currentUserId = null,
                    settings = ArcadeSettings(),
                    profileState = com.example.data.UiState.Success(com.example.data.PlayerProfile(displayName = "Zara")),
                    statsState = com.example.data.UiState.Success(emptyMap()),
                    historyState = com.example.data.UiState.Success(emptyList()),
                    recoverySnapshots = mapOf(GameKey.LUDO to savedLudo),
                    dailyChallenge = com.example.data.DailyChallenge("2026-12-18", GameKey.BUBBLE, "Daily", "Desc", 500L, 12),
                    dailyCompletedToday = false,
                    leaderboardState = com.example.data.UiState.Success(emptyList()),
                    tournamentState = null,
                    statusMessage = null,
                    onClearStatusMessage = {},
                    onLaunchGame = { launched = it },
                    onDiscardRecovery = {},
                    onOpenOnlineArena = {},
                    onStartTournament = { _, _, _ -> },
                    onResetTournament = {},
                    onSavePreferences = { _, _, _, _, _, _ -> },
                    onUpdateSettings = {},
                    onGoOnlineSignIn = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Both New Game and Resume are distinct on Ludo card
        composeTestRule.onNodeWithTag("hub_games_list").performScrollToNode(hasTestTag("play_button_ludo"))
        composeTestRule.onNodeWithTag("play_button_ludo").assertIsDisplayed().performClick()
        var current = requireNotNull(launched)
        assertEquals(GameKey.LUDO, current.gameKey)
        assertFalse("New Game button must NOT force recovery", current.recover)

        composeTestRule.onNodeWithTag("hub_games_list").performScrollToNode(hasTestTag("resume_button_ludo"))
        composeTestRule.onNodeWithTag("resume_button_ludo").assertIsDisplayed().performClick()
        current = requireNotNull(launched)
        assertTrue("Resume button must request recovery", current.recover)

        // Manual 3P Ludo button on card before starting launches 3P Manual cleanly
        composeTestRule.onNodeWithTag("hub_games_list").performScrollToNode(hasTestTag("hub_ludo_manual_3p"))
        composeTestRule.onNodeWithTag("hub_ludo_manual_3p").assertIsDisplayed().performClick()
        current = requireNotNull(launched)
        assertEquals(3, current.manualPlayers)
        assertFalse(current.recover)

        // Carrom card also exposes 2P/3P/4P Manual & Players studio before starting
        composeTestRule.onNodeWithTag("hub_games_list").performScrollToNode(hasTestTag("hub_carrom_studio"))
        composeTestRule.onNodeWithTag("hub_carrom_manual_2p").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hub_carrom_manual_3p").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hub_carrom_manual_4p").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hub_carrom_studio").assertIsDisplayed().performClick()
        current = requireNotNull(launched)
        assertEquals(GameKey.CARROM, current.gameKey)
        assertTrue(current.openPlayerSetup)
        assertFalse(current.recover)
    }

    @Test
    fun `game top bar menu exposes new game resume restart settings and home`() {
        var newGameCalls = 0
        var resumeCalls = 0
        var restartCalls = 0
        var settingsCalls = 0
        var homeCalls = 0

        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.hub.GameTopBar(
                    title = "Ludo Royal 3D",
                    subtitle = "3P Manual",
                    accentColor = androidx.compose.ui.graphics.Color.Yellow,
                    onBack = { homeCalls++ },
                    onRestart = { restartCalls++ },
                    onNewGame = { newGameCalls++ },
                    canResume = true,
                    onResumeMatch = { resumeCalls++ },
                    onOpenSettings = { settingsCalls++ }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("game_menu_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("menu_new_game").assertIsDisplayed().performClick()
        assertEquals(1, newGameCalls)

        composeTestRule.onNodeWithTag("game_menu_button").performClick()
        composeTestRule.onNodeWithTag("menu_resume_match").assertIsDisplayed().performClick()
        assertEquals(1, resumeCalls)

        composeTestRule.onNodeWithTag("game_menu_button").performClick()
        composeTestRule.onNodeWithTag("menu_restart").assertIsDisplayed().performClick()
        assertEquals(1, restartCalls)

        composeTestRule.onNodeWithTag("game_menu_button").performClick()
        composeTestRule.onNodeWithTag("menu_settings").assertIsDisplayed().performClick()
        assertEquals(1, settingsCalls)

        composeTestRule.onNodeWithTag("game_menu_button").performClick()
        composeTestRule.onNodeWithTag("menu_home").assertIsDisplayed().performClick()
        assertEquals(1, homeCalls)
    }
}
