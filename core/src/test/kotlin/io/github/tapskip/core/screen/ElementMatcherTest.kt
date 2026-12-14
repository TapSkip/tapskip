package io.github.tapskip.core.screen

import io.github.tapskip.core.markers.Criterion
import io.github.tapskip.core.markers.TextCriterion
import io.github.tapskip.core.markers.TextField
import io.github.tapskip.core.markers.TextMatch
import io.github.tapskip.core.markers.ViewIdCriterion
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ElementMatcherTest {
    @Test
    fun `compares the view id after the id separator exactly`() {
        val matcher = matcher(ViewIdCriterion("skip_ad_button"))

        assertTrue(matcher.matches(node(viewId = "com.google.android.youtube:id/skip_ad_button")))
        assertFalse(matcher.matches(node(viewId = "com.google.android.youtube:id/skip_ad_button2")))
        assertFalse(matcher.matches(node(viewId = "com.google.android.youtube:id/Skip_Ad_Button")))
        assertFalse(matcher.matches(node(viewId = null)))
    }

    @Test
    fun `compares a view id without separator as a whole`() {
        assertTrue(
            matcher(ViewIdCriterion("skip_ad_button")).matches(node(viewId = "skip_ad_button")),
        )
    }

    @Test
    fun `compares normalized texts`() {
        val matcher = matcher(text(TextMatch.EQUALS, "skip ad"))

        assertTrue(matcher.matches(node(text = "  SKIP\u00A0Ad ")))
        assertFalse(matcher.matches(node(text = "Skip ads")))
        assertFalse(matcher.matches(node(text = null)))
    }

    @Test
    fun `applies each match mode`() {
        val equals = matcher(text(TextMatch.EQUALS, "skip"))
        val startsWith = matcher(text(TextMatch.STARTS_WITH, "skip"))
        val contains = matcher(text(TextMatch.CONTAINS, "skip"))

        assertTrue(equals.matches(node(text = "Skip")))
        assertFalse(equals.matches(node(text = "Skip ad")))
        assertTrue(startsWith.matches(node(text = "Skip ad")))
        assertFalse(startsWith.matches(node(text = "Please skip")))
        assertTrue(contains.matches(node(text = "Please skip")))
        assertFalse(contains.matches(node(text = "Next")))
    }

    @Test
    fun `reads only the field of each criterion`() {
        val textMatcher = matcher(text(TextMatch.EQUALS, "skip"))
        val descriptionMatcher =
            matcher(TextCriterion(TextField.CONTENT_DESCRIPTION, TextMatch.EQUALS, listOf("skip")))

        assertFalse(textMatcher.matches(node(contentDescription = "Skip")))
        assertTrue(descriptionMatcher.matches(node(contentDescription = "Skip")))
        assertFalse(descriptionMatcher.matches(node(text = "Skip")))
    }

    @Test
    fun `matches when any criterion or any value matches`() {
        val matcher =
            matcher(
                ViewIdCriterion("skip_ad_button"),
                text(TextMatch.EQUALS, "ignorer", "skip"),
            )

        assertTrue(matcher.matches(node(viewId = "app:id/skip_ad_button")))
        assertTrue(matcher.matches(node(text = "Ignorer")))
        assertTrue(matcher.matches(node(text = "Skip")))
        assertFalse(matcher.matches(node(viewId = "app:id/other", text = "Other")))
    }

    @Test
    fun `matches nothing without criteria`() {
        assertFalse(
            matcher().matches(node(viewId = "app:id/a", text = "a", contentDescription = "a")),
        )
    }

    private fun matcher(vararg criteria: Criterion) = ElementMatcher(criteria.toList())

    private fun text(
        match: TextMatch,
        vararg values: String,
    ) = TextCriterion(TextField.TEXT, match, values.toList())

    private fun node(
        viewId: String? = null,
        text: String? = null,
        contentDescription: String? = null,
    ) = NodeTexts(
        NodeView(
            viewId = viewId,
            text = text,
            contentDescription = contentDescription,
            bounds = Rect(0, 0, 10, 10),
            visible = true,
            enabled = true,
        ),
    )
}
