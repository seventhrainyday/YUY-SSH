package com.pocketssh.lock

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-lock state and PIN storage (salted SHA-256). Settings live in private
 * SharedPreferences; the PIN itself is never stored in plaintext.
 */
@Singleton
class AppLockManager @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences("pocketssh_lock", Context.MODE_PRIVATE)

    private val _locked = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)
    fun hasPin(): Boolean = prefs.contains(KEY_PIN_HASH)
    fun isBiometricEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC, false)

    fun setPin(pin: String) {
        val salt = PinHasher.newSalt()
        prefs.edit()
            .putString(KEY_PIN_SALT, PinHasher.encode(salt))
            .putString(KEY_PIN_HASH, PinHasher.hash(pin, salt))
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null)?.let { runCatching { PinHasher.decode(it) }.getOrNull() }
            ?: return false
        val hash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return PinHasher.verify(pin, salt, hash)
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _locked.value = enabled
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun unlock() { _locked.value = false }
    fun lock() { if (isEnabled()) _locked.value = true }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_BIOMETRIC = "biometric"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_HASH = "pin_hash"
    }
}
