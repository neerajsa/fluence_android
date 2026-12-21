package com.fluence.android.ui.history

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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fluence.android.data.api.SessionStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HistoryScreen(state: HistoryState, retry: () -> Unit, openReport: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        val error = state.error
        when {
            state.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
            error != null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(error, color = MaterialTheme.colorScheme.error)
                Button(onClick = retry) { Text("Retry history") }
            }
            state.sessions.isEmpty() -> Text(
                "No sessions yet. Start a scenario to build your history.",
                Modifier.padding(16.dp),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.sessions, key = { it.id }) { session ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(session.scenarioTitle, style = MaterialTheme.typography.titleLarge)
                        Text(sessionDate.format(Instant.parse(session.createdAt).atZone(ZoneId.systemDefault())))
                        Text("${session.config.targetLanguageTag} · Level ${session.config.difficulty} · ${session.config.interactionStyle}")
                        when (session.status) {
                            SessionStatus.ACTIVE -> Text("Unfinished · Reopening is not available")
                            SessionStatus.REPORT_PENDING -> Text("Report pending")
                            SessionStatus.COMPLETED -> Text("Completed")
                        }
                        if (session.status != SessionStatus.ACTIVE) {
                            Button(onClick = { openReport(session.id) }) { Text("View report") }
                        }
                    }
                }
            }
        }
    }
}

private val sessionDate = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
