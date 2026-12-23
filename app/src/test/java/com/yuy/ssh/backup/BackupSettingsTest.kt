package com.yuy.ssh.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.yuy.ssh.data.crypto.Cipher
import com.yuy.ssh.data.crypto.SecretEnvelope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Random

/** 5B: app settings (theme choice etc.) are part of the encrypted backup. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupSettingsTest {

    private class SimpleCipher : Cipher {
        override fun encrypt(plaintext: ByteArray): SecretEnvelope {
            val iv = ByteArray(12).also { Random().nextBytes(it) }
            return SecretEnvelope(ByteArray(plaintext.size) { i -> (plaintext[i].toInt() xor iv[i % 12].toInt()).toByte() }, iv, 1)
        }
        override fun decrypt(e: SecretEnvelope) =
            ByteArray(e.ciphertext.size) { i -> (e.ciphertext[i].toInt() xor e.iv[i % 12].toInt()).toByte() }
    }

    private fun clearPrefs() {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("yuy_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun manager(): Triple<BackupManager, AppSettings, AppDatabase> {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val secrets = SecretsStore(db.secretDao(), SimpleCipher())
        val repo = ConnectionRepository(db.connectionDao(), db.groupDao(), db.tagDao(), db.proxyDao(), secrets)
        val settings = AppSettings(ApplicationProvider.getApplicationContext())
        val bm = BackupManager(repo, SnippetRepository(db.snippetDao()), PortForwardRepository(db.portForwardDao()),
            db.knownHostDao(), db.identityDao(), db.authDao(), db, secrets, settings)
        return Triple(bm, settings, db)
    }

    @Test
    fun settings_roundtrip() = runBlocking {
        clearPrefs()
        val (srcBm, srcSettings, _) = manager()
        srcSettings.setAppThemeId("sakura")
        srcSettings.setThemeMode(ThemeMode.DARK)
        srcSettings.setTerminalThemeId("dracula")
        srcSettings.setTerminalFontSp(15f)
        srcSettings.setGlassDim(true)
        srcSettings.setGlassEnabled(true)
        srcSettings.setKeyboardTwoRows(true)
        srcSettings.setKeyboardKeyOrder(listOf("Esc", "Tab", "Ctrl"))
        val payload = srcBm.exportEncrypted("pw")

        clearPrefs()
        val (dstBm, dstSettings, _) = manager()
        dstBm.importEncrypted("pw", payload)

        assertEquals("sakura", dstSettings.appThemeId.value)
        assertEquals(ThemeMode.DARK, dstSettings.themeMode.value)
        assertEquals("dracula", dstSettings.terminalThemeId.value)
        assertEquals(15f, dstSettings.terminalFontSp.value, 0.01f)
        assertTrue(dstSettings.glassDim.value)
        assertTrue(dstSettings.keyboardTwoRows.value)
        assertEquals(listOf("Esc", "Tab", "Ctrl"), dstSettings.keyboardKeyOrder.value)
    }
}
