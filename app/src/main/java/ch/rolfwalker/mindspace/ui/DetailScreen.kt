package ch.rolfwalker.mindspace.ui

import android.content.Intent
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Star
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.SUPPORT
import ch.rolfwalker.mindspace.core.SupportNotes
import ch.rolfwalker.mindspace.core.fragmentActivity
import ch.rolfwalker.mindspace.core.LinkedEvent
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.REMINDER_DONE
import ch.rolfwalker.mindspace.core.Reminder
import ch.rolfwalker.mindspace.core.ReminderSuggestion
import ch.rolfwalker.mindspace.system.Notifier
import ch.rolfwalker.mindspace.system.Reminders
import androidx.compose.ui.Alignment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.analysis.Analysis
import ch.rolfwalker.mindspace.core.EventSuggestion
import ch.rolfwalker.mindspace.core.STATUS_FAILED
import ch.rolfwalker.mindspace.core.EntryDelete
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.core.uncertainThreshold

private val HERO_HEIGHT = 200.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(id: String, onBack: () -> Unit, showBack: Boolean = true, onOpen: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val entry = Store.entries.firstOrNull { it.id == id }
    LaunchedEffect(entry == null) { if (entry == null) onBack() }
    if (entry == null) return
    if (AppLock.hides(ctx, entry)) {
        SupportGate(showBack, onBack)
        return
    }

    val color = categoryColor(entry.category)
    val bitmaps = remember(entry.imageFile, entry.pages) {
        (listOfNotNull(entry.imageFile) + entry.pages).mapNotNull { name ->
            Store.imageFile(name).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }
        }
    }

    var viewer by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (viewer) ImageViewer(bitmaps, onClose = { viewer = false })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eintrag löschen?") },
            text = { Text("«${entry.title.ifBlank { "Eintrag" }}» wird samt Bild und Erinnerungen endgültig gelöscht. Termine im Kalender bleiben bestehen.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; EntryDelete.delete(ctx, entry.id); onBack() }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(entry.category) },
                navigationIcon = {
                    if (showBack) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
                actions = {
                    IconButton(onClick = { Store.update(entry.id) { it.copy(important = !it.important) } }) {
                        Icon(
                            if (entry.important) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (entry.important) "Nicht mehr wichtig" else "Als wichtig markieren",
                            tint = if (entry.important) Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (bitmaps.isNotEmpty()) {
                // Hero: always the same-sized top crop; the whole image (all pages) opens full screen on tap.
                Box(
                    Modifier.fillMaxWidth().height(HERO_HEIGHT).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { viewer = true },
                ) {
                    Image(
                        bitmap = bitmaps.first(), contentDescription = "Bild, zum Vergrössern antippen",
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                    )
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(if (bitmaps.size > 1) "Vollbild · ${bitmaps.size} Seiten" else "Vollbild", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(color)) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 48.dp)) {
                Text(entry.category, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
                Text(
                    entry.title.ifBlank { "Ohne Titel" },
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                )
                if (entry.tags.isNotEmpty()) {
                    Text(entry.tags.joinToString("  ") { "#$it" }, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                }
            }
            if (entry.status == ch.rolfwalker.mindspace.core.STATUS_DONE && !SupportNotes.localOnly(ctx, entry)) {
                Icon(
                    Icons.Default.AutoAwesome, contentDescription = "Von der KI analysiert",
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(26.dp), tint = Color.White,
                )
            }
            }
            if (entry.status == STATUS_FAILED) {
                Text(entry.error ?: "Analyse fehlgeschlagen", color = MaterialTheme.colorScheme.error)
            }
            if (entry.summary.isNotBlank()) SummaryText(entry.summary)
            if (SupportNotes.looksLikeSecret(entry)) {
                WarnBanner("Sieht nach einem Passwort oder Schlüssel aus. Bitte im Passwortmanager speichern und hier entfernen.")
            }
            if (entry.category == SUPPORT) SupportBlock(entry)
            entry.duplicateOf?.let { oid -> Store.get(oid)?.let { other -> DuplicateBanner(entry, other, onOpen, onBack) } }
            entry.link?.let { url ->
                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                Text(
                    url, fontSize = 12.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { runCatching { uri.openUri(url) } },
                )
                if (entry.linkInfo.isNotBlank()) Text(entry.linkInfo, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            entry.receipt?.let { r ->
                Section("Beleg")
                Block {
                    ReceiptLine("Händler", r.haendler)
                    ReceiptLine("Betrag", r.betrag?.let { ch.rolfwalker.mindspace.core.Receipts.money(it, r.waehrung.ifBlank { "CHF" }) }.orEmpty())
                    ReceiptLine("MwSt.", r.mwst?.let { ch.rolfwalker.mindspace.core.Receipts.money(it, r.waehrung.ifBlank { "CHF" }) }.orEmpty())
                    ReceiptLine("Datum", r.datum.orEmpty())
                    ReceiptLine("Zahlbar bis", r.zahlungsfrist.orEmpty())
                    ReceiptLine("Rechnungsnummer", r.rechnungsnummer)
                    ReceiptLine("IBAN / Referenz", r.ibanReferenz)
                    Text("Nur zur Anzeige, die App bezahlt nichts.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (entry.events.isNotEmpty()) {
                Section("Termine")
                entry.events.forEach { EventBlock(entry.id, it) }
            }
            if (entry.linkedEvents.isNotEmpty()) {
                Section("Verknüpfte Termine")
                entry.linkedEvents.forEach { LinkedEventBlock(entry.id, it) }
            }
            if (entry.tasks.isNotEmpty()) {
                Section("Aufgaben")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        ctx.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_SUBJECT, entry.title.ifBlank { "Aufgaben" })
                                    .putExtra(Intent.EXTRA_TEXT, tasksText(entry)),
                                "Aufgaben teilen",
                            ),
                        )
                    }) { Text("Teilen / Mailen") }
                    OutlinedButton(onClick = {
                        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Aufgaben", tasksText(entry)))
                        android.widget.Toast.makeText(ctx, "Aufgaben kopiert", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text("Kopieren") }
                }
                entry.tasks.forEach { t ->
                    Block {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(
                                checked = t in entry.doneTasks,
                                onCheckedChange = { on ->
                                    Store.update(entry.id) { it.copy(doneTasks = if (on) it.doneTasks + t else it.doneTasks - t) }
                                },
                            )
                            Text(t)
                        }
                    }
                }
            }
            var linkDialog by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { linkDialog = true }) { Text("Termin verknüpfen …") }
            if (linkDialog) LinkEventDialog(entry.id) { linkDialog = false }
            Section("Erinnerungen")
            entry.reminderSuggestions.forEach { ReminderSuggestionBlock(entry.id, it) }
            entry.reminders.forEach { ReminderBlock(entry.id, it) }
            var addReminder by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { addReminder = true }) { Text("Erinnerung hinzufügen …") }
            if (addReminder) {
                ReminderDialog(
                    initialTitle = entry.title, initialAt = null,
                    onDismiss = { addReminder = false },
                    onSave = { title, at -> Reminders.add(ctx, entry.id, title, at); addReminder = false },
                )
            }
            if (entry.text.isNotBlank()) {
                Section("Originaltext")
                Block { Text(entry.text, fontSize = 13.sp) }
            }

            CategoryBlock(entry)
            CollectionsBlock(entry)
            SimilarBlock(entry, onOpen)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { Analysis.enqueue(ctx, entry.id) }) { Text("Erneut analysieren") }
                OutlinedButton(onClick = { confirmDelete = true }) { Text("Löschen") }
            }
        }
    }
}

