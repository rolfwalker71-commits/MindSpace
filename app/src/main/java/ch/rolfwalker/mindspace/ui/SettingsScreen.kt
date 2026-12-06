package ch.rolfwalker.mindspace.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Checkbox
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.system.DailySummary
import ch.rolfwalker.mindspace.system.Notifier
import ch.rolfwalker.mindspace.system.Reminders
import ch.rolfwalker.mindspace.system.ScreenshotWatch
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.core.ProviderId
import ch.rolfwalker.mindspace.core.Settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onDuplicates: () -> Unit, onRules: () -> Unit = {}) {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf(Settings.provider(ctx)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Darstellung", fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "System", "light" to "Hell", "dark" to "Dunkel").forEach { (key, label) ->
                    androidx.compose.material3.FilterChip(
                        selected = ThemeState.mode == key,
                        onClick = { ThemeState.mode = key; Settings.setThemeMode(ctx, key) },
                        label = { Text(label) },
                    )
                }
            }
            Text("KI-Anbieter", fontWeight = FontWeight.Medium)
            Text(
                "Screenshots und Texte werden zur Analyse an den gewählten Anbieter gesendet. " +
                    "Die Schlüssel bleiben verschlüsselt auf diesem Gerät.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ProviderId.entries.forEach { id ->
                ProviderCard(id, selected == id) {
                    selected = id
                    Settings.setProvider(ctx, id)
                }
            }
            CaptureSection()
            ReminderSection()
            RulesRow(onRules)
            SecuritySection()
            BackupSection()
            CalendarSection(onDuplicates)
            UpdateSection(ctx)
        }
    }
}

@Composable
private fun CaptureSection() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Settings.screenshotWatch(ctx) && ScreenshotWatch.hasImagePermission(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ScreenshotWatch.hasImagePermission(ctx)) {
            ScreenshotWatch.enable(ctx)
            on = true
        } else {
            Settings.setScreenshotWatch(ctx, false)
            on = false
        }
    }
    Text("Erfassen", fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Screenshots beobachten")
            Text(
                "Bei einem neuen Screenshot fragt eine Benachrichtigung, ob er abgelegt werden soll. " +
                    "Ohne Tippen auf \"Ablegen\" wird nichts gespeichert.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.Switch(checked = on, onCheckedChange = { want ->
            if (want) launcher.launch(ScreenshotWatch.permissions())
            else { ScreenshotWatch.disable(ctx); on = false }
        })
    }
    var delAudio by remember { mutableStateOf(Settings.deleteAudio(ctx)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Sprachaufnahme nach der Umwandlung löschen")
            Text(
                "Die Audiodatei wird gelöscht, sobald der Text vorliegt. Sprachnotizen brauchen Gemini oder OpenAI als Anbieter.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.Switch(checked = delAudio, onCheckedChange = { delAudio = it; Settings.setDeleteAudio(ctx, it) })
    }
}

@Composable
private fun ReminderSection() {
    val ctx = LocalContext.current
    var daily by remember { mutableStateOf(Settings.dailyEnabled(ctx)) }
    var minutes by remember { mutableStateOf(Settings.dailyMinutes(ctx)) }
    var exact by remember { mutableStateOf(Reminders.canScheduleExact(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        daily = Notifier.canPost(ctx)
        Settings.setDailyEnabled(ctx, daily)
        DailySummary.schedule(ctx)
    }
    Text("Erinnerungen und Tagesübersicht", fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Tägliche Zusammenfassung")
            Text(
                "Termine des Tages, fällige Erinnerungen, offene Aufgaben und neue Einträge, lokal berechnet. Es geht nichts an die KI.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.Switch(checked = daily, onCheckedChange = { want ->
            if (want && !Notifier.canPost(ctx)) launcher.launch(Notifier.notificationPermissions())
            else { daily = want; Settings.setDailyEnabled(ctx, want); DailySummary.schedule(ctx) }
        })
    }
    if (daily) {
        androidx.compose.material3.OutlinedButton(onClick = {
            android.app.TimePickerDialog(ctx, { _, h, m ->
                minutes = h * 60 + m
                Settings.setDailyMinutes(ctx, minutes)
                DailySummary.schedule(ctx)
            }, minutes / 60, minutes % 60, true).show()
        }) { Text("Uhrzeit: %02d:%02d".format(minutes / 60, minutes % 60)) }
    }
    var freeMin by remember { mutableStateOf(Settings.freeMinutes(ctx)) }
    Text("Freie Zeit finden: Mindestdauer", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(15, 30, 60, 90).forEach { m ->
            androidx.compose.material3.FilterChip(selected = freeMin == m, onClick = { freeMin = m; Settings.setFreeMinutes(ctx, m) }, label = { Text("$m Min.") })
        }
    }
    if (!exact) {
        Text(
            "Erinnerungen kommen ohne \"Wecker und Erinnerungen\"-Recht mit einigen Minuten Abweichung.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.material3.OutlinedButton(onClick = {
            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                android.net.Uri.parse("package:" + ctx.packageName)))
            exact = Reminders.canScheduleExact(ctx)
        }) { Text("Genaue Erinnerungen erlauben") }
    }
}

