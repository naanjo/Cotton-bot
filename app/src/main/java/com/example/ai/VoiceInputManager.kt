package com.example.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Handles microphone audio capture (16kHz 16-bit mono PCM -> WAV) with calibrated Voice Activity Detection.
 * Ignores static/ambient room noise so the assistant only responds to real intentional speech.
 */
class VoiceInputManager(private val context: Context) {

    private val micMutex = Mutex()

    @Volatile
    private var isRecordingActive = false

    @Volatile
    private var isContinuousLoopRequested = false

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isSpeechRecognizerAvailable(): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(context)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Optional continuous listening loop (only active when explicitly enabled in Settings).
     * Calibrates the ambient noise floor first and requires sustained high-energy speech
     * well above the room floor so ambient noise or emulator static never self-triggers.
     */
    suspend fun runContinuousListeningLoop(
        onSpeechStarted: () -> Unit,
        onSpeechCancelled: () -> Unit,
        onAmplitudeChanged: (Float) -> Unit,
        onUtteranceCaptured: suspend (ByteArray) -> Unit,
        onMicUnavailable: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (!hasRecordPermission()) {
            onMicUnavailable("마이크 권한이 없어 터치 대기 모드로 동작합니다.")
            return@withContext
        }

        isContinuousLoopRequested = true

        val capturedWav: ByteArray? = micMutex.withLock {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            } catch (e: SecurityException) {
                Log.e(TAG, "RECORD_AUDIO permission missing", e)
                onMicUnavailable("마이크 권한이 필요합니다.")
                return@withLock null
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize continuous AudioRecord", e)
                onMicUnavailable("마이크를 초기화하지 못해 터치로 대화 모드로 동작합니다.")
                return@withLock null
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                onMicUnavailable("마이크 장치를 열 수 없어 터치로 대화 모드로 동작합니다.")
                return@withLock null
            }

            val readBuf = ShortArray(1024)
            val preRollQueue = ArrayDeque<ByteArray>(8)
            var capturingSpeech = false
            var consecutiveSpeechFrames = 0
            var utteranceStartMs = 0L
            var lastVoiceMs = 0L
            var pcmOut = ByteArrayOutputStream()
            var resultWav: ByteArray? = null
            var noiseFloorRms = 400f
            var calibrationFrames = 0

            try {
                recorder.startRecording()

                while (currentCoroutineContext().isActive && isContinuousLoopRequested) {
                    val readCount = recorder.read(readBuf, 0, readBuf.size)
                    if (readCount <= 0) continue

                    val now = System.currentTimeMillis()
                    var sumSquares = 0.0
                    val byteBuf = ByteBuffer.allocate(readCount * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until readCount) {
                        val s = readBuf[i]
                        byteBuf.putShort(s)
                        sumSquares += (s * s).toDouble()
                    }
                    val frameBytes = byteBuf.array()
                    val rms = sqrt(sumSquares / readCount).toFloat()

                    // Calibrate first ~800ms of room noise before allowing triggers
                    if (calibrationFrames < 14) {
                        calibrationFrames++
                        noiseFloorRms = if (calibrationFrames == 1) rms else (noiseFloorRms * 0.7f + rms * 0.3f)
                        continue
                    }

                    val startThreshold = maxOf(2100f, noiseFloorRms * 4.0f)
                    val continueThreshold = maxOf(1100f, noiseFloorRms * 2.2f)

                    if (!capturingSpeech) {
                        if (rms < startThreshold) {
                            noiseFloorRms = noiseFloorRms * 0.96f + rms * 0.04f
                        }
                        if (preRollQueue.size >= 6) {
                            preRollQueue.removeFirst()
                        }
                        preRollQueue.addLast(frameBytes)

                        if (rms > startThreshold) {
                            consecutiveSpeechFrames++
                        } else {
                            consecutiveSpeechFrames = 0
                        }

                        if (consecutiveSpeechFrames >= 6) {
                            capturingSpeech = true
                            utteranceStartMs = now
                            lastVoiceMs = now
                            pcmOut = ByteArrayOutputStream()
                            while (preRollQueue.isNotEmpty()) {
                                pcmOut.write(preRollQueue.removeFirst())
                            }
                            onSpeechStarted()
                            onAmplitudeChanged((rms / 4000f).coerceIn(0f, 1f))
                        }
                    } else {
                        pcmOut.write(frameBytes)
                        onAmplitudeChanged((rms / 4000f).coerceIn(0f, 1f))

                        if (rms > continueThreshold) {
                            lastVoiceMs = now
                        }

                        val silenceElapsed = now - lastVoiceMs > 1_250L
                        val maxElapsed = now - utteranceStartMs > 10_000L
                        if (silenceElapsed || maxElapsed || !isContinuousLoopRequested) {
                            val pcmBytes = pcmOut.toByteArray()
                            capturingSpeech = false
                            consecutiveSpeechFrames = 0
                            onAmplitudeChanged(0f)

                            if (pcmBytes.size >= 16000) {
                                resultWav = wrapPcmAsWav(
                                    pcmData = pcmBytes,
                                    sampleRate = sampleRate,
                                    channels = 1,
                                    bitsPerSample = 16
                                )
                                isContinuousLoopRequested = false
                                break
                            } else {
                                onSpeechCancelled()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in continuous mic listening", e)
            } finally {
                onAmplitudeChanged(0f)
                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                recorder.release()
            }
            resultWav
        }

        if (capturedWav != null) {
            onUtteranceCaptured(capturedWav)
        }
    }

    fun stopContinuousListening() {
        isContinuousLoopRequested = false
    }

    /**
     * Captures a single utterance directly as 16kHz 16-bit mono WAV bytes using AudioRecord.
     * Used when user explicitly taps the screen or answers a follow-up prompt.
     */
    suspend fun captureVoiceAsWav(
        maxDurationMs: Long = 10_000L,
        silenceStopMs: Long = 1_350L,
        onAmplitudeChanged: (Float) -> Unit = {}
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (!hasRecordPermission()) return@withContext null

        stopContinuousListening()

        micMutex.withLock {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            } catch (e: SecurityException) {
                Log.e(TAG, "RECORD_AUDIO permission missing", e)
                return@withContext null
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize AudioRecord", e)
                return@withContext null
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return@withContext null
            }

            val pcmOut = ByteArrayOutputStream()
            val readBuf = ShortArray(1024)
            isRecordingActive = true
            var speechDetected = false
            var speechFrameCount = 0

            try {
                recorder.startRecording()
                val startTime = System.currentTimeMillis()
                var lastVoiceTime = startTime

                while (currentCoroutineContext().isActive && isRecordingActive) {
                    val now = System.currentTimeMillis()
                    if (now - startTime > maxDurationMs) break

                    val readCount = recorder.read(readBuf, 0, readBuf.size)
                    if (readCount > 0) {
                        var sumSquares = 0.0
                        val byteBuf = ByteBuffer.allocate(readCount * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until readCount) {
                            val s = readBuf[i]
                            byteBuf.putShort(s)
                            sumSquares += (s * s).toDouble()
                        }
                        pcmOut.write(byteBuf.array())

                        val rms = sqrt(sumSquares / readCount).toFloat()
                        onAmplitudeChanged((rms / 4000f).coerceIn(0f, 1f))

                        if (rms > 950f) {
                            speechFrameCount++
                            if (speechFrameCount >= 3) {
                                speechDetected = true
                            }
                            lastVoiceTime = now
                        } else if (speechDetected && (now - lastVoiceTime > silenceStopMs)) {
                            break
                        } else if (!speechDetected && (now - startTime > 4_800L)) {
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error capturing microphone audio", e)
            } finally {
                isRecordingActive = false
                onAmplitudeChanged(0f)
                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                recorder.release()
            }

            val pcmBytes = pcmOut.toByteArray()
            if (!speechDetected || pcmBytes.size < 9600) return@withContext null
            wrapPcmAsWav(pcmBytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        }
    }

    fun stopCapture() {
        isRecordingActive = false
        isContinuousLoopRequested = false
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val out = ByteArrayOutputStream(44 + pcmData.size)

        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }

        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        out.write("RIFF".toByteArray())
        writeIntLE(totalDataLen)
        out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray())
        writeIntLE(16)
        writeShortLE(1)
        writeShortLE(channels)
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(channels * bitsPerSample / 8)
        writeShortLE(bitsPerSample)
        out.write("data".toByteArray())
        writeIntLE(pcmData.size)
        out.write(pcmData)
        return out.toByteArray()
    }

    companion object {
        private const val TAG = "VoiceInputManager"
    }
}
