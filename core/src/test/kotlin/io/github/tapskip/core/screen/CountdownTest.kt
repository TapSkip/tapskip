package io.github.tapskip.core.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class CountdownTest {
    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "0:15 | 15000",
            "1:05 | 65000",
            "05:09 | 309000",
            "12:34 | 754000",
            "Ad · 0:15 | 15000",
            "Annonce 1 sur 2 · 0:07 | 7000",
            "0:30 then 0:05 | 5000",
            "Skip in 0:03. | 3000",
        ],
    )
    fun `reads the last m colon ss or mm colon ss`(
        text: String,
        expectedMs: Long,
    ) {
        assertEquals(expectedMs, Countdown.parseRemainingMs(text))
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["", "Ad", "0:5", "0:60", "123:45", "1:02:03", "10:00:00", "0:155", "1 : 05"],
    )
    fun `gives no value for anything else`(text: String) {
        assertNull(Countdown.parseRemainingMs(text))
    }
}
