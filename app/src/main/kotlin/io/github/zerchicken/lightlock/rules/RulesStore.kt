package io.github.zerchicken.lightlock.rules

import android.content.Context
import android.content.SharedPreferences
import io.github.zerchicken.lightlock.engine.BlockingRules
import io.github.zerchicken.lightlock.engine.Rule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether LightLock is on at all, and which blocking rules are switched on, in a tiny private
 * SharedPreferences file. Only the switched-off rules are stored, so a rule added later is on by
 * default. The engine host reads [current] at each event: a switch takes effect on the next thing
 * Instagram does. The services watch [enabled] to stop listening altogether while LightLock is off.
 */
object RulesStore {
    private const val FILE = "blocking_rules"
    private const val KEY_DISABLED = "disabled"
    private const val KEY_ENABLED = "enabled"

    private var prefs: SharedPreferences? = null
    private val mutableRules = MutableStateFlow(BlockingRules())
    val rules: StateFlow<BlockingRules> = mutableRules.asStateFlow()

    private val mutableEnabled = MutableStateFlow(true)

    /** The master switch: when off, LightLock does nothing to Instagram. On until the user turns it off. */
    val enabled: StateFlow<Boolean> = mutableEnabled.asStateFlow()

    /** The rules now in force; every rule is on until [init] has read what the user switched off. */
    val current: BlockingRules get() = mutableRules.value

    fun init(context: Context) {
        val stored = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = stored
        mutableRules.value = BlockingRules.fromNames(stored.getStringSet(KEY_DISABLED, emptySet()).orEmpty().toList())
        mutableEnabled.value = stored.getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(on: Boolean) {
        mutableEnabled.value = on
        prefs?.edit()?.putBoolean(KEY_ENABLED, on)?.apply()
    }

    fun set(rule: Rule, on: Boolean) {
        val next = mutableRules.value.with(rule, on)
        mutableRules.value = next
        prefs?.edit()?.putStringSet(KEY_DISABLED, next.disabledNames())?.apply()
    }
}
