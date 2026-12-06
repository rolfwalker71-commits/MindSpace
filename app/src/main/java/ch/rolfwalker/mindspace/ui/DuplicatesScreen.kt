package ch.rolfwalker.mindspace.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.CalEvent
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.DeletionLog
import ch.rolfwalker.mindspace.core.Duplicates
import ch.rolfwalker.mindspace.core.LoggedDeletion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZonedDateTime

private fun CalEvent.whenText(): String =
    if (allDay) CalendarAccess.DISPLAY.format(Instant.ofEpochMilli(start)).substringBefore(' ') + " (ganztägig)"
    else CalendarAccess.format(start)

/**
 * Finds groups of events with the same start and a similar title. Nothing is deleted without an explicit
 * confirmation per group, and every deleted event is saved to the local log first (restorable below).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(CalendarAccess.hasPermission(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = CalendarAccess.hasPermission(ctx)
    }
    var months by remember { mutableIntStateOf(6) }
    var rescan by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf(false) }
    val groups = remember { mutableStateListOf<List<CalEvent>>() }
    val keep = remember { mutableStateMapOf<Long, Long>() } // group key (first event id) -> event id that stays
    val log = remember { mutableStateListOf<LoggedDeletion>() }
    var confirm by remember { mutableStateOf<List<CalEvent>?>(null) }

    fun key(g: List<CalEvent>) = g.first().eventId
    fun reloadLog() { log.clear(); log.addAll(DeletionLog.all(ctx)) }

    LaunchedEffect(Unit) { reloadLog() }
    LaunchedEffect(granted, months, rescan) {
        if (!granted) return@LaunchedEffect
        scanning = true
        val from = System.currentTimeMillis()
        val to = ZonedDateTime.now(CalendarAccess.ZONE).plusMonths(months.toLong()).toInstant().toEpochMilli()
        val found = withContext(Dispatchers.IO) { Duplicates.scan(ctx, from, to) }
        groups.clear(); groups.addAll(found)
        keep.clear(); found.forEach { keep[key(it)] = it.first().eventId }
        scanning = false
        scanned = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Dubletten") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Banner(ch.rolfwalker.mindspace.R.drawable.info_kalender) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Gleicher Start und ähnlicher Titel. Wiederkehrende Termine werden nicht angefasst. " +
                            "Gelöschte Termine werden über die Synchronisation auch auf dem CalDAV-Server gelöscht.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!granted) {
                        Button(onClick = { launcher.launch(CalendarAccess.PERMISSIONS) }) { Text("Kalenderzugriff erlauben") }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 6, 12).forEach { m ->
                                FilterChip(selected = months == m, onClick = { months = m }, label = { Text(if (m == 1) "1 Monat" else "$m Monate") })
                            }
                        }
                        Text(
                            when {
                                scanning -> "Suche läuft …"
                                scanned && groups.isEmpty() -> "Keine Dubletten gefunden."
                                scanned -> "${groups.size} ${if (groups.size == 1) "Gruppe" else "Gruppen"} gefunden"
                                else -> ""
                            },
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            items(groups, key = { key(it) }) { g ->
                GroupCard(
                    group = g,
                    keepId = keep[key(g)] ?: g.first().eventId,
                    onKeep = { keep[key(g)] = it },
                    onSkip = { groups.remove(g) },
                    onDelete = { confirm = g },
                )
            }

            if (log.isNotEmpty()) {
                item { Text("Protokoll gelöschter Termine", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp)) }
                items(log, key = { it.deletedAt.toString() + it.event.eventId }) { l ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(10.dp),
                    ) {
                        Text(l.event.title, fontWeight = FontWeight.Medium)
                        Text(
                            "${l.event.whenText()} · ${l.event.calendar}" + (if (l.event.place.isNotBlank()) " · ${l.event.place}" else ""),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Gelöscht am ${CalendarAccess.format(l.deletedAt)}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (l.restoredAt != null) {
                            Text("Wiederhergestellt am ${CalendarAccess.format(l.restoredAt)}", fontSize = 12.sp, color = StatusGreen)
                        } else {
                            OutlinedButton(onClick = {
                                val ok = Duplicates.restore(ctx, l)
                                Toast.makeText(ctx, if (ok) "Termin wiederhergestellt" else "Wiederherstellen nicht möglich", Toast.LENGTH_LONG).show()
                                reloadLog()
                                if (ok) rescan++
                            }) { Text("Wiederherstellen") }
                        }
                    }
                }
            }
        }
    }

    confirm?.let { g ->
        val stays = g.first { it.eventId == (keep[key(g)] ?: g.first().eventId) }
        val toDelete = g.filter { it.eventId != stays.eventId }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("${toDelete.size} ${if (toDelete.size == 1) "Termin" else "Termine"} löschen?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bleibt: ${stays.title} (${stays.calendar})")
                    Text("Wird gelöscht:", fontWeight = FontWeight.Medium)
                    toDelete.forEach { Text("${it.title} · ${it.whenText()} · ${it.calendar}", fontSize = 13.sp) }
                    Text(
                        "Die Termine werden vorher im Protokoll gesichert und lassen sich von dort wiederherstellen. " +
                            "Die Löschung wird auf den CalDAV-Server synchronisiert.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val failed = toDelete.count { !Duplicates.deleteLogged(ctx, it) }
                    confirm = null
                    reloadLog()
                    Toast.makeText(
                        ctx,
                        if (failed == 0) "Gelöscht, im Protokoll gesichert" else "$failed Termin(e) konnten nicht gelöscht werden",
                        Toast.LENGTH_LONG,
                    ).show()
                    if (failed == 0) groups.remove(g) else rescan++
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun GroupCard(group: List<CalEvent>, keepId: Long, onKeep: (Long) -> Unit, onSkip: () -> Unit, onDelete: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Welcher Termin bleibt?", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        group.forEach { e ->
            Row(verticalAlignment = Alignment.Top) {
                RadioButton(selected = e.eventId == keepId, onClick = { onKeep(e.eventId) })
                Column(Modifier.weight(1f).padding(top = 10.dp)) {
                    Text(e.title, fontWeight = FontWeight.Medium)
                    Text(
                        listOf(e.whenText(), e.place.takeIf { it.isNotBlank() }, e.calendar).filterNotNull().joinToString(" · "),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (e.description.isNotBlank()) {
                        Text(e.description.take(80), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDelete) { Text("Löschen") }
            OutlinedButton(onClick = onSkip) { Text("Überspringen") }
        }
    }
}
