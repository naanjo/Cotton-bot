package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.example.data.settings.SoundTone
import com.example.ui.eyes.EyeEmotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesizes soft, round, cartoon-like "홍홍홍고" humming sound effects (never uncanny speech),
 * gentle mechanical watch ticks, and soft rounded timer chimes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SoundEffectsEngine {
    private val hummingScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val effectScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var alarmJob: Job? = null

    /**
     * Plays a compact, synchronized "홍홍홍고" cadence starting right as a sentence appears,
     * staying strictly within a gentle 1-octave melodic range with smooth fade-in and fade-out.
     */
    fun playSentenceSyncChime(
        sentenceLength: Int,
        emotion: EyeEmotion,
        tone: SoundTone,
        volume: Float
    ) {
        if (volume <= 0.01f) return
        val effectiveVolume = (volume * 0.62f).coerceIn(0.03f, 0.75f)
        val base = emotionPitchWithinOctave(emotion) * tone.pitchMultiplier

        // Keep total cadence compact (~240ms to ~440ms) so sound finishes cleanly with the visual reveal
        val syllableCount = when {
            sentenceLength <= 10 -> 2
            sentenceLength <= 22 -> 3
            else -> 4
        }

        hummingScope.launch {
            for (step in 0 until syllableCount) {
                val isGo = step == syllableCount - 1
                val jitter = (Random.nextFloat() * 0.03f - 0.015f)
                val stepFactor = 1f + step * 0.025f
                val startHz = (base * (if (isGo) 1.07f else 0.94f) * stepFactor * (1f + jitter)).coerceIn(175f, 330f)
                val midHz = (base * (if (isGo) 1.03f else 1.01f) * stepFactor * (1f + jitter)).coerceIn(175f, 330f)
                val endHz = (base * (if (isGo) 0.95f else 0.98f) * stepFactor * (1f + jitter)).coerceIn(175f, 330f)
                val durMs = when (emotion) {
                    EyeEmotion.SLEEPY, EyeEmotion.SAD, EyeEmotion.BORED -> if (isGo) 105 else 88
                    EyeEmotion.SURPRISED, EyeEmotion.EXCITED, EyeEmotion.LAUGHING -> if (isGo) 82 else 68
                    else -> if (isGo) 92 else 76
                }
                playSoftChimeSyllable(startHz, midHz, endHz, durMs, effectiveVolume)
                if (!isGo) delay(22L)
            }
        }
    }

    /**
     * Plays a soft 4-syllable "홍-홍-홍-고" preview cadence.
     */
    fun playHongHongHongGoSample(tone: SoundTone, volume: Float) {
        playSentenceSyncChime(
            sentenceLength = 28,
            emotion = EyeEmotion.NEUTRAL,
            tone = tone,
            volume = volume
        )
    }

    private fun emotionPitchWithinOctave(emotion: EyeEmotion): Float {
        // Strictly within a gentle 1-octave band (196 Hz .. 262 Hz) — zero sudden leaps
        return when (emotion) {
            EyeEmotion.EXCITED, EyeEmotion.SURPRISED -> 256f
            EyeEmotion.LAUGHING, EyeEmotion.WINK -> 248f
            EyeEmotion.HAPPY, EyeEmotion.CURIOUS -> 240f
            EyeEmotion.PROUD, EyeEmotion.SHY -> 232f
            EyeEmotion.NEUTRAL, EyeEmotion.THINKING -> 220f
            EyeEmotion.WORRIED, EyeEmotion.SULKY -> 208f
            EyeEmotion.BORED, EyeEmotion.SAD -> 200f
            EyeEmotion.SLEEPY, EyeEmotion.ANGRY -> 196f
        }
    }

    fun playTimerTick(volume: Float) {
        if (volume <= 0.01f) return
        val effectiveVolume = (volume * 0.45f).coerceIn(0f, 0.8f)
        effectScope.launch {
            playMechanicalTick(effectiveVolume)
        }
    }

    fun startAlarmLoop(volume: Float) {
        stopAlarmLoop()
        val effectiveVolume = (volume * 0.65f).coerceIn(0.06f, 0.78f)
        alarmJob = effectScope.launch {
            while (isActive) {
                // Soft rounded marimba-like two-note chime (C5 -> E5 -> G5), never harsh
                playSoftTone(523.25f, 523.25f, 190, effectiveVolume)
                delay(90)
                playSoftTone(659.25f, 659.25f, 240, effectiveVolume)
                delay(180)
                playSoftTone(523.25f, 523.25f, 190, effectiveVolume)
                delay(90)
                playSoftTone(783.99f, 783.99f, 280, effectiveVolume)
                delay(1050)
            }
        }
    }

    fun stopAlarmLoop() {
        alarmJob?.cancel()
        alarmJob = null
    }

    private fun playSoftChimeSyllable(
        startHz: Float,
        midHz: Float,
        endHz: Float,
        durationMs: Int,
        volume: Float
    ) {
        val sampleRate = 22050
        val numSamples = (sampleRate * durationMs / 1000).coerceAtLeast(128)
        val buffer = ShortArray(numSamples)
        var phase = 0.0

        for (i in 0 until numSamples) {
            val t = i.toFloat() / numSamples.toFloat()
            val freq = if (t < 0.45f) {
                val u = t / 0.45f
                startHz + (midHz - startHz) * u
            } else {
                val u = (t - 0.45f) / 0.55f
                midHz + (endHz - midHz) * u
            }
            phase += 2.0 * PI * freq / sampleRate

            // Gentle cosine-eased fade-in and fade-out so syllables never pop or cut abruptly
            val attack = sin((t / 0.28f).coerceIn(0f, 1f) * (PI / 2.0)).toFloat()
            val release = sin(((1f - t) / 0.40f).coerceIn(0f, 1f) * (PI / 2.0)).toFloat()
            val envelope = attack * release

            // Simple, round cartoon-like tone (pure fundamental + whisper of soft 2nd harmonic)
            val wave = 0.90 * sin(phase) + 0.10 * sin(phase * 2.0)

            buffer[i] = (wave * envelope * volume * Short.MAX_VALUE * 0.42)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        writePcmAndPlay(sampleRate, buffer)
    }

    private fun playSoftTone(
        startHz: Float,
        endHz: Float,
        durationMs: Int,
        volume: Float
    ) {
        val sampleRate = 22050
        val numSamples = (sampleRate * durationMs / 1000).coerceAtLeast(64)
        val buffer = ShortArray(numSamples)
        var phase = 0.0

        for (i in 0 until numSamples) {
            val t = i.toFloat() / numSamples.toFloat()
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sampleRate

            val attack = sin((t / 0.22f).coerceIn(0f, 1f) * (PI / 2.0)).toFloat()
            val release = sin(((1f - t) / 0.55f).coerceIn(0f, 1f) * (PI / 2.0)).toFloat()
            val envelope = attack * release

            val wave = 0.88 * sin(phase) + 0.12 * sin(phase * 2.0)

            buffer[i] = (wave * envelope * volume * Short.MAX_VALUE * 0.36)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        writePcmAndPlay(sampleRate, buffer)
    }

    private fun playMechanicalTick(volume: Float) {
        val sampleRate = 22050
        val numSamples = sampleRate * 24 / 1000
        val buffer = ShortArray(numSamples)

        for (i in 0 until numSamples) {
            val t = i.toFloat() / sampleRate.toFloat()
            val decay = exp(-t * 210f)
            val clickWave = sin(2.0 * PI * 1800.0 * t) * 0.65 + sin(2.0 * PI * 2900.0 * t) * 0.35
            buffer[i] = (clickWave * decay * volume * Short.MAX_VALUE * 0.30)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        writePcmAndPlay(sampleRate, buffer)
    }

    private fun writePcmAndPlay(sampleRate: Int, samples: ShortArray) {
        try {
            val byteSize = samples.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((samples.size * 1000L / sampleRate) + 12L)
            track.stop()
            track.release()
        } catch (e: Exception) {
            Log.w("SoundEffects", "AudioTrack playback skipped: ${e.message}")
        }
    }
}
