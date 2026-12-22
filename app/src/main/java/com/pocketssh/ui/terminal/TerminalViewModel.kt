package com.pocketssh.ui.terminal

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.pocketssh.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import org.connectbot.terminal.TerminalEmulator
import javax.inject.Inject

/** Thin ViewModel over the app-scoped [SessionManager]. */
@HiltViewModel
class TerminalViewModel @Inject constructor(
    private val sessions: SessionManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionList: StateFlow<List<SessionManager.SessionUi>> = sessions.sessions
    val activeId: StateFlow<String?> = sessions.activeId
    val hostKeyPrompt: StateFlow<HostKeyPrompt?> = sessions.hostKeyPrompt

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
}
