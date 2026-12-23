package io.github.tapskip.network

import android.content.Context

/** The installed version of TapSkip. */
internal object AppVersion {
    /** Returns the `versionName` of the installed app. */
    fun name(context: Context): String =
        context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName
            .orEmpty()
}
