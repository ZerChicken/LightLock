package io.github.zerchicken.lightlock.recorder

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Short vibration confirming a marker (one pulse) or a snapshot (two pulses). */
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
            val timings = if (pulses <= 1) {
                longArrayOf(0, PULSE_MS)
            } else {
                longArrayOf(0, PULSE_MS, GAP_MS, PULSE_MS)
            }
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        } catch (e: SecurityException) {
            // Vibration is a nicety; never let it break a recording.
        }
    }
}
