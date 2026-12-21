package com.fluence.android.ui.review

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class EnrollmentActions<T>(private val scope: CoroutineScope, private val enroll: suspend (T) -> Unit) {
    private enum class Status { SAVING, SAVED, FAILED }
    private val statuses = mutableStateMapOf<T, Status>()

    fun canSave(item: T) = statuses[item] != Status.SAVING && statuses[item] != Status.SAVED
    fun isSaving(item: T) = statuses[item] == Status.SAVING
    fun label(item: T) = when (statuses[item]) {
        Status.SAVING -> "Saving…"
        Status.SAVED -> "Saved to review"
        Status.FAILED -> "Retry save"
        null -> "Save to review"
    }

    fun save(items: List<T>) {
        val pending = items.distinct().filter(::canSave)
        pending.forEach { statuses[it] = Status.SAVING }
        scope.launch {
            for (item in pending) {
                statuses[item] = try {
                    enroll(item)
                    Status.SAVED
                } catch (_: IOException) {
                    Status.FAILED
                }
            }
        }
    }
}

@Composable
internal fun <T> rememberEnrollment(key: Any, enroll: suspend (T) -> Unit): EnrollmentActions<T> {
    val scope = rememberCoroutineScope()
    return remember(scope, key) { EnrollmentActions(scope, enroll) }
}

@Composable
internal fun <T> SaveToReview(item: T, enrollment: EnrollmentActions<T>) {
    val label = enrollment.label(item)
    TextButton(
        onClick = { enrollment.save(listOf(item)) },
        enabled = enrollment.canSave(item),
    ) {
        Text(label, color = if (label == "Retry save") MaterialTheme.colorScheme.error
            else Color.Unspecified)
    }
}
