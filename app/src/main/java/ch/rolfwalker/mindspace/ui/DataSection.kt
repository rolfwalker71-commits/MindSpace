package ch.rolfwalker.mindspace.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import ch.rolfwalker.mindspace.core.DataTools
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.Store

/** Settings block "Daten": uncertainty threshold, plain export, delete everything. */
@Composable
fun DataSection() {
    val ctx = LocalContext.current
    var threshold by remember { mutableStateOf(Settings.uncertain(ctx)) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Text("Daten", fontWeight = FontWeight.Medium)
    Text(
        "Schwellwert für unsichere Termine und Fristen: darunter gibt es immer erst die Vorschau zum Prüfen.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0.5, 0.6, 0.7, 0.8, 0.9).forEach { v ->
            FilterChip(
                selected = kotlin.math.abs(threshold - v) < 0.001,
                onClick = { threshold = v; Settings.setUncertain(ctx, v) },
                label = { Text("${(v * 100).toInt()} %") },
            )
        }
    }
    Text(
        "Export als ZIP: alle Einträge als JSON mit Bildern und Audio, unverschlüsselt. Für ein verschlüsseltes Backup den Block darüber nutzen.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = {
        runCatching {
            val zip = DataTools.exportZip(ctx)
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", zip)
            ctx.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "Export teilen",
                ),
            )
        }.onFailure { error = it.message ?: "Export fehlgeschlagen" }
    }) { Text("Alle Einträge exportieren (ZIP)") }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
    OutlinedButton(onClick = { confirmDelete = true }) { Text("Alle Daten löschen …", color = MaterialTheme.colorScheme.error) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Alle Daten löschen?") },
            text = {
                Text(
                    "${Store.entries.size} Einträge mit Bildern, Audio und Erinnerungen, alle Sammlungen und Regeln werden unwiderruflich gelöscht. " +
                        "Einstellungen, Schlüssel und Kalendertermine bleiben. Ein Backup oder Export vorher ist empfohlen.",
                )
            },
            confirmButton = {
                TextButton(onClick = { DataTools.deleteAll(ctx); confirmDelete = false }) {
                    Text("Endgültig löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}
