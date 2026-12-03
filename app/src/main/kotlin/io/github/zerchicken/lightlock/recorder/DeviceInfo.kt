package io.github.zerchicken.lightlock.recorder

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.util.Locale

/** What the session header and the settings screen say about the phone and the Instagram build. */
data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val release: String,
    val sdk: Int,
    val locale: String,
    val dpi: Int,
    val fontScale: Float,
    /** LightLock's own version (versionName, versionCode = CI run number). */
    val appVersionName: String?,
    val appVersionCode: Long,
    val instagramName: String?,
    val instagramCode: Long?,
) {
    companion object {
        fun collect(context: Context): DeviceInfo {
            val resources = context.resources
            val instagram = versionOf(context, Recorder.INSTAGRAM_PACKAGE)
            val own = versionOf(context, context.packageName)
            return DeviceInfo(
                manufacturer = Build.MANUFACTURER,
                model = Build.MODEL,
                release = Build.VERSION.RELEASE,
                sdk = Build.VERSION.SDK_INT,
                locale = Locale.getDefault().toLanguageTag(),
                dpi = resources.displayMetrics.densityDpi,
                fontScale = resources.configuration.fontScale,
                appVersionName = own?.first,
                appVersionCode = own?.second ?: 0L,
                instagramName = instagram?.first,
                instagramCode = instagram?.second,
            )
        }

        @Suppress("DEPRECATION")
        private fun versionOf(context: Context, packageName: String): Pair<String?, Long>? = try {
            val info = context.packageManager.getPackageInfo(packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
            info.versionName to code
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
}
