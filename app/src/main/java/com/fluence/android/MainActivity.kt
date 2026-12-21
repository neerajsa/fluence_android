package com.fluence.android

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fluence.android.data.api.SessionStatus
import com.fluence.android.ui.history.HistoryScreen
import com.fluence.android.ui.history.HistoryViewModel
import com.fluence.android.ui.launch.LaunchScreen
import com.fluence.android.ui.launch.LaunchViewModel
import com.fluence.android.ui.practice.PracticeScreen
import com.fluence.android.ui.practice.PracticeViewModel
import com.fluence.android.ui.report.ReportScreen
import com.fluence.android.ui.report.ReportViewModel
import com.fluence.android.ui.review.MistakeLogScreen
import com.fluence.android.ui.review.ReviewScreen
import com.fluence.android.ui.review.ReviewViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF375346),
                secondary = Color(0xFF485D79),
                surface = Color(0xFFF8F9F3),
                surfaceVariant = Color(0xFFE3EAE0),
            )) { FluenceApp() }
        }
    }
}

@Composable
private fun FluenceApp(launch: LaunchViewModel = viewModel()) {
    val nav = rememberNavController()
    val state by launch.state.collectAsStateWithLifecycle()
    val home: () -> Unit = {
        launch.clearSession()
        nav.popBackStack("launch", inclusive = false)
    }
    NavHost(navController = nav, startDestination = "launch") {
        composable("launch") {
            LaunchedEffect(state.active) {
                if (state.active != null && nav.currentDestination?.route == "launch") nav.navigate("practice")
            }
            ScreenFrame("Fluence", action = {
                TextButton(enabled = !state.loading, onClick = { nav.navigate("history") }) { Text("History") }
                TextButton(enabled = !state.loading, onClick = { nav.navigate("settings") }) { Text("Settings") }
            }) {
                Row(Modifier.padding(horizontal = 12.dp)) {
                    TextButton(enabled = !state.loading, onClick = { nav.navigate("review") }) { Text("Review") }
                    TextButton(enabled = !state.loading, onClick = { nav.navigate("mistakes") }) { Text("Mistake log") }
                }
                LaunchScreen(state, launch::launch)
            }
        }
        composable("review") {
            val model = viewModel { ReviewViewModel(launch::serverApi) }
            ScreenFrame("Vocabulary review", onBack = { nav.popBackStack() }) { ReviewScreen(model) }
        }
        composable("mistakes") {
            ScreenFrame("Mistake log", onBack = { nav.popBackStack() }) {
                MistakeLogScreen(launch::serverApi) { nav.navigate("mistake-report/${Uri.encode(it)}") }
            }
        }
        composable("mistake-report/{sessionId}") { entry ->
            val back: () -> Unit = { nav.popBackStack() }
            val sessionId = checkNotNull(entry.arguments?.getString("sessionId"))
            val model = viewModel { ReportViewModel(launch::serverApi, sessionId) }
            ScreenFrame("Report card", onBack = back) {
                ReportScreen(model, emptyList(), initialDelay = 0, home = back,
                    exitLabel = "Back to mistake log", loadSessionVocabulary = true)
            }
        }
        composable("history") {
            val model = viewModel { HistoryViewModel(launch::serverApi) }
            val history by model.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            val openReport: (String) -> Unit = { id -> nav.navigate("history/report/${Uri.encode(id)}") }
            LifecycleResumeEffect(model) {
                model.refresh()
                onPauseOrDispose {}
            }
            ScreenFrame("Session history", onBack = { nav.popBackStack() }) {
                HistoryScreen(history, model::refresh, resume = { id ->
                    scope.launch {
                        model.resume(id) { detail ->
                            if (nav.currentDestination?.route != "history") return@resume
                            when (detail.session.status) {
                                SessionStatus.ACTIVE -> {
                                    launch.resume(detail)
                                    nav.navigate("practice")
                                }
                                SessionStatus.REPORT_PENDING, SessionStatus.COMPLETED -> {
                                    model.refresh()
                                    openReport(detail.session.id)
                                }
                            }
                        }
                    }
                }, openReport = openReport)
            }
        }
        composable("history/report/{sessionId}") { entry ->
            val id = checkNotNull(entry.arguments?.getString("sessionId"))
            val historyEntry = remember(entry) { nav.getBackStackEntry("history") }
            val historyModel = viewModel(historyEntry) { HistoryViewModel(launch::serverApi) }
            LaunchedEffect(historyModel) {
                if (historyModel.state.value.loading) historyModel.refresh()
            }
            val history by historyModel.state.collectAsStateWithLifecycle()
            val vocabulary = history.redirectedReport?.takeIf { it.id == id }?.vocabulary
                ?: history.sessions.firstOrNull { it.id == id }?.vocabulary.orEmpty()
            val model = viewModel { ReportViewModel(launch::serverApi, id) }
            val back: () -> Unit = { nav.popBackStack() }
            ScreenFrame("Report card", onBack = back) {
                ReportScreen(model, vocabulary, 0, back,
                    exitLabel = "Return to history", loadSessionVocabulary = true)
            }
        }
        composable("settings") {
            ScreenFrame("Server settings", onBack = { nav.popBackStack() }) {
                SettingsScreen(state.address) { address, key ->
                    launch.saveServer(address, key).also { if (it == null) nav.popBackStack() }
                }
            }
        }
        composable("practice") {
            var confirmLeave by rememberSaveable { mutableStateOf(false) }
            val active = state.active
            val leave: () -> Unit = {
                launch.clearSession()
                nav.popBackStack()
            }
            if (active == null) {
                SessionUnavailable(home)
            } else {
                val model = viewModel { PracticeViewModel(active) }
                val practice by model.state.collectAsStateWithLifecycle()
                val back = { confirmLeave = true }
                LaunchedEffect(practice.reportDelayMs) {
                    practice.reportDelayMs?.let { delay ->
                        nav.navigate("report/$delay") { popUpTo("practice") { inclusive = true } }
                    }
                }
                BackHandler { back() }
                ScreenFrame("Practice", onBack = back) {
                    PracticeScreen(active, model, practice, active.mediaClient)
                }
                if (confirmLeave) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { confirmLeave = false },
                        title = { Text("Leave this practice?") },
                        text = { Text("You can reopen this unfinished session from History if your server supports resuming sessions.") },
                        confirmButton = { TextButton(onClick = leave) { Text("Leave") } },
                        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Keep practicing") } },
                    )
                }
            }
        }
        composable("report/{delay}") { entry ->
            BackHandler(onBack = home)
            val active = state.active
            if (active == null) {
                SessionUnavailable(home)
            } else {
                val model = viewModel { ReportViewModel({ active.api }, active.opening.sessionId) }
                ScreenFrame("Report card", onBack = home) {
                    ReportScreen(model, active.opening.vocabulary,
                        entry.arguments?.getString("delay")?.toLongOrNull() ?: 1000L, home)
                }
            }
        }
    }
}

