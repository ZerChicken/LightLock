package io.github.zerchicken.lightlock.update

import android.content.Context
import android.content.SharedPreferences
import io.github.zerchicken.lightlock.AppInfo
import io.github.zerchicken.lightlock.config.ConfigParser
import io.github.zerchicken.lightlock.engine.Config
import io.github.zerchicken.lightlock.engine.EngineConfig
import io.github.zerchicken.lightlock.rules.RulesStore
import io.github.zerchicken.lightlock.update.core.ConfigGuard
import java.io.File

/**
 * Which configuration is in force: the one built into the app (`assets/config.json`) or a newer one that was
 * downloaded, checked and kept in the app's private storage. A downloaded one has been through the signed
 * manifest and the parser's limits before it is kept, and is read again through the parser at each start.
 * If it keeps tripping the circuit breaker, it is given up and the built-in one takes over again.
 */
internal object ConfigStore {
    private const val PREFS = "config_store"
    private const val KEY_REJECTED = "rejected_version"
    private const val DIR = "config"
    private const val FILE = "config.json"

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private var appVersion: String = "0.0"
    private var builtIn: EngineConfig = EngineConfig()
    private val guard = ConfigGuard()

    /** The version of a downloaded configuration that was given up (0 if none); it and older ones are not taken again. */
    val rejectedVersion: Int get() = prefs.getInt(KEY_REJECTED, 0)

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        appVersion = AppInfo.versionName(appContext) ?: "0.0"
        builtIn = readBuiltIn()
        Config.use(chooseAtStart())
    }

    private fun readBuiltIn(): EngineConfig = try {
        val text = appContext.assets.open("config.json").bufferedReader().use { it.readText() }
        (ConfigParser.parse(text, appVersion) as? ConfigParser.Result.Ok)?.config ?: EngineConfig()
    } catch (e: Exception) {
        // The unit tests keep the file and the defaults in step, so this is not expected.
        EngineConfig()
    }

    private fun file() = File(File(appContext.filesDir, DIR), FILE)

    private fun chooseAtStart(): EngineConfig {
        val file = file()
        if (!file.exists()) return builtIn
        val downloaded = try {
            (ConfigParser.parse(file.readText(), appVersion, fromDownload = true) as? ConfigParser.Result.Ok)?.config
        } catch (e: Exception) {
            null
        }
        // A downloaded file that no longer parses, is not newer than the built-in one (the app was updated),
        // or was given up, is dropped.
        if (downloaded == null || downloaded.version <= builtIn.version || downloaded.version <= rejectedVersion) {
            file.delete()
            return builtIn
        }
        return downloaded
    }

    /**
     * Puts a downloaded configuration in force: [text] has already been checked against the signed manifest.
     * Returns null if it was taken, otherwise a short reason.
     */
    @Synchronized
    fun apply(text: String): String? {
        val parsed = when (val result = ConfigParser.parse(text, appVersion, fromDownload = true)) {
            is ConfigParser.Result.Ok -> result.config
            is ConfigParser.Result.Rejected -> return "config: ${result.reason}"
            is ConfigParser.Result.NeedsNewerApp -> return "config: needs app ${result.minApp}"
        }
        if (parsed.version <= Config.current.version) return null
        val file = file()
        val dir = file.parentFile ?: return "storage"
        if (!dir.exists() && !dir.mkdirs()) return "storage"
        // Written beside the file and renamed over it: a start never reads half of one.
        val temporary = File(dir, "$FILE.part")
        try {
            temporary.writeText(text)
            if (!temporary.renameTo(file)) return "storage"
        } catch (e: java.io.IOException) {
            return "storage"
        }
        guard.reset()
        Config.use(parsed)
        RulesStore.defaultsChanged()
        return null
    }

    /** Called by the engine host each time the circuit breaker trips. */
    @Synchronized
    fun onBreakerTrip(now: Long) {
        val current = Config.current
        if (!guard.onTrip(now, current.fromDownload)) return
        prefs.edit().putInt(KEY_REJECTED, current.version).apply()
        file().delete()
        Config.use(builtIn)
        RulesStore.defaultsChanged()
        Updates.reportGivenUp(current.version)
    }
}
