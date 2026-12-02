package io.github.zerchicken.lightlock

import android.app.Application
import io.github.zerchicken.lightlock.recorder.Recorder

class LightLockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Recorder.init(this)
    }
}
