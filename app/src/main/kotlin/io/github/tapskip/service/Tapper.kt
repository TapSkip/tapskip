package io.github.tapskip.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.view.accessibility.AccessibilityNodeInfo
import io.github.tapskip.core.screen.Rect
import io.github.tapskip.core.tap.TapAction

/**
 * Performs the taps decided by the state machine, on the main thread.
 *
 * A gesture that the system refuses or cancels falls back to a click on the button's node,
 * within the same attempt.
 *
 * @param service The running accessibility service.
 * @param handler Handler of the main thread, where the gesture callbacks run.
 */
internal class Tapper(
    private val service: AccessibilityService,
    private val handler: Handler,
) {
    /** Performs [action] on the button with the given [bounds]. */
    fun tap(
        action: TapAction,
        bounds: Rect,
    ) {
        when (action) {
            is TapAction.Gesture -> gesture(action, bounds)
            TapAction.Click -> click(bounds)
        }
    }

    private fun gesture(
        action: TapAction.Gesture,
        bounds: Rect,
    ) {
        val path = Path().apply { moveTo(action.x, action.y) }
        val gesture =
            GestureDescription
                .Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, action.durationMs))
                .build()
        val callback =
            object : AccessibilityService.GestureResultCallback() {
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    click(bounds)
                }
            }
        if (!service.dispatchGesture(gesture, callback, handler)) click(bounds)
    }

    // The state machine checks the result at its next scans: a click that fails here only
    // leaves the button on the screen, which counts as a failed attempt.
    private fun click(bounds: Rect) {
        val root = YouTubeScreen.foregroundRoot(service.windows) ?: return
        YouTubeScreen
            .findClickTarget(root, bounds)
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
}
