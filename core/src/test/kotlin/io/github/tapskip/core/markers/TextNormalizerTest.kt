package io.github.tapskip.core.markers

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TextNormalizerTest {
    @Test
    fun `composes characters to NFC`() {
        // "e" followed by a combining acute accent.
        assertEquals("\u00e9", TextNormalizer.normalize("e\u0301"))
    }

    @Test
    fun `replaces non-breaking spaces with spaces`() {
        assertEquals(
            "ignorer l'annonce : 5 s",
            TextNormalizer.normalize("Ignorer\u00A0l'annonce\u202F:\u20075\u00A0s"),
        )
    }

    @Test
    fun `trims leading and trailing spaces, including non-breaking ones`() {
        assertEquals("skip", TextNormalizer.normalize(" \u00A0 Skip\t\u202F"))
    }

    @Test
    fun `lowercases without depending on the default locale`() {
        // With a Turkish default locale, "I" would become a dotless "ı".
        assertEquals("skip ad", TextNormalizer.normalize("SKIP AD"))
        assertEquals("i", TextNormalizer.normalize("I"))
    }

    @Test
    fun `keeps inner spaces`() {
        assertEquals("skip  ad", TextNormalizer.normalize("Skip  Ad"))
    }
}
