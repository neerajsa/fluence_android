package com.fluence.android.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.fluence.android.data.api.FluenceApi
import com.fluence.android.data.api.ReviewGrade
import com.fluence.android.data.api.ReviewQueue
import com.fluence.android.data.api.ReviewSchedule
import com.fluence.android.data.api.ReviewSource
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class ReviewState(
    val queue: ReviewQueue? = null,
    val loading: Boolean = true,
    val index: Int = 0,
    val revealed: Boolean = false,
    val grading: Boolean = false,
    val error: String? = null,
    val previousBox: Int? = null,
    val lastSchedule: ReviewSchedule? = null,
)

internal class ReviewViewModel(private val api: () -> FluenceApi) : ViewModel() {
    private val mutable = MutableStateFlow(ReviewState())
    val state = mutable.asStateFlow()
    private val server by lazy(api)

    init { load() }

    fun load() {
        mutable.value = ReviewState()
        viewModelScope.launch {
            try {
                mutable.value = ReviewState(queue = server.reviewQueue(), loading = false)
            } catch (error: IOException) {
                mutable.value = ReviewState(loading = false, error = error.message ?: "Could not load review.")
            }
        }
    }

    fun reveal() { mutable.value = mutable.value.copy(revealed = true) }

    fun grade(grade: ReviewGrade) {
        val current = mutable.value
        val card = current.queue?.items?.getOrNull(current.index) ?: return
        if (!current.revealed || current.grading) return
        mutable.value = current.copy(grading = true, error = null)
        viewModelScope.launch {
            try {
                val schedule = server.gradeReview(card.id, grade).item.schedule
                mutable.value = current.copy(
                    index = current.index + 1, revealed = false, error = null,
                    previousBox = card.schedule.box, lastSchedule = schedule,
                )
            } catch (error: IOException) {
                mutable.value = current.copy(error = error.message ?: "Could not save your grade.")
            }
        }
    }
}

@Composable
internal fun ReviewScreen(model: ReviewViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val queue = state.queue
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.loading) {
            CircularProgressIndicator()
            return@Column
        }
        if (queue == null) {
            Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
            Button(onClick = model::load) { Text("Retry review") }
            return@Column
        }
        Text(
            if (queue.dueCount == 0) "You're all caught up."
            else "${queue.dueCount} due at start",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text("${queue.totalCount} saved overall")
        val card = queue.items.getOrNull(state.index)
        val schedule = state.lastSchedule
        if (schedule != null) {
            val interval = if (schedule.intervalDays == 1) "1 day" else "${schedule.intervalDays} days"
            Text("Last card: Box ${state.previousBox} → Box ${schedule.box} · Due in $interval")
        }
        when {
            queue.items.isEmpty() -> Text("Nothing is due now. Save vocabulary from a session or a mistake from the log.")
            card == null -> {
                Text("You reviewed ${state.index} of ${queue.items.size} cards in this batch.")
                Button(onClick = model::load) { Text("Check for more due cards") }
            }
            else -> {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Card ${state.index + 1} of ${queue.items.size} · Box ${card.schedule.box}")
                        when (val source = card.source) {
                            is ReviewSource.Vocabulary -> {
                                Text(source.entry.category.replaceFirstChar { it.titlecase() })
                                Text(source.entry.text, style = MaterialTheme.typography.headlineSmall)
                                if (state.revealed) Text(source.entry.translation)
                            }
                            is ReviewSource.Mistake -> {
                                Text("Mistake · Recall the correction")
                                Text(source.prompt.text, style = MaterialTheme.typography.headlineSmall)
                                if (state.revealed) {
                                    Text(source.answer.text, style = MaterialTheme.typography.titleMedium)
                                    Text(source.explanation.text)
                                }
                            }
                        }
                    }
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.revealed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { model.grade(ReviewGrade.AGAIN) }, enabled = !state.grading) {
                            Text("Again")
                        }
                        Button(onClick = { model.grade(ReviewGrade.GOOD) }, enabled = !state.grading) { Text("Good") }
                    }
                } else {
                    Button(onClick = model::reveal) { Text("Reveal answer") }
                }
            }
        }
    }
}
