package io.github.tapskip.service

import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import io.github.tapskip.core.screen.NodeView
import io.github.tapskip.core.screen.Rect
import io.github.tapskip.core.screen.ScreenNode
import io.github.tapskip.core.screen.ScreenScanner
import io.github.tapskip.core.screen.ScreenSnapshot
import android.graphics.Rect as AndroidRect

/** Reads the YouTube screen through the accessibility API. */
internal object YouTubeScreen {
    /** Package of the official YouTube app. */
    const val PACKAGE = "com.google.android.youtube"

    // A tappable button is rarely more than a few levels below its clickable container.
    private const val MAX_CLICK_ANCESTORS = 4

    /**
     * Returns the root of the YouTube window among [windows] if YouTube is in the foreground, or
     * `null` otherwise.
     *
     * YouTube is in the foreground when the active application window belongs to it and is not in
     * picture-in-picture. Only the package of the other windows is read, never their content.
     */
    fun foregroundRoot(windows: List<AccessibilityWindowInfo>): AccessibilityNodeInfo? {
        val window =
            windows.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive
            }
                ?: return null
        if (window.isInPictureInPictureMode) return null
        return window.root?.takeIf { it.packageName == PACKAGE }
    }

    /** Scans the foreground YouTube window, if any, with [scanner]. */
    fun scan(
        windows: List<AccessibilityWindowInfo>,
        scanner: ScreenScanner,
    ): ScreenSnapshot {
        val root = foregroundRoot(windows) ?: return ScreenSnapshot.OUTSIDE_YOUTUBE
        return scanner.scan(AccessibilityScreenNode(root))
    }

    /**
     * Finds the node to click for a button with the given [bounds] under [root]: the first
     * visible node with these bounds in breadth-first order, or its closest clickable ancestor
     * when the node itself is not clickable. Returns `null` if no node has these bounds.
     */
    fun findClickTarget(
        root: AccessibilityNodeInfo,
        bounds: Rect,
    ): AccessibilityNodeInfo? {
        val node = findByBounds(root, bounds) ?: return null
        var candidate: AccessibilityNodeInfo? = node
        repeat(MAX_CLICK_ANCESTORS + 1) {
            val current = candidate ?: return node
            if (current.isClickable) return current
            candidate = current.parent
        }
        return node
    }

    private fun findByBounds(
        root: AccessibilityNodeInfo,
        bounds: Rect,
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.addLast(root to 1)
        var visited = 0
        // Same bounds as a scan: the button was found within them.
        while (queue.isNotEmpty() && visited < ScreenScanner.MAX_NODES) {
            val (node, depth) = queue.removeFirst()
            visited++
            if (node.isVisibleToUser && node.screenBounds() == bounds) return node
            if (depth < ScreenScanner.MAX_DEPTH) {
                var index = 0
                while (index < node.childCount && visited + queue.size < ScreenScanner.MAX_NODES) {
                    node.getChild(index)?.let { queue.addLast(it to depth + 1) }
                    index++
                }
            }
        }
        return null
    }
}

/** A [ScreenNode] on top of an [AccessibilityNodeInfo]; children are read only when asked. */
internal class AccessibilityScreenNode(
    private val node: AccessibilityNodeInfo,
) : ScreenNode {
    override val childCount: Int get() = node.childCount

    override fun child(index: Int): ScreenNode? =
        node.getChild(index)?.let(::AccessibilityScreenNode)

    override fun view(): NodeView =
        NodeView(
            viewId = node.viewIdResourceName,
            text = node.text,
            contentDescription = node.contentDescription,
            bounds = node.screenBounds(),
            visible = node.isVisibleToUser,
            enabled = node.isEnabled,
        )
}

private fun AccessibilityNodeInfo.screenBounds(): Rect {
    val bounds = AndroidRect().also(::getBoundsInScreen)
    return Rect(bounds.left, bounds.top, bounds.right, bounds.bottom)
}
