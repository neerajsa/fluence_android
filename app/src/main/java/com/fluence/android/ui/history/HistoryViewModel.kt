package com.fluence.android.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fluence.android.data.api.FluenceApi
import com.fluence.android.data.api.HistorySession
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HistoryState(
    val sessions: List<HistorySession> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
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
                mutable.value = HistoryState(serverApi().listSessions().sessions, loading = false)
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
}
