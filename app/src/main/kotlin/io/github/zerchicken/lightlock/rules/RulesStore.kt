package io.github.zerchicken.lightlock.rules

import android.content.Context
import android.content.SharedPreferences
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.engine.BlockingRules
import io.github.zerchicken.lightlock.engine.Group
import io.github.zerchicken.lightlock.engine.GroupMode
import io.github.zerchicken.lightlock.engine.Rule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether LightLock is on at all, which apps it limits, and which blocking rules are switched on, in a tiny private
 * SharedPreferences file. Only what differs from the defaults is stored (the rules switched off, the
 * rules switched on although off by default, the groups that are not neutral), so a rule added later
 * starts at its own default. The engine host reads [current] at each event: a switch takes effect on the next thing
 * Instagram does. The services watch [enabled] to stop listening altogether while LightLock is off.
 */
object RulesStore {
    private const val FILE = "blocking_rules"
    private const val KEY_DISABLED = "disabled"
    private const val KEY_FORCED_ON = "forced_on"
    private const val KEY_MODES = "modes"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_DISABLED_APPS = "disabled_apps"

    private var prefs: SharedPreferences? = null
    private val mutableRules = MutableStateFlow(BlockingRules())
    val rules: StateFlow<BlockingRules> = mutableRules.asStateFlow()

    private val mutableEnabled = MutableStateFlow(true)

    /** The master switch: when off, LightLock does nothing to Instagram. On until the user turns it off. */
    val enabled: StateFlow<Boolean> = mutableEnabled.asStateFlow()

    private val mutableDisabledApps = MutableStateFlow<Set<App>>(emptySet())

    /** The apps switched off one by one; every app is on until the user turns it off. */
    val disabledApps: StateFlow<Set<App>> = mutableDisabledApps.asStateFlow()

    /** Whether LightLock acts on this app (the master switch is another matter, see [enabled]). */
    fun appEnabled(app: App): Boolean = app !in mutableDisabledApps.value

    /** The rules now in force; the defaults until [init] has read what the user changed. */
    val current: BlockingRules get() = mutableRules.value

    fun init(context: Context) {
        val stored = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = stored
        mutableRules.value = BlockingRules.fromNames(
            disabledNames = stored.getStringSet(KEY_DISABLED, emptySet()).orEmpty().toList(),
            modeNames = stored.getStringSet(KEY_MODES, emptySet()).orEmpty().toList(),
            enabledNames = stored.getStringSet(KEY_FORCED_ON, emptySet()).orEmpty().toList(),
        )
        mutableEnabled.value = stored.getBoolean(KEY_ENABLED, true)
        val off = stored.getStringSet(KEY_DISABLED_APPS, emptySet()).orEmpty()
        mutableDisabledApps.value = App.entries.filterTo(HashSet()) { it.name in off }
    }

    fun setEnabled(on: Boolean) {
        mutableEnabled.value = on
        prefs?.edit()?.putBoolean(KEY_ENABLED, on)?.apply()
    }

    fun setApp(app: App, on: Boolean) = replaceApps(if (on) mutableDisabledApps.value - app else mutableDisabledApps.value + app)

    /** Replaces the set of apps that are off (the development edition's tests set and restore it). */
    fun replaceApps(off: Set<App>) {
        mutableDisabledApps.value = off
        prefs?.edit()?.putStringSet(KEY_DISABLED_APPS, off.mapTo(HashSet()) { it.name })?.apply()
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
            ?.putStringSet(KEY_FORCED_ON, next.enabledNames())
            ?.putStringSet(KEY_MODES, next.modeNames())
            ?.apply()
    }
}
