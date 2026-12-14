package io.github.tapskip.core.tap

import io.github.tapskip.core.screen.Rect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.random.Random

class TapRandomizerTest {
    // Delay

    @Test
    fun `gives the only value of a single-value range without drawing`() {
        val randomizer = TapRandomizer(ScriptedRandom())

        assertEquals(1_200L, randomizer.delayMs(DelayRange(1_200, 1_200)))
    }

    @Test
    fun `uses the second smallest of six uniform draws`() {
        val randomizer = TapRandomizer(ScriptedRandom(0.9, 0.1, 0.5, 0.3, 0.7, 0.2))

        // Second smallest: 0.2, so 400 + 1100 × 0.2.
        assertEquals(620L, randomizer.delayMs(DelayRange.DEFAULT))
    }

    @Test
    fun `reaches the bounds of the range at the extreme draws`() {
        val low = TapRandomizer(ScriptedRandom(*DoubleArray(6) { 0.0 }))
        val high = TapRandomizer(ScriptedRandom(*DoubleArray(6) { ALMOST_ONE }))

        assertEquals(400L, low.delayMs(DelayRange.DEFAULT))
        assertEquals(1_500L, high.delayMs(DelayRange.DEFAULT))
    }

    @Test
    fun `stays within the range`() {
        val randomizer = TapRandomizer(Random(1))
        val range = DelayRange(250, 3_000)

        repeat(SAMPLES) {
            assertTrue(randomizer.delayMs(range) in 250..3_000)
        }
    }

    @Test
    fun `follows a Beta(2, 5) distribution over the range`() {
        val randomizer = TapRandomizer(Random(2))
        val range = DelayRange(0, 5_000)
        val fractions = List(SAMPLES) { randomizer.delayMs(range) / 5_000.0 }

        // Mean of Beta(2, 5): 2/7.
        assertEquals(2.0 / 7, fractions.average(), 0.005)
        // P(X < 0.5) for Beta(2, 5): 57/64.
        assertEquals(57.0 / 64, fractions.count { it < 0.5 }.toDouble() / SAMPLES, 0.005)
        // Mode at 0.2: the most frequent tenth is one of the two around it.
        val tenths = fractions.groupingBy { (it * 10).toInt().coerceAtMost(9) }.eachCount()
        assertTrue(tenths.maxBy { it.value }.key in 1..2, "$tenths")
    }

    @Test
    fun `gives a mean near 0_71 s with the default range`() {
        val randomizer = TapRandomizer(Random(3))

        val mean = List(SAMPLES) { randomizer.delayMs(DelayRange.DEFAULT) }.average()

        assertEquals(714.0, mean, 5.0)
    }

    // Gesture

    @ParameterizedTest
    @CsvSource("0, 0, 7, 100", "0, 0, 100, 7", "10, 10, 10, 10", "50, 50, 10, 10")
    fun `clicks buttons smaller than 8 px on a side`(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        assertEquals(
            TapAction.Click,
            TapRandomizer(ScriptedRandom()).tap(Rect(left, top, right, bottom)),
        )
    }

    @Test
    fun `uses a gesture from 8 px on a side`() {
        val action = TapRandomizer(Random(4)).tap(Rect(0, 0, 8, 8))

        assertTrue(action is TapAction.Gesture, "$action")
    }

    @Test
    fun `maps the draws to the central quarter of the button`() {
        val bounds = Rect(100, 200, 300, 280)

        val center =
            TapRandomizer(
                ScriptedRandom(0.5, 0.5, 0.5, 0.5, longs = listOf(80L)),
            ).tap(bounds)
        val corner =
            TapRandomizer(
                ScriptedRandom(0.0, 0.0, 0.0, 0.0, longs = listOf(40L)),
            ).tap(bounds)

        assertEquals(TapAction.Gesture(x = 200f, y = 240f, durationMs = 80), center)
        // Shrunk by 25 % of the width (50 px) and of the height (20 px) on each side.
        assertEquals(TapAction.Gesture(x = 150f, y = 220f, durationMs = 40), corner)
    }

    @Test
    fun `never touches outside the central quarter, and favors its center`() {
        val randomizer = TapRandomizer(Random(5))
        val bounds = Rect(100, 200, 300, 280)
        val gestures = List(SAMPLES) { randomizer.tap(bounds) as TapAction.Gesture }

        assertTrue(gestures.all { it.x in 150f..250f && it.y in 220f..260f })
        // Mean of two uniform draws: 75 % fall in the middle half, against 50 % for one draw.
        val middle = gestures.count { it.x in 175f..225f }.toDouble() / SAMPLES
        assertEquals(0.75, middle, 0.01)
        assertEquals(200.0, gestures.map { it.x.toDouble() }.average(), 0.5)
        assertEquals(240.0, gestures.map { it.y.toDouble() }.average(), 0.5)
    }

    @Test
    fun `holds the gesture 40 to 120 ms, each duration being possible`() {
        val randomizer = TapRandomizer(Random(6))

        val durations = List(SAMPLES) { (randomizer.tap(BUTTON) as TapAction.Gesture).durationMs }

        assertEquals((40L..120L).toSet(), durations.toSet())
    }

    /** Returns the given values in order, and fails on any draw it was not given. */
    private class ScriptedRandom(
        vararg doubles: Double,
        longs: List<Long> = emptyList(),
    ) : Random() {
        private val doubles = ArrayDeque(doubles.toList())
        private val longs = ArrayDeque(longs)

        override fun nextBits(bitCount: Int): Int = error("Unexpected draw")

        override fun nextDouble(): Double = doubles.removeFirst()

        override fun nextLong(
            from: Long,
            until: Long,
        ): Long {
            val value = longs.removeFirst()
            check(value in from until until) { "$value is not in [$from, $until)" }
            return value
        }
    }

    private companion object {
        const val SAMPLES = 100_000
        const val ALMOST_ONE = 0.999_999_999
        val BUTTON = Rect(800, 1_500, 1_040, 1_620)
    }
}
