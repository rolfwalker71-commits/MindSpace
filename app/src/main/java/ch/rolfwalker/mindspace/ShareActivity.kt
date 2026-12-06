package ch.rolfwalker.mindspace

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.IntentCompat
import ch.rolfwalker.mindspace.core.Capture

/** Share target and text-selection action: images and text from the Android share sheet land here, get stored and queued for analysis. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val type = intent.type.orEmpty()
        val uri = if (type.startsWith("image/")) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        } else null
        // SEND gives EXTRA_TEXT, the text selection menu (PROCESS_TEXT) gives EXTRA_PROCESS_TEXT.
        val text = (intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()).orEmpty()
        val id = Capture.add(this, text, uri)
        Toast.makeText(
            this,
            if (id != null) "In Mind Space abgelegt" else "Nichts zum Ablegen gefunden",
            Toast.LENGTH_SHORT,
        ).show()
        finish()
    }
}
