package ch.rolfwalker.mindspace.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Plain export of all data (portable, not encrypted) and deleting everything. The encrypted backup is in [Backup]. */
object DataTools {
    /** ZIP with data.json, collections.json, rules.json and the image and audio files. Lives in cache/export for sharing. */
    fun exportZip(ctx: Context): File {
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("MindSpace-Export-") }?.forEach { it.delete() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.GERMAN).format(Date())
        val out = File(dir, "MindSpace-Export-$stamp.zip")
        val files = ctx.filesDir
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            fun add(name: String, f: File) {
                if (!f.isFile) return
                zip.putNextEntry(ZipEntry(name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            listOf("data.json", "collections.json", "rules.json").forEach { add(it, File(files, it)) }
            listOf("images", "audio").forEach { d ->
                File(files, d).listFiles()?.sortedBy { it.name }?.forEach { add("$d/${it.name}", it) }
            }
        }
        return out
    }

    /** Deletes all entries (with reminders, images, audio), collections and rules. Settings, keys and calendar events stay. */
    fun deleteAll(ctx: Context) {
        Store.entries.toList().forEach { EntryDelete.delete(ctx, it.id) }
        Collections.all.toList().forEach { Collections.delete(it.id) }
        Rules.all.toList().forEach { Rules.delete(it.id) }
    }
}
