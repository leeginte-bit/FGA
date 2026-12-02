package io.github.fate_grand_automata.scripts.modules.smart

import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test

/**
 * The segment brightness values here were measured on the reference screenshots in
 * docs/reference-images (720p grayscale, 38 segments of the gauge).
 */
class NpGaugeTest {
    private fun gauge(vararg filled: Int, empty: Int = 16): List<Double> =
        (filled.toList() + List(38 - filled.size) { empty }).map { it.toDouble() }

    @Test
    fun `NA screenshot at 70 percent`() {
        val segments = gauge(
            81, 86, 92, 97, 98, 99, 100, 102, 103, 104, 104, 103, 101, 101, 100, 99, 98, 98,
            97, 97, 97, 97, 97, 92, 86, 80, 49
        )

        assertThat(NpGauge.percent(segments)).isBetween(67, 73)
    }

    @Test
    fun `KR screenshot at 50 percent`() {
        val segments = gauge(
            84, 92, 100, 102, 105, 106, 107, 109, 109, 109, 109, 108, 107, 105, 103, 101, 97, 89, 73,
            empty = 14
        )

        assertThat(NpGauge.percent(segments)).isBetween(47, 53)
    }

    @Test
    fun `NA screenshot at 20 percent`() {
        val segments = gauge(93, 99, 103, 101, 99, 98, 92, 48, empty = 17)

        assertThat(NpGauge.percent(segments)).isBetween(17, 23)
    }

    @Test
    fun `JP screenshot at 0 percent`() {
        val segments = gauge(empty = 2)

        assertThat(NpGauge.percent(segments)).isEqualTo(0)
    }

    @Test
    fun `NA screenshot at 110 percent reads as ready`() {
        val segments = gauge(
            163, 166, 168, 167, 154, 105, 98, 99, 100, 100, 101, 102, 103, 104, 104, 103, 103, 102,
            101, 100, 100, 99, 99, 98, 98, 98, 97, 97, 97, 97, 96, 96, 96, 93, 88, 84, 79, 66
        )

        val percent = NpGauge.percent(segments)

        assertThat(percent).isEqualTo(100)
        assertThat(NpGauge.isReady(percent)).isTrue()
    }

    @Test
    fun `an almost full gauge is not ready`() {
        val segments = gauge(*IntArray(37) { 100 })

        assertThat(NpGauge.isReady(NpGauge.percent(segments))).isFalse()
    }

    @Test
    fun `a bright spot after an empty part does not count`() {
        // e.g. the bright right end cap, or text over the gauge
        val segments = gauge(100, 100, 100).toMutableList().also { it[30] = 120.0 }

        assertThat(NpGauge.percent(segments)).isEqualTo(3 * 100 / 38)
    }
}
