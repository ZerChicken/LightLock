package io.github.zerchicken.lightlock.notice

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.zerchicken.lightlock.MainActivity
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.rules.RulesStore

/**
 * Makes LightLock show up among the active apps while it is on: the accessibility service of the
 * edition promotes itself to a foreground service, with one quiet notification. Stopping it from the
 * list of active apps stops the app (Android force-stops it, which also switches the accessibility
 * service off); the notification's own button, like the switch on the home screen, turns LightLock off.
 *
 * Nothing runs here: it is only a notification, shown when the service connects or the screen opens,
 * and removed when LightLock is switched off.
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

    /** Call it when the service goes away. */
    fun detach(service: Service) {
        if (this.service === service) this.service = null
    }

    /**
     * Shows or removes the notification to match the master switch. Starting a foreground service from
     * the background is sometimes refused by Android: then it is tried again whenever the screen opens.
     */
    fun sync() {
        val service = service ?: return
        try {
            if (RulesStore.enabled.value) show(service) else hide(service)
        } catch (refused: RuntimeException) {
            // Not allowed right now (for example a start from the background): sync() runs again later.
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
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            service.startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun hide(service: Service) {
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
    }
}
