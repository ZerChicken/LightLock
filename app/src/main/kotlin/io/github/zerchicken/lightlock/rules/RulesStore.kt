package io.github.zerchicken.lightlock.rules

import android.content.Context
import android.content.SharedPreferences
import io.github.zerchicken.lightlock.engine.BlockingRules
import io.github.zerchicken.lightlock.engine.Group
import io.github.zerchicken.lightlock.engine.GroupMode
import io.github.zerchicken.lightlock.engine.Rule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether LightLock is on at all, and which blocking rules are switched on, in a tiny private
 * SharedPreferences file. Only the switched-off rules and the groups that are not neutral are stored,
 * so a rule added later is on by default. The engine host reads [current] at each event: a switch takes effect on the next thing
 * Instagram does. The services watch [enabled] to stop listening altogether while LightLock is off.
 */
object RulesStore {
    private const val FILE = "blocking_rules"
    private const val KEY_DISABLED = "disabled"
    private const val KEY_MODES = "modes"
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
        mutableRules.value = BlockingRules.fromNames(
            names = stored.getStringSet(KEY_DISABLED, emptySet()).orEmpty().toList(),
            modeNames = stored.getStringSet(KEY_MODES, emptySet()).orEmpty().toList(),
        )
        mutableEnabled.value = stored.getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(on: Boolean) {
        mutableEnabled.value = on
        prefs?.edit()?.putBoolean(KEY_ENABLED, on)?.apply()
    }

    fun set(rule: Rule, on: Boolean) = save(mutableRules.value.with(rule, on))

    /** Replaces every rule and group mode at once (the development edition's tests set and restore them). */
    fun replace(next: BlockingRules) = save(next)

    /** Sets a group's own switch; the switches of its rules are left as they are. */
    fun setMode(group: Group, mode: GroupMode) = save(mutableRules.value.withMode(group, mode))

    private fun save(next: BlockingRules) {
        mutableRules.value = next
        prefs?.edit()
            ?.putStringSet(KEY_DISABLED, next.disabledNames())
            ?.putStringSet(KEY_MODES, next.modeNames())
            ?.apply()
    }
}
