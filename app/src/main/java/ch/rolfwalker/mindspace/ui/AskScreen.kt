package ch.rolfwalker.mindspace.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ch.rolfwalker.mindspace.analysis.Ask
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.Settings
import kotlinx.coroutines.launch

/** The conversation survives leaving the screen (it lives in memory only, never on disk). */
private class Turn(val question: String, val answer: Ask.Answer? = null, val error: String? = null)

private object AskChat {
    val turns = mutableStateListOf<Turn>()
    var busy by mutableStateOf(false)
}

private val EXAMPLES = listOf(
    "Wo habe ich die WLAN-Daten gespeichert?",
    "Wann ist mein nächster Termin?",
    "Habe ich morgen Zeit?",
    "Welche Rechnungen sind noch offen?",
)

/** Chat over the own stock (Etappe 12): answers only from found entries and released calendars, with tappable sources. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AskScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val turns = AskChat.turns

    fun send(q: String) {
        val question = q.trim()
        if (question.isEmpty() || AskChat.busy) return
        val prev = turns.lastOrNull { it.answer != null }?.let { it.question to it.answer!!.text }
        turns += Turn(question)
        input = ""
        AskChat.busy = true
        scope.launch {
            val result = runCatching { Ask.ask(ctx, question, prev) }
            val idx = turns.indexOfLast { it.question == question && it.answer == null && it.error == null }
            val done = result.getOrNull()?.let { Turn(question, answer = it) }
                ?: Turn(question, error = result.exceptionOrNull()?.message ?: "Fehler")
            if (idx >= 0) turns[idx] = done else turns += done
            AskChat.busy = false
        }
    }

    LaunchedEffect(turns.size, AskChat.busy) { if (turns.isNotEmpty()) list.animateScrollToItem(turns.size - 1) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Fragen") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    if (turns.isNotEmpty()) IconButton(onClick = { turns.clear() }) { Icon(Icons.Default.DeleteSweep, contentDescription = "Verlauf leeren") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
            if (turns.isEmpty()) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    Text("Frag deinen Bestand", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Die App sucht passende Einträge und Termine und beantwortet die Frage nur daraus, mit Quellen zum Antippen. " +
                            "Bilder werden dabei nicht gesendet, nur Text. Termine nur aus Kalendern, die du in den Einstellungen für die KI freigegeben hast.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EXAMPLES.forEach { ex -> AssistChip(onClick = { send(ex) }, label = { Text(ex) }) }
                    }
                    val released = Settings.aiCalendarIds(ctx).size
                    Text(
                        if (released == 0) "Kalender: keiner für die KI freigegeben (Einstellungen → Kalender)." else "Kalender für die KI freigegeben: $released",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(), state = list,
                    contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(turns.size) { i -> TurnView(turns[i], pending = AskChat.busy && i == turns.lastIndex && turns[i].answer == null && turns[i].error == null, onOpen = onOpen) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                    placeholder = { Text("Frage stellen …") }, maxLines = 4, shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send(input) }),
                )
                IconButton(onClick = { send(input) }, enabled = input.isNotBlank() && !AskChat.busy) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Senden")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TurnView(t: Turn, pending: Boolean, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Text(t.question, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        when {
            pending -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Suche in deinen Einträgen …", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            t.error != null -> Text(t.error, color = MaterialTheme.colorScheme.error)
            t.answer != null -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(t.answer.text, style = MaterialTheme.typography.bodyLarge)
                        if (t.answer.entries.isNotEmpty() || t.answer.events.isNotEmpty()) {
                            Text("Quellen", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            t.answer.entries.forEach { e -> EntrySource(e) { onOpen(e.id) } }
                            t.answer.events.forEach { f ->
                                SourceCard(onClick = {
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, CalendarAccess.eventUri(f.eventId)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }) {
                                    Icon(Icons.Default.Event, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.padding(start = 10.dp)) {
                                        Text(f.title.ifBlank { "Termin" }, fontWeight = FontWeight.Medium)
                                        Text("${f.whenText()} · ${f.calendar}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntrySource(e: Entry, onClick: () -> Unit) = SourceCard(onClick) {
    Column {
        Text(e.title.ifBlank { "Eintrag" }, fontWeight = FontWeight.Medium)
        Text("${e.category} · ${CalendarAccess.format(e.createdAt).take(10)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourceCard(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}
