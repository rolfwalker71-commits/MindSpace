package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import ch.rolfwalker.mindspace.analysis.CollectionSummary
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Collections
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.Receipts
import ch.rolfwalker.mindspace.core.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val day = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)

/** All collections (projects); tap one to open its view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sammlungen") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = { IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, contentDescription = "Neue Sammlung") } },
            )
        },
    ) { pad ->
        val list = Collections.all
        if (list.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Banner(ch.rolfwalker.mindspace.R.drawable.info_sammlungen)
                Text("Noch keine Sammlung", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
                Text(
                    "Bündle Einträge zu einem Projekt, z. B. Reise oder Hauskauf. Einer Sammlung lassen sich Kalender zuordnen.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                )
                TextButton(onClick = { adding = true }) { Text("Sammlung anlegen") }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Banner(ch.rolfwalker.mindspace.R.drawable.info_sammlungen) }
                items(list, key = { it.id }) { c ->
                    val entries = Collections.entriesOf(c.id)
                    val (done, total) = Collections.progress(entries)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onOpen(c.id) }.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tintOf(Purple)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Folder, null, tint = onTint(Purple))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Medium)
                            Text(
                                "${entries.size} Einträge" + (if (total > 0) " · Aufgaben $done/$total" else "") +
                                    (if (c.calendarIds.isNotEmpty()) " · ${c.calendarIds.size} Kalender" else ""),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Neue Sammlung") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("z. B. Reise oder Hauskauf") }) },
            confirmButton = {
                TextButton(onClick = { if (name.isNotBlank()) { onOpen(Collections.create(name).id); name = ""; adding = false } }) { Text("Anlegen") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Abbrechen") } },
        )
    }
}

/** One collection: search, task progress, receipts, calendars and their events in time order, and the entries. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CollectionScreen(id: String, onBack: () -> Unit, onOpenEntry: (String) -> Unit) {
    val ctx = LocalContext.current
    val col = Collections.all.firstOrNull { it.id == id }
    if (col == null) { onBack(); return }
    var query by remember { mutableStateOf("") }
    var rename by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var newName by remember(col.name) { mutableStateOf(col.name) }
    var adding by remember { mutableStateOf(false) }
    var calOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    var granted by remember { mutableStateOf(CalendarAccess.hasPermission(ctx)) }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = CalendarAccess.hasPermission(ctx) }
    val calendars = remember(granted) { CalendarAccess.calendars(ctx) }
    val events by produceState(emptyList<CalendarAccess.Found>(), col.calendarIds, granted) {
        value = if (!granted || col.calendarIds.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            val names = calendars.filter { it.id in col.calendarIds }.map { it.name }.toSet()
            val now = System.currentTimeMillis()
            CalendarAccess.eventsBetween(ctx, now - 90L * 86_400_000, now + 365L * 86_400_000)
                .filter { it.calendar in names }.sortedBy { it.start }
        }
    }

    val entries = Collections.entriesOf(id)
    val shown = entries.filter { e ->
        query.isBlank() || listOf(e.title, e.summary, e.text, e.tags.joinToString(" ")).any { it.contains(query, ignoreCase = true) }
    }
    val (done, total) = Collections.progress(entries)
    val sums = Receipts.sums(entries)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(col.name) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    IconButton(onClick = { Collections.shareSummary(ctx, col, events) }) { Icon(Icons.Default.Share, contentDescription = "Als PDF teilen") }
                    IconButton(onClick = { rename = true }) { Icon(Icons.Default.Edit, contentDescription = "Umbenennen") }
                    IconButton(onClick = { delete = true }) { Icon(Icons.Default.Delete, contentDescription = "Sammlung löschen") }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                SummaryCard(
                    col = col, hasEntries = entries.isNotEmpty(), busy = busy, error = error,
                    onRefresh = {
                        busy = true; error = null
                        scope.launch {
                            runCatching { CollectionSummary.refresh(ctx, col.id) }.onFailure { error = it.message ?: "Zusammenfassung fehlgeschlagen" }
                            busy = false
                        }
                    },
                )
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("In dieser Sammlung suchen") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                    shape = RoundedCornerShape(14.dp),
                )
            }
            if (total > 0) item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
                    Text("Aufgaben: $done von $total erledigt", fontWeight = FontWeight.Medium)
                    LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
            if (sums.isNotEmpty()) item {
                Text("Belege: $sums", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { Head(if (query.isBlank()) "Einträge (${entries.size})" else "Treffer (${shown.size})") }
            if (shown.isEmpty()) item {
                Text(
                    if (entries.isEmpty()) "Noch leer. Öffne einen Eintrag und wähle unter \"Sammlungen\" diese Sammlung." else "Keine Treffer.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(shown.sortedByDescending { it.createdAt }, key = { it.id }) { e ->
                Card2(entryTitle(e), entrySub(e), { onOpenEntry(e.id) }, onRemove = { Collections.toggle(e.id, col.id) })
            }
            item { OutlinedButton(onClick = { adding = true }) { Text("Einträge hinzufügen …") } }
            item {
                val grey = MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    "Kalender" + (if (col.calendarIds.isNotEmpty()) " (${col.calendarIds.size})" else "") + if (calOpen) "  ▴" else "  ▾",
                    fontSize = 12.sp, color = grey,
                    modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp)).clickable { calOpen = !calOpen }.padding(vertical = 6.dp, horizontal = 4.dp),
                )
            }
            if (calOpen) {
                item {
                    if (!granted) {
                        TextButton(onClick = { permission.launch(arrayOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR)) }) {
                            Text("Kalenderzugriff erlauben", fontSize = 12.sp)
                        }
                    } else if (calendars.isEmpty()) {
                        Text("Keine Kalender auf diesem Gerät.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            calendars.forEach { cal ->
                                FilterChip(
                                    selected = cal.id in col.calendarIds,
                                    onClick = {
                                        Collections.update(col.id) { it.copy(calendarIds = if (cal.id in it.calendarIds) it.calendarIds - cal.id else it.calendarIds + cal.id) }
                                    },
                                    label = { Text(cal.name, fontSize = 11.sp) },
                                    modifier = Modifier.height(28.dp),
                                )
                            }
                        }
                    }
                }
                items(events.take(60), key = { "ev${it.eventId}-${it.start}" }) { ev ->
                    Text(ev.whenText() + " · " + ev.title + " (" + ev.calendar + ")", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (adding) AddEntriesDialog(col.id) { adding = false }
    if (rename) {
        AlertDialog(
            onDismissRequest = { rename = false },
            title = { Text("Sammlung umbenennen") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (newName.isNotBlank()) { Collections.update(col.id) { it.copy(name = newName.trim()) }; rename = false } }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Abbrechen") } },
        )
    }
    if (delete) {
        AlertDialog(
            onDismissRequest = { delete = false },
            title = { Text("Sammlung löschen?") },
            text = { Text("Die ${entries.size} Einträge bleiben erhalten, sie gehören nur nicht mehr zu dieser Sammlung.") },
            confirmButton = { TextButton(onClick = { delete = false; Collections.delete(col.id); onBack() }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { delete = false }) { Text("Abbrechen") } },
        )
    }
}

private fun entryTitle(e: Entry) = (if (e.important) "★ " else "") + e.title.ifBlank { e.text.lineSequence().firstOrNull().orEmpty().ifBlank { "Eintrag" } }

private fun entrySub(e: Entry): String {
    val r = e.receipt
    val extra = if (r != null) " · " + listOf(r.haendler, r.betrag?.let { Receipts.money(it, r.waehrung.ifBlank { "CHF" }) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" ") else ""
    return "${e.category} · ${day.format(Date(e.createdAt))}$extra"
}

@Composable
private fun Head(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun Card2(title: String, sub: String, onClick: (() -> Unit)?, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, maxLines = 2)
            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) { Icon(Icons.Default.Close, contentDescription = "Aus der Sammlung entfernen", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** The central summary of a collection: text, age, "outdated" hint, and the button to (re)build it. */
