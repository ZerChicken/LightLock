package io.github.zerchicken.lightlock

import android.app.Application
import io.github.zerchicken.lightlock.rules.RulesStore

class LightLockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RulesStore.init(this)
    }
}
