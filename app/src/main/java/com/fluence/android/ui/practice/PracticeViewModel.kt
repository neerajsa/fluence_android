package com.fluence.android.ui.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fluence.android.data.api.ApiException
import com.fluence.android.data.api.Feedback
import com.fluence.android.data.api.HintResponse
import com.fluence.android.data.api.TurnPayload
import com.fluence.android.media.capture.WavClip
import com.fluence.android.media.capture.WavRecorder
import com.fluence.android.ui.launch.ActiveSession
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val MAX_TURNS = 10

data class PracticeState(
    val turns: List<TurnPayload> = emptyList(),
    val hint: HintResponse? = null,
    val recording: Boolean = false,
    val elapsed: Int = 0,
    val clip: WavClip? = null,
    val busy: Boolean = false,
    val serverTurnLimit: Boolean = false,
    val uploadUncertain: Boolean = false,
    val error: String? = null,
    val feedbackTurnId: String? = null,
    val feedback: Feedback? = null,
    val reportDelayMs: Long? = null,
) {
    val atLimit get() = serverTurnLimit || turns.size >= MAX_TURNS
}

class PracticeViewModel(private val session: ActiveSession) : ViewModel() {
    private val mutable = MutableStateFlow(PracticeState(turns = session.initialTurns))
    val state = mutable.asStateFlow()
    private val sessionId = session.opening.sessionId
    @Volatile private var recorder: WavRecorder? = null
    private var capture: Job? = null

    fun startCapture() {
        if (!mutable.value.canAct() || mutable.value.atLimit || mutable.value.uploadUncertain) return
        val source = WavRecorder()
        recorder = source
        mutable.update { it.copy(recording = true, elapsed = 0, clip = null, error = null) }
        capture = viewModelScope.launch {
            try {
                val clip = source.record { seconds ->
                    mutable.update { if (recorder === source) it.copy(elapsed = seconds) else it }
                }
                mutable.update { if (recorder === source) it.copy(clip = clip) else it }
            } catch (error: IOException) {
                mutable.update { it.copy(error = error.message ?: "Could not record audio.") }
            } catch (error: SecurityException) {
                mutable.update { it.copy(error = "Microphone permission is required.") }
            } catch (error: IllegalStateException) {
                mutable.update { it.copy(error = "Could not use the microphone.") }
            } finally {
                if (recorder === source) {
                    recorder = null
                    mutable.update { it.copy(recording = false) }
                }
            }
        }
    }

    fun stopCapture() { recorder?.stop() }

    fun cancelCapture() {
        if (!mutable.value.recording) return
        recorder?.stop()
        recorder = null
        capture?.cancel()
        mutable.update { it.copy(recording = false, elapsed = 0) }
    }

    fun discardClip() { mutable.update { it.copy(clip = null) } }

    fun send() {
        val snapshot = mutable.value
        val clip = snapshot.clip ?: return
        if (snapshot.atLimit || snapshot.uploadUncertain) return
        action {
            try {
                val turn = session.api.turn(sessionId, clip).turnPayload
                mutable.update { it.copy(turns = it.turns + turn, clip = null, hint = null) }
            } catch (error: ApiException) {
                when {
                    error.status == 409 -> mutable.update { it.copy(serverTurnLimit = true) }
                    error.status >= 500 -> markUploadUncertain()
                    else -> throw error
                }
                if (error.status == 409) throw error
            } catch (error: IOException) {
                markUploadUncertain()
            }
        }
    }

    private fun markUploadUncertain() = mutable.update {
        it.copy(
            uploadUncertain = true,
            clip = null,
            error = "The upload result is unknown. It may have been saved, so it will not be resent.",
        )
    }

    fun hint() {
        val prior = mutable.value.hint
        if (prior?.hasMore == false) return
        action {
            val hint = session.api.hint(sessionId, prior?.hint?.level ?: 0)
            mutable.update { it.copy(hint = hint) }
        }
    }

    fun feedback(turn: TurnPayload) = action {
        val feedback = turn.feedbackSummary ?: session.api.feedback(turn.id)
        mutable.update { current ->
            current.copy(feedbackTurnId = turn.id, feedback = feedback,
                turns = current.turns.map { if (it.id == turn.id) it.copy(feedbackSummary = feedback) else it })
        }
    }

    fun closeFeedback() { mutable.update { it.copy(feedback = null, feedbackTurnId = null) } }

    fun finish() {
        val snapshot = mutable.value
        if (snapshot.turns.isEmpty() && !snapshot.uploadUncertain && !snapshot.serverTurnLimit) return
        action {
            val result = session.api.complete(sessionId)
            mutable.update { it.copy(clip = null, reportDelayMs = result.pollAfterMs) }
        }
    }

    private fun action(block: suspend () -> Unit) {
        if (!mutable.value.canAct()) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (error: IOException) {
                mutable.update { it.copy(error = error.message ?: "Server request failed.") }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    private fun PracticeState.canAct() = !busy && !recording && reportDelayMs == null
}
