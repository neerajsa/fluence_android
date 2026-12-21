package com.fluence.android.media.capture

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class WavRecorderTest {
    @Test fun encodesPcmWaveAtThirtySecondCap() {
        val samples = ShortArray(30 * 16_000).apply { this[0] = -32768; this[lastIndex] = 32767 }
        val clip = encodeWav(samples, samples.size)
        val data = ByteBuffer.wrap(clip.bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(30_000, clip.durationMs)
        assertEquals("RIFF", clip.bytes.decodeToString(0, 4))
        assertEquals(clip.bytes.size - 8, data.getInt(4))
        assertEquals("WAVE", clip.bytes.decodeToString(8, 12))
        assertEquals(1, data.getShort(22).toInt())
        assertEquals(16_000, data.getInt(24))
        assertEquals(16, data.getShort(34).toInt())
        assertEquals(samples.size * 2, data.getInt(40))
        assertEquals(samples.first(), data.getShort(44))
        assertEquals(samples.last(), data.getShort(clip.bytes.size - 2))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSamplesBeyondThirtySeconds() {
        val samples = ShortArray(30 * 16_000 + 1)
        encodeWav(samples, samples.size)
    }
}
