package io.github.tapskip.core.fixture

import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.markers.TextCriterion
import io.github.tapskip.core.markers.TextField
import io.github.tapskip.core.markers.TextMatch
import io.github.tapskip.core.markers.ViewIdCriterion
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AnonymizerTest {
    private val anonymizer = Anonymizer(MARKERS)

    @Test
    fun `masks every text without markers`() {
        val node = node(text = "Skip", contentDescription = "Ad")

        assertEquals(node(text = "…", contentDescription = "…"), Anonymizer(null).anonymize(node))
    }

    @Test
    fun `keeps texts that match a marker, as written`() {
        assertEquals("Annonce", anonymizer.anonymize(node(text = "Annonce")).text)
        assertEquals("  SKIP ", anonymizer.anonymize(node(text = "  SKIP ")).text)
    }

    @Test
    fun `keeps descriptions that match a description marker`() {
        val node = node(contentDescription = "Ignorer l'annonce")

        assertEquals("Ignorer l'annonce", anonymizer.anonymize(node).contentDescription)
    }

    @Test
    fun `checks each field against its own criteria`() {
        // "Annonce" is a text marker, not a description marker, and the reverse for "Ignorer".
        val node = node(text = "Ignorer", contentDescription = "Annonce")

        assertEquals(node(text = "…", contentDescription = "…"), anonymizer.anonymize(node))
    }

    @Test
    fun `masks other texts but keeps their times`() {
        assertEquals("…", anonymizer.anonymize(node(text = "My holiday video")).text)
        assertEquals("… 0:12", anonymizer.anonymize(node(text = "Ad · 0:12")).text)
        assertEquals(
            "… 1:05 12:34",
            anonymizer
                .anonymize(
                    node(contentDescription = "Video 1:05 of 12:34"),
                ).contentDescription,
        )
        assertEquals("…", anonymizer.anonymize(node(text = "1:02:03")).text)
    }

    @Test
    fun `keeps ids, classes, bounds and states, and goes through every level`() {
        val tree =
            node(
                viewId = "app:id/player",
                className = "android.widget.FrameLayout",
                children =
                    listOf(
                        node(
                            text = "Title",
                            children = listOf(node(viewId = "app:id/deep", text = "Channel")),
                        ),
                    ),
            )

        val anonymized = anonymizer.anonymize(tree)

        assertEquals(
            node(
                viewId = "app:id/player",
                className = "android.widget.FrameLayout",
                children =
                    listOf(
                        node(
                            text = "…",
                            children = listOf(node(viewId = "app:id/deep", text = "…")),
                        ),
                    ),
            ),
            anonymized,
        )
    }

    private fun node(
        viewId: String? = null,
        className: String? = null,
        text: String? = null,
        contentDescription: String? = null,
        children: List<CapturedNode> = emptyList(),
    ) = CapturedNode(
        viewId = viewId,
        className = className,
        text = text,
        contentDescription = contentDescription,
        bounds = listOf(0, 0, 100, 50),
        visible = true,
        enabled = false,
        children = children,
    )

    private companion object {
        val MARKERS =
            Markers(
                markersVersion = 1,
                minAppVersionCode = 0,
                minYouTubeVersionCode = 0,
                skipButton =
                    listOf(
                        ViewIdCriterion("skip_ad_button"),
                        TextCriterion(TextField.TEXT, TextMatch.EQUALS, listOf("skip")),
                        TextCriterion(
                            TextField.CONTENT_DESCRIPTION,
                            TextMatch.STARTS_WITH,
                            listOf("ignorer"),
                        ),
                    ),
                adActive =
                    listOf(
                        TextCriterion(TextField.TEXT, TextMatch.EQUALS, listOf("annonce")),
                    ),
                adCountdown = emptyList(),
            )
    }
}
