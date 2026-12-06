package io.github.zerchicken.lightlock.update

/** What the status line under the service banner says about the updates. */
sealed interface UpdateState {
    /** Nothing checked yet in this run: nothing to say. */
    data object Idle : UpdateState

    /** The user switched the checks off. */
    data object Disabled : UpdateState

    data object Checking : UpdateState

    /** Checked: this is the newest, configuration [version] in force. */
    data class Current(val version: Int, val optionalApp: String? = null) : UpdateState

    /** A newer configuration was just applied. */
    data class ConfigUpdated(val version: Int) : UpdateState

    /** A downloaded configuration kept tripping the breaker and was given up for the built-in one. */
    data class GivenUp(val version: Int) : UpdateState

    /** The app itself has to be reinstalled ([required]) or could be ([required] false). */
    data class AppAvailable(val version: String, val required: Boolean, val sizeBytes: Long) : UpdateState

    data object Downloading : UpdateState

    /** The system has to be told that LightLock may install apps. */
    data object NeedsInstallPermission : UpdateState

    data object Installing : UpdateState

    /** Nothing is published yet (the repository has no release with a manifest). */
    data object NothingPublished : UpdateState

    /** Could not check or apply: [code] is short and says why (`io`, `signature`, `hash`, `http 500`...). */
    data class Failed(val code: String) : UpdateState
}
