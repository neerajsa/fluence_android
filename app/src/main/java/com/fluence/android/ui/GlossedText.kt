package com.fluence.android.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.fluence.android.data.api.TokenGloss

@Composable
fun GlossedText(
    text: String,
    glosses: List<TokenGloss>,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val matches = remember(text, glosses) { matchGlosses(text, glosses) }
    if (matches.isEmpty()) {
        Text(text, style = style)
        return
    }
    var selected by remember(text, glosses) { mutableStateOf<TokenGloss?>(null) }
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, matches, linkColor) {
        buildAnnotatedString {
            var offset = 0
            matches.forEach { (range, gloss) ->
                append(text.substring(offset, range.first))
                withLink(
                    LinkAnnotation.Clickable(
                        tag = range.first.toString(),
                        styles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                        linkInteractionListener = { selected = gloss },
                    ),
                ) { append(text.substring(range)) }
                offset = range.last + 1
            }
            append(text.substring(offset))
        }
    }
    Text(annotated, style = style)
    selected?.let { gloss ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(gloss.token) },
            text = { Text(gloss.gloss) },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Done") } },
        )
    }
}

private val wordPattern = Regex("""[가-힣]+|[\p{L}\p{M}\p{N}&&[^가-힣]]+""")

internal fun matchGlosses(text: String, glosses: List<TokenGloss>): List<Pair<IntRange, TokenGloss>> {
    if (glosses.isEmpty()) return emptyList()
    val remaining = glosses.groupByTo(mutableMapOf(), TokenGloss::token).mapValues { ArrayDeque(it.value) }
    return wordPattern.findAll(text).mapNotNull { match ->
        remaining[match.value]?.removeFirstOrNull()?.let { match.range to it }
    }.toList()
}
