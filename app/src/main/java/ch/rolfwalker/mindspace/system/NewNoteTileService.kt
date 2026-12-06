package ch.rolfwalker.mindspace.system

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ch.rolfwalker.mindspace.MainActivity

/** Quick-settings tile that opens the app with one capture action (see MainActivity.EXTRA_ACTION). */
abstract class CaptureTileService(private val action: String, private val requestCode: Int) : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        val i = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ACTION, action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, requestCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            startActivityAndCollapse(i)
        }
    }
}

/** Tile "Neue Notiz": opens the note dialog. */
class NewNoteTileService : CaptureTileService("note", 1)

/** Tile "Zwischenablage": asks to store the current clipboard (Android only allows the read in the foreground). */
class ClipboardTileService : CaptureTileService("clipboard", 2)
