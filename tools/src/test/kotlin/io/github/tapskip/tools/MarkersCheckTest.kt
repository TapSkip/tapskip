package io.github.tapskip.tools

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MarkersCheckTest {
    @Test
    fun `accepts a valid file without reference`() {
        assertEquals(emptyList<String>(), MarkersCheck.problems(markers(version = 1), null))
    }

    @Test
    fun `rejects an invalid file`() {
        val problems = MarkersCheck.problems("{}".toByteArray(), null)

        assertEquals(1, problems.size)
        assertTrue(problems[0].startsWith("invalid file: "), problems[0])
    }

    @Test
    fun `accepts an unchanged file`() {
        val file = markers(version = 3)

        assertEquals(emptyList<String>(), MarkersCheck.problems(file, file.copyOf()))
    }

    @Test
    fun `accepts a changed file with a higher version`() {
        val problems = MarkersCheck.problems(markers(version = 4, skip = "b"), markers(version = 3))

        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun `rejects a changed file with the same version`() {
        val problems = MarkersCheck.problems(markers(version = 3, skip = "b"), markers(version = 3))

        assertEquals(
            listOf("the file changed but markersVersion is 3; it must be higher than 3"),
            problems,
        )
    }

    @Test
    fun `rejects a changed file with a lower version`() {
        val problems = MarkersCheck.problems(markers(version = 2), markers(version = 3))

        assertEquals(1, problems.size)
    }

    @Test
    fun `accepts a changed file when the reference is invalid`() {
        val problems = MarkersCheck.problems(markers(version = 1), "{}".toByteArray())

        assertEquals(emptyList<String>(), problems)
    }

    private fun markers(
        version: Int,
        skip: String = "a",
    ): ByteArray =
        """
        {
          "schemaVersion": 1,
          "markersVersion": $version,
          "minAppVersionCode": 0,
          "minYouTubeVersionCode": 0,
          "elements": {
            "skipButton": [{ "viewId": "$skip" }],
            "adActive": [{ "viewId": "ad" }]
          }
        }
        """.trimIndent().toByteArray()
}
