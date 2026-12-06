package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.ACT_CALENDAR
import ch.rolfwalker.mindspace.core.ACT_COLLECTION
import ch.rolfwalker.mindspace.core.ACT_IMPORTANT
import ch.rolfwalker.mindspace.core.ACT_REMINDER
import ch.rolfwalker.mindspace.core.ACT_TAG
import ch.rolfwalker.mindspace.core.CATEGORIES
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.COND_CATEGORY
import ch.rolfwalker.mindspace.core.COND_KEYWORD
import ch.rolfwalker.mindspace.core.COND_TAG
import ch.rolfwalker.mindspace.core.Collections
import ch.rolfwalker.mindspace.core.Rule
import ch.rolfwalker.mindspace.core.Rules

/** If-then rules that run after every analysis. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Regeln") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = { IconButton(onClick = { editing = true }) { Icon(Icons.Default.Add, contentDescription = "Neue Regel") } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    "Regeln laufen nach jeder Analyse und lassen sich einzeln ausschalten. Neue Regeln gelten für künftige Analysen, die Vorschau zeigt nur, wie viele bestehende Einträge sie träfen.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (Rules.all.isEmpty()) item { Text("Noch keine Regeln.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(Rules.all, key = { it.id }) { r ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(Rules.describe(ctx, r), fontWeight = FontWeight.Medium)
                        Text(Rules.previewCount(r).let { if (it == 1) "Trifft 1 bestehenden Eintrag" else "Trifft $it bestehende Einträge" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = r.enabled, onCheckedChange = { on -> Rules.update(r.id) { it.copy(enabled = on) } })
                    IconButton(onClick = { Rules.delete(r.id) }) { Icon(Icons.Default.Delete, contentDescription = "Regel löschen") }
                }
            }
        }
    }
    if (editing) RuleDialog(onDismiss = { editing = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var condKind by remember { mutableStateOf(COND_CATEGORY) }
    var condValue by remember { mutableStateOf(CATEGORIES.first()) }
    var actKind by remember { mutableStateOf(ACT_COLLECTION) }
    var actValue by remember { mutableStateOf("") }
    val calendars = remember { CalendarAccess.writeTargets(ctx) }
    val rule = Rule("", true, condKind, condValue, actKind, actValue)
    val valid = condValue.isNotBlank() && when (actKind) {
        ACT_CALENDAR, ACT_COLLECTION, ACT_TAG -> actValue.isNotBlank()
        else -> true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neue Regel") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Wenn", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(COND_CATEGORY to "Kategorie", COND_TAG to "Tag", COND_KEYWORD to "Stichwort").forEach { (k, l) ->
                        FilterChip(selected = condKind == k, onClick = { condKind = k; condValue = if (k == COND_CATEGORY) CATEGORIES.first() else "" }, label = { Text(l) })
                    }
                }
                if (condKind == COND_CATEGORY) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CATEGORIES.forEach { c -> FilterChip(selected = condValue == c, onClick = { condValue = c }, label = { Text(c) }) }
                    }
                } else {
                    OutlinedTextField(condValue, { condValue = it }, singleLine = true, placeholder = { Text(if (condKind == COND_TAG) "Tag ohne #" else "Wort im Text") })
                }
                Text("Dann", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ACT_COLLECTION to "Sammlung", ACT_CALENDAR to "Zielkalender", ACT_TAG to "Tag", ACT_REMINDER to "Erinnerung", ACT_IMPORTANT to "Wichtig").forEach { (k, l) ->
                        FilterChip(selected = actKind == k, onClick = { actKind = k; actValue = "" }, label = { Text(l) })
                    }
                }
                when (actKind) {
                    ACT_COLLECTION ->
                        if (Collections.all.isEmpty()) Text("Lege zuerst eine Sammlung an.", fontSize = 13.sp)
                        else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Collections.all.forEach { c -> FilterChip(selected = actValue == c.id, onClick = { actValue = c.id }, label = { Text(c.name) }) }
                        }
                    ACT_CALENDAR ->
                        if (calendars.isEmpty()) Text("Kein beschreibbarer Kalender (Zugriff in den Einstellungen erlauben).", fontSize = 13.sp)
                        else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            calendars.forEach { c -> FilterChip(selected = actValue == c.id.toString(), onClick = { actValue = c.id.toString() }, label = { Text(c.name) }) }
                        }
                    ACT_TAG -> OutlinedTextField(actValue, { actValue = it }, singleLine = true, placeholder = { Text("Tag ohne #") })
                    else -> Unit
                }
                if (valid) Text(Rules.previewCount(rule).let { if (it == 1) "Würde 1 bestehenden Eintrag treffen." else "Würde $it bestehende Einträge treffen." }, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { Rules.add(rule); onDismiss() }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
