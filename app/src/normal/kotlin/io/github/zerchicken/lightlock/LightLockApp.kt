package io.github.zerchicken.lightlock

import android.app.Application
import io.github.zerchicken.lightlock.disclosure.DisclosureStore
import io.github.zerchicken.lightlock.rules.RulesStore
import io.github.zerchicken.lightlock.ui.ConsentGate

class LightLockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RulesStore.init(this)
        ConsentGate.pending = { !DisclosureStore.isAccepted(it) }
    }
}
