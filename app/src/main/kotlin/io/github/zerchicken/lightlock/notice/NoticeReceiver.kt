package io.github.zerchicken.lightlock.notice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the button of the notification (see [ActiveNotice]): LightLock off. */
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ActiveNotice.onAction(intent.action)
    }
}
