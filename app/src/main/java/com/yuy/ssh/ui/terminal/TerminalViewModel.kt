package com.yuy.ssh.ui.terminal

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import org.connectbot.terminal.TerminalEmulator
import javax.inject.Inject

/** Thin ViewModel over the app-scoped [SessionManager]. */
@HiltViewModel
class TerminalViewModel @Inject constructor(
    private val sessions: SessionManager,
    snippetRepository: SnippetRepository,
    private val appSettings: AppSettings,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionList: StateFlow<List<SessionManager.SessionUi>> = sessions.sessions
    val activeId: StateFlow<String?> = sessions.activeId
    val hostKeyPrompt: StateFlow<HostKeyPrompt?> = sessions.hostKeyPrompt

    val terminalThemeId = appSettings.terminalThemeId
    val terminalFontId = appSettings.terminalFontId
    val terminalBoldBright = appSettings.terminalBoldBright
    fun toggleBoldBright() {
        val next = !appSettings.terminalBoldBright.value
        appSettings.setTerminalBoldBright(next)
        sessions.applyBoldBright(next)
    }
    val terminalLetterSpacing = appSettings.terminalLetterSpacing
    fun setTerminalLetterSpacing(v: Float) = appSettings.setTerminalLetterSpacing(v)
    val terminalLineHeight = appSettings.terminalLineHeight
    fun setTerminalLineHeight(v: Float) = appSettings.setTerminalLineHeight(v)
    val terminalBgOpaque = appSettings.terminalBgOpaque
    val terminalBgAlpha = appSettings.terminalBgAlpha
    fun toggleTerminalBgOpaque() {
        appSettings.setTerminalBgOpaque(!appSettings.terminalBgOpaque.value)
        sessions.applyTerminalBgOpacity()
    }
    fun setTerminalBgAlpha(v: Float) {
        appSettings.setTerminalBgAlpha(v)
        sessions.applyTerminalBgOpacity()
    }
    val terminalCursorStyle = appSettings.terminalCursorStyle
    val terminalCursorBlink = appSettings.terminalCursorBlink
    val terminalImportedFontPath = appSettings.terminalImportedFontPath
    val terminalFontSp = appSettings.terminalFontSp
    val keepScreenOn = appSettings.keepScreenOn
    val keyboardTwoRows = appSettings.keyboardTwoRows
    val keyboardKeyOrder = appSettings.keyboardKeyOrder
    val haptics = appSettings.haptics

    // 1.7.3: terminal copy enhancements
    val copySmartJoin = appSettings.copySmartJoin
    fun setCopySmartJoin(v: Boolean) = appSettings.setCopySmartJoin(v)
    val linkDetectionEnabled = appSettings.linkDetectionEnabled
    fun setLinkDetectionEnabled(v: Boolean) = appSettings.setLinkDetectionEnabled(v)
    val clipboardHistoryEnabled = appSettings.clipboardHistoryEnabled
    fun setClipboardHistoryEnabled(v: Boolean) = appSettings.setClipboardHistoryEnabled(v)
    val clipboardHistory = appSettings.clipboardHistory
    fun recordClipboard(text: String) = appSettings.recordClipboard(text)
    fun clearClipboardHistory() = appSettings.clearClipboardHistory()

    val snippets: StateFlow<List<SnippetEntity>> = snippetRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        val connectionId = savedStateHandle.get<Long>("connectionId") ?: 0L
        if (connectionId != 0L) sessions.openOrActivate(connectionId)
    }

    fun emulatorFor(id: String): TerminalEmulator? = sessions.emulatorFor(id)
    fun setActive(id: String) = sessions.setActive(id)
    fun closeSession(id: String) = sessions.closeSession(id)
    fun answerHostKey(accept: Boolean) = sessions.answerHostKey(accept)
    fun toggleCtrl(id: String) = sessions.toggleCtrl(id)
    fun toggleAlt(id: String) = sessions.toggleAlt(id)
    fun sendSpecial(id: String, sequence: String) = sessions.sendSpecial(id, sequence)

    val recording = sessions.recording
    fun isLogging(id: String) = sessions.isLogging(id)
    fun startLogging(id: String) = sessions.startLogging(id)
    fun stopLogging(id: String): String? = sessions.stopLogging(id)

    val mouseMode = appSettings.mouseMode
    fun toggleMouseMode() = appSettings.setMouseMode(!appSettings.mouseMode.value)

    /** 5D: SGR mouse press+release at 1-based cell coordinates. */
    fun sendMouseClick(id: String, col: Int, row: Int, button: Int = 0) {
        val c = col.coerceAtLeast(1); val r = row.coerceAtLeast(1)
        sessions.sendSpecial(id, "\u001b[<${button};${c};${r}M")
        sessions.sendSpecial(id, "\u001b[<${button};${c};${r}m")
    }

    fun reconnectNow(id: String) = sessions.reconnectNow(id)

    /** Open another independent session for the same host as the active tab. */
    fun newSessionForActive() {
        val active = sessionList.value.firstOrNull { it.id == activeId.value } ?: return
        sessions.openNew(active.connectionId)
    }
    fun cancelReconnect(id: String) = sessions.cancelReconnect(id)

    fun setTerminalTheme(id: String) = appSettings.setTerminalThemeIdManual(id)
    fun applyTerminalTheme(id: String) = sessions.applyTerminalTheme(id)

    /** Cycles block -> underline -> bar and applies to all live sessions. */
    fun cycleCursorStyle() {
        val next = when (appSettings.terminalCursorStyle.value) {
            "block" -> "underline"
            "underline" -> "bar"
            else -> "block"
        }
        appSettings.setTerminalCursorStyle(next)
        sessions.applyCursorOverride(next, appSettings.terminalCursorBlink.value)
    }

    fun toggleCursorBlink() {
        val next = !appSettings.terminalCursorBlink.value
        appSettings.setTerminalCursorBlink(next)
        sessions.applyCursorOverride(appSettings.terminalCursorStyle.value, next)
    }
    fun nudgeFont(delta: Float) =
        appSettings.setTerminalFontSp((appSettings.terminalFontSp.value + delta).coerceIn(6f, 24f))

    /** 1.7.5: pinch-to-zoom persists the new font size (synced with the settings slider). */
    fun setTerminalFontSp(v: Float) = appSettings.setTerminalFontSp(v.coerceIn(6f, 24f))
    fun setTerminalFontId(id: String) = appSettings.setTerminalFontId(id)
    fun setKeepScreenOn(v: Boolean) = appSettings.setKeepScreenOn(v)
    fun setKeyboardTwoRows(v: Boolean) = appSettings.setKeyboardTwoRows(v)
    fun setKeyboardKeyOrder(labels: List<String>) = appSettings.setKeyboardKeyOrder(labels)

    /** Send a snippet's command to the active session, followed by Enter (CR). */
    fun sendSnippet(command: String) {
        val id = sessions.activeId.value ?: return
        sessions.sendSpecial(id, command + "\r")
    }

    /** 1.7.3: paste raw text into the active session (no Enter). */
    /** 1.13：清除终端（清 scrollback + 清屏）。 */
    fun clearTerminal(id: String) {
        sessions.emulatorFor(id)?.let { e ->
            runCatching { e.clearScrollback() }
            runCatching { e.clearScreen() }
        }
    }

    fun sendText(text: String) {
        val id = sessions.activeId.value ?: return
        sessions.sendSpecial(id, text)
    }
}
