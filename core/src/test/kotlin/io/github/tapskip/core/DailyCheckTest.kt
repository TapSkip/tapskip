package io.github.tapskip.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DailyCheckTest {
    @Test
    fun `checks at once when there was no check`() {
        assertEquals(0, DailyCheck.nextDelayMs(null, NOW))
    }

    @Test
    fun `waits for the rest of the day after a check`() {
        val hour = 3_600_000L

        assertEquals(23 * hour, DailyCheck.nextDelayMs(NOW - hour, NOW))
        assertEquals(0, DailyCheck.nextDelayMs(NOW - 24 * hour, NOW))
        assertEquals(0, DailyCheck.nextDelayMs(NOW - 48 * hour, NOW))
    }

    @Test
    fun `waits a day at most when the clock was set back`() {
        val delay = DailyCheck.nextDelayMs(NOW * 2, NOW)

        assertEquals(DailyCheck.INTERVAL_MS, delay)
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