@Composable
private fun CalendarSection(onDuplicates: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(CalendarAccess.hasPermission(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = CalendarAccess.hasPermission(ctx)
    }
    val calendars = remember(granted) { CalendarAccess.calendars(ctx) }
    var readIds by remember(granted) { mutableStateOf(CalendarAccess.readIds(ctx, calendars)) }
    var writeId by remember(granted) { mutableStateOf(CalendarAccess.writeId(ctx, calendars)) }

    Text("Kalender", fontWeight = FontWeight.Medium)
    Text(
        "Der Kalender wird per Synchronisation (z. B. DAVx5) aufs Gerät geholt. Mind Space liest und schreibt nur " +
            "über die Android-Kalenderschnittstelle und löscht nie etwas.",
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!granted) {
        Button(onClick = { launcher.launch(CalendarAccess.PERMISSIONS) }) { Text("Kalenderzugriff erlauben") }
        return
    }
    if (calendars.isEmpty()) {
        Text("Keine Kalender auf dem Gerät gefunden.", fontSize = 13.sp)
        return
    }
    androidx.compose.material3.OutlinedButton(onClick = onDuplicates) { Text("Dubletten im Kalender suchen") }
    Text("Zum Abgleich lesen / neue Termine schreiben in:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    var writeIds by remember(granted) { mutableStateOf(CalendarAccess.writeTargets(ctx, calendars).map { it.id }.toSet()) }
    var aiIds by remember(granted) { mutableStateOf(Settings.aiCalendarIds(ctx)) }
    calendars.forEach { cal ->
        var kw by remember(cal.id) { mutableStateOf(Settings.calendarKeywords(ctx, cal.id)) }
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(cal.name, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(cal.account, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RoleRow("Lesen (Abgleich, Anzeige)", cal.id in readIds) { on ->
                readIds = if (on) readIds + cal.id else readIds - cal.id
                Settings.setReadCalendarIds(ctx, readIds)
            }
            if (cal.writable) {
                RoleRow("Schreiben (Ziel neuer Termine)", cal.id in writeIds) { on ->
                    writeIds = if (on) writeIds + cal.id else writeIds - cal.id
                    Settings.setWriteCalendarIds(ctx, writeIds)
                }
                if (cal.id in writeIds) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = writeId == cal.id, onClick = {
                            writeId = cal.id
                            Settings.setWriteCalendarId(ctx, cal.id)
                        })
                        Text("Standard-Schreibkalender", fontSize = 13.sp)
                    }
                    OutlinedTextField(
                        value = kw,
                        onValueChange = { kw = it; Settings.setCalendarKeywords(ctx, cal.id, it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Stichwörter für Zuordnung") },
                        placeholder = { Text("z. B. elternabend, schule") },
                        singleLine = true,
                    )
                }
            }
            RoleRow("Für KI freigeben", cal.id in aiIds) { on ->
                aiIds = if (on) aiIds + cal.id else aiIds - cal.id
                Settings.setAiCalendarIds(ctx, aiIds)
            }
        }
    }
    Text(
        "KI-Freigabe: Nur Termine freigegebener Kalender dürfen an den KI-Anbieter gesendet werden. Voreinstellung: aus. " +
            "Abgleich, Dubletten und die Ansicht \"Heute\" laufen immer lokal.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ProviderCard(id: ProviderId, active: Boolean, onSelect: () -> Unit) {
    val ctx = LocalContext.current
    var model by remember { mutableStateOf(Settings.model(ctx, id)) }
    var key by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(Settings.apiKey(ctx, id).isNotBlank()) }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = active, onClick = onSelect)
            Text(id.label + if (hasKey) " (Schlüssel gespeichert)" else "")
        }
        OutlinedTextField(
            value = model,
            onValueChange = { model = it; Settings.setModel(ctx, id, it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Modell") },
            singleLine = true,
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("API-Key") },
            placeholder = { Text(if (hasKey) "Neuen Schlüssel eingeben zum Ersetzen" else "Schlüssel eintragen") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (key.isNotBlank()) {
                    Settings.setApiKey(ctx, id, key)
                    key = ""
                    hasKey = true
                }
            }) { Text("Schlüssel speichern") }
            if (hasKey) {
                androidx.compose.material3.OutlinedButton(onClick = {
                    Settings.setApiKey(ctx, id, "")
                    hasKey = false
                }) { Text("Entfernen") }
            }
        }
    }
}

@Composable
private fun RoleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, fontSize = 13.sp)
    }
}

@Composable
private fun RulesRow(onRules: () -> Unit) {
    val n = ch.rolfwalker.mindspace.core.Rules.all.count { it.enabled }
    Text("Regeln", fontWeight = FontWeight.Medium)
    Text(
        "Wenn-Dann-Regeln laufen nach jeder Analyse: Sammlung, Tag, Zielkalender, Erinnerung oder \"wichtig\" zuweisen.",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    androidx.compose.material3.OutlinedButton(onClick = onRules) { Text(if (n == 0) "Regeln einrichten" else "Regeln bearbeiten ($n aktiv)") }
}
