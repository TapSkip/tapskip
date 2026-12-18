package io.github.tapskip.service

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.view.accessibility.AccessibilityManager

/** Tells whether the user enabled the TapSkip service in the accessibility settings. */
internal object ServiceStatus {
    /** Returns whether the TapSkip accessibility service is enabled. */
    fun isEnabled(context: Context): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        val ours = ComponentName(context, TapSkipService::class.java)
        return manager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val service = info.resolveInfo.serviceInfo
                ComponentName(service.packageName, service.name) == ours
            }
    }
}
