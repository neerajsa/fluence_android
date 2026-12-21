package com.fluence.android.ui.launch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fluence.android.data.api.SessionConfig
import kotlin.math.roundToInt

@Composable
fun LaunchScreen(state: LaunchState, onLaunch: (SessionConfig) -> Unit) {
    val catalog = state.catalog
    var slug by rememberSaveable { mutableStateOf(catalog.scenarios.first().slug) }
    var custom by rememberSaveable { mutableStateOf("") }
    var difficulty by rememberSaveable { mutableIntStateOf(4) }
    var textModel by rememberSaveable { mutableStateOf(catalog.textModels.last()) }
    var speechModel by rememberSaveable { mutableStateOf(catalog.speechModels.first()) }
    var voiceModel by rememberSaveable { mutableStateOf(catalog.voiceModels.first()) }
    var showModels by rememberSaveable { mutableStateOf(false) }
    val enabled = !state.loading
    val isCustom = slug == "custom"

    Column(Modifier.padding(horizontal = 20.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Practice Korean", style = MaterialTheme.typography.headlineMedium)
            Text("Choose a real-life scenario and speak your way through it.")
            catalog.scenarios.forEach { scenario ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        FilterChip(
                            selected = slug == scenario.slug,
                            onClick = { slug = scenario.slug },
                            enabled = enabled,
                            label = { Text(scenario.title) },
                        )
                        Text(scenario.description)
                        Text("${scenario.tags.joinToString(" · ")}  ·  Levels ${scenario.recommendedDifficulty.joinToString("–")}",
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            FilterChip(selected = isCustom, onClick = { slug = "custom" }, enabled = enabled,
                label = { Text("Custom scenario") })
            if (isCustom) {
                OutlinedTextField(
                    value = custom, onValueChange = { custom = it }, enabled = enabled,
                    label = { Text("Describe the situation") },
                    supportingText = { Text("At least 8 characters") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("Difficulty: $difficulty / 10", style = MaterialTheme.typography.titleMedium)
            Slider(value = difficulty.toFloat(), onValueChange = { difficulty = it.roundToInt() },
                valueRange = 1f..10f, steps = 8, enabled = enabled)
            OutlinedButton(onClick = { showModels = !showModels }) {
                Text(if (showModels) "Hide model choices" else "Show model choices")
            }
            if (showModels) {
                Option("Text", textModel, catalog.textModels, enabled) { textModel = it }
                Option("Transcription", speechModel, catalog.speechModels, enabled) { speechModel = it }
                Option("Voice", voiceModel, catalog.voiceModels, enabled) { voiceModel = it }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            enabled = enabled && (!isCustom || custom.trim().length >= 8),
            onClick = {
                onLaunch(SessionConfig(
                    scenarioSource = if (isCustom) "custom" else "preset",
                    scenarioSlug = slug.takeUnless { isCustom },
                    customScenarioText = custom.trim().takeIf { isCustom },
                    difficulty = difficulty,
                    textModel = textModel,
                    speechToTextModel = speechModel,
                    textToSpeechModel = voiceModel,
                ))
            },
        ) { Text(if (state.loading) "Starting…" else "Start practice") }
    }
}

@Composable
private fun Option(label: String, value: String, options: List<String>, enabled: Boolean, change: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) { Text("$label: $value") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { change(option); expanded = false })
            }
        }
    }
}
