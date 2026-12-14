package io.github.tapskip.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import io.github.tapskip.debug.DebugTools

/**
 * The accessibility service of TapSkip, enabled by the user in the accessibility settings.
 *
 * For now it only hosts the debug tools, which capture the YouTube screen to build test cases;
 * the release build does nothing with it yet.
 */
class TapSkipService : AccessibilityService() {
    private var debugTools: DebugTools? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        debugTools = DebugTools(this).also { it.start() }
    }

    // Events are not used yet: the debug capture reads the window list when the user asks.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        stopDebugTools()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopDebugTools()
        super.onDestroy()
    }

    private fun stopDebugTools() {
        debugTools?.stop()
        debugTools = null
    }
}
