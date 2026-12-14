package io.github.tapskip.core.screen

import io.github.tapskip.core.markers.Criterion
import io.github.tapskip.core.markers.TextCriterion
import io.github.tapskip.core.markers.TextField
import io.github.tapskip.core.markers.TextMatch
import io.github.tapskip.core.markers.TextNormalizer
import io.github.tapskip.core.markers.ViewIdCriterion

/** Tells whether a node matches one element of the marker set: any of its criteria. */
internal class ElementMatcher(
    criteria: List<Criterion>,
) {
    private val viewIds = criteria.filterIsInstance<ViewIdCriterion>().map { it.viewId }.toSet()
    private val textCriteria =
        criteria.filterIsInstance<TextCriterion>().filter { it.field == TextField.TEXT }
    private val descriptionCriteria =
        criteria.filterIsInstance<TextCriterion>().filter {
            it.field == TextField.CONTENT_DESCRIPTION
        }

    fun matches(node: NodeTexts): Boolean =
        (viewIds.isNotEmpty() && node.shortViewId in viewIds) ||
            (textCriteria.isNotEmpty() && matchesAny(node.normalizedText, textCriteria)) ||
            (
                descriptionCriteria.isNotEmpty() &&
                    matchesAny(node.normalizedDescription, descriptionCriteria)
            )

    private fun matchesAny(
        value: String?,
        criteria: List<TextCriterion>,
    ): Boolean =
        value != null &&
            criteria.any { criterion ->
                criterion.values.any { matches(value, criterion.match, it) }
            }

    private fun matches(
        value: String,
        match: TextMatch,
        expected: String,
    ): Boolean =
        when (match) {
            TextMatch.EQUALS -> value == expected
            TextMatch.STARTS_WITH -> value.startsWith(expected)
            TextMatch.CONTAINS -> value.contains(expected)
        }
}

/**
 * A node with its derived values, computed at most once and only when a criterion needs them:
 * normalizing every text of a 2,000-node tree would be wasted work.
 */
internal class NodeTexts(
    val view: NodeView,
) {
    /** The part of the view id after `:id/`, or the whole id if it has no such part. */
    val shortViewId: String? by lazy(LazyThreadSafetyMode.NONE) {
        view.viewId?.substringAfter(ID_SEPARATOR)
    }

    val normalizedText: String? by lazy(LazyThreadSafetyMode.NONE) {
        view.text?.let(TextNormalizer::normalize)
    }

    val normalizedDescription: String? by lazy(LazyThreadSafetyMode.NONE) {
        view.contentDescription?.let(TextNormalizer::normalize)
    }

    private companion object {
        const val ID_SEPARATOR = ":id/"
    }
}
