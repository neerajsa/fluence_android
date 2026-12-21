@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fluence.android.ui.practice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fluence.android.data.api.AudioAsset
import com.fluence.android.data.api.Feedback
import com.fluence.android.data.api.Utterance
import com.fluence.android.data.api.VocabularyEntry
import com.fluence.android.media.capture.MAX_RECORDING_SECONDS
import com.fluence.android.media.playback.Playback
import com.fluence.android.ui.GlossedText
import com.fluence.android.ui.formatScore
import com.fluence.android.ui.launch.ActiveSession
import com.fluence.android.ui.review.EnrollmentActions
import com.fluence.android.ui.review.SaveToReview
import com.fluence.android.ui.review.rememberEnrollment
import okhttp3.OkHttpClient

@Composable
fun PracticeScreen(session: ActiveSession, model: PracticeViewModel, state: PracticeState, client: OkHttpClient) {
    val enrollment = rememberEnrollment<VocabularyEntry>(session) {
        session.api.enrollVocabulary(it, session.opening.sessionId)
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var mediaError by remember { mutableStateOf<String?>(null) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var rate by rememberSaveable { mutableStateOf(1f) }
    var vocabularyOpen by rememberSaveable { mutableStateOf(false) }
    val playback = remember(context, client) { Playback(context, client) { mediaError = it } }
    DisposableEffect(playback, lifecycle, model) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                model.cancelCapture()
                model.discardClip()
                playback.stop()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            playback.release()
        }
    }
    LaunchedEffect(playback, rate) { playback.speed(rate) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        if (granted) model.startCapture()
    }
    val list = rememberLazyListState()
    LaunchedEffect(state.turns.size, state.hint?.hint?.level) {
        if (state.hint != null) list.scrollToItem(state.turns.size + 2)
        else if (state.turns.isNotEmpty()) list.scrollToItem(state.turns.size + 1)
    }
    val canAct = !state.busy && !state.recording && state.reportDelayMs == null
    val canRecord = !state.atLimit && !state.uploadUncertain
    val play: (List<AudioAsset>) -> Unit = { playback.play(it, session.api) }
    val scenario = session.scenario

    Column {
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(scenario?.title ?: "Custom scenario", style = MaterialTheme.typography.headlineSmall)
                    Text("${scenario?.partnerRole ?: "Conversation partner"} · Level ${session.config.difficulty} · ${session.config.interactionStyle}")
                    Text(scenario?.openingGuidance ?: session.config.customScenarioText.orEmpty())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1f to "1×", 0.75f to "0.75×", 0.5f to "0.5×").forEach { (speed, label) ->
                            FilterChip(selected = rate == speed, onClick = { rate = speed }, label = { Text(label) })
                        }
                        if (session.opening.vocabulary.isNotEmpty()) {
                            TextButton(onClick = { vocabularyOpen = !vocabularyOpen }) {
                                Text(if (vocabularyOpen) "Hide vocabulary" else "Vocabulary")
                            }
                        }
                    }
                    if (vocabularyOpen) Vocabulary(session.opening.vocabulary, enrollment)
                }
            }
            item {
                ConversationCard("Partner · Opening", session.opening.assistantOpeningUtterances,
                    session.config.uiLanguageTag, session.opening.assistantAudio, !state.recording, play)
            }
            items(state.turns, key = { it.id }) { turn ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConversationCard("You", listOf(turn.userUtterance, turn.userTranslation),
                        session.config.uiLanguageTag, listOf(turn.audio.userRecording), !state.recording, play)
                    ConversationCard("Partner", turn.assistantUtterances, session.config.uiLanguageTag,
                        turn.assistantAudio, !state.recording, play)
                    turn.corrections.forEach {
                        Text("${it.sourceText} → ${it.replacementText}", style = MaterialTheme.typography.titleSmall)
                        Text(it.explanation)
                    }
                    OutlinedButton(enabled = canAct, onClick = { model.feedback(turn) }) {
                        Text("Feedback for turn ${turn.turnIndex}")
                    }
                }
            }
            state.hint?.let { response ->
                item {
                    val hint = response.hint
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Hint ${hint.level} of 4 · ${hint.kind}", style = MaterialTheme.typography.labelLarge)
                            Text(hint.title, style = MaterialTheme.typography.titleMedium)
                            GlossedText(hint.content, hint.contentTokenGlosses)
                            hint.supportPhrases.forEach { GlossedText(it.text, it.tokenGlosses) }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            val count = if (state.atLimit) MAX_TURNS else state.turns.size
            Text("$count / $MAX_TURNS turns · ${MAX_RECORDING_SECONDS}s max per recording",
                style = MaterialTheme.typography.labelLarge)
            if (state.atLimit) Text("Turn limit reached. Finish to get your report.")
            if (state.busy) Text("Working…")
            if (permissionDenied) ErrorText("Allow microphone access to record a turn. You can also grant it in Android settings.")
            state.error?.let { ErrorText(it) }
            mediaError?.let { ErrorText(it) }
            if (state.recording) {
                Button(onClick = model::stopCapture, modifier = Modifier.fillMaxWidth()) {
                    Text("Stop recording · ${state.elapsed}s")
                }
            } else if (state.clip != null && canRecord) {
                val clip = state.clip
                Text("Recording ready · ${clip.durationMs / 1000.0}s")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = canAct, onClick = { playback.stop(); model.send() }) { Text("Send turn") }
                    OutlinedButton(enabled = canAct, onClick = { playback.play(clip) }) { Text("Preview") }
                    TextButton(enabled = canAct, onClick = { playback.stop(); model.discardClip() }) { Text("Discard") }
                }
            } else if (canRecord) {
                Button(
                    onClick = {
                        playback.stop()
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            permissionDenied = false
                            model.startCapture()
                        } else permission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    enabled = canAct,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Record voice turn") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = canAct && state.hint?.hasMore != false, onClick = model::hint) {
                    Text(when (state.hint?.hasMore) {
                        true -> "Next hint"
                        false -> "All hints shown"
                        null -> "Get a hint"
                    })
                }
                OutlinedButton(
                    enabled = canAct && (state.turns.isNotEmpty() || state.uploadUncertain || state.atLimit),
                    onClick = { playback.stop(); model.finish() },
                ) { Text("Finish session") }
            }
        }
    }
    state.feedback?.let { feedback ->
        FeedbackDialog(feedback, state.feedbackTurnId?.let { id ->
            state.turns.find { it.id == id }?.turnIndex
        }, mediaError, play) { playback.stop(); mediaError = null; model.closeFeedback() }
    }
}

