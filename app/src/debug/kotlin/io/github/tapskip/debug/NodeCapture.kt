package io.github.tapskip.debug

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import io.github.tapskip.core.fixture.CapturedNode
import io.github.tapskip.core.screen.ScreenScanner

/** Copies the tree of the YouTube window into a [CapturedNode], before anonymization. */
internal class NodeCapture {
    private var nodes = 0

    /** Returns the copy of the tree under [root], within the bounds of a scan. */
    fun capture(root: AccessibilityNodeInfo): CapturedNode = copy(root, depth = 1)

    private fun copy(
        node: AccessibilityNodeInfo,
        depth: Int,
    ): CapturedNode {
        nodes++
        val bounds = Rect().also(node::getBoundsInScreen)
        val children = mutableListOf<CapturedNode>()
        // Same bounds as a live scan: a fixture holds what the scanner can see.
        if (depth < ScreenScanner.MAX_DEPTH) {
            for (index in 0 until node.childCount) {
                if (nodes >= ScreenScanner.MAX_NODES) break
                node.getChild(index)?.let { children += copy(it, depth + 1) }
            }
        }
        return CapturedNode(
            viewId = node.viewIdResourceName,
            className = node.className?.toString(),
            text = node.text?.toString(),
            contentDescription = node.contentDescription?.toString(),
            bounds = listOf(bounds.left, bounds.top, bounds.right, bounds.bottom),
            visible = node.isVisibleToUser,
            enabled = node.isEnabled,
            children = children,
        )
    }

    companion object {
        /** Package of the official YouTube app. */
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"

        /** Returns the root of the YouTube application window among [windows], or `null`. */
        fun youTubeRoot(windows: List<AccessibilityWindowInfo>): AccessibilityNodeInfo? =
            windows
                .asSequence()
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .mapNotNull { it.root }
                .firstOrNull { it.packageName == YOUTUBE_PACKAGE }
    }
}
