package ch.rolfwalker.mindspace.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ch.rolfwalker.mindspace.analysis.AgendaAi
import ch.rolfwalker.mindspace.analysis.Ask
import ch.rolfwalker.mindspace.core.Agenda
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private class Loaded(val days: List<Agenda.Day>, val missing: List<Agenda.Missing>)

private val CAL_COLORS = listOf(Blue, Teal, Purple, Coral, Amber, Color(0xFF3B6D11), Color(0xFF993556))

private fun calColor(name: String): Color = CAL_COLORS[(name.hashCode() and 0x7fffffff) % CAL_COLORS.size]

private fun hm(ms: Long) = CalendarAccess.format(ms).takeLast(5)

private fun load(minutes: Int) = if (minutes <= 0) "" else if (minutes % 60 == 0) "${minutes / 60} h" else "${minutes / 60} h ${minutes % 60} min"

/** Agenda (Stufen 1 bis 3): the coming days with events, reminders and deadlines, local analysis, optional AI preview. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgendaScreen(onBack: () -> Unit, onOpenEntry: (String) -> Unit, onCalendars: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var range by remember { mutableIntStateOf(14) }
    var onlyCal by remember { mutableStateOf<Long?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf<Long?>(null) }
    var moving by remember { mutableStateOf<CalendarAccess.Found?>(null) }
    var prep by remember { mutableStateOf<Triple<CalendarAccess.Found, Boolean, Result<Ask.Answer>?>?>(null) }
    var preview by remember { mutableStateOf(Settings.agendaPreview(ctx)) }
    var previewBusy by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val hasPerm = CalendarAccess.hasPermission(ctx)
    val calendars = remember(tick) { CalendarAccess.calendars(ctx).let { all -> val r = CalendarAccess.readIds(ctx, all); all.filter { it.id in r } } }
    var calMenu by remember { mutableStateOf(false) }
    val today = LocalDate.now(CalendarAccess.ZONE)

    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }

    val data by produceState<Loaded?>(null, range, onlyCal, tick) {
        value = withContext(Dispatchers.IO) {
            Loaded(Agenda.build(ctx, today, range, onlyCal?.let { setOf(it) }), Agenda.missing(ctx))
        }
    }
    val stale by produceState(false, preview, tick) {
        value = preview.isNotBlank() && Settings.agendaPreviewHash(ctx) != AgendaAi.fingerprint(ctx)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Agenda") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    IconButton(onClick = onCalendars) { Icon(Icons.Default.CalendarMonth, contentDescription = "Kalender auswählen") }
                    IconButton(onClick = { tick++ }) { Icon(Icons.Default.Refresh, contentDescription = "Neu laden") }
                },
            )
        },
    ) { pad ->
        val d = data
        LazyColumn(
            Modifier.fillMaxSize().padding(pad), state = list,
            contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Banner(ch.rolfwalker.mindspace.R.drawable.info_agenda) }
            if (!hasPerm) item {
                Text("Kalenderzugriff in den Einstellungen erlauben, dann erscheinen hier die Termine.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7 to "Woche", 14 to "2 Wochen", 30 to "Monat").forEach { (n, l) ->
                        FilterChip(selected = range == n, onClick = { range = n }, label = { Text(l) })
                    }
                    if (calendars.size > 1) Box {
                        FilterChip(
                            selected = onlyCal != null, onClick = { calMenu = true },
                            label = { Text(calendars.firstOrNull { it.id == onlyCal }?.name ?: "Alle Kalender (${calendars.size})", maxLines = 1) },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, Modifier.size(18.dp)) },
                        )
                        DropdownMenu(expanded = calMenu, onDismissRequest = { calMenu = false }) {
                            DropdownMenuItem(text = { Text("Alle Kalender") }, onClick = { onlyCal = null; calMenu = false })
                            calendars.forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { onlyCal = c.id; calMenu = false })
                            }
                        }
                    }
                }
            }
            if (d != null) item { WeekStrip(d.days.take(7)) { date ->
                val idx = d.days.indexOfFirst { it.date == date }
                if (idx >= 0) scope.launch { list.animateScrollToItem(dayItemIndex(d, idx, staticCount(!hasPerm, true))) }
            } }
            item {
                PreviewCard(
                    text = preview, stale = stale, busy = previewBusy, error = previewError,
                    onRefresh = {
                        previewBusy = true; previewError = null
                        scope.launch {
                            runCatching { AgendaAi.refresh(ctx) }.onSuccess { preview = it }.onFailure { previewError = it.message ?: "Fehler" }
                            previewBusy = false
                        }
                    },
                )
            }
            if (d != null && d.missing.isNotEmpty()) item {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Noch nicht im Kalender", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        d.missing.take(5).forEach { m ->
                            Text(
                                "${m.ev.titel} · ${CalendarAccess.format(m.start)}  →  Eintrag öffnen",
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.clickable { onOpenEntry(m.entry.id) },
                            )
                        }
                    }
                }
            }
            if (d == null) item { Text("Lädt …") }
            else d.days.forEach { day ->
                if (day.rows.isEmpty() && day.date != today) return@forEach
                item(key = "h-${day.date}") { DayHeader(day, today) }
                if (day.rows.isEmpty()) item(key = "e-${day.date}") {
                    Text("Nichts geplant.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                day.rows.forEach { row ->
                    item(key = "r-${day.date}-${row.hashCode()}") {
                        when (row) {
                            is Agenda.EventRow -> EventCard(
                                row, expanded == row.ev.eventId,
                                onToggle = { expanded = if (expanded == row.ev.eventId) null else row.ev.eventId },
                                onOpenEntry = onOpenEntry,
                                onOpenCalendar = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, CalendarAccess.eventUri(row.ev.eventId)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                                onMove = { moving = row.ev },
                                onPrepare = {
                                    prep = Triple(row.ev, true, null)
                                    scope.launch { prep = Triple(row.ev, false, runCatching { AgendaAi.prepare(ctx, row.ev) }) }
                                },
                            )
                            is Agenda.ReminderRow -> InfoRow("🔔", "${hm(row.reminder.at)}  ${row.reminder.title.ifBlank { "Erinnerung" }}", row.entry.title) { onOpenEntry(row.entry.id) }
                            is Agenda.DeadlineRow -> InfoRow("🧾", "Zahlungsfrist: ${row.entry.title.ifBlank { "Beleg" }}", row.entry.receipt?.haendler.orEmpty()) { onOpenEntry(row.entry.id) }
                        }
                    }
                }
            }
        }
    }

    moving?.let { ev -> MoveEventDialog(ev, onDismiss = { moving = null }, onMoved = { moving = null; tick++ }) }
    prep?.let { (ev, busy, res) ->
        AlertDialog(
            onDismissRequest = { prep = null },
            title = { Text("Vorbereiten: ${ev.title}") },
            text = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        busy -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text("Suche passende Einträge …")
                        }
                        res?.isFailure == true -> Text(res.exceptionOrNull()?.message ?: "Fehler", color = MaterialTheme.colorScheme.error)
                        res != null -> {
                            val a = res.getOrThrow()
                            Text(a.text)
                            a.entries.forEach { e -> AssistChip(onClick = { prep = null; onOpenEntry(e.id) }, label = { Text(e.title.ifBlank { "Eintrag" }) }) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { prep = null }) { Text("Schliessen") } },
        )
    }
}

private fun staticCount(permHint: Boolean, strip: Boolean): Int = 1 + (if (permHint) 1 else 0) + 1 + (if (strip) 1 else 0) + 1

/** Flat LazyColumn index of a day header, counting the static items before the days and the rows of earlier days. */
private fun dayItemIndex(d: Loaded, dayIdx: Int, static: Int): Int {
    var n = static + (if (d.missing.isNotEmpty()) 1 else 0)
    for (i in 0 until dayIdx) {
        val day = d.days[i]
        if (day.rows.isEmpty() && day.date != LocalDate.now(CalendarAccess.ZONE)) continue
        n += 1 + maxOf(1, day.rows.size).let { if (day.rows.isEmpty()) 1 else day.rows.size }
    }
    return n
}

