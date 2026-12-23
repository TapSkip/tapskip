package io.github.tapskip.core.tap

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class DelayRangeTest {
    @Test
    fun `defaults to 400 to 1500 ms`() {
        assertEquals(DelayRange(400, 1_500), DelayRange.DEFAULT)
    }

    @ParameterizedTest
    @CsvSource("0, 0", "0, 5000", "5000, 5000", "1200, 1200")
    fun `accepts bounds from 0 to 5000 ms`(
        min: Long,
        max: Long,
    ) {
        DelayRange(min, max)
    }

    @ParameterizedTest
    @CsvSource("-1, 100", "0, 5001", "5001, 5001", "1500, 400")
    fun `rejects bounds out of range or inverted`(
        min: Long,
        max: Long,
    ) {
        assertThrows<IllegalArgumentException> { DelayRange(min, max) }
    }
}
