package ch.rolfwalker.mindspace.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import ch.rolfwalker.mindspace.analysis.Analysis
import java.io.File
import java.util.UUID
import kotlin.math.max

object Capture {
    /** Stores a new entry (text and/or image) and queues its analysis. Returns the new entry id. */
    fun add(ctx: Context, text: String, imageUri: Uri?): String? {
        val id = UUID.randomUUID().toString().uppercase()
        val imageName = imageUri?.let { saveImage(ctx, it, id) }
        if (text.isBlank() && imageName == null) return null
        Store.add(Entry(id = id, createdAt = System.currentTimeMillis(), text = text.trim(), imageFile = imageName))
        Analysis.enqueue(ctx, id)
        return id
    }

    /** Stores a scanned document: first page as the entry image, further pages in [Entry.pages]. */
    fun addScan(ctx: Context, pages: List<Uri>): String? {
        if (pages.isEmpty()) return null
        val id = UUID.randomUUID().toString().uppercase()
        val names = pages.mapIndexedNotNull { i, u -> saveImage(ctx, u, if (i == 0) id else "$id-${i + 1}") }
        if (names.isEmpty()) return null
        Store.add(Entry(id = id, createdAt = System.currentTimeMillis(), imageFile = names.first(), pages = names.drop(1)))
        Analysis.enqueue(ctx, id)
        return id
    }

    /** Stores a recorded voice note (moved into files/audio) and queues transcription + analysis. */
    fun addVoice(ctx: Context, recording: File): String? {
        if (!recording.exists() || recording.length() == 0L) return null
        val id = UUID.randomUUID().toString().uppercase()
        val dir = File(ctx.filesDir, "audio").apply { mkdirs() }
        val name = "$id.m4a"
        recording.copyTo(File(dir, name), overwrite = true)
        recording.delete()
        Store.add(Entry(id = id, createdAt = System.currentTimeMillis(), audioFile = name))
        Analysis.enqueue(ctx, id)
        return id
    }

    /** Copies the image into app storage, scaled to max 1600 px as JPEG. The original stays untouched. */
    private fun saveImage(ctx: Context, uri: Uri, id: String): String? {
        val bmp = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return null
        val longest = max(bmp.width, bmp.height)
        val scaled = if (longest > 1600) {
            val s = 1600f / longest
            Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
        } else bmp
        val dir = File(ctx.filesDir, "images").apply { mkdirs() }
        File(dir, "$id.jpg").outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return "$id.jpg"
    }
}