@Composable
private fun SummaryCard(col: ch.rolfwalker.mindspace.core.Collection, hasEntries: Boolean, busy: Boolean, error: String?, onRefresh: () -> Unit) {
    val stale = CollectionSummary.isStale(col)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Zusammenfassung", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            if (col.summary.isNotBlank()) {
                Icon(Icons.Default.AutoAwesome, contentDescription = "Von der KI erstellt", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (col.summary.isNotBlank()) {
            var expanded by remember { mutableStateOf(false) }
            val allLines = col.summary.lines()
            val long = allLines.size > 16
            SummaryBody(if (expanded || !long) allLines else allLines.take(16), MaterialTheme.colorScheme.onPrimaryContainer)
            if (long) {
                Text(
                    if (expanded) "Weniger anzeigen" else "Mehr anzeigen", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { expanded = !expanded },
                )
            }
            Text(
                "Stand ${SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(Date(col.summaryAt))}" +
                    if (stale) " · seither wurde die Sammlung geändert" else "",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
        } else {
            Text(
                if (hasEntries) "Noch keine Zusammenfassung. Die KI fasst Titel, Inhalte, Aufgaben und Belege der Sammlung zusammen."
                else "Füge zuerst Einträge hinzu, dann lässt sich die Sammlung zusammenfassen.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        if (error != null) Text(error, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        if (hasEntries) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onRefresh, enabled = !busy) { Text(if (col.summary.isBlank()) "Zusammenfassen" else "Aktualisieren") }
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
    }
}

/** Renders the structured collection summary: section headings, block titles ("**Titel**"), bullet lines, plain text. */
@Composable
private fun SummaryBody(lines: List<String>, color: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        lines.forEach { raw ->
            val t = raw.trim()
            when {
                t.isEmpty() -> Spacer(Modifier.height(4.dp))
                CollectionSummary.isHeading(t) -> Text(t, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color, modifier = Modifier.padding(top = 10.dp))
                t.startsWith("**") && t.endsWith("**") && t.length > 4 ->
                    Text(t.removeSurrounding("**"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color, modifier = Modifier.padding(top = 6.dp))
                t.startsWith("- ") -> {
                    val body = t.removePrefix("- ")
                    val label = Regex("""^([^:]{1,40}):\s+(.*)$""").find(body)
                    Row(Modifier.padding(start = 4.dp)) {
                        Text("•  ", fontSize = 14.sp, color = color)
                        if (label != null) Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Medium))
                                append(label.groupValues[1] + ": ")
                                pop()
                                append(label.groupValues[2])
                            },
                            fontSize = 14.sp, color = color,
                        ) else Text(body, fontSize = 14.sp, color = color)
                    }
                }
                else -> Text(t, fontSize = 14.sp, color = color)
            }
        }
    }
}

