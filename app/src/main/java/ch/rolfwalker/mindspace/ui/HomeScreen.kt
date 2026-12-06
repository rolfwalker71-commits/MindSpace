package ch.rolfwalker.mindspace.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Capture
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.STATUS_FAILED
import ch.rolfwalker.mindspace.core.STATUS_PENDING
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.core.UNCERTAIN_THRESHOLD
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onToday: () -> Unit,
    onDuplicates: () -> Unit,
    selectedId: String? = null,
) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Alle") }
    var showAdd by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    val all = Store.entries.toList()
    val dayStart = remember {
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val q = query.trim().lowercase()
    val filters = listOf("Alle", "Heute", "Mit Termin", "Unsicher") + all.map { it.category }.distinct().sorted()
    val shown = all.filter { e ->
        val matchesQuery = q.isEmpty() || e.title.lowercase().contains(q) || e.summary.lowercase().contains(q) ||
            e.text.lowercase().contains(q) || e.tags.any { it.lowercase().contains(q) }
        val matchesFilter = when (filter) {
            "Alle" -> true
            "Heute" -> e.createdAt >= dayStart
            "Mit Termin" -> e.events.isNotEmpty()
            "Unsicher" -> e.events.any { it.confidence < UNCERTAIN_THRESHOLD || it.start == null }
            else -> e.category == filter
        }
        matchesQuery && matchesFilter
    }
    val openTasks = all.sumOf { e -> e.tasks.count { it !in e.doneTasks } }
    val todayCount = all.count { it.createdAt >= dayStart }
    val eventCount = all.sumOf { it.events.size }
    val calOk = CalendarAccess.hasPermission(ctx)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            Capture.add(ctx, note, uri)
            note = ""
            showAdd = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.ic_mindspace_logo), contentDescription = null, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Mind Space", fontWeight = FontWeight.Medium)
                    }
                },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Einstellungen") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, contentDescription = "Neu") }
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Suchen") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            }
            item {
                // Equal-size areas in one scrollable row: more areas (Belege, Sammlungen, Fragen) just add tiles.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
                    item { AreaTile(Icons.Default.Today, Purple, "Heute", "$todayCount neu · $openTasks offen", onToday) }
                    item { AreaTile(Icons.Default.Event, Coral, "Termine", "$eventCount erkannt") { filter = "Mit Termin" } }
                    item { AreaTile(Icons.Default.CalendarMonth, Blue, "Kalender", if (calOk) "Abgleich aktiv" else "Zugriff erlauben", onSettings) }
                    item { AreaTile(Icons.Default.ContentCopy, Teal, "Dubletten", "Bereinigen", onDuplicates) }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filters) { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) })
                    }
                }
            }
            if (shown.isEmpty()) {
                item { EmptyState(firstUse = all.isEmpty()) }
            }
            items(shown, key = { it.id }) { e -> EntryRow(e, selected = e.id == selectedId, onClick = { onOpen(e.id) }) }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Neue Notiz") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Text oder Idee") },
                    minLines = 3,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (note.isNotBlank()) {
                        Capture.add(ctx, note, null)
                        note = ""
                        showAdd = false
                    }
                }) { Text("Speichern") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { picker.launch("image/*") }) { Text("Bild wählen") }
                    TextButton(onClick = { showAdd = false }) { Text("Abbrechen") }
                }
            },
        )
    }
}

@Composable
private fun AreaTile(icon: ImageVector, color: Color, label: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .size(width = 118.dp, height = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(tintOf(color)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = onTint(color), modifier = Modifier.size(18.dp))
        }
        Column {
            Text(label, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
            Text(value, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyState(firstUse: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (firstUse) {
            Image(
                painterResource(R.drawable.info_tipp),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.height(12.dp))
            Text("Noch nichts abgelegt", fontWeight = FontWeight.Medium)
            Text(
                "Teile einen Screenshot mit Mind Space oder tippe auf +. Den Rest erledigt die KI.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        } else {
            Text("Keine Treffer", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun EntryRow(e: Entry, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tintOf(categoryColor(e.category))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(categoryIcon(e.category), contentDescription = null, tint = onTint(categoryColor(e.category)))
        }
        Column(Modifier.weight(1f)) {
            val title = e.title.ifBlank { e.text.lineSequence().firstOrNull().orEmpty().ifBlank { "Screenshot" } }
            Text(title, fontWeight = FontWeight.Medium, maxLines = 2)
            Text(
                "${e.category} · ${dateFmt.format(Date(e.createdAt))}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (e.status) {
                STATUS_PENDING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Wird analysiert …", fontSize = 12.sp)
                }
                STATUS_FAILED -> Text("Analyse fehlgeschlagen", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
