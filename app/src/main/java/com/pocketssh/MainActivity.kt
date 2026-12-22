package com.pocketssh

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketssh.lock.AppLockManager
import com.pocketssh.ui.PocketSshApp
import com.pocketssh.ui.lock.LockScreen
import com.pocketssh.ui.theme.PocketSshTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var appLockManager: AppLockManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PocketSshTheme {
                val locked by appLockManager.locked.collectAsStateWithLifecycle()
                if (locked) {
                    LockScreen(
                        appLockManager = appLockManager,
                        onUnlocked = { appLockManager.unlock() },
                    )
                } else {
                    PocketSshApp()
                }
            }
        }
    }
}
