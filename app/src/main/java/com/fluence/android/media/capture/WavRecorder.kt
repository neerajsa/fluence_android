package com.fluence.android.media.capture

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

const val MAX_RECORDING_SECONDS = 30
private const val SAMPLE_RATE = 16_000
private const val BYTES_PER_SAMPLE = 2

data class WavClip(val bytes: ByteArray, val durationMs: Int)

internal fun encodeWav(samples: ShortArray, count: Int): WavClip {
    require(count in 1..minOf(samples.size, SAMPLE_RATE * MAX_RECORDING_SECONDS))
    val pcmSize = count * BYTES_PER_SAMPLE
    val data = ByteBuffer.allocate(44 + pcmSize).order(ByteOrder.LITTLE_ENDIAN)
    data.put("RIFF".encodeToByteArray()).putInt(36 + pcmSize)
    data.put("WAVEfmt ".encodeToByteArray()).putInt(16).putShort(1).putShort(1)
    data.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * BYTES_PER_SAMPLE)
    data.putShort(BYTES_PER_SAMPLE.toShort()).putShort(16)
    data.put("data".encodeToByteArray()).putInt(pcmSize)
    repeat(count) { data.putShort(samples[it]) }
    return WavClip(data.array(), (count * 1000L / SAMPLE_RATE).toInt().coerceAtLeast(1))
}

class WavRecorder {
    private val stopRequested = AtomicBoolean()
    fun stop() { stopRequested.set(true) }

    @SuppressLint("MissingPermission") // The practice screen requests permission before capture.
    suspend fun record(onElapsed: (Int) -> Unit): WavClip = withContext(Dispatchers.IO) {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val buffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, channel, format)
        if (buffer <= 0) throw IOException("This microphone does not support PCM recording.")
        val capacity = SAMPLE_RATE * MAX_RECORDING_SECONDS
        val samples = ShortArray(capacity)
        val source = AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, channel, format, buffer)
        var count = 0
        var shownSeconds = 0
        try {
            if (source.state != AudioRecord.STATE_INITIALIZED) throw IOException("Microphone unavailable.")
            source.startRecording()
            if (source.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw IOException("Could not start the microphone.")
            while (count < capacity && !stopRequested.get()) {
                ensureActive()
                val read = source.read(samples, count, minOf(SAMPLE_RATE / 50, capacity - count))
                if (read < 0) throw IOException("Microphone recording was interrupted.")
                count += read
                val seconds = count / SAMPLE_RATE
                if (seconds != shownSeconds) {
                    shownSeconds = seconds
                    onElapsed(seconds)
                }
            }
        } finally {
            try {
                if (source.recordingState == AudioRecord.RECORDSTATE_RECORDING) source.stop()
            } finally {
                source.release()
            }
        }
        if (count == 0) throw IOException("No audio captured. Try recording again.")
        encodeWav(samples, count)
    }
}
