package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.SUPPORT
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.core.fragmentActivity

/** Support notes grouped by customer (Etappe 13). Behind the extra lock only a notice and the unlock button show. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val notes = Store.entries.filter { it.category == SUPPORT }
    val locked = notes.isNotEmpty() && AppLock.hides(ctx, notes.first())
    val groups = notes.groupBy { it.customer.ifBlank { "Ohne Kunde" } }.toSortedMap(compareBy<String> { it == "Ohne Kunde" }.thenBy { it.lowercase() })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Support") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { pad ->
        when {
            notes.isEmpty() -> Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Noch keine Support-Notizen.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Notizen mit IP-Adressen oder Stichwörtern wie Ticket, Kunde, VPN oder RDP werden automatisch hier abgelegt, " +
                        "jeder Eintrag lässt sich im Detail der Kategorie Support zuordnen. Sie bleiben lokal, ausser du erlaubst die KI-Analyse in den Einstellungen.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            locked -> Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Support-Einträge sind gesperrt.", style = MaterialTheme.typography.titleMedium)
                Button(onClick = {
                    ctx.fragmentActivity()?.let { a -> AppLock.authenticate(a, "Support-Einträge entsperren", onOk = { AppLock.supportUnlocked = true }) }
                }) { Text("Entsperren") }
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Banner(ch.rolfwalker.mindspace.R.drawable.info_support) }
                groups.forEach { (customer, list) ->
                    item(key = "h-$customer") {
                        Text("$customer · ${list.size}", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
                    }
                    items(list.sortedByDescending { it.createdAt }, key = { it.id }) { e -> NoteRow(e) { onOpen(e.id) } }
                }
            }
        }
    }
}

@Composable
private fun NoteRow(e: Entry, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Text(e.title.ifBlank { e.text.lineSequence().firstOrNull().orEmpty().ifBlank { "Notiz" } }, fontWeight = FontWeight.Medium, maxLines = 2)
            Text(CalendarAccess.format(e.createdAt).take(10), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
