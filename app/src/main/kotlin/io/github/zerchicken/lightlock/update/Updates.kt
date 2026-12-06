package io.github.zerchicken.lightlock.update

import android.content.Context
import android.content.SharedPreferences
import io.github.zerchicken.lightlock.AppInfo
import io.github.zerchicken.lightlock.engine.Config
import io.github.zerchicken.lightlock.update.core.Hashing
import io.github.zerchicken.lightlock.update.core.Hosts
import io.github.zerchicken.lightlock.update.core.Installed
import io.github.zerchicken.lightlock.update.core.Manifest
import io.github.zerchicken.lightlock.update.core.ManifestParser
import io.github.zerchicken.lightlock.update.core.Plan
import io.github.zerchicken.lightlock.update.core.SignatureVerifier
import io.github.zerchicken.lightlock.update.core.UpdatePlanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.security.DigestOutputStream

/** What the dialog says about an app update. */
data class AppOffer(val version: String, val required: Boolean, val sizeBytes: Long)

/**
 * Looks for updates on GitHub when the app is opened, and applies what it finds under the rules in
 * docs/UPDATES.md. In short:
 *  - one read-only request for a signed manifest of the newest release, at most once every [MIN_GAP_MS];
 *  - the manifest is trusted only if its signature matches the key built into the app;
 *  - data files it lists (the configuration) are applied by themselves, after their hash and their
 *    contents have been checked, if the app knows them all and they fit it;
 *  - otherwise, or for a newer app that nothing requires, the app itself is offered, and only installed
 *    after the user said yes (and the system asked too).
 * Nothing here reads what Instagram displays, and nothing the app knows about the user leaves it: the
 * requests carry no more than the app's name and version.
 */
object Updates {
    private const val PREFS = "updates"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_LAST_SERIAL = "last_serial"

    /** Opening the app again within this time of a check does not make another. */
    private const val MIN_GAP_MS = 15 * 60_000L

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private var appVersion = "0.0"
    private var edition = "normal"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private val mutableEnabled = MutableStateFlow(true)
    private val mutableOffer = MutableStateFlow<AppOffer?>(null)
    private val mutableDialog = MutableStateFlow(false)

    @Volatile
    private var running = false

    /** The APK that [mutableOffer] speaks of. */
    private var pendingApk: Pair<String, Manifest>? = null

    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    /** The switch for the checks: on until the user turns it off. */
    val enabled: StateFlow<Boolean> = mutableEnabled.asStateFlow()

    /** The app update that can be installed, if any. */
    val offer: StateFlow<AppOffer?> = mutableOffer.asStateFlow()

