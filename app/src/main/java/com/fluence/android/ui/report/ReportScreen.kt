package com.fluence.android.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.fluence.android.data.api.DisplayText
import com.fluence.android.data.api.VocabularyEntry
import com.fluence.android.ui.GlossedText
import com.fluence.android.ui.formatScore
import com.fluence.android.ui.practice.Vocabulary
import com.fluence.android.ui.review.rememberEnrollment

@Composable
fun ReportScreen(
    model: ReportViewModel,
    fallbackVocabulary: List<VocabularyEntry>,
    initialDelay: Long,
    home: () -> Unit,
    exitLabel: String = "Return to scenarios",
    loadSessionVocabulary: Boolean = false,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val enrollment = rememberEnrollment(model, model::enrollVocabulary)
    var attempt by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, model, attempt) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.poll(initialDelay)
        }
    }
    LaunchedEffect(lifecycle, model, loadSessionVocabulary) {
        if (loadSessionVocabulary) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.loadVocabulary() }
        }
    }
    val vocabulary = state.vocabulary ?: fallbackVocabulary
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val report = state.report
        val error = state.error
        when {
            report != null -> {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(report.overall.label, style = MaterialTheme.typography.titleLarge)
                        Text("${formatScore(report.overall.score, decimalPlaces = 0)} / 100",
                            style = MaterialTheme.typography.displaySmall)
                        GlossedText(report.overall.summary.text, report.overall.summary.tokenGlosses)
                    }
                }
                if (report.rubric.isNotEmpty()) Section("Rubric") {
                    report.rubric.forEach {
                        Text("${it.category} · ${formatScore(it.score, decimalPlaces = 0)} / 100",
                            style = MaterialTheme.typography.titleSmall)
                        GlossedText(it.rationale.text, it.rationale.tokenGlosses)
                    }
                }
                Points("Strengths", report.strengths)
                Points("Growth areas", report.growthAreas)
                Points("Next steps", report.nextSteps)
                if (report.sessionExamples.isNotEmpty()) Section("Session examples") {
                    report.sessionExamples.forEach {
                        GlossedText(it.original.text, it.original.tokenGlosses, MaterialTheme.typography.titleSmall)
                        GlossedText("→ ${it.improved.text}", it.improved.tokenGlosses, MaterialTheme.typography.titleSmall)
                        GlossedText(it.explanation.text, it.explanation.tokenGlosses)
                    }
                }
                if (vocabulary.isNotEmpty()) Section("Session vocabulary") {
                    val pending = vocabulary.distinct().count(enrollment::canSave)
                    val saving = vocabulary.any(enrollment::isSaving)
                    Button(onClick = { enrollment.save(vocabulary) }, enabled = !saving && pending > 0) {
                        Text(when {
                            saving -> "Saving vocabulary…"
                            pending == 0 -> "Vocabulary saved to review"
                            else -> "Add $pending to review"
                        })
                    }
                    Vocabulary(vocabulary, enrollment)
                }
            }
            error != null -> {
                Text(error, color = MaterialTheme.colorScheme.error)
                Button(onClick = { attempt++ }) { Text("Retry report") }
            }
            else -> {
                CircularProgressIndicator()
                Text("Preparing your report…", style = MaterialTheme.typography.titleMedium)
            }
        }
        Button(onClick = home) { Text(exitLabel) }
    }
}

@Composable
private fun Points(title: String, points: List<DisplayText>) = Section(title) {
    points.forEach { GlossedText("• ${it.text}", it.tokenGlosses) }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