@Composable
private fun SessionUnavailable(home: () -> Unit) {
    ScreenFrame("Session unavailable", onBack = home) {
        Column(Modifier.padding(20.dp)) {
            Text("This session wasn't restored. You can look for it in History.")
            Button(onClick = home) { Text("Return to scenarios") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenFrame(
    title: String,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = { if (onBack != null) TextButton(onClick = onBack) { Text("Back") } },
            actions = { action() },
        )
    }) { padding -> Column(Modifier.fillMaxSize().padding(padding)) { content() } }
}

@Composable
private fun SettingsScreen(address: String, save: (String, String?) -> String?) {
    var draft by rememberSaveable { mutableStateOf(address) }
    var key by remember { mutableStateOf("") }
    var clearKey by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Connect to your private Fluence server.", style = MaterialTheme.typography.titleMedium)
        Text("Use a mock server for testing. A live host may incur provider charges.", Modifier.padding(vertical = 12.dp))
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it; error = null },
            label = { Text("Server base URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            supportingText = {
                if (BuildConfig.DEBUG) Text("Emulator host: http://10.0.2.2:3000")
                else Text("HTTPS required")
            },
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it; clearKey = false; error = null },
            label = { Text("Access key") },
            supportingText = { Text(if (clearKey) "The saved key will be cleared." else "Optional. Leave blank to keep the saved key.") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = { key = ""; clearKey = !clearKey }) {
            Text(if (clearKey) "Keep saved key" else "Clear saved key")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = { error = save(draft, if (clearKey || key.isNotBlank()) key else null) }) {
            Text("Save server")
        }
    }
}
