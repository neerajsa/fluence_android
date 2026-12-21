package com.fluence.android.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fluence.android.data.api.ApiException
import com.fluence.android.data.api.FluenceApi
import com.fluence.android.data.api.HistorySession
import com.fluence.android.data.api.SessionDetail
import com.fluence.android.data.api.SessionDetailResponse
import com.fluence.android.data.api.SessionStatus
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryState(
    val sessions: List<HistorySession> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val resumingId: String? = null,
    val resumeError: String? = null,
    val redirectedReport: SessionDetail? = null,
)

class HistoryViewModel(private val serverApi: () -> FluenceApi) : ViewModel() {
    private val mutable = MutableStateFlow(HistoryState())
    val state = mutable.asStateFlow()
    private var loading: Boolean = false

    fun refresh() {
        if (loading) return
        loading = true
        mutable.value = mutable.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val sessions = serverApi().listSessions().sessions
                mutable.update { it.copy(sessions = sessions, loading = false) }
            } catch (error: IOException) {
                mutable.value = mutable.value.copy(
                    loading = false,
                    error = error.message ?: "Could not load session history.",
                )
            } finally {
                loading = false
            }
        }
    }

    suspend fun resume(sessionId: String, open: (SessionDetailResponse) -> Unit) {
        if (mutable.value.resumingId != null) return
        mutable.update { it.copy(resumingId = sessionId, resumeError = null) }
        try {
            val detail = serverApi().getSessionDetail(sessionId)
            if (detail.session.status != SessionStatus.ACTIVE) {
                mutable.update { it.copy(redirectedReport = detail.session) }
            }
            open(detail)
        } catch (error: IOException) {
            val message = when ((error as? ApiException)?.status) {
                404, 405 -> "This session couldn't be reopened. It may no longer be available, or the server doesn't support resuming sessions yet."
                else -> "Could not reopen this session. Try again."
            }
            mutable.update { it.copy(resumeError = message) }
        } finally {
            mutable.update { it.copy(resumingId = null) }
        }
    }
}
