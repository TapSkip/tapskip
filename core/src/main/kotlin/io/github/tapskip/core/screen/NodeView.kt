package io.github.tapskip.core.screen

/**
 * What the classification needs to know about one node of the YouTube screen.
 *
 * A view is built for one scan and dropped right after: nothing read from the screen is kept
 * between two scans.
 *
 * @property viewId The full view id resource name, such as `com.google.android.youtube:id/x`, or
 * `null` if the node has none.
 * @property text The node's text, or `null`.
 * @property contentDescription The node's content description, or `null`.
 * @property bounds The node's bounds on the screen.
 * @property visible Whether the node is visible to the user.
 * @property enabled Whether the node is enabled.
 */
public data class NodeView(
    val viewId: String?,
    val text: CharSequence?,
    val contentDescription: CharSequence?,
    val bounds: Rect,
    val visible: Boolean,
    val enabled: Boolean,
)

/**
 * A node of the screen tree, as walked by [ScreenScanner].
 *
 * The app implements it on top of `AccessibilityNodeInfo`, tests on top of plain data. Children
 * are read only if the scan goes on, so a large tree costs only what is visited.
 */
public interface ScreenNode {
    /** Number of children, as reported by the node. */
    public val childCount: Int

    /** Returns the child at [index], or `null` if it is no longer available. */
    public fun child(index: Int): ScreenNode?

    /** Returns the properties of this node. */
    public fun view(): NodeView
}
