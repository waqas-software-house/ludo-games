package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundFxManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    fun triggerHaptic(haptics: HapticFeedback, heavy: Boolean = false) {
        if (!hapticsEnabled) return
        haptics.performHapticFeedback(
            if (heavy) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
        )
    }

    fun playDiceRoll() = playToneSequence(listOf(320f to 45, 440f to 45, 560f to 55))
    fun playMoveTick() = playToneSequence(listOf(620f to 40))
    fun playCapture() = playToneSequence(listOf(520f to 55, 780f to 90))
    fun playPop(combo: Int = 1) {
        val base = (480f + (combo.coerceAtMost(8) * 65f))
        playToneSequence(listOf(base to 50, base * 1.25f to 65))
    }
    fun playPowerUp() = playToneSequence(listOf(440f to 45, 660f to 50, 880f to 75, 1175f to 100))
    fun playStrike() = playToneSequence(listOf(220f to 55, 160f to 45))
    fun playPocket() = playToneSequence(listOf(540f to 50, 720f to 75, 960f to 95))
    fun playBallDrop() = playToneSequence(listOf(420f to 35, 560f to 55))
    fun playMerge(power: Int) {
        val freq = (300f + power.coerceAtMost(10) * 55f)
        playToneSequence(listOf(freq to 45, freq * 1.2f to 55))
    }
    fun playAchievement() = playToneSequence(listOf(587f to 65, 740f to 65, 880f to 75, 1175f to 140))
    fun playWin() = playToneSequence(listOf(523f to 80, 659f to 80, 784f to 95, 1046f to 160))

    private fun playToneSequence(notes: List<Pair<Float, Int>>) {
        if (!soundEnabled) return
        scope.launch {
            runCatching {
                val sampleRate = 22050
                val totalSamples = notes.sumOf { (sampleRate * it.second) / 1000 }
                if (totalSamples <= 0) return@runCatching
                val pcm = ShortArray(totalSamples)
                var offset = 0
                for ((freq, durationMs) in notes) {
                    val count = (sampleRate * durationMs) / 1000
                    for (i in 0 until count) {
                        val t = i.toDouble() / sampleRate
                        val env = exp(-i.toDouble() / (count * 0.45))
                        val sample = sin(2.0 * PI * freq * t) * env * 0.25
                        pcm[offset + i] = (sample * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    }
                    offset += count
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                kotlinx.coroutines.delay(notes.sumOf { it.second.toLong() } + 50L)
                track.stop()
                track.release()
            }
        }
    }
}

val LocalSoundFx = staticCompositionLocalOf { SoundFxManager() }
