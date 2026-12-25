package io.github.zerchicken.lightlock.notice

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.zerchicken.lightlock.MainActivity
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.rules.RulesStore

/**
 * One quiet, ongoing notification while LightLock is on, with a button that turns it off (the same as
 * the master switch on the home screen: the rules stop, the accessibility service stays on, so there is
 * nothing to enable again afterwards).
 *
 * It is deliberately NOT a foreground service. Android lists every app that runs one under "Active apps",
 * with a Stop button that removes the whole app from memory; Android then switches the accessibility
 * service off in the settings, and no app can intercept that Stop. Without a foreground service there is
 * no such button, and the blocking never depended on one: Android binds the accessibility service itself.
 *
 * Nothing runs here: it is only a notification, shown when the service connects or the screen opens,
 * and removed when LightLock is switched off or the service goes away.
 */
object ActiveNotice {
    private const val CHANNEL = "active"
    private const val NOTIFICATION_ID = 1
    private const val ACTION_OFF = "io.github.zerchicken.lightlock.OFF"
    private const val FILE = "notice"
    private const val KEY_ASKED = "permissionAsked"

    private var service: Service? = null

    /** The service that carries the notification; call it when it connects. */
    fun attach(service: Service) {
        this.service = service
        sync()
    }

    /** Call it when the service goes away: the notification goes with it. */
    fun detach(service: Service) {
        if (this.service === service) {
            hide(service)
            this.service = null
        }
    }

    /** Shows or removes the notification to match the master switch. */
    fun sync() {
        val service = service ?: return
        try {
            if (RulesStore.enabled.value) show(service) else hide(service)
        } catch (refused: RuntimeException) {
            // Notifications refused right now: sync() runs again whenever the screen opens.
        }
    }

    /** True once, on Android 13 and up, when the notification cannot be shown for lack of permission. */
    fun shouldAskPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !RulesStore.enabled.value) return false
        val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (granted || prefs.getBoolean(KEY_ASKED, false)) return false
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        return true
    }

    /** What the notification's button does: switches LightLock off. */
    internal fun onAction(action: String?) {
        if (action == ACTION_OFF) RulesStore.setEnabled(false)
    }

    private fun show(service: Service) {
        val manager = service.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, service.getString(R.string.notice_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            service,
            0,
            Intent(service, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val off = PendingIntent.getBroadcast(
            service,
            1,
            Intent(service, NoticeReceiver::class.java).setAction(ACTION_OFF),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(service, CHANNEL)
            .setSmallIcon(R.drawable.ic_notice)
            .setContentTitle(service.getString(R.string.notice_title))
            .setContentText(service.getString(R.string.notice_detail))
            .setContentIntent(open)
            .addAction(0, service.getString(R.string.notice_off), off)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun hide(service: Service) {
        service.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }
}
