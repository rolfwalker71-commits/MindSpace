package ch.rolfwalker.mindspace.analysis

import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** A web page reduced to what the AI needs: title and readable text. */
data class Page(val title: String, val text: String)

/**
 * Loads a linked web page so it can be summarised. The page text is fetched by the phone itself and only
 * the extracted text goes to the chosen AI provider, like any other entry.
 */
object WebPage {
    private const val MAX_BYTES = 2_000_000L
    private const val MAX_CHARS = 15_000
    private val urlRegex = Regex("""https?://[^\s<>"')\]]+""")

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** The link of an entry whose text is essentially a link (the rest of the text is at most 300 characters). */
    fun linkOf(text: String): String? {
        val m = urlRegex.find(text) ?: return null
        val url = m.value.trimEnd('.', ',', ';', ':', '!', '?')
        return url.takeIf { text.length - m.value.length <= 300 }
    }

    /**
     * Dates carried by the address itself (shop and booking pages often keep the chosen date only in the query,
     * e.g. sailDate=2028-04-11, while the page text says "Loading date...").
     */
    fun urlDates(url: String): List<String> = runCatching {
        val query = java.net.URI(url).rawQuery.orEmpty()
        query.split('&').mapNotNull { kv ->
            val (k, v) = kv.split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            val value = java.net.URLDecoder.decode(v, "UTF-8")
            if (Regex("""\d{4}-\d{2}-\d{2}|\b\d{8}\b|\d{2}[./]\d{2}[./]\d{4}""").containsMatchIn(value)) "$k=$value" else null
        }
    }.getOrDefault(emptyList())

    /** The text without the link, e.g. the page title a browser adds when sharing. */
    fun withoutLink(text: String, url: String): String = text.replace(url, "").trim()

    /** Null when the page cannot be loaded or is no HTML; the caller then analyses only the address. */
    suspend fun fetch(url: String): Page? = withContext(Dispatchers.IO) {
        runCatching {
            val u = java.net.URI(url)
            val host = u.host ?: return@runCatching null
            // Only public web pages: no addresses inside the own network or on the phone itself.
            if (InetAddress.getAllByName(host).any { it.isLoopbackAddress || it.isSiteLocalAddress || it.isLinkLocalAddress || it.isAnyLocalAddress }) {
                return@runCatching null
            }
            val req = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) MindSpace/1.0")
                .header("Accept-Language", "de-CH,de;q=0.9,en;q=0.7")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val type = res.header("Content-Type").orEmpty().lowercase()
                if (!type.contains("html") && !type.contains("text/plain")) return@use null
                val body = res.body ?: return@use null
                val src = body.source()
                src.request(MAX_BYTES)
                val html = src.buffer.clone().readString(
                    body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8,
                ).take(MAX_BYTES.toInt())
                parse(html)
            }
        }.getOrNull()
    }

    internal fun parse(html: String): Page? {
        fun meta(name: String): String? =
            Regex("""<meta[^>]+(?:property|name)=["']$name["'][^>]*content=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.let { decode(it) }?.takeIf { it.isNotBlank() }
        val title = meta("og:title")
            ?: Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.get(1)?.let { decode(it) }.orEmpty()
        var body = html
        for (tag in listOf("script", "style", "noscript", "svg", "nav", "header", "footer", "aside", "form", "iframe")) {
            body = body.replace(Regex("""<$tag\b.*?</$tag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
        }
        body = body.replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("""<(br|/p|/div|/li|/h\d|/tr)\b[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        val text = decode(body.replace(Regex("""<[^>]+>"""), " "))
            .lines().map { it.replace(Regex("""\s+"""), " ").trim() }.filter { it.length > 1 }
            .joinToString("\n").take(MAX_CHARS)
        if (title.isBlank() && text.isBlank()) return null
        return Page(title.trim(), text)
    }

    private fun decode(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().trim()
}
