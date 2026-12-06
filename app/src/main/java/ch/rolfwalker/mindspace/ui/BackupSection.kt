package ch.rolfwalker.mindspace.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.Backup
import ch.rolfwalker.mindspace.core.BadBackupException
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.WrongPasswordException
import ch.rolfwalker.mindspace.system.BackupWorker
import ch.rolfwalker.mindspace.system.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Encrypted backup to a folder of the user's choice, automatic backups and restore (Etappe 13). */
@Composable
fun BackupSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tree by remember { mutableStateOf(Settings.backupTree(ctx)) }
    var hasPw by remember { mutableStateOf(Settings.backupPassword(ctx).isNotBlank()) }
    var days by remember { mutableStateOf(Settings.backupDays(ctx)) }
    var lastAt by remember { mutableStateOf(Settings.backupLastAt(ctx)) }
    var lastErr by remember { mutableStateOf(Settings.backupLastError(ctx)) }
    var busy by remember { mutableStateOf(false) }
    var pwDialog by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePw by remember { mutableStateOf("") }
    var confirmRestore by remember { mutableStateOf(false) }
    var restoreMsg by remember { mutableStateOf<String?>(null) }
    var pwError by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            tree = uri.toString(); Settings.setBackupTree(ctx, tree)
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { restoreUri = uri; restorePw = ""; restoreMsg = null; pwError = null }
    }

    fun refresh() { lastAt = Settings.backupLastAt(ctx); lastErr = Settings.backupLastError(ctx) }

    Text("Backup", fontWeight = FontWeight.Medium)
    Text(
        "Alle Einträge, Bilder, Sammlungen und Regeln als verschlüsselte Datei (AES-256) in einen Ordner deiner Wahl, auch Nextcloud oder WebDAV, soweit als Dokumentenanbieter eingebunden. " +
            "API-Schlüssel sind nie enthalten. Ohne das Passwort lässt sich ein Backup nicht öffnen.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = { pickFolder.launch(null) }) {
        Text(if (tree.isBlank()) "Backup-Ordner wählen …" else "Ordner: " + Uri.decode(tree).substringAfterLast(':').ifBlank { "gewählt" })
    }
    OutlinedButton(onClick = { pwDialog = true }) { Text(if (hasPw) "Passwort ändern …" else "Passwort festlegen …") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to "Aus", 1 to "Täglich", 7 to "Wöchentlich").forEach { (d, label) ->
            FilterChip(selected = days == d, onClick = { days = d; Settings.setBackupDays(ctx, d); BackupWorker.schedule(ctx) }, label = { Text(label) })
        }
    }
    OutlinedButton(
        enabled = !busy && tree.isNotBlank() && hasPw,
        onClick = { busy = true; scope.launch { withContext(Dispatchers.IO) { BackupWorker.run(ctx) }; refresh(); busy = false } },
    ) { Text(if (busy) "Sichere …" else "Jetzt sichern") }
    Text(
        when {
            lastErr.isNotBlank() -> "Letzter Versuch fehlgeschlagen: $lastErr"
            lastAt > 0 -> "Letztes Backup: " + CalendarAccess.format(lastAt)
            else -> "Noch kein Backup erstellt."
        },
        fontSize = 12.sp,
        color = if (lastErr.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = { pickFile.launch(arrayOf("*/*")) }) { Text("Aus Backup wiederherstellen …") }
    restoreMsg?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }

    if (pwDialog) {
        var a by remember { mutableStateOf("") }
        var b by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pwDialog = false },
            title = { Text("Backup-Passwort") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gut aufbewahren: ohne dieses Passwort ist ein Backup verloren.", fontSize = 13.sp)
                    OutlinedTextField(a, { a = it }, label = { Text("Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(b, { b = it }, label = { Text("Wiederholen") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    if (a.isNotEmpty() && a.length < 8) Text("Mindestens 8 Zeichen.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    else if (b.isNotEmpty() && a != b) Text("Die Eingaben sind verschieden.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = a.length >= 8 && a == b, onClick = { Settings.setBackupPassword(ctx, a); hasPw = true; pwDialog = false }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { pwDialog = false }) { Text("Abbrechen") } },
        )
    }

    restoreUri?.let { uri ->
        if (!confirmRestore) {
            AlertDialog(
                onDismissRequest = { restoreUri = null },
                title = { Text("Backup-Passwort eingeben") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(restorePw, { restorePw = it; pwError = null }, label = { Text("Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), isError = pwError != null)
                        pwError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    }
                },
                confirmButton = {
                    TextButton(enabled = restorePw.isNotEmpty() && !checking, onClick = {
                        val pw = restorePw
                        checking = true
                        scope.launch {
                            val err = withContext(Dispatchers.IO) {
                                try {
                                    Backup.checkPassword(pw) { ctx.contentResolver.openInputStream(uri) ?: throw java.io.IOException("Datei nicht lesbar") }
                                    null
                                } catch (e: WrongPasswordException) { "Passwort falsch."
                                } catch (e: BadBackupException) { e.message ?: "Ungültiges Backup"
                                } catch (e: Exception) { "Datei nicht lesbar: " + (e.message ?: e.javaClass.simpleName) }
                            }
                            checking = false
                            if (err == null) confirmRestore = true else pwError = err
                        }
                    }) { Text(if (checking) "Prüfe …" else "Weiter") }
                },
                dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Abbrechen") } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { confirmRestore = false; restoreUri = null },
                title = { Text("Alles ersetzen?") },
                text = { Text("Alle Einträge, Bilder, Sammlungen und Regeln auf diesem Gerät werden durch den Stand des Backups ersetzt. Das lässt sich nicht rückgängig machen.") },
                confirmButton = {
                    TextButton(onClick = {
                        val pw = restorePw
                        confirmRestore = false; restoreUri = null; busy = true; restoreMsg = "Stelle wieder her …"
                        scope.launch {
                            restoreMsg = withContext(Dispatchers.IO) {
                                try {
                                    Backup.restore(ctx, pw) { ctx.contentResolver.openInputStream(uri) ?: throw java.io.IOException("Datei nicht lesbar") }
                                    Reminders.rearm(ctx)
                                    "Backup wiederhergestellt."
                                } catch (e: WrongPasswordException) { "Passwort falsch. Es wurde nichts verändert." }
                                catch (e: BadBackupException) { (e.message ?: "Ungültiges Backup") + ". Es wurde nichts verändert." }
                                catch (e: Exception) { "Wiederherstellen fehlgeschlagen: " + (e.message ?: e.javaClass.simpleName) }
                            }
                            busy = false
                        }
                    }) { Text("Ersetzen") }
                },
                dismissButton = { TextButton(onClick = { confirmRestore = false; restoreUri = null }) { Text("Abbrechen") } },
            )
        }
    }
}
