package io.github.zerchicken.lightlock.notice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives the end of the phone's start and the replacement of the app by an update. The accessibility
 * service itself needs none of it: Android binds it again by itself, as long as it is switched on in the
 * accessibility settings. What this is for is the notification (see [ActiveNotice]): from Android 12 a
 * service may not become a foreground service from the background, except just after one of these two
 * broadcasts, so the notification is asked for again here, while that is allowed. Nothing else runs.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> ActiveNotice.sync()
        }
    }
}
