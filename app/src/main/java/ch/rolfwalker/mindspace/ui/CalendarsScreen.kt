package ch.rolfwalker.mindspace.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Settings

private val COL = 44.dp
private val AI_COLOR = Color(0xFF7A4FD6)

/**
 * Own area for the calendar roles (instead of a long block in the settings): one compact line per calendar,
 * grouped by account, with three switches per line: read (match, display), write (target of new events),
 * release for the AI. Details (default target, keywords) only open on tap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarsScreen(onBack: () -> Unit, onDuplicates: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(CalendarAccess.hasPermission(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = CalendarAccess.hasPermission(ctx)
    }
    val calendars = remember(granted) { CalendarAccess.calendars(ctx) }
    var readIds by remember(granted) { mutableStateOf(CalendarAccess.readIds(ctx, calendars)) }
    var writeIds by remember(granted) { mutableStateOf(CalendarAccess.writeTargets(ctx, calendars).map { it.id }.toSet()) }
    var aiIds by remember(granted) { mutableStateOf(Settings.aiCalendarIds(ctx)) }
    var writeId by remember(granted) { mutableStateOf(CalendarAccess.writeId(ctx, calendars)) }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<Long?>(null) }

    fun setRead(ids: Set<Long>) { readIds = ids; Settings.setReadCalendarIds(ctx, ids) }
    fun setWrite(ids: Set<Long>) { writeIds = ids; Settings.setWriteCalendarIds(ctx, ids) }
    fun setAi(ids: Set<Long>) { aiIds = ids; Settings.setAiCalendarIds(ctx, ids) }

    val shown = calendars.filter { query.isBlank() || it.name.contains(query, true) || it.account.contains(query, true) }
    val groups = shown.groupBy { it.account.ifBlank { "Auf dem Gerät" } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kalender") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (!granted) {
                item { Button(onClick = { launcher.launch(CalendarAccess.PERMISSIONS) }, modifier = Modifier.padding(top = 8.dp)) { Text("Kalenderzugriff erlauben") } }
                return@LazyColumn
            }
            if (calendars.isEmpty()) {
                item { Text("Keine Kalender auf dem Gerät gefunden.", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                return@LazyColumn
            }
            item { Column(Modifier.padding(top = 8.dp)) { Banner(ch.rolfwalker.mindspace.R.drawable.info_kalenderwahl) } }
            item {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${readIds.size} von ${calendars.size} gelesen", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text("${writeIds.size} als Ziel · ${aiIds.size} für die KI", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = onDuplicates, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Dubletten", fontSize = 13.sp) }
                    }
                }
            }
            if (calendars.size > 6) item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    placeholder = { Text("Kalender suchen") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Leeren") } },
                    shape = RoundedCornerShape(24.dp),
                )
            }
            item { Legend() }
            groups.forEach { (account, list) ->
                item(key = "g-$account") {
                    val writable = list.filter { it.writable }
                    val listIds = list.map { it.id }.toSet()
                    val writableIds = writable.map { it.id }.toSet()
                    val read = list.all { it.id in readIds }
                    val write = writable.isNotEmpty() && writable.all { it.id in writeIds }
                    val ai = list.all { it.id in aiIds }
                    GroupHeader(
                        account, list.size, read, write, writable.isNotEmpty(), ai,
                        onRead = { setRead(if (read) readIds - listIds else readIds + listIds) },
                        onWrite = { setWrite(if (write) writeIds - writableIds else writeIds + writableIds) },
                        onAi = { setAi(if (ai) aiIds - listIds else aiIds + listIds) },
                    )
                }
                list.forEach { cal ->
                    item(key = "c-${cal.id}") {
                        val expandable = cal.writable && cal.id in writeIds
                        CalendarRow(
                            cal, expandable, open == cal.id, isDefault = writeId == cal.id,
                            read = cal.id in readIds, write = cal.id in writeIds, ai = cal.id in aiIds,
                            onToggle = { open = if (open == cal.id) null else cal.id },
                            onRead = { setRead(if (cal.id in readIds) readIds - cal.id else readIds + cal.id) },
                            onWrite = { setWrite(if (cal.id in writeIds) writeIds - cal.id else writeIds + cal.id) },
                            onAi = { setAi(if (cal.id in aiIds) aiIds - cal.id else aiIds + cal.id) },
                            onDefault = { writeId = cal.id; Settings.setWriteCalendarId(ctx, cal.id) },
                        )
                    }
                }
            }
            if (shown.isEmpty()) item { Text("Kein Kalender passt zur Suche.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item {
                Text(
                    "Der Kalender kommt per Synchronisation (z. B. DAVx5) aufs Gerät; Mind Space nutzt nur die Android-Kalenderschnittstelle und löscht nie etwas von selbst. " +
                        "KI-Freigabe: Nur Termine freigegebener Kalender dürfen an den KI-Anbieter gesendet werden (Voreinstellung: aus). " +
                        "Abgleich, Dubletten und die Ansichten \"Heute\" und \"Agenda\" laufen immer lokal.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun Legend() {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f))
        LegendCell(Icons.Default.Visibility, "Lesen")
        LegendCell(Icons.Default.Edit, "Ziel")
        LegendCell(Icons.Default.AutoAwesome, "KI")
    }
}

@Composable
private fun LegendCell(icon: ImageVector, label: String) {
    Column(Modifier.width(COL), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GroupHeader(
    account: String, count: Int, read: Boolean, write: Boolean, hasWrite: Boolean, ai: Boolean,
    onRead: () -> Unit, onWrite: () -> Unit, onAi: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$account · $count", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
        RoleToggle(read, true, MaterialTheme.colorScheme.primary, Icons.Default.Visibility, "Alle lesen", onRead)
        RoleToggle(write, hasWrite, MaterialTheme.colorScheme.tertiary, Icons.Default.Edit, "Alle als Ziel", onWrite)
        RoleToggle(ai, true, AI_COLOR, Icons.Default.AutoAwesome, "Alle für die KI", onAi)
    }
}

@Composable
private fun CalendarRow(
    cal: CalendarAccess.CalendarInfo, expandable: Boolean, open: Boolean, isDefault: Boolean,
    read: Boolean, write: Boolean, ai: Boolean,
    onToggle: () -> Unit, onRead: () -> Unit, onWrite: () -> Unit, onAi: () -> Unit, onDefault: () -> Unit,
) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).then(if (expandable) Modifier.clickable(onClick = onToggle) else Modifier).padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(cal.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (isDefault && write) Icon(Icons.Default.Star, contentDescription = "Standard-Ziel", Modifier.padding(start = 4.dp).size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
                    if (expandable) Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RoleToggle(read, true, MaterialTheme.colorScheme.primary, Icons.Default.Visibility, "${cal.name}: lesen", onRead)
                RoleToggle(write, cal.writable, MaterialTheme.colorScheme.tertiary, Icons.Default.Edit, "${cal.name}: Ziel für neue Termine", onWrite)
                RoleToggle(ai, true, AI_COLOR, Icons.Default.AutoAwesome, "${cal.name}: für die KI freigeben", onAi)
            }
            AnimatedVisibility(open && expandable) {
                var kw by remember(cal.id) { mutableStateOf(Settings.calendarKeywords(ctx, cal.id)) }
                Column(Modifier.padding(horizontal = 10.dp).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.clickable(onClick = onDefault), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = isDefault, onClick = onDefault)
                        Text("Standard-Zielkalender für neue Termine", fontSize = 13.sp)
                    }
                    OutlinedTextField(
                        value = kw, onValueChange = { kw = it; Settings.setCalendarKeywords(ctx, cal.id, it) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Stichwörter für die Zuordnung") },
                        placeholder = { Text("z. B. elternabend, schule") }, singleLine = true,
                    )
                }
            }
        }
    }
}

/** A round on/off toggle for one role; greyed out and inert when the role is impossible (read-only calendar). */
@Composable
private fun RoleToggle(on: Boolean, enabled: Boolean, color: Color, icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.width(COL).heightIn(min = 40.dp).then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (on && enabled) color.copy(alpha = 0.18f) else Color.Transparent,
            modifier = Modifier.size(30.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon, contentDescription = description, Modifier.size(18.dp),
                    tint = when {
                        !enabled -> MaterialTheme.colorScheme.outlineVariant
                        on -> color
                        else -> MaterialTheme.colorScheme.outline
                    },
                )
            }
        }
    }
}
