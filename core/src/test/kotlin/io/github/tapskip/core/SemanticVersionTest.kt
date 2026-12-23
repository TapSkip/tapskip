package io.github.tapskip.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class SemanticVersionTest {
    @Test
    fun `parse reads the three components`() {
        assertEquals(SemanticVersion(1, 2, 3), SemanticVersion.parse("1.2.3"))
        assertEquals(SemanticVersion(0, 0, 0), SemanticVersion.parse("0.0.0"))
        assertEquals(SemanticVersion(10, 20, 30), SemanticVersion.parse("10.20.30"))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "1", "1.2", "1.2.3.4", "01.2.3", "1.02.3", "1.2.03", " 1.2.3", "1.2.3 ",
            "1.2.3-beta", "1.2.3+build", "v1.2.3", "a.b.c", "-1.2.3", "1.2.99999999999",
        ],
    )
    fun `parse rejects anything but X dot Y dot Z`(text: String) {
        assertNull(SemanticVersion.parse(text))
    }

    @Test
    fun `parseTag accepts only the vX dot Y dot Z format`() {
        assertEquals(SemanticVersion(1, 2, 3), SemanticVersion.parseTag("v1.2.3"))
        assertNull(SemanticVersion.parseTag("1.2.3"))
        assertNull(SemanticVersion.parseTag("V1.2.3"))
        assertNull(SemanticVersion.parseTag("v1.2.3-rc1"))
        assertNull(SemanticVersion.parseTag("release-1.2.3"))
    }

    @Test
    fun `versions compare numerically component by component`() {
        val ordered =
            listOf("0.9.9", "1.0.0", "1.0.1", "1.0.10", "1.2.0", "1.10.0", "2.0.0")
                .map { SemanticVersion.parse(it)!! }
        assertEquals(ordered, ordered.shuffled(kotlin.random.Random(42)).sorted())
        assertTrue(SemanticVersion(1, 10, 0) > SemanticVersion(1, 9, 99))
    }

    @Test
    fun `versionCode follows major x 10000 + minor x 100 + patch`() {
        assertEquals(10_203, SemanticVersion(1, 2, 3).versionCode)
        assertEquals(100, SemanticVersion(0, 1, 0).versionCode)
        assertEquals(29_999, SemanticVersion(2, 99, 99).versionCode)
    }

    @Test
    fun `versionCode refuses components that would collide`() {
        assertThrows<IllegalStateException> { SemanticVersion(1, 100, 0).versionCode }
        assertThrows<IllegalStateException> { SemanticVersion(1, 0, 100).versionCode }
        assertThrows<IllegalStateException> { SemanticVersion(Int.MAX_VALUE, 0, 0).versionCode }
    }

    @Test
    fun `negative components are refused`() {
        assertThrows<IllegalArgumentException> { SemanticVersion(-1, 0, 0) }
    }

    @Test
    fun `toString gives the X dot Y dot Z form`() {
        assertEquals("1.2.3", SemanticVersion(1, 2, 3).toString())
    }

    @Test
    fun `tag gives the form that parseTag reads`() {
        assertEquals("v1.2.3", SemanticVersion(1, 2, 3).tag)
        assertEquals(SemanticVersion(1, 2, 3), SemanticVersion.parseTag("v1.2.3"))
    }
}
