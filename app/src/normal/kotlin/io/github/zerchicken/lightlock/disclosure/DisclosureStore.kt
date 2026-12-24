package io.github.zerchicken.lightlock.disclosure

import android.content.Context

/**
 * Whether the user has read and accepted the disclosure about the accessibility service (Google Play's
 * "prominent disclosure and consent"). The key carries a version: if LightLock ever does something more
 * with the service (another app, another kind of action), bump it so that the screen is shown again.
 * Nothing but this flag is stored.
 */
object DisclosureStore {
    private const val FILE = "disclosure"
    private const val KEY = "accepted_v1"

    fun isAccepted(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun accept(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply()
    }
}
