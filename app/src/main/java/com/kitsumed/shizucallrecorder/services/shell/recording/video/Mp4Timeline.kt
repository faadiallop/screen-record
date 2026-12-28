/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork (video call recording).
 */

package com.kitsumed.shizucallrecorder.services.shell.recording.video

import kotlin.math.abs

/**
 * Puts the video and audio samples of one MP4 on a single time axis.
 *
 * The axis is "active time": time since the video recording started, minus the time spent paused. This keeps
 * both tracks contiguous across pause/resume and keeps them in sync with each other.
 *
 * All values are in microseconds. [startUs] and every `nowUs` must come from the same monotonic clock.
 *
 * @param startUs The clock value at which the video recording started.
 * @param audioSampleRate The sample rate of the audio track, in Hz.
 * @param maxAudioDriftUs How far the audio sample clock may fall behind the real clock before it is moved forward.
 * @param maxAudioLeadUs How far the audio sample clock may run ahead of the real clock before blocks are dropped.
 * @param blocksBeforeAudioJump How many blocks in a row must be behind by more than [maxAudioDriftUs] before the audio
 *   sample clock is moved forward. Sound that was only held up arrives in a burst and catches up by itself.
 * @param blocksPerLeadCheck After this many blocks, sound that was late all along is caught up by dropping as much.
 * @param audioLeadInFrames The number of silent frames the caller wrote at time zero, before the first audio block.
 */
class Mp4Timeline(
    private val startUs: Long,
    private val audioSampleRate: Int,
    private val maxAudioDriftUs: Long = 200_000L,
    private val maxAudioLeadUs: Long = 100_000L,
    private val blocksBeforeAudioJump: Int = 1,
    private val blocksPerLeadCheck: Int = 50,
    audioLeadInFrames: Int = 0,
) {
    companion object {
        /** A first video timestamp further than this from the clock means the frames use another clock domain. */
        private const val CLOCK_MISMATCH_US = 500_000L
    }

    private var pausedTotalUs = 0L
    private var pauseStartUs: Long? = null

    private var videoClockOffsetUs: Long? = null
    private var lastVideoPtsUs = -1L

    /** The audio sample clock: [audioAnchorUs] plus the duration of [audioFramesSinceAnchor] frames. */
    private var audioAnchorUs = 0L
    private var audioFramesSinceAnchor = audioLeadInFrames.toLong()
    private var hasAudio = false
    private var blocksBehind = 0

    private var leastLeadUs = Long.MAX_VALUE
    private var blocksSinceLeadCheck = 0
    private var blocksToDrop = 0

    val isPaused: Boolean
        @Synchronized get() = pauseStartUs != null

    @Synchronized
    fun pause(nowUs: Long) {
        if (pauseStartUs == null) pauseStartUs = nowUs
    }

    @Synchronized
    fun resume(nowUs: Long) {
        val pausedAt = pauseStartUs ?: return
        pausedTotalUs += maxOf(0L, nowUs - pausedAt)
        pauseStartUs = null
    }

    /**
     * Returns the presentation time for a video frame, or null when the frame must be dropped
     * (recording paused, or the frame is not later than the previous one).
     *
     * @param rawUs The timestamp the encoder reported for the frame.
     * @param nowUs The current clock value.
     */
    @Synchronized
    fun videoPtsUs(rawUs: Long, nowUs: Long): Long? {
        if (pauseStartUs != null) return null

        // Frames are normally stamped with the same monotonic clock we use. If the first one is far away from it,
        // the producer uses another clock domain, so we measure the offset once and keep it.
        val offsetUs = videoClockOffsetUs ?: (if (abs(rawUs - nowUs) > CLOCK_MISMATCH_US) rawUs - nowUs else 0L).also { videoClockOffsetUs = it }

        val ptsUs = activeTimeUs(rawUs - offsetUs)
        if (ptsUs <= lastVideoPtsUs) return null

        lastVideoPtsUs = ptsUs
        return ptsUs
    }

    /**
     * Returns the presentation time for an audio block.
     *
     * Audio normally follows its own sample clock, which is what keeps it gap-free. When blocks were lost and the
     * sample clock falls more than [maxAudioDriftUs] behind the real clock, it is moved forward to the real clock.
     * It never moves backward. The first block always starts at the real clock, as nothing before it can be stretched.
     *
     * @param nowUs The clock value at which the block finished arriving.
     * @param frameCount The number of audio frames in the block.
     */
    @Synchronized
    fun audioPtsUs(nowUs: Long, frameCount: Int): Long {
        val blockDurationUs = frameCount * 1_000_000L / audioSampleRate
        val clockUs = activeTimeUs(nowUs) - blockDurationUs
        val sampleClockUs = sampleClockUs()
        blocksBehind = if (clockUs - sampleClockUs > maxAudioDriftUs) blocksBehind + 1 else 0
        val isFirstBlock = !hasAudio
        hasAudio = true

        val mustJump = if (isFirstBlock) clockUs > sampleClockUs else blocksBehind >= blocksBeforeAudioJump
        val ptsUs = if (mustJump) {
            blocksBehind = 0
            audioAnchorUs = clockUs
            audioFramesSinceAnchor = 0L
            clockUs
        } else {
            sampleClockUs
        }

        audioFramesSinceAnchor += frameCount
        return ptsUs
    }

    /**
     * Whether an audio block must be left out because the sound already runs too far behind the picture.
     *
     * This happens when blocks piled up somewhere and arrive in a burst. Keeping them all would delay every later
     * block for the rest of the recording. A smaller delay is dropped too once it proves lasting: the block that
     * arrived with the least delay shows how late the sound really is.
     *
     * Call this once for every block, before [audioPtsUs].
     *
     * @param nowUs The clock value at which the block finished arriving.
     * @param frameCount The number of audio frames in the block.
     */
    @Synchronized
    fun shouldDropAudio(nowUs: Long, frameCount: Int): Boolean {
        val blockDurationUs = frameCount * 1_000_000L / audioSampleRate
        val leadUs = sampleClockUs() - (activeTimeUs(nowUs) - blockDurationUs)
        if (leadUs > maxAudioLeadUs) return true
        if (blocksToDrop > 0) {
            blocksToDrop--
            return true
        }

        leastLeadUs = minOf(leastLeadUs, leadUs)
        if (++blocksSinceLeadCheck >= blocksPerLeadCheck) {
            blocksToDrop = (leastLeadUs.coerceAtLeast(0L) / blockDurationUs).toInt()
            leastLeadUs = Long.MAX_VALUE
            blocksSinceLeadCheck = 0
        }
        return false
    }

    private fun sampleClockUs(): Long = audioAnchorUs + audioFramesSinceAnchor * 1_000_000L / audioSampleRate

    private fun activeTimeUs(clockUs: Long): Long {
        val currentPauseUs = pauseStartUs?.let { maxOf(0L, clockUs - it) } ?: 0L
        return maxOf(0L, clockUs - startUs - pausedTotalUs - currentPauseUs)
    }
}
