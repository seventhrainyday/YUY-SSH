package com.yuy.ssh.data.settings

import android.content.Context
import android.content.res.Configuration
import com.yuy.ssh.ui.theme.AppThemes
import com.yuy.ssh.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Small preference store for appearance / terminal options (SharedPreferences). */
@Singleton
class AppSettings @Inject constructor(@ApplicationContext private val context: Context) {

    private val prefs = context.getSharedPreferences("yuy_settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(ThemeMode.fromName(prefs.getString(K_THEME, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()
    fun setThemeMode(v: ThemeMode) {
        _themeMode.value = v
        prefs.edit().putString(K_THEME, v.name).apply()
        applyTerminalFollowIfNeeded()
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

    // ---- 5C: terminal font ----
    private val _terminalFontId = MutableStateFlow(prefs.getString(K_TERM_FONT, null) ?: "system")
    val terminalFontId: StateFlow<String> = _terminalFontId.asStateFlow()
    fun setTerminalFontId(v: String) {
        _terminalFontId.value = v
        prefs.edit().putString(K_TERM_FONT, v).apply()
    }

    private val _terminalImportedFontPath = MutableStateFlow(prefs.getString(K_TERM_FONT_PATH, null))
    val terminalImportedFontPath: StateFlow<String?> = _terminalImportedFontPath.asStateFlow()
    fun setTerminalImportedFontPath(v: String) {
        _terminalImportedFontPath.value = v
        prefs.edit().putString(K_TERM_FONT_PATH, v).apply()
    }

    // ---- 5C: terminal cursor ----
    private val _terminalCursorStyle = MutableStateFlow(prefs.getString(K_TERM_CURSOR, null) ?: "block")
    val terminalCursorStyle: StateFlow<String> = _terminalCursorStyle.asStateFlow()
    fun setTerminalCursorStyle(v: String) {
        _terminalCursorStyle.value = v
        prefs.edit().putString(K_TERM_CURSOR, v).apply()
    }

    private val _terminalCursorBlink = MutableStateFlow(prefs.getBoolean(K_TERM_BLINK, false))
    val terminalCursorBlink: StateFlow<Boolean> = _terminalCursorBlink.asStateFlow()
    fun setTerminalCursorBlink(v: Boolean) {
        _terminalCursorBlink.value = v
        prefs.edit().putBoolean(K_TERM_BLINK, v).apply()
    }

    // ---- 5B/5C: terminal background translucency ----
    private val _terminalBgOpaque = MutableStateFlow(prefs.getBoolean(K_TERM_BG_OPAQUE, true))
    val terminalBgOpaque: StateFlow<Boolean> = _terminalBgOpaque.asStateFlow()
    fun setTerminalBgOpaque(v: Boolean) {
        _terminalBgOpaque.value = v
        prefs.edit().putBoolean(K_TERM_BG_OPAQUE, v).apply()
    }

    private val _terminalBgAlpha = MutableStateFlow(prefs.getFloat(K_TERM_BG_ALPHA, 0.86f))
    val terminalBgAlpha: StateFlow<Float> = _terminalBgAlpha.asStateFlow()
    fun setTerminalBgAlpha(v: Float) {
        val a = v.coerceIn(0.35f, 1f)
        _terminalBgAlpha.value = a
        prefs.edit().putFloat(K_TERM_BG_ALPHA, a).apply()
    }

    /** Effective alpha for the terminal default background (1 = opaque). */
    fun effectiveTerminalBgAlpha(): Float = if (_terminalBgOpaque.value) 1f else _terminalBgAlpha.value

    // ---- 5C: terminal line height ----
    private val _terminalLineHeight = MutableStateFlow(prefs.getFloat(K_TERM_LINE_H, 1f))
    val terminalLineHeight: StateFlow<Float> = _terminalLineHeight.asStateFlow()
    fun setTerminalLineHeight(v: Float) {
        val sc = v.coerceIn(0.9f, 1.6f)
        _terminalLineHeight.value = sc
        prefs.edit().putFloat(K_TERM_LINE_H, sc).apply()
    }

    // ---- 5C: bold uses bright ANSI colours ----
    private val _terminalBoldBright = MutableStateFlow(prefs.getBoolean(K_TERM_BOLD_BRIGHT, true))
    val terminalBoldBright: StateFlow<Boolean> = _terminalBoldBright.asStateFlow()
    fun setTerminalBoldBright(v: Boolean) {
        _terminalBoldBright.value = v
        prefs.edit().putBoolean(K_TERM_BOLD_BRIGHT, v).apply()
    }

    // ---- 5C: terminal letter spacing (em) ----
    private val _terminalLetterSpacing = MutableStateFlow(prefs.getFloat(K_TERM_LETTER_SP, 0f))
    val terminalLetterSpacing: StateFlow<Float> = _terminalLetterSpacing.asStateFlow()
    fun setTerminalLetterSpacing(v: Float) {
        val sp = v.coerceIn(-0.05f, 0.25f)
        _terminalLetterSpacing.value = sp
        prefs.edit().putFloat(K_TERM_LETTER_SP, sp).apply()
    }

    // ---- 5D: OSC 52 clipboard write from remote programs (default OFF) ----
    private val _osc52Enabled = MutableStateFlow(prefs.getBoolean(K_OSC52, false))
    val osc52Enabled: StateFlow<Boolean> = _osc52Enabled.asStateFlow()
    fun setOsc52Enabled(v: Boolean) {
        _osc52Enabled.value = v
        prefs.edit().putBoolean(K_OSC52, v).apply()
    }

    // ---- 5D: mouse mode (touch -> SGR mouse events for tmux/vim) ----
    private val _mouseMode = MutableStateFlow(prefs.getBoolean(K_MOUSE_MODE, false))
    val mouseMode: StateFlow<Boolean> = _mouseMode.asStateFlow()
    fun setMouseMode(v: Boolean) {
        _mouseMode.value = v
        prefs.edit().putBoolean(K_MOUSE_MODE, v).apply()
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

    // ---- 5B: app theme (glass), dynamic colour, glass switches, terminal follow ----

    private val _appThemeId = MutableStateFlow(prefs.getString(K_APP_THEME, null) ?: AppThemes.DEFAULT_ID)
    val appThemeId: StateFlow<String> = _appThemeId.asStateFlow()
    fun setAppThemeId(v: String) {
        _appThemeId.value = v
        prefs.edit().putString(K_APP_THEME, v).apply()
        applyTerminalFollowIfNeeded()
    }

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean(K_DYN, false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()
    fun setDynamicColor(v: Boolean) {
        _dynamicColor.value = v
        prefs.edit().putBoolean(K_DYN, v).apply()
    }

    private val _glassEnabled = MutableStateFlow(prefs.getBoolean(K_GLASS, true))
    val glassEnabled: StateFlow<Boolean> = _glassEnabled.asStateFlow()
    fun setGlassEnabled(v: Boolean) {
        _glassEnabled.value = v
        prefs.edit().putBoolean(K_GLASS, v).apply()
    }

    private val _glassDim = MutableStateFlow(prefs.getBoolean(K_GLASS_DIM, false))
    val glassDim: StateFlow<Boolean> = _glassDim.asStateFlow()
    fun setGlassDim(v: Boolean) {
        _glassDim.value = v
        prefs.edit().putBoolean(K_GLASS_DIM, v).apply()
    }

    private val _wallpaperUri = MutableStateFlow(prefs.getString(K_WALLPAPER, null))
    val wallpaperUri: StateFlow<String?> = _wallpaperUri.asStateFlow()
    fun setWallpaperUri(v: String?) {
        _wallpaperUri.value = v
        prefs.edit().apply { if (v == null) remove(K_WALLPAPER) else putString(K_WALLPAPER, v) }.apply()
    }

    private val _terminalFollowApp = MutableStateFlow(prefs.getBoolean(K_TERM_FOLLOW, false))
    val terminalFollowApp: StateFlow<Boolean> = _terminalFollowApp.asStateFlow()
    fun setTerminalFollowApp(v: Boolean) {
        _terminalFollowApp.value = v
        prefs.edit().putBoolean(K_TERM_FOLLOW, v).apply()
        if (v) applyTerminalFollowIfNeeded()
    }

    /** Manual terminal theme choice turns "follow app theme" off. */
    fun setTerminalThemeIdManual(v: String) {
        if (_terminalFollowApp.value) {
            _terminalFollowApp.value = false
            prefs.edit().putBoolean(K_TERM_FOLLOW, false).apply()
        }
        setTerminalThemeId(v)
    }

    fun isDarkResolved(): Boolean {
        val spec = AppThemes.byId(_appThemeId.value)
        return when {
            spec.darkOnly -> true
            _themeMode.value == ThemeMode.DARK -> true
            _themeMode.value == ThemeMode.LIGHT -> false
            else -> (context.applicationContext.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    /** 5B: when "terminal follows app theme" is on, keep terminalThemeId in sync. */
    fun applyTerminalFollowIfNeeded() {
        if (!_terminalFollowApp.value) return
        val spec = AppThemes.byId(_appThemeId.value)
        val paired = AppThemes.pairedTerminal(spec, isDarkResolved())
        if (_terminalThemeId.value != paired) setTerminalThemeId(paired)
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
        const val K_APP_THEME = "app_theme"
        const val K_DYN = "dynamic_color"
        const val K_GLASS = "glass_enabled"
        const val K_GLASS_DIM = "glass_dim"
        const val K_WALLPAPER = "wallpaper_uri"
        const val K_TERM_FOLLOW = "terminal_follow_app"
        const val K_TERM_FONT = "terminal_font_id"
        const val K_TERM_FONT_PATH = "terminal_font_path"
        const val K_TERM_CURSOR = "terminal_cursor_style"
        const val K_TERM_BLINK = "terminal_cursor_blink"
        const val K_TERM_BG_OPAQUE = "terminal_bg_opaque"
        const val K_TERM_BG_ALPHA = "terminal_bg_alpha"
        const val K_TERM_LINE_H = "terminal_line_height"
        const val K_TERM_BOLD_BRIGHT = "terminal_bold_bright"
        const val K_TERM_LETTER_SP = "terminal_letter_spacing"
        const val K_OSC52 = "osc52_enabled"
        const val K_MOUSE_MODE = "terminal_mouse_mode"
    }
}
