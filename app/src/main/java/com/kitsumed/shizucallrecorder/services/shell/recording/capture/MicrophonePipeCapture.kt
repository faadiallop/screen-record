package com.kitsumed.shizucallrecorder.services.shell.recording.capture

import android.os.ParcelFileDescriptor
import com.kitsumed.shizucallrecorder.data.recording.CapturePlan
import com.kitsumed.shizucallrecorder.services.shell.recording.AudioConfig
import com.kitsumed.shizucallrecorder.utils.AppLogger
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.concurrent.thread

/**
 * FORK: [IAudioCapture] whose sound is recorded by the app process and arrives over a pipe.
 *
 * It must be paired with a second capture that blocks in real time, see [PcmJitterBuffer].
 */
class MicrophonePipeCapture(override val plan: CapturePlan.MicrophonePipe) : IAudioCapture<CapturePlan.MicrophonePipe> {

    private companion object {
        const val CUSHION_BLOCKS = 2 // 40 ms
        const val CAPACITY_BLOCKS = 15 // 300 ms
    }

    private val buffer = PcmJitterBuffer(
        cushionBytes = CUSHION_BLOCKS * AudioConfig.BLOCK_SIZE_BYTES,
        capacityBytes = CAPACITY_BLOCKS * AudioConfig.BLOCK_SIZE_BYTES,
    )

    @Volatile
    private var input: ParcelFileDescriptor.AutoCloseInputStream? = null

    override fun start() {
        val stream = ParcelFileDescriptor.AutoCloseInputStream(plan.readEnd)
        input = stream
        thread(name = "ShellRecordingEngine-MicrophonePipe", isDaemon = true) {
            val chunk = ByteArray(AudioConfig.BLOCK_SIZE_BYTES)
            try {
                while (input != null) {
                    val count = stream.read(chunk)
                    if (count < 0) break
                    buffer.write(chunk, count)
                }
                AppLogger.d("Microphone pipe ended.")
            } catch (e: IOException) {
                if (input != null) AppLogger.w("Microphone pipe failed. The microphone is silent from here on.", e)
            }
        }
    }

    override fun read(buffer: ByteBuffer, size: Int): Int {
        if (input == null) return -1
        this.buffer.read(buffer, size)
        return size
    }

    override fun stop() {
        val stream = input
        input = null
        stream?.close()
    }

    /** Only the app process, which owns the AudioRecord, can tell. It logs that itself. */
    override fun isCaptureSilenced(): Boolean = false
}
