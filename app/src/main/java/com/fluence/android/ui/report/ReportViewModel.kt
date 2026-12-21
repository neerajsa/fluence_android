package com.fluence.android.ui.report

import androidx.lifecycle.ViewModel
import com.fluence.android.data.api.Report
import com.fluence.android.data.api.ReportResponse
import com.fluence.android.ui.launch.ActiveSession
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ReportState(val report: Report? = null, val error: String? = null)

class ReportViewModel(private val session: ActiveSession) : ViewModel() {
    private val mutable = MutableStateFlow(ReportState())
    val state = mutable.asStateFlow()

    suspend fun poll(initialDelayMs: Long) {
        if (mutable.value.report != null) return
        mutable.value = ReportState()
        try {
            var wait = initialDelayMs
            while (true) {
                delay(wait)
                when (val response = session.api.report(session.opening.sessionId)) {
                    is ReportResponse.Completed -> {
                        mutable.value = ReportState(report = response.report)
                        return
                    }
                    is ReportResponse.Pending -> wait = response.pollAfterMs.coerceAtLeast(250)
                }
            }
        } catch (error: IOException) {
            mutable.value = ReportState(error = error.message ?: "Could not load the report.")
        }
    }
}
