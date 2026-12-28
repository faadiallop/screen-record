package com.kitsumed.shizucallrecorder.services.shell.recording.capture

import java.nio.ByteBuffer

/**
 * FORK: holds the microphone PCM that arrives over a pipe until the capture loop asks for it.
 *
 * [read] never waits. The other capture of the plan already paces the loop in real time, so when the pipe is
 * late or dead the reader gets silence instead of stalling the whole recording.
 *
 * After running dry it waits for [cushionBytes] before delivering again, which hides small delays. Once more than
 * [capacityBytes] is waiting, the oldest sound is dropped so that the voice cannot drift behind the picture.
 *
 * Sound that piled up, for example while the recording was starting, would otherwise wait here for good, because it is
 * read as fast as it comes in. So after every [readsPerTrim] reads, whatever was never needed is dropped.
 */
class PcmJitterBuffer(
    private val cushionBytes: Int,
    capacityBytes: Int,
    private val readsPerTrim: Int = 50,
) {
    private val ring = ByteArray(capacityBytes)
    private var head = 0
    private var available = 0
    private var filling = true
    private var readsSinceTrim = 0
    private var leastWaiting = Int.MAX_VALUE

    init {
        require(cushionBytes in 1..capacityBytes) { "cushionBytes must be between 1 and capacityBytes" }
        require(capacityBytes % 2 == 0) { "capacityBytes must hold whole PCM16 samples" }
    }

    @Synchronized
    fun write(source: ByteArray, length: Int) {
        for (i in 0 until length) {
            ring[(head + available) % ring.size] = source[i]
            if (available < ring.size) available++ else head = (head + 1) % ring.size
        }
    }

    /**
     * Writes exactly [size] bytes at the position of [target]: sound if there is enough of it, otherwise silence.
     * @return true if the bytes are sound that was captured.
     */
    @Synchronized
    fun read(target: ByteBuffer, size: Int): Boolean {
        if (filling && available >= cushionBytes) filling = false
        if (filling || available < size) {
            filling = true
            restartTrimWindow()
            repeat(size) { target.put(0) }
            return false
        }
        repeat(size) {
            target.put(ring[head])
            head = (head + 1) % ring.size
        }
        available -= size
        trim()
        return true
    }

    private fun trim() {
        leastWaiting = minOf(leastWaiting, available)
        if (++readsSinceTrim < readsPerTrim) return

        val excess = (leastWaiting - cushionBytes).coerceAtLeast(0) / 2 * 2 // Whole PCM16 samples.
        head = (head + excess) % ring.size
        available -= excess
        restartTrimWindow()
    }

    private fun restartTrimWindow() {
        readsSinceTrim = 0
        leastWaiting = Int.MAX_VALUE
    }
}
