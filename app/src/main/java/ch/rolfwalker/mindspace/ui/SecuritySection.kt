package ch.rolfwalker.mindspace.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.fragmentActivity

/** App lock, preview protection and the Support settings (Etappe 13). */
@Composable
fun SecuritySection() {
    val ctx = LocalContext.current
    var lock by remember { mutableStateOf(Settings.lockEnabled(ctx)) }
    var minutes by remember { mutableStateOf(Settings.lockMinutes(ctx)) }
    var secure by remember { mutableStateOf(Settings.secureWindow(ctx)) }
    var supportAi by remember { mutableStateOf(Settings.supportAnalyze(ctx)) }
    var supportLock by remember { mutableStateOf(Settings.supportLocked(ctx)) }

    /** Ask for fingerprint or PIN first, so nobody locks themselves out with a lock that cannot be opened. */
    fun confirmed(title: String, then: () -> Unit) {
        val a = ctx.fragmentActivity()
        if (a == null || !AppLock.available(ctx)) {
            Toast.makeText(ctx, "Auf diesem Gerät ist kein Fingerabdruck oder keine Bildschirmsperre eingerichtet.", Toast.LENGTH_LONG).show()
            return
        }
        AppLock.authenticate(a, title, onOk = then, onFail = { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() })
    }

    Text("Sicherheit und Support", fontWeight = FontWeight.Medium)
    SwitchRow(
        "App-Sperre", "Fingerabdruck oder Geräte-PIN beim Start und nach der Zeit im Hintergrund.", lock,
    ) { want ->
        if (want) confirmed("App-Sperre einschalten") { lock = true; Settings.setLockEnabled(ctx, true); ctx.fragmentActivity()?.let(AppLock::applyWindow) }
        else confirmed("App-Sperre ausschalten") { lock = false; Settings.setLockEnabled(ctx, false); ctx.fragmentActivity()?.let(AppLock::applyWindow) }
    }
    if (lock) {
        Text("Sperren nach", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Sofort", 1 to "1 Min.", 5 to "5 Min.", 15 to "15 Min.").forEach { (m, label) ->
                FilterChip(selected = minutes == m, onClick = { minutes = m; Settings.setLockMinutes(ctx, m) }, label = { Text(label) })
            }
        }
        SwitchRow("Vorschau verbergen", "Kein Bild im App-Wechsler und keine Bildschirmfotos der App.", secure) {
            secure = it; Settings.setSecureWindow(ctx, it); ctx.fragmentActivity()?.let(AppLock::applyWindow)
        }
    }
    SwitchRow(
        "Support-Einträge zusätzlich sperren", "Einträge der Kategorie Support öffnen sich nur nach erneutem Fingerabdruck oder PIN.", supportLock,
    ) { want ->
        if (want) confirmed("Support-Sperre einschalten") { supportLock = true; Settings.setSupportLocked(ctx, true) }
        else { supportLock = false; Settings.setSupportLocked(ctx, false) }
    }
    SwitchRow(
        "Support-Notizen analysieren",
        "Aus: Support-Notizen bleiben lokal und gehen nie an die KI. Ein: sie werden wie jeder Eintrag an den gewählten Anbieter gesendet. Passwörter gehören nicht in Notizen.",
        supportAi,
    ) { supportAi = it; Settings.setSupportAnalyze(ctx, it) }
}

@Composable
internal fun SwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(hint, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
