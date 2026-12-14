package io.github.tapskip.core.fixture

import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.markers.ViewIdCriterion
import io.github.tapskip.core.screen.Rect
import io.github.tapskip.core.screen.ScreenScanner
import io.github.tapskip.core.screen.ScreenSnapshot
import kotlinx.serialization.SerializationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class FixtureTest {
    @Test
    fun `reads the example of the technical design`() {
        val fixture =
            Fixture.decode(
                """
                {
                  "youTubeVersion": "20.49.37",
                  "case": "skippable-button-visible",
                  "tree": { "viewId": "…", "text": "…", "contentDescription": "…",
                            "bounds": [0, 0, 1080, 2400], "visible": true, "enabled": true,
                            "children": [] },
                  "expected": { "adActive": true, "skipButton": true, "remainingMs": 12000 }
                }
                """,
            )

        assertEquals("20.49.37", fixture.youTubeVersion)
        assertEquals("skippable-button-visible", fixture.case)
        assertEquals(listOf(0, 0, 1080, 2400), fixture.tree.bounds)
        assertEquals(
            Expected(adActive = true, skipButton = true, remainingMs = 12_000),
            fixture.expected,
        )
    }

    @Test
    fun `writes a fresh capture with an empty expected result and no null fields`() {
        val fixture =
            Fixture(
                youTubeVersion = "20.49.37",
                case = "capture",
                tree = CapturedNode(bounds = listOf(0, 0, 10, 20), visible = true, enabled = true),
                expected = null,
            )

        assertEquals(
            """
            {
                "youTubeVersion": "20.49.37",
                "case": "capture",
                "tree": {
                    "bounds": [
                        0,
                        0,
                        10,
                        20
                    ],
                    "visible": true,
                    "enabled": true
                },
                "expected": null
            }
            """.trimIndent(),
            Fixture.encode(fixture),
        )
    }

    @Test
    fun `reads back what it writes`() {
        val fixture = Fixture("20.49.37", "ad", TREE, Expected(adActive = true, skipButton = true))

        assertEquals(fixture, Fixture.decode(Fixture.encode(fixture)))
    }

    @Test
    fun `rejects bounds that are not four values`() {
        assertThrows<IllegalArgumentException> {
            CapturedNode(bounds = listOf(0, 0, 10), visible = true, enabled = true)
        }
    }

    @Test
    fun `rejects an invalid file`() {
        assertThrows<SerializationException> { Fixture.decode("""{ "case": "x" }""") }
    }

    @Test
    fun `can be scanned like the live screen`() {
        val markers =
            Markers(
                markersVersion = 1,
                minAppVersionCode = 0,
                minYouTubeVersionCode = 0,
                skipButton = listOf(ViewIdCriterion("skip_ad_button")),
                adActive = listOf(ViewIdCriterion("ad_badge")),
                adCountdown = listOf(ViewIdCriterion("ad_countdown")),
            )

        val snapshot = ScreenScanner(markers).scan(TREE)

        assertEquals(
            ScreenSnapshot(
                youTubeForeground = true,
                adActive = true,
                skipButton = Rect(800, 1_500, 1_040, 1_620),
                remainingMs = 12_000,
            ),
            snapshot,
        )
        assertTrue(TREE.childCount == 3)
    }

    private companion object {
        val TREE =
            CapturedNode(
                viewId = "com.google.android.youtube:id/player",
                bounds = listOf(0, 0, 1_080, 2_400),
                visible = true,
                enabled = true,
                children =
                    listOf(
                        CapturedNode(
                            viewId = "com.google.android.youtube:id/ad_badge",
                            text = "…",
                            bounds = listOf(40, 1_500, 120, 1_540),
                            visible = true,
                            enabled = true,
                        ),
                        CapturedNode(
                            viewId = "com.google.android.youtube:id/ad_countdown",
                            text = "… 0:12",
                            bounds = listOf(40, 1_560, 200, 1_600),
                            visible = true,
                            enabled = true,
                        ),
                        CapturedNode(
                            viewId = "com.google.android.youtube:id/skip_ad_button",
                            className = "android.widget.Button",
                            bounds = listOf(800, 1_500, 1_040, 1_620),
                            visible = true,
                            enabled = true,
                        ),
                    ),
            )
    }
}
