package com.yuy.ssh.data.settings

import android.content.Context
import com.yuy.ssh.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Small preference store for appearance / terminal options (SharedPreferences). */
@Singleton
class AppSettings @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences("yuy_settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(ThemeMode.fromName(prefs.getString(K_THEME, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()
    fun setThemeMode(v: ThemeMode) {
        _themeMode.value = v
        prefs.edit().putString(K_THEME, v.name).apply()
    }

    private val _terminalThemeId = MutableStateFlow(prefs.getString(K_TERM_THEME, null) ?: "midnight")
    val terminalThemeId: StateFlow<String> = _terminalThemeId.asStateFlow()
    fun setTerminalThemeId(v: String) {
        _terminalThemeId.value = v
        prefs.edit().putString(K_TERM_THEME, v).apply()
    }

    private val _terminalFontSp = MutableStateFlow(prefs.getFloat(K_FONT, 12f))
    val terminalFontSp: StateFlow<Float> = _terminalFontSp.asStateFlow()
    fun setTerminalFontSp(v: Float) {
        _terminalFontSp.value = v
        prefs.edit().putFloat(K_FONT, v).apply()
    }

    private val _keepScreenOn = MutableStateFlow(prefs.getBoolean(K_KEEP_ON, false))
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()
    fun setKeepScreenOn(v: Boolean) {
        _keepScreenOn.value = v
        prefs.edit().putBoolean(K_KEEP_ON, v).apply()
    }

    private val _keyboardTwoRows = MutableStateFlow(prefs.getBoolean(K_KB2, false))
    val keyboardTwoRows: StateFlow<Boolean> = _keyboardTwoRows.asStateFlow()
    fun setKeyboardTwoRows(v: Boolean) {
        _keyboardTwoRows.value = v
        prefs.edit().putBoolean(K_KB2, v).apply()
    }

    private val _haptics = MutableStateFlow(prefs.getBoolean(K_HAPTIC, true))
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()
    fun setHaptics(v: Boolean) {
        _haptics.value = v
        prefs.edit().putBoolean(K_HAPTIC, v).apply()
    }

    private val _keyboardKeyOrder = MutableStateFlow(parseOrder(prefs.getString(K_KB_ORDER, null)))
    val keyboardKeyOrder: StateFlow<List<String>> = _keyboardKeyOrder.asStateFlow()
    fun setKeyboardKeyOrder(v: List<String>) {
        _keyboardKeyOrder.value = v
        prefs.edit().putString(K_KB_ORDER, v.joinToString(",")).apply()
    }

    private fun parseOrder(s: String?): List<String> =
        s?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    // ---- snippet favorites ----
    private val _favoriteSnippets = MutableStateFlow(parseLongSet(prefs.getString(K_FAV_SNIPPETS, null)))
    val favoriteSnippets: StateFlow<Set<Long>> = _favoriteSnippets.asStateFlow()
    fun toggleFavoriteSnippet(id: Long) {
        val next = _favoriteSnippets.value.let { if (id in it) it - id else it + id }
        _favoriteSnippets.value = next
        prefs.edit().putString(K_FAV_SNIPPETS, next.joinToString(",")).apply()
    }
    private fun parseLongSet(s: String?): Set<Long> =
        s?.split(",")?.mapNotNull { it.trim().toLongOrNull() }?.toSet() ?: emptySet()

    // ---- security extras ----
    private val _secureScreen = MutableStateFlow(prefs.getBoolean(K_SECURE, false))
    val secureScreen: StateFlow<Boolean> = _secureScreen.asStateFlow()
    fun setSecureScreen(v: Boolean) {
        _secureScreen.value = v
        prefs.edit().putBoolean(K_SECURE, v).apply()
    }

    private val _expiryReminderEnabled = MutableStateFlow(prefs.getBoolean(K_EXPIRY_REMINDER, false))
    val expiryReminderEnabled: StateFlow<Boolean> = _expiryReminderEnabled.asStateFlow()
    fun setExpiryReminderEnabled(v: Boolean) {
        _expiryReminderEnabled.value = v
        prefs.edit().putBoolean(K_EXPIRY_REMINDER, v).apply()
    }

    private val _clearClipboardOnBackground = MutableStateFlow(prefs.getBoolean(K_CLEAR_CLIP, false))
    val clearClipboardOnBackground: StateFlow<Boolean> = _clearClipboardOnBackground.asStateFlow()
    fun setClearClipboardOnBackground(v: Boolean) {
        _clearClipboardOnBackground.value = v
        prefs.edit().putBoolean(K_CLEAR_CLIP, v).apply()
    }

    private companion object {
        const val K_THEME = "theme_mode"
        const val K_TERM_THEME = "terminal_theme"
        const val K_FONT = "terminal_font_sp"
        const val K_KEEP_ON = "keep_screen_on"
        const val K_KB2 = "keyboard_two_rows"
        const val K_HAPTIC = "haptics"
        const val K_KB_ORDER = "keyboard_key_order"
        const val K_SECURE = "secure_screen"
        const val K_CLEAR_CLIP = "clear_clipboard_bg"
        const val K_EXPIRY_REMINDER = "expiry_reminder"
        const val K_FAV_SNIPPETS = "favorite_snippets"
    }
}
