package io.github.tapskip.debug

import android.accessibilityservice.AccessibilityService

/**
 * Debug tools of the accessibility service: none in the release build.
 *
 * The debug build has its own implementation, with the screen capture of the regression
 * fixtures; this one keeps the feature out of the published APK.
 *
 * @param service The running accessibility service.
 */
@Suppress("UNUSED_PARAMETER", "unused")
internal class DebugTools(
    service: AccessibilityService,
) {
    /** Does nothing in the release build. */
    fun start() = Unit

    /** Does nothing in the release build. */
    fun onEvent() = Unit

    /** Does nothing in the release build. */
    fun stop() = Unit
}
