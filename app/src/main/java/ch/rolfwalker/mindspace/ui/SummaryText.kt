package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BULLET = Regex("^\\s*[•\\-*]\\s+")
private val LABEL = Regex("^([^:*]{1,28}):\\s+(.*)$")

/**
 * Shows an AI summary structured: the first line of a multi-line summary is its title (bold, larger), "**Name**" a block heading (plain), "• Label: Wert" a bullet
 * with the label in bold, an empty line a gap. A plain one-paragraph summary looks as before.
 */
@Composable
fun SummaryText(text: String, modifier: Modifier = Modifier) {
    val lines = remember(text) { text.replace("\r", "").trim().lines() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        lines.forEachIndexed { i, raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(4.dp))
                BULLET.containsMatchIn(line) -> {
                    val body = line.replace(BULLET, "")
                    Row {
                        Text("•", Modifier.width(16.dp), color = MaterialTheme.colorScheme.primary)
                        Text(bulletText(body), Modifier.weight(1f))
                    }
                }
                line.startsWith("**") && line.endsWith("**") && line.length > 4 && !line.drop(2).dropLast(2).contains("**") -> {
                    Text(line.drop(2).dropLast(2), modifier = Modifier.padding(top = if (i == 0) 0.dp else 8.dp))
                }
                // first line of a structured summary = its title: bold and a little larger
                i == 0 && lines.size > 1 -> Text(line.replace("**", ""), fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                else -> Text(bold(line))
            }
        }
    }
}

/** "Label: Wert" gets a bold label unless the model already marked something with **. */
private fun bulletText(body: String): AnnotatedString {
    if (body.contains("**")) return bold(body)
    val m = LABEL.find(body) ?: return AnnotatedString(body)
    return buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(m.groupValues[1] + ":") }
        append(" " + m.groupValues[2])
    }
}

private fun bold(line: String): AnnotatedString = buildAnnotatedString {
    var on = false
    line.split("**").forEach { part ->
        if (on) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part)
        on = !on
    }
}
