package ch.rolfwalker.mindspace.core

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.Json

class WrongPasswordException : Exception("Passwort falsch")
class BadBackupException(msg: String) : Exception(msg)

/**
 * Encrypted backup (Etappe 13): a ZIP of data.json, collections.json, rules.json, deleted_events.json, images/ and audio/,
 * encrypted with AES-256-CBC and authenticated with HMAC-SHA256 (encrypt-then-MAC, keys from PBKDF2 over the user's password).
 * File layout: "MSBK1" | salt 16 | iv 16 | iterations 4 | key check 32 | ciphertext | MAC 32.
 * API keys and settings are never part of a backup.
 */
object Backup {
    private const val MAGIC = "MSBK1"
    private const val ITERATIONS = 300_000
    private const val HEADER = 5 + 16 + 16 + 4 + 32
    private const val MAC_LEN = 32
    const val NAME_PREFIX = "MindSpace-Backup-"
    private const val KEEP = 5
    private val JSON_FILES = listOf("data.json", "collections.json", "rules.json", "deleted_events.json")
    private val DIRS = listOf("images", "audio")

    private class Keys(val enc: ByteArray, val mac: ByteArray)

    private fun derive(password: String, salt: ByteArray, iterations: Int): Keys {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 512)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Keys(raw.copyOfRange(0, 32), raw.copyOfRange(32, 64))
    }

    private fun hmac(key: ByteArray): Mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }

    private fun keyCheck(k: Keys): ByteArray = hmac(k.mac).doFinal("MSBK1-check".toByteArray())

    /** Writes the backup to [out] (not closed). */
    fun write(ctx: Context, password: String, out: OutputStream) {
        require(password.isNotEmpty()) { "Kein Passwort gesetzt" }
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(16).also(rnd::nextBytes)
        val keys = derive(password, salt, ITERATIONS)
        val header = MAGIC.toByteArray() + salt + iv +
            byteArrayOf((ITERATIONS ushr 24).toByte(), (ITERATIONS ushr 16).toByte(), (ITERATIONS ushr 8).toByte(), ITERATIONS.toByte()) +
            keyCheck(keys)
        val mac = hmac(keys.mac)
        val macOut = MacOutputStream(NoClose(out), mac)
        macOut.write(header)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(keys.enc, "AES"), IvParameterSpec(iv)) }
        ZipOutputStream(CipherOutputStream(macOut, cipher)).use { zip ->
            val dir = ctx.filesDir
            // data.json is read once into memory so a write by the app during the backup cannot tear it.
            for (name in JSON_FILES) {
                val f = File(dir, name)
                if (f.exists()) { zip.putNextEntry(ZipEntry(name)); zip.write(f.readBytes()); zip.closeEntry() }
            }
            for (d in DIRS) File(dir, d).listFiles()?.filter { it.isFile }?.forEach { f ->
                zip.putNextEntry(ZipEntry("$d/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        out.write(mac.doFinal())
        out.flush()
    }

    /** Creates a backup file in the chosen folder and keeps only the newest [KEEP]. Returns the file name. */
    fun writeToTree(ctx: Context, tree: Uri, password: String): String {
        val resolver = ctx.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = NAME_PREFIX + SimpleDateFormat("yyyyMMdd-HHmm", Locale.GERMAN).format(Date()) + ".msbackup"
        val doc = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
            ?: throw java.io.IOException("Datei im Ordner nicht anlegbar")
        try {
            resolver.openOutputStream(doc)?.use { write(ctx, password, it) } ?: throw java.io.IOException("Ordner nicht beschreibbar")
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, doc) }
            throw e
        }
        prune(ctx, tree)
        return name
    }

    private fun prune(ctx: Context, tree: Uri) {
        val resolver = ctx.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val found = mutableListOf<Pair<String, String>>()
        runCatching {
            resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) if (c.getString(1).startsWith(NAME_PREFIX)) found += c.getString(1) to c.getString(0)
            }
        }
        found.sortedByDescending { it.first }.drop(KEEP).forEach { (_, id) ->
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }

    fun checkPassword(password: String, open: () -> InputStream) {
        val header = ByteArray(HEADER)
        open().use { raw ->
            DataInputStream(raw).apply { runCatching { readFully(header) }.getOrElse { throw BadBackupException("Keine gültige Backup-Datei") } }
            if (String(header, 0, 5) != MAGIC) throw BadBackupException("Keine gültige Backup-Datei")
            val iter = ((header[37].toInt() and 255) shl 24) or ((header[38].toInt() and 255) shl 16) or ((header[39].toInt() and 255) shl 8) or (header[40].toInt() and 255)
            if (iter !in 1000..5_000_000) throw BadBackupException("Keine gültige Backup-Datei")
            val keys = derive(password, header.copyOfRange(5, 21), iter)
            if (!MessageDigest.isEqual(keyCheck(keys), header.copyOfRange(41, 73))) throw WrongPasswordException()
        }
    }

    /**
     * Checks the password and integrity, then replaces all local data by the backup's content.
     * [open] is called twice (once to verify, once to read). Throws [WrongPasswordException] or [BadBackupException]
     * before anything local is touched.
     */
    fun restore(ctx: Context, password: String, open: () -> InputStream) {
        val header = ByteArray(HEADER)
        val keys: Keys
        val iv: ByteArray
        open().use { raw ->
            DataInputStream(raw).apply { runCatching { readFully(header) }.getOrElse { throw BadBackupException("Keine gültige Backup-Datei") } }
            if (String(header, 0, 5) != MAGIC) throw BadBackupException("Keine gültige Backup-Datei")
            val salt = header.copyOfRange(5, 21)
            iv = header.copyOfRange(21, 37)
            val iter = ((header[37].toInt() and 255) shl 24) or ((header[38].toInt() and 255) shl 16) or ((header[39].toInt() and 255) shl 8) or (header[40].toInt() and 255)
            if (iter !in 1000..5_000_000) throw BadBackupException("Keine gültige Backup-Datei")
            keys = derive(password, salt, iter)
            if (!MessageDigest.isEqual(keyCheck(keys), header.copyOfRange(41, 73))) throw WrongPasswordException()
            // Pass 1: the MAC over header and ciphertext must match before a single byte is decrypted.
            val mac = hmac(keys.mac).apply { update(header) }
            val strip = TailStrip(raw, MAC_LEN)
            val buf = ByteArray(64 * 1024)
            while (true) { val n = strip.read(buf); if (n < 0) break; mac.update(buf, 0, n) }
            if (!MessageDigest.isEqual(mac.doFinal(), strip.tail())) throw BadBackupException("Backup ist beschädigt oder verändert")
        }
        // Pass 2: decrypt into a scratch folder, validate, then swap.
        val scratch = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            open().use { raw ->
                DataInputStream(raw).readFully(ByteArray(HEADER))
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(keys.enc, "AES"), IvParameterSpec(iv)) }
                ZipInputStream(CipherInputStream(TailStrip(raw, MAC_LEN), cipher)).use { zip ->
                    while (true) {
                        val e = zip.nextEntry ?: break
                        val ok = e.name in JSON_FILES || DIRS.any { d -> e.name.startsWith("$d/") && e.name.count { it == '/' } == 1 && !e.name.contains("..") }
                        if (!ok || e.isDirectory) continue
                        val target = File(scratch, e.name).also { it.parentFile?.mkdirs() }
                        target.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
            val data = File(scratch, "data.json")
            if (!data.exists()) throw BadBackupException("Backup enthält keine Einträge")
            runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<List<Entry>>(data.readText()) }
                .getOrElse { throw BadBackupException("Backup enthält keine lesbaren Einträge") }

            val dir = ctx.filesDir
            for (name in JSON_FILES) {
                val src = File(scratch, name)
                if (src.exists()) src.copyTo(File(dir, name), overwrite = true) else File(dir, name).delete()
            }
            for (d in DIRS) {
                File(dir, d).deleteRecursively()
                File(scratch, d).takeIf { it.exists() }?.copyRecursively(File(dir, d), overwrite = true)
            }
        } finally {
            scratch.deleteRecursively()
        }
        Store.reload()
        Collections.reload()
        Rules.reload()
    }

    private class MacOutputStream(out: OutputStream, private val mac: Mac) : FilterOutputStream(out) {
        override fun write(b: Int) { out.write(b); mac.update(b.toByte()) }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); mac.update(b, off, len) }
    }

    private class NoClose(out: OutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
        override fun close() { flush() }
    }

    /** Passes everything through except the last [tail] bytes of the stream, which [tail] returns at the end. */
    private class TailStrip(private val src: InputStream, private val tailLen: Int) : InputStream() {
        private val win = ByteArray(64 * 1024 + tailLen)
        private var held = 0
        private var ready = ByteArray(0)
        private var pos = 0
        private var eof = false

        fun tail(): ByteArray = win.copyOfRange(0, held)

        override fun read(): Int {
            val b = ByteArray(1)
            return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            while (pos >= ready.size) {
                if (eof) return -1
                val n = src.read(win, held, win.size - held)
                if (n < 0) { eof = true; return -1 }
                val total = held + n
                val deliver = maxOf(0, total - tailLen)
                ready = win.copyOfRange(0, deliver)
                pos = 0
                System.arraycopy(win, deliver, win, 0, total - deliver)
                held = total - deliver
            }
            val c = minOf(len, ready.size - pos)
            System.arraycopy(ready, pos, b, off, c)
            pos += c
            return c
        }
    }
}
