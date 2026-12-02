package io.github.fate_grand_automata.scripts.modules.smart

/**
 * Turns the brightness of the NP gauge's segments into an NP percentage.
 *
 * The filled part of the gauge is bright (orange below 100%, lighter colors above), the empty
 * part is nearly black. The gauge fills from the left, so the NP is the length of the bright run
 * that starts at the left edge.
 */
object NpGauge {
    /**
     * Segments brighter than this count as filled. Measured filled segments are 66 and up,
     * empty ones 25 and below.
     */
    const val FILLED_BRIGHTNESS = 45.0

    /** A gauge at this percentage or above can use its NP. */
    const val READY_PERCENT = 100

    /**
     * The NP percentage shown by a gauge whose segments, from left to right, have the given
     * brightness. Gauges above 100% are full, so they read as 100.
     */
    fun percent(segmentBrightness: List<Double>): Int {
        if (segmentBrightness.isEmpty()) {
            return 0
        }

        val filled = segmentBrightness
            .takeWhile { it > FILLED_BRIGHTNESS }
            .size

        return filled * 100 / segmentBrightness.size
    }

    fun isReady(percent: Int) = percent >= READY_PERCENT
}
