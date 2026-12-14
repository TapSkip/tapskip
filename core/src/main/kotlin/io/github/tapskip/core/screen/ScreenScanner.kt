package io.github.tapskip.core.screen

import io.github.tapskip.core.markers.Markers

/**
 * Turns the YouTube screen tree into a [ScreenSnapshot], using one marker set.
 *
 * The tree is walked breadth-first, bounded to [MAX_DEPTH] levels and [MAX_NODES] nodes, and the
 * walk stops as soon as the "Skip" button, a sign of an ad and a readable countdown have all been
 * found. A scanner keeps nothing between two scans; build a new one when the marker set changes.
 *
 * @param markers The marker set used to recognize the elements.
 */
public class ScreenScanner(
    markers: Markers,
) {
    private val skipButton = ElementMatcher(markers.skipButton)
    private val adActive = ElementMatcher(markers.adActive)
    private val adCountdown = ElementMatcher(markers.adCountdown)
    private val countdownWanted = markers.adCountdown.isNotEmpty()

    /**
     * Scans the tree under [root], the YouTube window shown in the foreground.
     *
     * A `null` root, for a window whose content is not available, gives a snapshot without ad.
     */
    public fun scan(root: ScreenNode?): ScreenSnapshot {
        var skipButtonBounds: Rect? = null
        var adActiveFound = false
        var remainingMs: Long? = null

        val queue = ArrayDeque<Pending>()
        if (root != null) queue.addLast(Pending(root, depth = 1))
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val (node, depth) = queue.removeFirst()
            visited++
            val texts = NodeTexts(node.view())

            // A node the user cannot see says nothing about what is playing, and cannot be tapped.
            if (texts.view.visible) {
                if (skipButtonBounds == null && texts.view.enabled && skipButton.matches(texts)) {
                    skipButtonBounds = texts.view.bounds
                }
                if (!adActiveFound && adActive.matches(texts)) {
                    adActiveFound = true
                }
                if (countdownWanted && remainingMs == null && adCountdown.matches(texts)) {
                    remainingMs = texts.readRemainingMs()
                }
            }
            val countdownDone = remainingMs != null || !countdownWanted
            if (skipButtonBounds != null && adActiveFound && countdownDone) break

            if (depth < MAX_DEPTH) {
                // Reading a child costs a call to the system in the app: read no more children
                // than the scan can still visit.
                var index = 0
                while (index < node.childCount && visited + queue.size < MAX_NODES) {
                    node.child(index)?.let { queue.addLast(Pending(it, depth + 1)) }
                    index++
                }
            }
        }
        return ScreenSnapshot(
            youTubeForeground = true,
            adActive = adActiveFound,
            skipButton = skipButtonBounds,
            remainingMs = remainingMs,
        )
    }

    private fun NodeTexts.readRemainingMs(): Long? =
        view.text?.let(Countdown::parseRemainingMs)
            ?: view.contentDescription?.let(Countdown::parseRemainingMs)

    private data class Pending(
        val node: ScreenNode,
        val depth: Int,
    )

    /** Bounds of a scan. */
    public companion object {
        /** Deepest level visited; the root is level 1. */
        public const val MAX_DEPTH: Int = 40

        /** Largest number of nodes visited in one scan. */
        public const val MAX_NODES: Int = 2_000
    }
}
