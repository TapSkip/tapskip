package io.github.tapskip.core.screen

/**
 * A rectangle in screen pixels, with the same conventions as Android's `Rect`: [right] and
 * [bottom] are exclusive.
 *
 * @property left Left edge.
 * @property top Top edge.
 * @property right Right edge, exclusive.
 * @property bottom Bottom edge, exclusive.
 */
public data class Rect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    /** Width in pixels; negative if the rectangle is inverted. */
    public val width: Int get() = right - left

    /** Height in pixels; negative if the rectangle is inverted. */
    public val height: Int get() = bottom - top
}
