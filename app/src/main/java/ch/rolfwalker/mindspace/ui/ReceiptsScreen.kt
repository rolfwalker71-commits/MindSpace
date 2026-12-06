package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.Receipts
import ch.rolfwalker.mindspace.core.Store
import java.time.format.TextStyle
import java.util.Locale

/** All receipts, grouped by month with the sum per month, and the CSV export. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val list = Store.entries.filter { it.receipt != null }.sortedByDescending { Receipts.dateOf(it) }
    val months = list.groupBy { Receipts.dateOf(it).let { d -> d.year to d.monthValue } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Belege") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    if (list.isNotEmpty()) IconButton(onClick = { ctx.startActivity(Receipts.shareIntent(ctx, list)) }) {
                        Icon(Icons.Default.Share, contentDescription = "Als CSV exportieren")
                    }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Banner(R.drawable.info_faellig) }
            if (list.isEmpty()) {
                item {
                    Text(
                        "Noch keine Belege. Scanne ein Dokument oder teile einen Beleg-Screenshot, die KI erkennt Händler, Betrag und Frist.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            months.forEach { (ym, entries) ->
                item(key = "m-${ym.first}-${ym.second}") {
                    Column(Modifier.padding(top = 8.dp)) {
                        Text(
                            java.time.Month.of(ym.second).getDisplayName(TextStyle.FULL, Locale.GERMAN) + " " + ym.first,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(Receipts.sums(entries).ifBlank { "ohne Betrag" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(entries, key = { it.id }) { e -> ReceiptRow(e) { onOpen(e.id) } }
            }
        }
    }
}

@Composable
private fun ReceiptRow(e: Entry, onClick: () -> Unit) {
    val r = e.receipt ?: return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick).padding(12.dp),
    ) {
        Text(r.haendler.ifBlank { e.title.ifBlank { "Beleg" } }, fontWeight = FontWeight.Medium)
        Text(
            listOfNotNull(
                r.betrag?.let { Receipts.money(it, r.waehrung.ifBlank { "CHF" }) },
                Receipts.dateOf(e).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                r.zahlungsfrist?.let { "zahlbar bis $it" },
            ).joinToString(" · "),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