    /** Whether the dialog for [offer] is showing: it opens by itself when the update is required. */
    val dialogOpen: StateFlow<Boolean> = mutableDialog.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        appVersion = AppInfo.versionName(appContext) ?: "0.0"
        edition = if (appContext.packageName.endsWith(".normal")) "normal" else "dev"
        ConfigStore.init(appContext)
        mutableEnabled.value = prefs.getBoolean(KEY_ENABLED, true)
        if (!mutableEnabled.value) mutableState.value = UpdateState.Disabled
    }

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        mutableEnabled.value = on
        if (!on) {
            mutableOffer.value = null
            mutableDialog.value = false
        }
        mutableState.value = if (on) UpdateState.Idle else UpdateState.Disabled
    }

    fun openDialog() {
        if (mutableOffer.value != null) mutableDialog.value = true
    }

    fun dismissDialog() {
        mutableDialog.value = false
    }

    /** Called when the app comes on screen. */
    fun checkOnLaunch() {
        if (!::prefs.isInitialized || !mutableEnabled.value || running) return
        val now = System.currentTimeMillis()
        val since = now - prefs.getLong(KEY_LAST_CHECK, 0)
        if (since in 0 until MIN_GAP_MS) return
        running = true
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
        mutableState.value = UpdateState.Checking
        scope.launch {
            try {
                check()
            } finally {
                running = false
            }
        }
    }

    private fun userAgent() = "LightLock/$appVersion"

    private fun fail(code: String) {
        mutableState.value = UpdateState.Failed(code)
    }

    private fun check() {
        val agent = userAgent()
        try {
            val manifestBytes = GitHubClient.get(Hosts.LATEST + "manifest.json", ManifestParser.MAX_BYTES.toLong(), agent)
            val signature = GitHubClient.get(Hosts.LATEST + "manifest.sig", 1024, agent)
            if (!SignatureVerifier.verify(manifestBytes, String(signature, Charsets.UTF_8), UpdateKey.PUBLIC_KEY_BASE64)) {
                return fail("signature")
            }
            val manifest = when (val parsed = ManifestParser.parse(String(manifestBytes, Charsets.UTF_8))) {
                is ManifestParser.Result.Ok -> parsed.manifest
                is ManifestParser.Result.Rejected -> return fail("manifest: ${parsed.reason}")
                is ManifestParser.Result.UnsupportedFormat -> return fail("manifest format ${parsed.format}")
            }
            val installed = Installed(
                appVersion = appVersion,
                edition = edition,
                configVersion = Config.current.version,
                rejectedConfigVersion = ConfigStore.rejectedVersion,
                lastSerial = prefs.getLong(KEY_LAST_SERIAL, 0),
            )
            when (val plan = UpdatePlanner.plan(manifest, installed)) {
                Plan.Stale -> {
                    mutableState.value = UpdateState.Current(Config.current.version)
                }
                is Plan.Blocked -> {
                    fail("blocked ${plan.reason}")
                }
                is Plan.UpToDate -> {
                    remember(manifest)
                    finish(manifest, plan.optionalApp, updated = false)
                }
                is Plan.Files -> {
                    remember(manifest)
                    for ((name, entry) in plan.files) {
                        val bytes = GitHubClient.get(manifest.base + name, entry.size, agent)
                        if (bytes.size.toLong() != entry.size || Hashing.sha256(bytes) != entry.sha256) return fail("hash $name")
                        if (name == "config.json") {
                            val refused = ConfigStore.apply(String(bytes, Charsets.UTF_8))
                            if (refused != null) return fail(refused)
                        }
                    }
                    finish(manifest, plan.optionalApp, updated = Config.current.version > installed.configVersion)
                }
                is Plan.App -> {
                    remember(manifest)
                    offerApp(manifest, plan.version, required = true)
                }
            }
        } catch (e: GitHubClient.Failure) {
            mutableState.value = if (e.notFound) UpdateState.NothingPublished else UpdateState.Failed(e.code)
        }
    }

    private fun remember(manifest: Manifest) {
        if (manifest.serial > prefs.getLong(KEY_LAST_SERIAL, 0)) prefs.edit().putLong(KEY_LAST_SERIAL, manifest.serial).apply()
    }

    private fun finish(manifest: Manifest, optionalApp: String?, updated: Boolean) {
        val version = Config.current.version
        if (optionalApp != null) offerApp(manifest, optionalApp, required = false, keepState = true)
        mutableState.value = when {
            updated -> UpdateState.ConfigUpdated(version)
            else -> UpdateState.Current(version, optionalApp)
        }
        if (optionalApp == null) mutableOffer.value = null
    }

    private fun offerApp(manifest: Manifest, version: String, required: Boolean, keepState: Boolean = false) {
        val apk = manifest.apks[edition] ?: return fail("no apk for $edition")
        pendingApk = apk.sha256 to manifest
        mutableOffer.value = AppOffer(version, required, apk.size)
        if (!keepState) mutableState.value = UpdateState.AppAvailable(version, required, apk.size)
        if (required) mutableDialog.value = true
    }

    /** The user said yes: download the APK, check it, hand it to the system's installer. */
    fun installOffered(context: Context) {
        val chosen = mutableOffer.value ?: return
        val (sha256, manifest) = pendingApk ?: return
        mutableDialog.value = false
        if (!ApkInstaller.canInstall(context)) {
            mutableState.value = UpdateState.NeedsInstallPermission
            ApkInstaller.openPermissionSettings(context)
            return
        }
        if (running) return
        running = true
        mutableState.value = UpdateState.Downloading
        val agent = userAgent()
        scope.launch {
            try {
                val dir = File(appContext.cacheDir, "update").apply { mkdirs() }
                val file = File(dir, "LightLock.apk").also { it.delete() }
                val digest = Hashing.newSha256()
                val size = FileOutputStream(file).use { out ->
                    GitHubClient.stream(manifest.base + apkFileName(), chosen.sizeBytes, agent, DigestOutputStream(out, digest))
                }
                if (size != chosen.sizeBytes || Hashing.hex(digest.digest()) != sha256) {
                    file.delete()
                    return@launch fail("hash apk")
                }
                mutableState.value = UpdateState.Installing
                ApkInstaller.install(appContext, file)
            } catch (e: GitHubClient.Failure) {
                fail(e.code)
            } catch (e: Exception) {
                fail("install")
            } finally {
                running = false
            }
        }
    }

    private fun apkFileName() = if (edition == "normal") "LightLock.apk" else "LightLock-dev.apk"

    /** From [ConfigStore]: the downloaded configuration was given up. */
    internal fun reportGivenUp(version: Int) {
        mutableState.value = UpdateState.GivenUp(version)
    }

    /** From [InstallResultReceiver]. */
    internal fun reportInstallFailed(code: String) {
        mutableState.value = UpdateState.Failed(code)
    }
}
