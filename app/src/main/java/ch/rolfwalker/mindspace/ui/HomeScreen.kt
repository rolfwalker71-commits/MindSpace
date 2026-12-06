package ch.rolfwalker.mindspace.ui

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.Capture
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.STATUS_FAILED
import ch.rolfwalker.mindspace.core.STATUS_PENDING
import ch.rolfwalker.mindspace.core.Store
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpen: (String) -> Unit, onSettings: () -> Unit, onToday: () -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    val all = Store.entries.toList()
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) all else all.filter { e ->
        e.title.lowercase().contains(q) || e.summary.lowercase().contains(q) ||
            e.text.lowercase().contains(q) || e.tags.any { it.lowercase().contains(q) }
    }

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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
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
                )
            }
            item { InfoCards(all, onToday) }
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (all.isEmpty()) "Noch nichts abgelegt. Teile einen Screenshot oder tippe auf +." else "Keine Treffer.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            items(shown, key = { it.id }) { e -> EntryRow(e, onClick = { onOpen(e.id) }) }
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
private fun InfoCards(entries: List<Entry>, onToday: () -> Unit) {
    val start = remember { java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis }
    val today = entries.count { it.createdAt >= start }
    val tasks = entries.sumOf { e -> e.tasks.count { it !in e.doneTasks } }
    val events = entries.sumOf { it.events.size }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoCard(R.drawable.info_heute, Purple, "Heute", "$today neu, $tasks offene Aufgaben", Modifier.weight(1f).clickable(onClick = onToday))
            InfoCard(R.drawable.info_tipp, Teal, "Tipp", "Teilen genügt, den Rest macht die KI", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoCard(R.drawable.info_faellig, Coral, "Erkannte Termine", "$events Vorschläge", Modifier.weight(1f))
            InfoCard(R.drawable.info_kalender, Blue, "Kalender", if (ch.rolfwalker.mindspace.core.CalendarAccess.hasPermission(androidx.compose.ui.platform.LocalContext.current)) "Abgleich aktiv" else "Zugriff in den Einstellungen erlauben", Modifier.weight(1f))
        }
    }
}

@Composable
private fun InfoCard(@DrawableRes img: Int, color: Color, label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(color)) {
        Image(
            painterResource(img),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            contentScale = ContentScale.Crop,
        )
        Column(Modifier.padding(10.dp)) {
            Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
            Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun EntryRow(e: Entry, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(categoryColor(e.category)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(categoryIcon(e.category), contentDescription = null, tint = Color.White)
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