/** The tasks as plain text for sharing: title, then one line per task with its state. */
private fun tasksText(e: ch.rolfwalker.mindspace.core.Entry): String =
    (listOf(e.title.ifBlank { "Aufgaben" }) + e.tasks.map { (if (it in e.doneTasks) "☑ " else "☐ ") + it }).joinToString("\n")

@Composable
private fun ReceiptLine(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Section(title: String) {
    Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Block(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(10.dp)
    ) { Column { content() } }
}

@Composable
private fun EventBlock(entryId: String, ev: EventSuggestion) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(CalendarAccess.hasPermission(ctx)) }
    var refresh by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = CalendarAccess.hasPermission(ctx)
    }
    val match by produceState<CalendarAccess.Match?>(null, granted, refresh, ev) {
        value = if (granted) withContext(Dispatchers.IO) { CalendarAccess.match(ctx, ev) } else null
    }
    val uncertain = ev.confidence < uncertainThreshold || ev.start == null
    // "Schon vorhanden" links the entry to the existing event automatically
    LaunchedEffect(match) {
        val ex = match?.existing
        if (match?.status == CalendarAccess.Status.EXISTING && ex != null) {
            val cal = CalendarAccess.calendars(ctx).firstOrNull { it.name == ex.calendar }?.id ?: -1L
            CalendarAccess.link(entryId, ex, cal)
        }
    }

    Block {
        Text(ev.titel.ifBlank { "Termin" }, fontWeight = FontWeight.Medium)
        Text(
            listOfNotNull(
                ev.start?.let { "Start: " + (CalendarAccess.parseIso(it)?.let { ms -> CalendarAccess.format(ms) } ?: it) } ?: "Start: unbekannt",
                ev.ende?.let { "Ende: " + (CalendarAccess.parseIso(it)?.let { ms -> CalendarAccess.format(ms) } ?: it) },
                ev.ort,
            ).joinToString(" · "),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (uncertain) {
            Text("Unsicher: bitte Datum prüfen", fontSize = 12.sp, color = Amber)
        }

        val m = match
        when {
            !granted -> OutlinedButton(onClick = { launcher.launch(CalendarAccess.PERMISSIONS) }) {
                Text("Kalender-Abgleich erlauben")
            }
            m == null -> Text("Abgleich läuft …", fontSize = 12.sp)
            m.status == CalendarAccess.Status.EXISTING -> {
                val ex = m.existing!!
                Text("\u2713 Schon im Kalender", color = StatusGreen, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                Text("${ex.title} · ${ex.whenText()} · ${ex.calendar}", fontSize = 12.sp)
                OutlinedButton(onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, CalendarAccess.eventUri(ex.eventId)))
                    }
                }) { Text("Termin öffnen") }
            }
            m.status == CalendarAccess.Status.CONFLICT -> {
                Text("\u26A0 Überschneidet sich mit:", color = StatusOrange, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                m.overlapping.take(3).forEach { Text("${it.title} · ${it.whenText()}", fontSize = 12.sp) }
                OutlinedButton(onClick = { editing = true }) { Text("Trotzdem hinzufügen …") }
            }
            else -> Button(onClick = { editing = true }) {
                Text(if (uncertain) "Prüfen und hinzufügen …" else "Zum Kalender hinzufügen")
            }
        }
    }

    if (editing) {
        EventEditDialog(
            entryId = entryId,
            ev = ev,
            conflicts = match?.overlapping.orEmpty(),
            onDismiss = { editing = false },
            onSaved = { editing = false; refresh++ },
        )
    }
}