/** Add existing entries to a collection (checkbox list with search). */
@Composable
private fun AddEntriesDialog(collectionId: String, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val picked = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    val candidates = Store.entries.filter { collectionId !in it.collectionIds }.filter { e ->
        q.isBlank() || listOf(e.title, e.summary, e.text, e.tags.joinToString(" ")).any { it.contains(q, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Einträge hinzufügen") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Suchen") }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 360.dp)) {
                    if (candidates.isEmpty()) item { Text("Keine passenden Einträge.", fontSize = 13.sp) }
                    items(candidates, key = { it.id }) { e ->
                        Row(Modifier.fillMaxWidth().clickable { if (e.id in picked) picked.remove(e.id) else picked.add(e.id) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = e.id in picked, onCheckedChange = { if (it) picked.add(e.id) else picked.remove(e.id) })
                            Column {
                                Text(entryTitle(e), maxLines = 1)
                                Text(entrySub(e), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = picked.isNotEmpty(), onClick = {
                picked.forEach { id -> Collections.toggle(id, collectionId) }
                onDismiss()
            }) { Text(if (picked.isEmpty()) "Hinzufügen" else "${picked.size} hinzufügen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Choose the collections of an entry (any number); used from the list via long press. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectionPickerDialog(entryId: String, onDismiss: () -> Unit) {
    val entry = Store.entries.firstOrNull { it.id == entryId } ?: return
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("In Sammlung ablegen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(entryTitle(entry), fontWeight = FontWeight.Medium, maxLines = 2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Collections.all.forEach { c ->
                        FilterChip(selected = c.id in entry.collectionIds, onClick = { Collections.toggle(entryId, c.id) }, label = { Text(c.name) })
                    }
                    androidx.compose.material3.AssistChip(onClick = { adding = !adding }, label = { Text("Neue Sammlung") })
                }
                if (adding) {
                    OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = {
                        if (name.isNotBlank()) { Collections.toggle(entryId, Collections.create(name).id); name = ""; adding = false }
                    }) { Text("Anlegen und ablegen") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}