@Composable
private fun ConversationCard(
    label: String, utterances: List<Utterance>, uiLanguage: String,
    audio: List<AudioAsset>, canPlay: Boolean, play: (List<AudioAsset>) -> Unit,
) {
    var translated by rememberSaveable { mutableStateOf(false) }
    val (translation, spoken) = utterances.partition { it.languageTag == uiLanguage }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            (spoken.ifEmpty { translation }).forEach { GlossedText(it.text, it.tokenGlosses) }
            if (translated && spoken.isNotEmpty()) translation.forEach { GlossedText(it.text, it.tokenGlosses) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (spoken.isNotEmpty() && translation.isNotEmpty()) {
                    TextButton(onClick = { translated = !translated }) {
                        Text(if (translated) "Hide translation" else "Translate")
                    }
                }
                if (audio.any { it.playbackUrl != null }) {
                    TextButton(enabled = canPlay, onClick = { play(audio) }) { Text("Play $label") }
                }
            }
        }
    }
}

@Composable
internal fun Vocabulary(entries: List<VocabularyEntry>, enrollment: EnrollmentActions<VocabularyEntry>? = null) {
    entries.groupBy { it.category }.forEach { (category, words) ->
        Text(category.replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.titleSmall)
        words.forEach {
            GlossedText("${it.text} — ${it.translation}", it.tokenGlosses)
            if (enrollment != null) SaveToReview(it, enrollment)
        }
    }
}

@Composable
private fun ErrorText(message: String) = Text(message, color = MaterialTheme.colorScheme.error)

@Composable
private fun FeedbackDialog(
    feedback: Feedback, turnNumber: Int?, mediaError: String?,
    play: (List<AudioAsset>) -> Unit, onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(turnNumber?.let { "Turn $it feedback" } ?: "Turn feedback") },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val scores = feedback.scores
                listOf("Accuracy" to scores.accuracy, "Fluency" to scores.fluency,
                    "Pronunciation (transcript)" to scores.pronunciation, "Appropriateness" to scores.appropriateness)
                    .forEach { (name, score) -> Text("$name: ${score?.let { "${formatScore(it)} / 10" } ?: "Not scored"}") }
                Text("Coaching insight", style = MaterialTheme.typography.titleSmall)
                Text(feedback.insight)
                Text("Practice drill", style = MaterialTheme.typography.titleSmall)
                Text(feedback.practiceDrill)
                feedback.highlights.forEach {
                    Text("${it.label} · ${formatScore(it.score)} / 10", style = MaterialTheme.typography.titleSmall)
                    Text(it.detail)
                }
                feedback.listenUrl?.let { url ->
                    OutlinedButton(onClick = { play(listOf(AudioAsset(url))) }) { Text("Listen to my recording") }
                }
                mediaError?.let { ErrorText(it) }
                Text("Audio pronunciation", style = MaterialTheme.typography.titleSmall)
                val pronunciation = feedback.pronunciationAssessment
                if (pronunciation == null) Text("Audio assessment unavailable.")
                else {
                    Text(pronunciation.overallImpression.replace('_', ' '))
                    pronunciation.approximateScore?.let { Text("Approximate score: ${formatScore(it)} / 10") }
                    pronunciation.flaggedSounds.forEach { Text("${it.text}: ${it.issue}") }
                    Text(pronunciation.coachingNote)
                }
            }
        },
    )
}