@Composable
private fun WeekStrip(days: List<Agenda.Day>, onPick: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        days.forEach { d ->
            val n = d.events.size
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onPick(d.date) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN).take(2), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${d.date.dayOfMonth}", fontWeight = FontWeight.Medium)
                Box(
                    Modifier.padding(top = 4.dp).height(4.dp).width(24.dp).clip(RoundedCornerShape(2.dp)).background(
                        when {
                            n == 0 -> MaterialTheme.colorScheme.outlineVariant
                            d.full || d.conflicts > 0 -> Coral
                            d.busyMinutes >= 180 -> Amber
                            else -> Teal
                        },
                    ),
                )
                Text(if (n == 0) "–" else "$n", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PreviewCard(text: String, stale: Boolean, busy: Boolean, error: String?, onRefresh: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Wochenvorschau", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
            }
            if (text.isBlank()) {
                Text(
                    "Die KI wertet die nächsten sieben Tage aus: Engpässe, was vorzubereiten ist, was im Kalender fehlt. Nur Termine aus für die KI freigegebenen Kalendern werden gesendet.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                text.lines().filter { it.isNotBlank() }.forEach { l ->
                    val bullet = l.trimStart().startsWith("- ")
                    Text(
                        l.trim(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = if (bullet) FontWeight.Normal else FontWeight.SemiBold,
                        modifier = if (bullet) Modifier.padding(start = 8.dp) else Modifier,
                    )
                }
                if (stale) Text("Seither hat sich etwas geändert.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            error?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
            Button(onClick = onRefresh, enabled = !busy) { Text(if (busy) "Wertet aus …" else if (text.isBlank()) "Vorschau erstellen" else "Aktualisieren") }
        }
    }
}

@Composable
private fun DayHeader(day: Agenda.Day, today: LocalDate) {
    val label = when (day.date) {
        today -> "Heute"
        today.plusDays(1) -> "Morgen"
        else -> day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMAN)
    } + " · %02d.%02d.".format(day.date.dayOfMonth, day.date.monthValue)
    Column(Modifier.padding(top = 10.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold)
        val bits = buildList {
            if (day.events.isNotEmpty()) add("${day.events.size} Termine" + if (day.busyMinutes > 0) " · ${load(day.busyMinutes)}" else "")
            if (day.full) add("voller Tag")
            day.free?.let { add("frei ${hm(it.first)}–${hm(it.second)}") }
        }
        if (bits.isNotEmpty()) Text(bits.joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventCard(
    r: Agenda.EventRow, open: Boolean, onToggle: () -> Unit, onOpenEntry: (String) -> Unit,
    onOpenCalendar: () -> Unit, onMove: () -> Unit, onPrepare: () -> Unit,
) {
    val ev = r.ev
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(calColor(ev.calendar)))
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (ev.allDay) "ganztägig" else "${hm(ev.start)}–${hm(ev.end)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ev.title.ifBlank { "Termin" }, fontWeight = FontWeight.Medium)
                val sub = listOfNotNull(ev.place.takeIf { it.isNotBlank() }, ev.calendar.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (r.overlaps.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Coral, modifier = Modifier.size(14.dp))
                    Text("Überschneidet: " + r.overlaps.joinToString { it.title }, fontSize = 12.sp, color = Coral)
                }
                if (r.duplicateOf != null) Text("Dublette: gleicher Termin in «${r.duplicateOf.calendar}»", fontSize = 12.sp, color = Amber)
                if (r.openTasks > 0) Text("${r.openTasks} offene Aufgabe(n) in den Unterlagen", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                if (r.docs.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.docs.forEach { e -> AssistChip(onClick = { onOpenEntry(e.id) }, label = { Text(e.title.ifBlank { "Eintrag" }, maxLines = 1) }) }
                }
                if (open) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenCalendar) { Text("Im Kalender") }
                    OutlinedButton(onClick = onMove) { Text("Verschieben …") }
                    OutlinedButton(onClick = onPrepare) { Text("Vorbereiten (KI)") }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(icon: String, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).clickable(onClick = onClick).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon)
        Column {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Moves one event to another start (same length) after the user confirmed. Not for recurring events or read-only
 * calendars. Used from the agenda and from the entry detail ("Termin verschieben").
 */
@Composable
fun MoveEventDialog(ev: CalendarAccess.Found, onDismiss: () -> Unit, onMoved: () -> Unit) {
    val ctx = LocalContext.current
    val blocked = remember(ev) { CalendarAccess.cannotMove(ctx, ev) }
    var start by remember { mutableStateOf(ev.start) }
    var error by remember { mutableStateOf<String?>(null) }
    val zoned = java.time.Instant.ofEpochMilli(start).atZone(CalendarAccess.ZONE)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Termin verschieben") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(ev.title, fontWeight = FontWeight.Medium)
                if (blocked != null) Text(blocked, color = MaterialTheme.colorScheme.error)
                else {
                    Text("Bisher: ${ev.whenText()}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Neu: " + if (ev.allDay) "%02d.%02d.%d".format(zoned.dayOfMonth, zoned.monthValue, zoned.year) else CalendarAccess.format(start), fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            android.app.DatePickerDialog(ctx, { _, y, m, d ->
                                start = zoned.withYear(y).withMonth(m + 1).withDayOfMonth(d).toInstant().toEpochMilli()
                            }, zoned.year, zoned.monthValue - 1, zoned.dayOfMonth).show()
                        }) { Text("Datum") }
                        if (!ev.allDay) OutlinedButton(onClick = {
                            android.app.TimePickerDialog(ctx, { _, h, mi ->
                                start = zoned.withHour(h).withMinute(mi).toInstant().toEpochMilli()
                            }, zoned.hour, zoned.minute, true).show()
                        }) { Text("Uhrzeit") }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = blocked == null && start != ev.start, onClick = {
                if (CalendarAccess.move(ctx, ev, start)) onMoved() else error = "Das Verschieben hat nicht geklappt."
            }) { Text("Verschieben") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
