package com.kitsumed.shizucallrecorder.services.shell.recording.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp4TimelineTest {

    private val start = 50_000_000L
    private fun ms(value: Long) = start + value * 1_000L
    private fun timeline() = Mp4Timeline(startUs = start, audioSampleRate = 16_000)

    /** 20 ms of audio at 16 kHz. */
    private val block = 320

    @Test
    fun videoFrameIsStampedRelativeToTheStart() {
        assertEquals(1_000_000L, timeline().videoPtsUs(rawUs = ms(1_000), nowUs = ms(1_010)))
    }

    @Test
    fun videoFramesAreDroppedWhilePausedAndContinueWithoutAGapAfterResume() {
        val timeline = timeline()
        assertEquals(500_000L, timeline.videoPtsUs(ms(500), ms(500)))

        timeline.pause(ms(1_000))
        assertNull(timeline.videoPtsUs(ms(1_500), ms(1_500)))

        timeline.resume(ms(3_000))
        assertEquals(1_500_000L, timeline.videoPtsUs(ms(3_500), ms(3_500)))
    }

    @Test
    fun aFrameStampedDuringThePauseIsDroppedEvenWhenSeenAfterResume() {
        val timeline = timeline()
        assertEquals(900_000L, timeline.videoPtsUs(ms(900), ms(900)))
        timeline.pause(ms(1_000))
        timeline.resume(ms(3_000))
        assertNull(timeline.videoPtsUs(ms(2_000), ms(3_001)))
    }

    @Test
    fun videoFrameThatIsNotLaterThanThePreviousOneIsDropped() {
        val timeline = timeline()
        assertEquals(100_000L, timeline.videoPtsUs(ms(100), ms(100)))
        assertNull(timeline.videoPtsUs(ms(100), ms(110)))
        assertNull(timeline.videoPtsUs(ms(90), ms(120)))
        assertEquals(133_000L, timeline.videoPtsUs(ms(133), ms(140)))
    }

    @Test
    fun videoTimestampsFromAnotherClockDomainAreCalibratedOnTheFirstFrame() {
        val timeline = timeline()
        val domainOffset = 10_000_000L
        assertEquals(40_000L, timeline.videoPtsUs(ms(40) + domainOffset, ms(40)))
        assertEquals(73_000L, timeline.videoPtsUs(ms(73) + domainOffset, ms(80)))
    }

    @Test
    fun audioBlocksArrivingOnTimeAreContiguous() {
        val timeline = timeline()
        assertEquals(0L, timeline.audioPtsUs(ms(20), block))
        assertEquals(20_000L, timeline.audioPtsUs(ms(40), block))
        assertEquals(40_000L, timeline.audioPtsUs(ms(60), block))
    }

    @Test
    fun audioJitterBelowTheDriftLimitDoesNotCreateGaps() {
        val timeline = timeline()
        assertEquals(0L, timeline.audioPtsUs(ms(20), block))
        assertEquals(20_000L, timeline.audioPtsUs(ms(190), block))
        assertEquals(40_000L, timeline.audioPtsUs(ms(191), block))
    }

    @Test
    fun audioJumpsForwardToTheClockAfterLostBlocksAndNeverGoesBackward() {
        val timeline = timeline()
        assertEquals(0L, timeline.audioPtsUs(ms(20), block))
        assertEquals(20_000L, timeline.audioPtsUs(ms(40), block))

        // One second of blocks was lost.
        val afterGap = timeline.audioPtsUs(ms(1_040), block)
        assertEquals(1_020_000L, afterGap)

        // A burst right after must keep increasing by one block each.
        val burst = timeline.audioPtsUs(ms(1_041), block)
        assertEquals(1_040_000L, burst)
        assertTrue(burst > afterGap)
    }

    @Test
    fun theFirstSoundStartsWhenItWasHeard() {
        val timeline = Mp4Timeline(startUs = start, audioSampleRate = 16_000, audioLeadInFrames = block)
        assertEquals(130_000L, timeline.audioPtsUs(ms(150), block))
        assertEquals(150_000L, timeline.audioPtsUs(ms(170), block))
    }

    @Test
    fun theFirstSoundNeverOverlapsTheSilenceBeforeIt() {
        val timeline = Mp4Timeline(startUs = start, audioSampleRate = 16_000, audioLeadInFrames = block)
        assertEquals(20_000L, timeline.audioPtsUs(ms(25), block))
    }

    @Test
    fun soundThatPiledUpDoesNotDelayTheRestOfTheRecording() {
        val timeline = timeline()
        // Two seconds of sound arrive at once, then the sound goes on in real time.
        val arrivals = List(100) { ms(20) } + (1..100L).map { ms(20 + it * 20) }

        var lastDelayUs = 0L
        for (nowUs in arrivals) {
            if (timeline.shouldDropAudio(nowUs, block)) continue
            lastDelayUs = timeline.audioPtsUs(nowUs, block) - (nowUs - start - 20_000L)
        }

        assertTrue("The sound is $lastDelayUs us late", lastDelayUs in 0L..100_000L)
    }

    @Test
    fun soundThatWasOnlyHeldUpIsKeptWithoutAGap() {
        val timeline = Mp4Timeline(startUs = start, audioSampleRate = 16_000, blocksBeforeAudioJump = 50)
        // Half a second is held up, arrives at once, and then the sound goes on in real time.
        val arrivals = (1..50L).map { ms(it * 20) } + List(25) { ms(1_500) } + (76..150L).map { ms(it * 20) }

        arrivals.forEachIndexed { index, nowUs ->
            assertEquals(false, timeline.shouldDropAudio(nowUs, block))
            assertEquals(index * 20_000L, timeline.audioPtsUs(nowUs, block))
        }
    }

    @Test
    fun soundThatIsReallyLostMovesTheRestForward() {
        val timeline = Mp4Timeline(startUs = start, audioSampleRate = 16_000, blocksBeforeAudioJump = 50)
        timeline.audioPtsUs(ms(20), block)

        // One second is lost, then the sound goes on in real time.
        var lastPtsUs = 0L
        for (i in 52..110L) lastPtsUs = timeline.audioPtsUs(ms(i * 20), block)

        assertEquals(109 * 20_000L, lastPtsUs)
    }

    @Test
    fun aSmallDelayThatLastsIsCaughtUp() {
        val timeline = timeline()
        // The first block is held up for 80 ms. Everything after it arrives on time.
        timeline.audioPtsUs(ms(100), block)

        var lastDelayUs = 0L
        for (i in 2..200L) {
            if (timeline.shouldDropAudio(ms(i * 20), block)) continue
            lastDelayUs = timeline.audioPtsUs(ms(i * 20), block) - (i - 1) * 20_000L
        }

        assertEquals(0L, lastDelayUs)
    }

    @Test
    fun aDelayThatComesAndGoesIsLeftAlone() {
        val timeline = timeline()
        for (i in 1..500L) {
            val nowUs = ms(i * 20 + if (i % 10 == 0L) 60 else 0)
            assertEquals(false, timeline.shouldDropAudio(nowUs, block))
            timeline.audioPtsUs(nowUs, block)
        }
    }

    @Test
    fun soundThatArrivesOnTimeIsKept() {
        val timeline = timeline()
        for (i in 1..500L) {
            assertEquals(false, timeline.shouldDropAudio(ms(i * 20), block))
            timeline.audioPtsUs(ms(i * 20), block)
        }
    }

    @Test
    fun audioStaysContiguousAcrossPauseAndResume() {
        val timeline = timeline()
        assertEquals(0L, timeline.audioPtsUs(ms(20), block))
        assertEquals(20_000L, timeline.audioPtsUs(ms(40), block))

        timeline.pause(ms(40))
        timeline.resume(ms(5_000))

        assertEquals(40_000L, timeline.audioPtsUs(ms(5_020), block))
    }

    @Test
    fun pauseAndResumeAreIdempotent() {
        val timeline = timeline()
        timeline.resume(ms(10))
        timeline.pause(ms(100))
        timeline.pause(ms(150))
        assertTrue(timeline.isPaused)
        timeline.resume(ms(200))
        timeline.resume(ms(900))
        // Only the 100 ms between the first pause and the first resume is excluded.
        assertEquals(900_000L, timeline.videoPtsUs(ms(1_000), ms(1_000)))
    }
}
