package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

data class MicTelemetry(
    val active: Boolean = false,
    val level: Float = 0f,
    val spectrum: List<Float> = List(14) { 0.08f },
)

class AudioCaptureManager {
    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private val _telemetry = MutableStateFlow(MicTelemetry())
    val telemetry: StateFlow<MicTelemetry> = _telemetry.asStateFlow()

    private val bufferLock = Any()
    @Volatile
    private var recordingFlag = false
    private var pcmBuffer = ByteArrayOutputStream()
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    suspend fun captureLoop(
        maxDurationMs: Long = 12_000L,
        autoStopOnSilence: Boolean = false,
        onAutoSilenceStop: () -> Unit = {},
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
            return@withContext Result.failure(IllegalStateException("Microphone is unavailable on this device."))
        }
        val bufferSize = maxOf(minBuf * 2, 4096)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create AudioRecord", e)
            return@withContext Result.failure(e)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext Result.failure(IllegalStateException("Unable to initialize microphone recorder."))
        }

        synchronized(bufferLock) {
            pcmBuffer = ByteArrayOutputStream()
        }
        audioRecord = recorder
        recordingFlag = true
        _telemetry.value = MicTelemetry(active = true, level = 0.08f)

        val shortChunk = ShortArray(512)
        val startedAt = System.currentTimeMillis()
        var lastSpeechAt = startedAt
        var heardSpeech = false

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive && recordingFlag) {
                val read = recorder.read(shortChunk, 0, shortChunk.size)
                if (read > 0) {
                    var sumSq = 0.0
                    synchronized(bufferLock) {
                        for (i in 0 until read) {
                            val s = shortChunk[i]
                            pcmBuffer.write(s.toInt() and 0xFF)
                            pcmBuffer.write((s.toInt() ushr 8) and 0xFF)
                            val norm = s / 32768.0
                            sumSq += norm * norm
                        }
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val level = (rms * 5.2f).coerceIn(0f, 1f)
                    val spectrum = buildBandSpectrum(shortChunk, read, level)
                    _telemetry.value = MicTelemetry(active = true, level = level, spectrum = spectrum)

                    val now = System.currentTimeMillis()
                    if (level > 0.14f) {
                        heardSpeech = true
                        lastSpeechAt = now
                    }
                    if (autoStopOnSilence && heardSpeech && now - lastSpeechAt > 1600L) {
                        recordingFlag = false
                        onAutoSilenceStop()
                        break
                    }
                    if (now - startedAt >= maxDurationMs) {
                        recordingFlag = false
                        onAutoSilenceStop()
                        break
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Audio capture error", e)
            Result.failure(e)
        } finally {
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            } catch (_: Exception) {
            }
            recorder.release()
            audioRecord = null
            recordingFlag = false
            _telemetry.value = MicTelemetry(active = false, level = 0f)
        }
    }

    fun stopAndBuildWav(): ByteArray {
        recordingFlag = false
        val pcm = synchronized(bufferLock) {
            val bytes = pcmBuffer.toByteArray()
            pcmBuffer.reset()
            bytes
        }
        if (pcm.size < 3200) return ByteArray(0) // Less than ~0.1s
        return pcmToWav(pcm, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
    }

    fun cancelRecording(job: Job?) {
        recordingFlag = false
        job?.cancel()
        synchronized(bufferLock) {
            pcmBuffer.reset()
        }
        _telemetry.value = MicTelemetry(active = false, level = 0f)
    }

    private fun buildBandSpectrum(samples: ShortArray, count: Int, level: Float): List<Float> {
        val bands = 14
        val slice = maxOf(1, count / bands)
        return List(bands) { b ->
            val start = b * slice
            val end = min(count, start + slice)
            var peak = 0f
            for (i in start until end) {
                val amp = abs(samples[i] / 32768f)
                if (amp > peak) peak = amp
            }
            val weight = 1f - abs((b - (bands - 1) / 2f) / (bands / 1.4f)) * 0.35f
            ((peak * 3.8f + level * 0.4f) * weight).coerceIn(0.06f, 1f)
        }
    }

    private fun pcmToWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcm.size + 36
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen)
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1) // PCM format
        writeShortLE(header, 22, channels.toShort())
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, blockAlign.toShort())
        writeShortLE(header, 34, bitsPerSample.toShort())
        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, pcm.size)

        return ByteArray(header.size + pcm.size).also { out ->
            System.arraycopy(header, 0, out, 0, header.size)
            System.arraycopy(pcm, 0, out, header.size, pcm.size)
        }
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, value: Short) {
        buf[offset] = (value.toInt() and 0xFF).toByte()
        buf[offset + 1] = ((value.toInt() ushr 8) and 0xFF).toByte()
    }

    private companion object {
        const val TAG = "AudioCapture"
    }
}
