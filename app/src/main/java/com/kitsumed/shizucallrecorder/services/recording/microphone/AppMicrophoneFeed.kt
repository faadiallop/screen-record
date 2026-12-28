package com.kitsumed.shizucallrecorder.services.recording.microphone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor
import android.os.Process
import com.kitsumed.shizucallrecorder.data.recording.CapturePlan
import com.kitsumed.shizucallrecorder.data.recording.RecordingPlan
import com.kitsumed.shizucallrecorder.services.shell.recording.AudioConfig
import com.kitsumed.shizucallrecorder.services.shell.recording.video.AudioTapWriter
import com.kitsumed.shizucallrecorder.utils.AppLogger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * FORK: records the microphone in the app process and sends it to the recording engine in the shell process.
 *
 * Android silences the shell's own microphone capture as soon as another app starts using the microphone. The
 * exception in [MicrophoneAccessService] belongs to this app, not to the shell, so the app has to do the listening.
 */
class AppMicrophoneFeed private constructor(
    private val recorder: AudioRecord,
    private val readEnd: ParcelFileDescriptor,
    private val writer: AudioTapWriter,
) {
    @Volatile
    private var running = true

    private val captureThread = thread(name = "AppMicrophoneFeed", isDaemon = true) { captureLoop() }

    /** The [original] plan, with its microphone replaced by this feed. */
    fun applyTo(original: RecordingPlan): RecordingPlan =
        original.copy(primary = CapturePlan.MicrophonePipe(readEnd))

    /** Closes our copy of the read end once the shell has its own, so that writing fails if the shell dies. */
    fun onHandedOver() {
        runCatching { readEnd.close() }
    }

    fun stop() {
        running = false
        captureThread.join(STOP_TIMEOUT_MS)
        writer.close()
        onHandedOver()
    }

    private fun captureLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val block = ByteBuffer.allocateDirect(AudioConfig.BLOCK_SIZE_BYTES).order(ByteOrder.nativeOrder())
        var blocks = 0L
        var wasSilenced = false
        try {
            while (running) {
                block.clear()
                val count = recorder.read(block, AudioConfig.BLOCK_SIZE_BYTES)
                if (count < 0) {
                    AppLogger.e("The app's microphone capture failed with AudioRecord error $count.")
                    break
                }
                block.position(0)
                block.limit(count)
                writer.offer(block)

                if (blocks++ % SILENCED_CHECK_INTERVAL_BLOCKS == 0L) {
                    val isSilenced = recorder.activeRecordingConfiguration?.isClientSilenced == true
                    if (isSilenced != wasSilenced) AppLogger.w("The app's microphone was silenced by Android? --> $isSilenced")
                    wasSilenced = isSilenced
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 500L
        private const val SILENCED_CHECK_INTERVAL_BLOCKS = 1_000L / AudioConfig.BLOCK_DURATION_MS

        fun hasPermission(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        /** Whether the user has done both steps that let this app hear the microphone next to another app. */
        fun isReady(context: Context): Boolean = hasPermission(context) && MicrophoneAccessService.isTurnedOn(context)

        /**
         * Only a plan that records the microphone next to the playback can use the feed: the playback paces the
         * recording, and with any other source the user did not ask for the microphone.
         */
        fun canReplaceMicrophoneOf(plan: RecordingPlan): Boolean {
            val source = (plan.primary as? CapturePlan.AudioRecord)?.audioSource
            val isMicrophone = source == MediaRecorder.AudioSource.VOICE_COMMUNICATION ||
                source == MediaRecorder.AudioSource.VOICE_RECOGNITION
            return isMicrophone && plan.secondary == CapturePlan.AudioPlayback
        }

        /** Starts listening, or returns null when that isn't possible; the recording then uses its original plan. */
        fun startFor(context: Context, plan: RecordingPlan): AppMicrophoneFeed? {
            if (!canReplaceMicrophoneOf(plan)) return null
            if (!isReady(context)) {
                AppLogger.i("The app's own microphone capture is not set up. The shell records the microphone.")
                return null
            }
            var recorder: AudioRecord? = null
            return try {
                recorder = createRecorder(context)
                recorder.startRecording()
                check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "AudioRecord did not start" }
                val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
                AppLogger.i("The app process records the microphone for this session.")
                AppMicrophoneFeed(recorder, readEnd, AudioTapWriter.fromPipe(writeEnd, AudioConfig.BLOCK_SIZE_BYTES))
            } catch (e: Exception) {
                AppLogger.e("The app could not record the microphone. The shell records it instead.", e)
                recorder?.release()
                null
            }
        }

        @SuppressLint("MissingPermission") // Checked by isReady().
        private fun createRecorder(context: Context): AudioRecord {
            val minBufferSize = AudioRecord.getMinBufferSize(
                AudioConfig.SAMPLE_RATE, AudioConfig.CAPTURE_CHANNEL_CONFIG, AudioConfig.PCM_ENCODING
            )
            val builder = AudioRecord.Builder()
                // The one source an accessibility app may use whatever else is recording.
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                // Never take the microphone away from the app the user is talking in.
                .setPrivacySensitive(false)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioConfig.PCM_ENCODING)
                        .setSampleRate(AudioConfig.SAMPLE_RATE)
                        .setChannelMask(AudioConfig.CAPTURE_CHANNEL_CONFIG)
                        .build()
                )
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) builder.setContext(context)
            if (minBufferSize > 0) builder.setBufferSizeInBytes(8 * minBufferSize)
            return builder.build()
        }
    }
}
