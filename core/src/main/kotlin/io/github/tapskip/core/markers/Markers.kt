package io.github.tapskip.core.markers

/**
 * A validated marker set: how TapSkip recognizes the elements of the YouTube screen.
 *
 * Instances come from [MarkersParser], which enforces every limit of the file format.
 *
 * @property markersVersion Version of the marker set, 1 or more. A higher version replaces a
 * lower one.
 * @property minAppVersionCode The set is ignored by TapSkip versions with a lower `versionCode`.
 * @property minYouTubeVersionCode The set is ignored if the installed YouTube has a lower
 * `versionCode`; `0` means every version.
 * @property skipButton Criteria of the tappable "Skip" button. Never empty.
 * @property adActive Criteria of a sign that an ad is playing. Never empty.
 * @property adCountdown Criteria of the node that shows the ad's remaining time. May be empty.
 */
public data class Markers(
    val markersVersion: Int,
    val minAppVersionCode: Int,
    val minYouTubeVersionCode: Long,
    val skipButton: List<Criterion>,
    val adActive: List<Criterion>,
    val adCountdown: List<Criterion>,
)

/** A way to recognize a screen node. A node matches an element if it meets any of its criteria. */
public sealed interface Criterion

/**
 * Matches a node whose view id, after `:id/`, equals [viewId] exactly.
 *
 * @property viewId The view id, without the package and `:id/` prefix.
 */
public data class ViewIdCriterion(
    val viewId: String,
) : Criterion

/**
 * Matches a node whose [field], once normalized with [TextNormalizer], matches one of [values].
 *
 * @property field The node property that is compared.
 * @property match How the property is compared with each value.
 * @property values The accepted values, already normalized with [TextNormalizer]. Never empty.
 */
public data class TextCriterion(
    val field: TextField,
    val match: TextMatch,
    val values: List<String>,
) : Criterion

/** The node property compared by a [TextCriterion]. */
public enum class TextField {
    /** The node's text. */
    TEXT,

    /** The node's content description. */
    CONTENT_DESCRIPTION,
}

/** How a [TextCriterion] compares a node property with its values. */
public enum class TextMatch {
    /** The property equals the value. */
    EQUALS,

    /** The property starts with the value. */
    STARTS_WITH,

    /** The property contains the value. */
    CONTAINS,
}

/** Whether the normalized [value] matches the normalized [expected] value in this mode. */
internal fun TextMatch.test(
    value: String,
    expected: String,
): Boolean =
    when (this) {
        TextMatch.EQUALS -> value == expected
        TextMatch.STARTS_WITH -> value.startsWith(expected)
        TextMatch.CONTAINS -> value.contains(expected)
    }

/** Whether the normalized [value] matches one of the values of this criterion. */
internal fun TextCriterion.test(value: String): Boolean = values.any { match.test(value, it) }
