package io.github.tapskip.core.fixture

import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.markers.TextCriterion
import io.github.tapskip.core.markers.TextField
import io.github.tapskip.core.markers.TextNormalizer
import io.github.tapskip.core.markers.test
import io.github.tapskip.core.screen.Countdown

/**
 * Removes from a captured screen every text that could reveal what the user watches.
 *
 * A text or description is kept only if it matches a text criterion of the marker set, such as
 * "Skip" or "Ad". Any other is replaced with [MASK], followed by the `m:ss` times it contained:
 * an ad countdown such as "Ad · 0:12" becomes "… 0:12", which keeps the remaining time testable.
 * View ids, class names, bounds and states are kept.
 *
 * @param markers The known markers, or `null` to mask every text.
 */
public class Anonymizer(
    markers: Markers?,
) {
    private val criteria =
        markers
            ?.let { it.skipButton + it.adActive + it.adCountdown }
            .orEmpty()
            .filterIsInstance<TextCriterion>()
    private val textCriteria = criteria.filter { it.field == TextField.TEXT }
    private val descriptionCriteria = criteria.filter { it.field == TextField.CONTENT_DESCRIPTION }

    /** Returns [node] and all its descendants with their texts anonymized. */
    public fun anonymize(node: CapturedNode): CapturedNode =
        node.copy(
            text = node.text?.let { anonymize(it, textCriteria) },
            contentDescription =
                node.contentDescription?.let {
                    anonymize(
                        it,
                        descriptionCriteria,
                    )
                },
            children = node.children.map(::anonymize),
        )

    private fun anonymize(
        value: String,
        criteria: List<TextCriterion>,
    ): String {
        val normalized = TextNormalizer.normalize(value)
        if (criteria.any { it.test(normalized) }) return value
        val times = Countdown.PATTERN.findAll(value).map { it.value }
        return (sequenceOf(MASK) + times).joinToString(" ")
    }

    /** Replacement of the masked texts. */
    public companion object {
        /** What replaces a text that matches no marker. */
        public const val MASK: String = "…"
    }
}
