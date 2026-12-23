package com.yuy.ssh

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.lock.AppLockManager
import com.yuy.ssh.ui.PendingNav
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
        handleIntent(intent)
        setContent {
            val themeMode by appSettings.themeMode.collectAsStateWithLifecycle()
            val appThemeId by appSettings.appThemeId.collectAsStateWithLifecycle()
            val dynamicColor by appSettings.dynamicColor.collectAsStateWithLifecycle()
            val glassEnabled by appSettings.glassEnabled.collectAsStateWithLifecycle()
            val glassDim by appSettings.glassDim.collectAsStateWithLifecycle()
            val wallpaperUri by appSettings.wallpaperUri.collectAsStateWithLifecycle()
            val secureScreen by appSettings.secureScreen.collectAsStateWithLifecycle()
            LaunchedEffect(secureScreen) {
                if (secureScreen) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            YuySshTheme(
                themeMode = themeMode,
                appThemeId = appThemeId,
                dynamicColor = dynamicColor,
                glassEnabled = glassEnabled,
                glassDim = glassDim,
                wallpaperUri = wallpaperUri,
            ) {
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        // 5D: refresh the home-screen widget after host data may have changed.
        lifecycleScope.launch {
            com.yuy.ssh.widget.HostsWidgetUpdater.refresh(applicationContext)
        }
    }

    private fun handleIntent(i: Intent?) {
        val id = i?.getLongExtra("hostId", -1L) ?: -1L
        if (id > 0) PendingNav.openHostId.value = id
        val sid = com.yuy.ssh.shortcut.AppShortcuts.hostIdFrom(i)
        if (sid > 0) PendingNav.openTerminalId.value = sid
    }
}
