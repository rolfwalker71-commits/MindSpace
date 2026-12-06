package ch.rolfwalker.mindspace

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import ch.rolfwalker.mindspace.core.Capture
import ch.rolfwalker.mindspace.core.Collections
import ch.rolfwalker.mindspace.ui.MindSpaceTheme

/**
 * Share target (SEND) and text-selection action (PROCESS_TEXT): images and text land here, get stored and queued
 * for analysis. If collections exist, a small dialog lets the user pick one first (empty = no collection).
 */
class ShareActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val type = intent.type.orEmpty()
        val isPdf = type == "application/pdf"
        val uri = if (type.startsWith("image/") || isPdf) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        } else null
        // SEND gives EXTRA_TEXT, the text selection menu (PROCESS_TEXT) gives EXTRA_PROCESS_TEXT.
        val text = (intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()).orEmpty()

        if (Collections.all.isEmpty()) {
            store(text, uri, null, isPdf)
            finish()
            return
        }

        val preview = when {
            text.isNotBlank() -> text.trim().lineSequence().first().take(80)
            uri != null -> if (isPdf) "PDF" else "Bild"
            else -> ""
        }
        setContent {
            MindSpaceTheme {
                var picked by rememberSaveable { mutableStateOf<String?>(null) }
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text("In Mind Space ablegen") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (preview.isNotBlank()) Text(preview, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            Text("Sammlung (leer = keine)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Collections.all.forEach { c ->
                                    FilterChip(
                                        selected = picked == c.id,
                                        onClick = { picked = if (picked == c.id) null else c.id },
                                        label = { Text(c.name) },
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { store(text, uri, picked, isPdf); finish() }) { Text("Ablegen") } },
                    dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
                )
            }
        }
    }

    private fun store(text: String, uri: Uri?, collectionId: String?, pdf: Boolean) {
        val id = if (pdf && uri != null) Capture.addPdf(this, uri) else Capture.add(this, text, uri)
        if (id != null && collectionId != null) Collections.toggle(id, collectionId)
        Toast.makeText(
            this,
            if (id != null) "In Mind Space abgelegt" else "Nichts zum Ablegen gefunden",
            Toast.LENGTH_SHORT,
        ).show()
    }
}
