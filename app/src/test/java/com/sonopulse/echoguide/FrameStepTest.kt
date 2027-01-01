package com.sonopulse.echoguide

import com.sonopulse.echoguide.core.media.FrameStep
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameStepTest {

    /** Frame an exact seek to [ms] shows: the first one starting at or after it. */
    private fun shown(ms: Long, fps: Float) = ceil(ms * fps / 1000.0 - 1e-3).toInt()

    @Test
    fun everyTapMovesExactlyOneFrameAtEveryBundledFrameRate() {
        // fps to frame count of bundled clips: PSAX AV, IVC, pathology, PLAX
        listOf(10f to 21, 12.5f to 63, 25f to 21, 51f to 102).forEach { (fps, frames) ->
            val duration = (frames * 1000.0 / fps).toLong()
            var position = 0L
            for (k in 1 until frames) {
                position = FrameStep.target(position, true, fps, duration, afterSeek = true)
                assertEquals("$fps fps forward", k, shown(position, fps))
            }
            assertEquals("stays on the last frame", position, FrameStep.target(position, true, fps, duration, afterSeek = true))
            for (k in frames - 2 downTo 0) {
                position = FrameStep.target(position, false, fps, duration, afterSeek = true)
                assertEquals("$fps fps back", k, shown(position, fps))
            }
            assertEquals("stays on the first frame", 0L, FrameStep.target(0L, false, fps, duration, afterSeek = true))
        }
    }

    @Test
    fun pausedPlaybackStartsFromTheFrameOnScreen() {
        // 10 fps, paused at 250 ms: frame 2 (200 ms) is on screen
        assertEquals(300L, FrameStep.target(250L, true, 10f, 2100L, afterSeek = false))
        assertEquals(100L, FrameStep.target(250L, false, 10f, 2100L, afterSeek = false))
        // After a seek to 250 ms the player shows frame 3 (300 ms)
        assertEquals(400L, FrameStep.target(250L, true, 10f, 2100L, afterSeek = true))
        assertEquals(200L, FrameStep.target(250L, false, 10f, 2100L, afterSeek = true))
    }

    @Test
    fun unknownFrameRateOrDurationFallsBack() {
        assertEquals(33L, FrameStep.target(0L, true, 0f, 0L, afterSeek = true))
        assertEquals(33L, FrameStep.target(0L, true, -1f, -1L, afterSeek = true))
    }
}
