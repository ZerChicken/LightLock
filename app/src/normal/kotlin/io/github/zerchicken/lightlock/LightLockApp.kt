package io.github.zerchicken.lightlock

import android.app.Application
import io.github.zerchicken.lightlock.rules.RulesStore
import io.github.zerchicken.lightlock.update.Updates

class LightLockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // The configuration first: the defaults of the rules come from it.
        Updates.init(this)
        RulesStore.init(this)
    }
}
