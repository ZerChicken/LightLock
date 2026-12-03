package io.github.zerchicken.lightlock.recorder

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Short vibration: one pulse for a marker or a next case, two for a snapshot, three for a finished route. */
object Haptics {
    private const val PULSE_MS = 35L
    private const val GAP_MS = 70L

    @Suppress("DEPRECATION")
    fun confirm(context: Context, pulses: Int) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                context.getSystemService(Vibrator::class.java)
            }
            if (vibrator == null) return
            val timings = LongArray(1 + 2 * pulses.coerceAtLeast(1) - 1)
            for (i in 1 until timings.size) timings[i] = if (i % 2 == 1) PULSE_MS else GAP_MS
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        } catch (e: SecurityException) {
            // Vibration is a nicety; never let it break a recording.
        }
    }
}
