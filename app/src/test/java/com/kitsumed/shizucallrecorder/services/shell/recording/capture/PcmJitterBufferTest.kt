package com.kitsumed.shizucallrecorder.services.shell.recording.capture

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class PcmJitterBufferTest {
    private val buffer = PcmJitterBuffer(cushionBytes = 4, capacityBytes = 8)

    private fun write(vararg bytes: Byte) = buffer.write(bytes, bytes.size)

    /** Reads two bytes over old content, so that a skipped write would show. */
    private fun read(): Pair<Boolean, ByteArray> {
        val target = ByteBuffer.wrap(byteArrayOf(99, 99))
        val isSound = buffer.read(target, 2)
        return isSound to target.array()
    }

    @Test
    fun givesSilenceUntilTheCushionIsFull() {
        write(1, 2)
        val (isSound, bytes) = read()

        assertFalse(isSound)
        assertArrayEquals(byteArrayOf(0, 0), bytes)
    }

    @Test
    fun givesTheSoundInOrderOnceTheCushionIsFull() {
        write(1, 2, 3, 4)

        assertArrayEquals(byteArrayOf(1, 2), read().second)
        assertArrayEquals(byteArrayOf(3, 4), read().second)
    }

    @Test
    fun aDeadPipeGivesSilenceInsteadOfBlocking() {
        write(1, 2, 3, 4)
        repeat(2) { read() }

        val (isSound, bytes) = read()
        assertFalse(isSound)
        assertArrayEquals(byteArrayOf(0, 0), bytes)
    }

    @Test
    fun dropsTheOldestSoundWhenTheReaderFallsBehind() {
        write(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)

        val (isSound, bytes) = read()
        assertTrue(isSound)
        assertArrayEquals(byteArrayOf(3, 4), bytes)
    }
}