/** Always shown before anything is written to the calendar, so a wrong date is caught here. */
@Composable
private fun EventEditDialog(entryId: String, ev: EventSuggestion, conflicts: List<CalendarAccess.Found>, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val startMs = CalendarAccess.parseIso(ev.start)
    var title by remember { mutableStateOf(ev.titel) }
    var start by remember { mutableStateOf(startMs?.let { CalendarAccess.format(it) } ?: "") }
    var end by remember { mutableStateOf(CalendarAccess.parseIso(ev.ende)?.let { CalendarAccess.format(it) } ?: "") }
    var place by remember { mutableStateOf(ev.ort.orEmpty()) }
    val targets = remember { CalendarAccess.writeTargets(ctx) }
    val suggested = remember { Store.get(entryId)?.targetCalendarId?.takeIf { id -> targets.any { it.id == id } } ?: CalendarAccess.suggestTarget(ctx, ev) }
    var target by remember { mutableStateOf(suggested ?: targets.firstOrNull()?.id) }
    val startValue = CalendarAccess.parseDisplay(start)
    val endValue = if (end.isBlank()) null else CalendarAccess.parseDisplay(end)
    val endInvalid = end.isNotBlank() && endValue == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Termin prüfen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (conflicts.isNotEmpty()) {
                    Text("\u26A0 Überschneidet sich mit: " + conflicts.take(3).joinToString { it.title }, color = StatusOrange, fontSize = 12.sp)
                }
                OutlinedTextField(title, { title = it }, label = { Text("Titel") }, singleLine = true)
                OutlinedTextField(
                    start, { start = it }, label = { Text("Start (dd.MM.yyyy HH:mm)") }, singleLine = true,
                    isError = startValue == null,
                    supportingText = { if (startValue == null) Text("Bitte Datum und Uhrzeit eintragen") },
                )
                OutlinedTextField(
                    end, { end = it }, label = { Text("Ende (optional)") }, singleLine = true,
                    isError = endInvalid,
                    supportingText = { if (endInvalid) Text("Format dd.MM.yyyy HH:mm") else Text("Leer = 1 Stunde") },
                )
                OutlinedTextField(place, { place = it }, label = { Text("Ort") }, singleLine = true)
                if (targets.isNotEmpty()) {
                    Text("Kalender", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    targets.forEach { cal ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(selected = target == cal.id, onClick = { target = cal.id })
                            Text(cal.name + if (cal.id == suggested) " (Vorschlag)" else "", fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = startValue != null && !endInvalid && title.isNotBlank(),
                onClick = {
                    val s = startValue!!
                    val e = (endValue ?: (s + 60 * 60 * 1000L)).coerceAtLeast(s + 60_000L)
                    val id = if (ev.ganztaegig) {
                        val ds = CalendarAccess.allDayMillis(s)
                        CalendarAccess.insert(ctx, title.trim(), ds, ds + 24 * 60 * 60 * 1000L, place, true, target)
                    } else {
                        CalendarAccess.insert(ctx, title.trim(), s, e, place, false, target)
                    }
                    Toast.makeText(
                        ctx,
                        if (id != null) "Im Kalender angelegt" else "Anlegen nicht möglich (kein schreibbarer Kalender?)",
                        Toast.LENGTH_LONG,
                    ).show()
                    if (id != null) {
                        val calId = target ?: CalendarAccess.writeId(ctx) ?: -1L
                        CalendarAccess.link(entryId, CalendarAccess.Found(id, title.trim(), s, e, ev.ganztaegig, ""), calId)
                        onSaved()
                    }
                },
            ) { Text(if (conflicts.isEmpty()) "Anlegen" else "Trotzdem anlegen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}


@Composable
private fun ReminderSuggestionBlock(entryId: String, sug: ReminderSuggestion) {
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { dialog = true }
    val at = CalendarAccess.parseIso(sug.zeit)
    val uncertain = at == null || sug.confidence < uncertainThreshold
    Block {
        Text(sug.titel.ifBlank { "Erinnerung" }, fontWeight = FontWeight.Medium)
        Text(
            at?.let { "Vorschlag: ${CalendarAccess.format(it)}" } ?: "Vorschlag: Zeitpunkt unbekannt",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (uncertain) Text("Unsicher: bitte Zeitpunkt prüfen", fontSize = 12.sp, color = Amber)
        Button(onClick = {
            val perms = Notifier.notificationPermissions()
            if (!Notifier.canPost(ctx) && perms.isNotEmpty()) permLauncher.launch(perms) else dialog = true
        }) { Text("Erinnerung einrichten …") }
    }
    if (dialog) {
        ReminderDialog(
            initialTitle = sug.titel, initialAt = at,
            onDismiss = { dialog = false },
            onSave = { title, time ->
                Reminders.add(ctx, entryId, title, time)
                Store.update(entryId) { e -> e.copy(reminderSuggestions = e.reminderSuggestions - sug) }
                dialog = false
            },
        )
    }
}

@Composable
private fun ReminderBlock(entryId: String, r: Reminder) {
    val ctx = LocalContext.current
    var move by remember { mutableStateOf(false) }
    val done = r.state == REMINDER_DONE
    Block {
        Text(r.title.ifBlank { "Erinnerung" }, fontWeight = FontWeight.Medium)
        Text(
            (if (done) "Erledigt · " else "") + CalendarAccess.format(r.at),
            fontSize = 13.sp, color = if (done) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!done) {
                Button(onClick = { Reminders.markDone(ctx, entryId, r.id) }) { Text("Erledigt") }
                OutlinedButton(onClick = { move = true }) { Text("Verschieben …") }
            }
            OutlinedButton(onClick = { Reminders.remove(ctx, entryId, r.id) }) { Text("Entfernen") }
        }
    }
    if (move) {
        ReminderDialog(
            initialTitle = r.title, initialAt = r.at,
            onDismiss = { move = false },
            onSave = { _, time -> Reminders.reschedule(ctx, entryId, r.id, time); move = false },
        )
    }
}

/** Always shown before a reminder is set, so an uncertain deadline gets checked first. */
@Composable
private fun ReminderDialog(initialTitle: String, initialAt: Long?, onDismiss: () -> Unit, onSave: (String, Long) -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(initialTitle) }
    var time by remember { mutableStateOf(initialAt?.let { CalendarAccess.format(it) } ?: "") }
    val value = CalendarAccess.parseDisplay(time)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Erinnerung") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Text") }, singleLine = true)
                OutlinedTextField(
                    time, { time = it }, label = { Text("Zeitpunkt (dd.MM.yyyy HH:mm)") }, singleLine = true,
                    isError = value == null,
                    supportingText = { if (value == null) Text("Bitte Datum und Uhrzeit eintragen") },
                )
                var slots by remember { mutableStateOf<List<Long>?>(null) }
                OutlinedButton(onClick = {
                    val now = System.currentTimeMillis()
                    val deadline = value?.takeIf { it > now } ?: initialAt?.takeIf { it > now } ?: (now + 7 * 86_400_000L)
                    slots = CalendarAccess.freeSlots(ctx, now, deadline, Settings.freeMinutes(ctx) * 60_000L)
                }) { Text("Freie Zeit finden") }
                slots?.let { list ->
                    if (!CalendarAccess.hasPermission(ctx)) Text("Kalenderzugriff in den Einstellungen erlauben.", fontSize = 12.sp)
                    else if (list.isEmpty()) Text("Kein freies Fenster bis zur Frist gefunden.", fontSize = 12.sp)
                    else list.forEach { t -> OutlinedButton(onClick = { time = CalendarAccess.format(t) }) { Text(CalendarAccess.format(t)) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { time = CalendarAccess.format(Reminders.plusHour()) }) { Text("+1 Std.") }
                    OutlinedButton(onClick = { time = CalendarAccess.format(Reminders.tomorrowMorning()) }) { Text("Morgen 09:00") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = value != null && value > System.currentTimeMillis() && title.isNotBlank(), onClick = { onSave(title.trim(), value!!) }) {
                Text("Speichern")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}


@Composable
private fun LinkedEventBlock(entryId: String, link: LinkedEvent) {
    val ctx = LocalContext.current
    val found by produceState<CalendarAccess.Found?>(null, link) {
        value = withContext(Dispatchers.IO) { CalendarAccess.resolve(ctx, link) }
    }
    var checked by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    // the event id may have changed through sync: keep the link up to date
    LaunchedEffect(found) {
        val f = found
        if (f != null && f.eventId != link.eventId) {
            Store.update(entryId) { e -> e.copy(linkedEvents = e.linkedEvents.map { if (it == link) it.copy(eventId = f.eventId, title = f.title, start = f.start) else it }) }
        }
        checked = true
    }
    Block {
        Text(found?.title ?: link.title, fontWeight = FontWeight.Medium)
        when {
            !checked -> Text("Prüfe …", fontSize = 12.sp)
            found != null -> Text("${found!!.whenText()} · ${found!!.calendar}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            !CalendarAccess.hasPermission(ctx) -> Text("Kalenderzugriff fehlt", fontSize = 12.sp, color = Amber)
            else -> Text("Termin nicht mehr gefunden (zuletzt ${CalendarAccess.format(link.start)})", fontSize = 12.sp, color = Amber)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            found?.let { f ->
                OutlinedButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, CalendarAccess.eventUri(f.eventId))) }
                }) { Text("Öffnen") }
                OutlinedButton(onClick = { moving = true }) { Text("Verschieben …") }
            }
            OutlinedButton(onClick = { Store.update(entryId) { e -> e.copy(linkedEvents = e.linkedEvents - link) } }) { Text("Lösen") }
        }
    }
    if (moving) found?.let { f -> MoveEventDialog(f, onDismiss = { moving = false }, onMoved = { moving = false }) }
}

/** Manual link: pick one of the upcoming (and last week's) events. */
@Composable
private fun LinkEventDialog(entryId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val events by produceState<List<CalendarAccess.Found>>(emptyList()) {
        val now = System.currentTimeMillis()
        value = withContext(Dispatchers.IO) { CalendarAccess.eventsBetween(ctx, now - 7 * 86_400_000L, now + 30 * 86_400_000L) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Termin verknüpfen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!CalendarAccess.hasPermission(ctx)) Text("Kalenderzugriff in den Einstellungen erlauben.")
                else if (events.isEmpty()) Text("Keine Termine in den nächsten 30 Tagen gefunden.")
                events.forEach { f ->
                    TextButton(onClick = {
                        val cal = CalendarAccess.calendars(ctx).firstOrNull { it.name == f.calendar }?.id ?: -1L
                        CalendarAccess.link(entryId, f, cal)
                        onDismiss()
                    }) { Text("${f.whenText()}  ${f.title}", fontSize = 13.sp) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schliessen") } },
    )
}


/** "Sieht aus wie ein bereits gespeicherter Eintrag": keep both, merge into the older one, or discard this one. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DuplicateBanner(entry: ch.rolfwalker.mindspace.core.Entry, other: ch.rolfwalker.mindspace.core.Entry, onOpen: (String) -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Sieht aus wie ein bereits gespeicherter Eintrag", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onTertiaryContainer)
        Text(
            other.title.ifBlank { "Eintrag" } + " (anzeigen)", fontSize = 13.sp, color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.clickable { onOpen(other.id) },
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Store.update(entry.id) { it.copy(duplicateOf = null) } }) { Text("Trotzdem speichern") }
            OutlinedButton(onClick = { ch.rolfwalker.mindspace.core.Similar.merge(entry.id, other.id); onOpen(other.id); onBack() }) { Text("Zusammenführen") }
            OutlinedButton(onClick = { Store.remove(entry.id); onBack() }) { Text("Verwerfen") }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CollectionsBlock(entry: ch.rolfwalker.mindspace.core.Entry) {
    val all = ch.rolfwalker.mindspace.core.Collections.all
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    Section("Sammlungen")
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { c ->
            androidx.compose.material3.FilterChip(
                selected = c.id in entry.collectionIds,
                onClick = { ch.rolfwalker.mindspace.core.Collections.toggle(entry.id, c.id) },
                label = { Text(c.name) },
            )
        }
        androidx.compose.material3.AssistChip(onClick = { adding = true }, label = { Text("Neue Sammlung") })
    }
    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Neue Sammlung") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("z. B. Reise oder Hauskauf") }) },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        val c = ch.rolfwalker.mindspace.core.Collections.create(name)
                        ch.rolfwalker.mindspace.core.Collections.toggle(entry.id, c.id)
                        name = ""; adding = false
                    }
                }) { Text("Anlegen") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun SimilarBlock(entry: ch.rolfwalker.mindspace.core.Entry, onOpen: (String) -> Unit) {
    // Recomputed when the entry changes; the list is small and the maths are cheap.
    val related = remember(entry.id, entry.summary, entry.tags, ch.rolfwalker.mindspace.core.Store.entries.size) {
        ch.rolfwalker.mindspace.core.Similar.related(entry)
    }
    if (related.isEmpty()) return
    Section("Ähnlich")
    related.forEach { o ->
        Block {
            Column(Modifier.fillMaxWidth().clickable { onOpen(o.id) }) {
                Text(o.title.ifBlank { "Eintrag" }, fontWeight = FontWeight.Medium)
                Text(o.category + if (o.tags.isNotEmpty()) " · " + o.tags.joinToString(" ") { "#$it" } else "", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupportGate(showBack: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Support") },
                navigationIcon = { if (showBack) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Dieser Support-Eintrag ist gesperrt.", style = MaterialTheme.typography.titleMedium)
            Button(onClick = {
                ctx.fragmentActivity()?.let { a -> AppLock.authenticate(a, "Support-Einträge entsperren", onOk = { AppLock.supportUnlocked = true }) }
            }) { Text("Entsperren") }
        }
    }
}

@Composable
private fun WarnBanner(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
        Text(text, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 13.sp)
    }
}

/** Customer field and the AI notice of a support note. */
@Composable
private fun SupportBlock(entry: ch.rolfwalker.mindspace.core.Entry) {
    val ctx = LocalContext.current
    Section("Support")
    Block {
        var customer by remember(entry.id) { mutableStateOf(entry.customer) }
        androidx.compose.material3.OutlinedTextField(
            value = customer, onValueChange = { customer = it; Store.update(entry.id) { e -> e.copy(customer = it.trim()) } },
            label = { Text("Kunde") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        if (SupportNotes.localOnly(ctx, entry)) {
            Text(
                "Diese Notiz bleibt lokal und wird nicht an die KI gesendet (Einstellungen: Support-Notizen analysieren).",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { Store.update(entry.id) { it.copy(aiAllowed = true) }; Analysis.enqueue(ctx, entry.id) }) {
                Text("Nur diese Notiz analysieren")
            }
        }
    }
}

private val CATEGORIES = listOf("Termin", "Aufgabe", "Idee", "Rezept", "Einkauf", "Kontakt", "Wissen", "Beleg", "Support", "Sonstiges")

@Composable
private fun CategoryBlock(entry: ch.rolfwalker.mindspace.core.Entry) {
    Section("Kategorie")
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CATEGORIES.forEach { c ->
            androidx.compose.material3.FilterChip(
                selected = entry.category == c,
                onClick = { Store.update(entry.id) { it.copy(category = c) } },
                label = { Text(c) },
            )
        }
    }
}
