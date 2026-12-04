package io.github.zerchicken.lightlock.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Recorder settings in a tiny private SharedPreferences file. */
object SettingsStore {
    private const val FILE = "recorder_settings"
    private const val KEY_BLOCKING = "blocking"
    private const val KEY_TIMEOUT = "timeoutMs"
    private const val KEY_COMPACT = "compact"
    private const val KEY_MAX_MB = "maxMb"
    private const val KEY_NOT_IMPORTANT = "includeNotImportant"

    private lateinit var prefs: SharedPreferences
    private val mutableSettings = MutableStateFlow(RecorderSettings())
    val settings: StateFlow<RecorderSettings> = mutableSettings.asStateFlow()

    val current: RecorderSettings get() = mutableSettings.value

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        mutableSettings.value = RecorderSettings(
            blocking = prefs.getBoolean(KEY_BLOCKING, true),
            timeoutMs = prefs.getLong(KEY_TIMEOUT, RecorderSettings.DEFAULT_TIMEOUT_MS),
            compact = prefs.getBoolean(KEY_COMPACT, false),
            maxMb = prefs.getInt(KEY_MAX_MB, RecorderSettings.DEFAULT_MAX_MB),
            includeNotImportant = prefs.getBoolean(KEY_NOT_IMPORTANT, false),
        ).normalized()
    }

    fun update(change: (RecorderSettings) -> RecorderSettings) {
        val next = change(mutableSettings.value).normalized()
        mutableSettings.value = next
        prefs.edit()
            .putBoolean(KEY_BLOCKING, next.blocking)
            .putLong(KEY_TIMEOUT, next.timeoutMs)
            .putBoolean(KEY_COMPACT, next.compact)
            .putInt(KEY_MAX_MB, next.maxMb)
            .putBoolean(KEY_NOT_IMPORTANT, next.includeNotImportant)
            .apply()
    }
}
