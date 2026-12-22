package com.yuy.ssh

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.lock.AppLockManager
import com.yuy.ssh.ui.YuySshApp
import com.yuy.ssh.ui.lock.LockScreen
import com.yuy.ssh.ui.theme.YuySshTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var appLockManager: AppLockManager

    @Inject
    lateinit var appSettings: AppSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by appSettings.themeMode.collectAsStateWithLifecycle()
            YuySshTheme(themeMode = themeMode) {
                val locked by appLockManager.locked.collectAsStateWithLifecycle()
                if (locked) {
                    LockScreen(
                        appLockManager = appLockManager,
                        onUnlocked = { appLockManager.unlock() },
                    )
                } else {
                    YuySshApp()
                }
            }
        }
    }
}
