package io.github.zerchicken.lightlock.ui

import android.content.Context

/**
 * Lets the shared activity know that a consent screen is still to be answered, so that it does not put a
 * system dialog (the notification permission) in front of it. The normal edition sets [pending]; the
 * development edition never shows a consent screen and keeps the default.
 */
object ConsentGate {
    @Volatile
    var pending: (Context) -> Boolean = { false }
}
