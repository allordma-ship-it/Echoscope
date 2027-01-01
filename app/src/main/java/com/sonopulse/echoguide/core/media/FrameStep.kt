package com.sonopulse.echoguide.core.media

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Frame-by-frame stepping for clips with a constant frame rate (the bundled loops run at 10 to 51 fps),
 * so one tap always moves by exactly one frame.
 *
 * ExoPlayer positions are whole milliseconds and an exact seek shows the first frame AT OR AFTER the
 * position, whereas a loop paused during playback shows the last frame at or before it. Seeking to the
 * frame's start rounded down therefore lands on that frame.
 */
internal object FrameStep {
    /** Used when the clip does not report its frame rate. */
    const val DEFAULT_FPS = 30f

    /**
     * Seek position (ms) of the next / previous frame.
     *
     * @param afterSeek the current position was set by a seek (freeze, scrub, step), not by pausing playback.
     * @param durationMs clip length, ≤ 0 when unknown.
     */
    fun target(positionMs: Long, forward: Boolean, fps: Float, durationMs: Long, afterSeek: Boolean): Long {
        val frameMs = 1000.0 / (if (fps > 0f) fps else DEFAULT_FPS)
        val last = if (durationMs > 0) ((durationMs / frameMs).roundToInt() - 1).coerceAtLeast(0) else Int.MAX_VALUE - 1
        val current = (if (afterSeek) ceil(positionMs / frameMs - 1e-3) else floor((positionMs + 1) / frameMs)).toInt().coerceIn(0, last)
        val frame = (if (forward) current + 1 else current - 1).coerceIn(0, last)
        // The tolerance keeps whole-number starts (frame 3 at 10 fps = 300 ms) from rounding down to 299.
        return floor(frame * frameMs + 1e-6).toLong()
    }
}
