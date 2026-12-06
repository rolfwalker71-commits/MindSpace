package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.system.DailySummary
import ch.rolfwalker.mindspace.system.Today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "Heute": open tasks, due reminders, new entries and today's events, all built locally. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val today by produceState<Today?>(null) { value = withContext(Dispatchers.IO) { DailySummary.build(ctx) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Heute") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
            )
        },
    ) { pad ->
        val t = today
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Banner(ch.rolfwalker.mindspace.R.drawable.info_heute)
            if (t == null) { Text("Lädt …"); return@Column }
            if (t.isEmpty) Text("Heute ist nichts offen.", color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (t.events.isNotEmpty()) {
                Head("Termine heute")
                t.events.forEach { ev ->
                    val docs = ch.rolfwalker.mindspace.core.Store.entries.filter { e ->
                        e.linkedEvents.any { l -> l.eventId == ev.eventId || (CalendarAccess.similar(l.title, ev.title) && kotlin.math.abs(l.start - ev.start) <= 2 * 3600_000L) }
                    }
                    Row2("${CalendarAccess.format(ev.start).takeLast(5)}  ${ev.title}", ev.calendar +
                        if (docs.isNotEmpty()) " · Unterlagen: " + docs.joinToString { it.title.ifBlank { "Eintrag" } } else "",
                        docs.firstOrNull()?.let { d -> { onOpen(d.id) } })
                }
            } else if (!CalendarAccess.hasPermission(ctx)) {
                Text("Kalenderzugriff in den Einstellungen erlauben, dann erscheinen hier die Termine.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (t.dueReminders.isNotEmpty()) {
                Head("Fällige Erinnerungen")
                t.dueReminders.forEach { (e, r) -> Row2(r.title.ifBlank { "Erinnerung" }, CalendarAccess.format(r.at)) { onOpen(e.id) } }
            }
            if (t.openTasks.isNotEmpty()) {
                Head("Offene Aufgaben")
                t.openTasks.take(15).forEach { (e, task) -> Row2(task, e.title) { onOpen(e.id) } }
            }
            if (t.newEntries.isNotEmpty()) {
                Head("Neu seit gestern")
                t.newEntries.take(15).forEach { e -> Row2(e.title.ifBlank { "Eintrag" }, e.category) { onOpen(e.id) } }
            }
        }
    }
}

@Composable
private fun Head(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun Row2(title: String, sub: String, onClick: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(10.dp),
    ) {
        Text(title, fontWeight = FontWeight.Medium)
        if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
