package ch.rolfwalker.mindspace.core

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** All entries as Compose state, persisted as JSON in files/data.json. Images live in files/images. */
object Store {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var dir: File

    val entries = mutableStateListOf<Entry>()

    /** Called after every save (the app uses it to refresh the home-screen widget). */
    var onChange: (() -> Unit)? = null

    fun init(context: Context) {
        dir = context.filesDir
        val f = File(dir, "data.json")
        if (f.exists()) {
            runCatching { entries.addAll(json.decodeFromString<List<Entry>>(f.readText())) }
        }
    }

    /** Re-reads data.json after a restore. */
    fun reload() {
        val f = File(dir, "data.json")
        val list = if (f.exists()) runCatching { json.decodeFromString<List<Entry>>(f.readText()) }.getOrDefault(emptyList()) else emptyList()
        entries.clear()
        entries.addAll(list)
        onChange?.invoke()
    }

    fun get(id: String): Entry? = entries.firstOrNull { it.id == id }

    fun imageFile(name: String): File = File(File(dir, "images"), name)

    fun audioFile(name: String): File = File(File(dir, "audio"), name)

    @Synchronized
    fun add(e: Entry) {
        entries.add(0, e)
        save()
    }

    @Synchronized
    fun update(id: String, change: (Entry) -> Entry) {
        val i = entries.indexOfFirst { it.id == id }
        if (i >= 0) {
            entries[i] = change(entries[i])
            save()
        }
    }

    @Synchronized
    fun remove(id: String) {
        val e = get(id) ?: return
        e.imageFile?.let { imageFile(it).delete() }
        e.audioFile?.let { audioFile(it).delete() }
        e.pages.forEach { imageFile(it).delete() }
        entries.removeAll { it.id == id }
        save()
    }

    private fun save() {
        val tmp = File(dir, "data.json.tmp")
        tmp.writeText(json.encodeToString(entries.toList()))
        tmp.renameTo(File(dir, "data.json"))
        onChange?.invoke()
    }
}
