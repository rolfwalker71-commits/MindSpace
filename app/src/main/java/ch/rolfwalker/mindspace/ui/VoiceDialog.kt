package ch.rolfwalker.mindspace.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ch.rolfwalker.mindspace.core.Capture
import ch.rolfwalker.mindspace.system.VoiceRecorder
import kotlinx.coroutines.delay

private const val MAX_SECONDS = 600

/** Records a voice note. The microphone permission is asked only when this dialog opens for the first time. */
@Composable
fun VoiceDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val recorder = remember { VoiceRecorder(ctx) }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var seconds by remember { mutableIntStateOf(0) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.RECORD_AUDIO) }
    LaunchedEffect(granted) {
        if (granted && !recording) {
            error = recorder.start()
            recording = error == null
        }
    }
    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            seconds++
            if (seconds >= MAX_SECONDS) save(ctx, recorder, onClose).also { recording = false }
        }
    }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    AlertDialog(
        onDismissRequest = { recorder.cancel(); onClose() },
        title = { Text("Sprachnotiz") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    denied -> Text("Ohne Zugriff auf das Mikrofon geht keine Aufnahme. Du kannst ihn in den Systemeinstellungen erlauben.")
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                    recording -> {
                        Text("Aufnahme läuft … %d:%02d".format(seconds / 60, seconds % 60))
                        Text(
                            "Beim Speichern wird die Aufnahme in Text umgewandelt und wie jeder andere Eintrag analysiert.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier,
                        )
                    }
                    else -> Text("Mikrofon wird vorbereitet …")
                }
            }
        },
        confirmButton = {
            if (recording) TextButton(onClick = { recording = false; save(ctx, recorder, onClose) }) { Text("Speichern") }
        },
        dismissButton = {
            TextButton(onClick = { recorder.cancel(); onClose() }) { Text(if (recording) "Verwerfen" else "Schliessen") }
        },
    )
}

private fun save(ctx: android.content.Context, recorder: VoiceRecorder, onClose: () -> Unit) {
    val f = recorder.stop()
    val id = f?.let { Capture.addVoice(ctx, it) }
    Toast.makeText(ctx, if (id != null) "Sprachnotiz abgelegt" else "Aufnahme war leer", Toast.LENGTH_SHORT).show()
    onClose()
}
