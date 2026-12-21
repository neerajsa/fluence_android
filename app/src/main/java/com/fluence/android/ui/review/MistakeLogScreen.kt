package com.fluence.android.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fluence.android.data.api.FluenceApi
import com.fluence.android.data.api.MistakeList
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun MistakeLogScreen(api: () -> FluenceApi, openReport: (String) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<MistakeList?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val enrollment = rememberEnrollment<String>(Unit) { api().enrollMistake(it) }
    LaunchedEffect(attempt) {
        error = null
        try {
            result = api().mistakes()
        } catch (failure: IOException) {
            error = failure.message ?: "Could not load the mistake log."
        }
    }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Weak points", style = MaterialTheme.typography.headlineSmall)
            Text("Review corrections collected across your practice sessions.")
        }
        val mistakes = result?.mistakes
        val failure = error
        when {
            failure != null -> item {
                Text(failure, color = MaterialTheme.colorScheme.error)
                Button(onClick = { attempt++ }) { Text("Retry mistake log") }
            }
            mistakes == null -> item { CircularProgressIndicator() }
            mistakes.isEmpty() -> item { Text("No recurring mistakes yet.") }
            else -> items(mistakes, key = { it.id }) { mistake ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val type = when (mistake.type) {
                            "grammar" -> "Grammar"
                            "word_choice" -> "Word choice"
                            "register" -> "Register"
                            "pronunciation_hint" -> "Pronunciation"
                            else -> mistake.type.replace('_', ' ').replaceFirstChar { it.titlecase() }
                        }
                        Text("$type · Seen ${mistake.occurrenceCount}×", style = MaterialTheme.typography.labelLarge)
                        Text("${mistake.sourceText.text} → ${mistake.replacementText.text}",
                            style = MaterialTheme.typography.titleMedium)
                        Text(mistake.explanation.text)
                        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                            .withZone(ZoneId.systemDefault()).format(Instant.parse(mistake.lastSeenAt))
                        TextButton(onClick = { openReport(mistake.lastOccurrence.sessionId) }) {
                            Text("Last seen $date · View report")
                        }
                        SaveToReview(mistake.id, enrollment)
                    }
                }
            }
        }
    }
}
