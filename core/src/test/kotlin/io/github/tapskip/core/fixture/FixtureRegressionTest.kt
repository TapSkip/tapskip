package io.github.tapskip.core.fixture

import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.markers.MarkersParser
import io.github.tapskip.core.markers.MarkersResult
import io.github.tapskip.core.screen.ScreenScanner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.io.File

/**
 * Scans every regression fixture with the marker file of the repository and compares the result
 * with the fixture's expected result.
 */
class FixtureRegressionTest {
    @Test
    fun `the marker file of the repository is valid`() {
        markers()
    }

    @Test
    fun `there are fixtures to replay`() {
        assertFalse(fixtureFiles().isEmpty(), "no fixture under $FIXTURES_DIRECTORY")
    }

    @TestFactory
    fun `each fixture gives its expected scan`(): List<DynamicTest> {
        val scanner = ScreenScanner(markers())
        return fixtureFiles().map { file ->
            val name = file.relativeTo(FIXTURES_DIRECTORY).invariantSeparatorsPath
            DynamicTest.dynamicTest(name) {
                val fixture = Fixture.decode(file.readText())
                val expected = fixture.expected ?: fail("$name: expected is not filled in")
                assertEquals(file.nameWithoutExtension, fixture.case, "$name: case and file name")
                assertEquals(file.parentFile.name, fixture.youTubeVersion, "$name: folder")

                val snapshot = scanner.scan(fixture.tree)

                assertEquals(expected.adActive, snapshot.adActive, "$name: adActive")
                assertEquals(expected.skipButton, snapshot.skipButton != null, "$name: skipButton")
                assertEquals(expected.remainingMs, snapshot.remainingMs, "$name: remainingMs")
            }
        }
    }

    private fun markers(): Markers {
        val path =
            checkNotNull(System.getProperty(MARKERS_PROPERTY)) { "$MARKERS_PROPERTY not set" }
        return when (val result = MarkersParser.parse(File(path).readBytes())) {
            is MarkersResult.Valid -> result.markers
            is MarkersResult.Invalid -> error("markers/markers.json is invalid: ${result.reason}")
        }
    }

    private fun fixtureFiles(): List<File> =
        FIXTURES_DIRECTORY
            .walkTopDown()
            .filter { it.isFile && it.extension == "json" }
            .sortedBy { it.path }
            .toList()

    private companion object {
        const val MARKERS_PROPERTY = "tapskip.markers"

        // Gradle runs the tests from the module's directory.
        val FIXTURES_DIRECTORY = File("src/test/resources/fixtures")
    }
}
