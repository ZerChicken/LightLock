package io.github.zerchicken.lightlock

import android.content.Context
import android.content.pm.PackageManager

/** Facts about the installed app itself. */
object AppInfo {
    /** `versionName` of this app (for example "0.1" or "0.1-dev"), or null if it cannot be read. */
    fun versionName(context: Context): String? = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}
