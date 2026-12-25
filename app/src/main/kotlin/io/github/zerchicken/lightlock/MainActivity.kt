package io.github.zerchicken.lightlock

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import io.github.zerchicken.lightlock.notice.ActiveNotice
import io.github.zerchicken.lightlock.ui.ConsentGate
import io.github.zerchicken.lightlock.ui.LightLockTheme
import io.github.zerchicken.lightlock.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { ActiveNotice.sync() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LightLockTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainScreen()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The app is on screen: show or hide the notification to match the master switch (it may have been refused earlier).
        ActiveNotice.sync()
        if (!ConsentGate.pending(this) && ActiveNotice.shouldAskPermission(this)) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
