package io.github.zerchicken.lightlock

import android.app.Application
import io.github.zerchicken.lightlock.cases.CaseStore
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.rules.RulesStore
import io.github.zerchicken.lightlock.update.Updates
import io.github.zerchicken.lightlock.settings.SettingsStore

class LightLockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Recorder.init(this)
        CaseStore.init(this)
        SettingsStore.init(this)
        // The configuration first: the defaults of the rules come from it.
        Updates.init(this)
        RulesStore.init(this)
    }
}
