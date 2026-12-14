package io.github.tapskip.core.markers

import java.text.Normalizer
import java.util.Locale

/**
 * Normalization applied to marker values and to screen texts before they are compared.
 *
 * Both sides go through the same function, so that a label typed in the marker file matches the
 * label displayed by YouTube whatever its Unicode form, spacing or case.
 */
public object TextNormalizer {
    // No-break space, figure space and narrow no-break space: French typography puts them before
    // some punctuation and in numbers, so a label may carry one where the marker has a space.
    private val NON_BREAKING_SPACES = charArrayOf('\u00A0', '\u2007', '\u202F')

    /**
     * Returns [text] in Unicode NFC, with non-breaking spaces replaced by spaces, without leading
     * and trailing spaces, in lowercase ([Locale.ROOT]).
     */
    public fun normalize(text: CharSequence): String {
        var result = Normalizer.normalize(text, Normalizer.Form.NFC)
        for (space in NON_BREAKING_SPACES) {
            result = result.replace(space, ' ')
        }
        return result.trim().lowercase(Locale.ROOT)
    }
}
