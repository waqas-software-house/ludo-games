package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AchievementId
import com.example.data.AiDifficulty
import com.example.data.ArcadeSettings
import com.example.data.BoardTheme
import com.example.data.GameKey
import com.example.data.GraphicsQuality
import com.example.data.LocalArcadeStore
import com.example.data.MatchOutcome
import com.example.data.MatchRecoverySnapshot
import com.example.data.TargetFps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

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
}
