package ch.rolfwalker.mindspace.core

import android.content.Context

/** Support notes (Etappe 13): customer information stays local unless the user allows AI analysis. */
object SupportNotes {
    private val ipv4 = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val keywords = Regex("""\b(ticket|hostname|kunde|rdp|vpn)\b""", RegexOption.IGNORE_CASE)

    /** A password, token or key in the text: "Passwort: xyz", "token=abc", "sk-…", "AKIA…", private key blocks. */
    private val secret = Regex(
        """(passwort|kennwort|password|passwd|pwd|pw|token|api[ _-]?key|secret|zugangsdaten)\s*[:=]\s*\S{4,}|""" +
            """\bsk-[A-Za-z0-9_-]{16,}|\bAKIA[0-9A-Z]{12,}|-----BEGIN [A-Z ]*PRIVATE KEY-----""",
        RegexOption.IGNORE_CASE,
    )

    fun looksLikeSupport(text: String): Boolean = text.isNotBlank() && (ipv4.containsMatchIn(text) || keywords.containsMatchIn(text))

    fun looksLikeSecret(e: Entry): Boolean = listOf(e.text, e.summary, e.title).any { secret.containsMatchIn(it) }

    /** Entry in the category "Support" that must not be sent to an AI (no allowance in settings or for this entry). */
    fun localOnly(ctx: Context, e: Entry): Boolean =
        e.category == SUPPORT && !Settings.supportAnalyze(ctx) && !e.aiAllowed

    /** Must this entry stay out of the analysis? Also true for text that only looks like a support note and has not been categorised yet. */
    fun blocksAi(ctx: Context, e: Entry): Boolean =
        localOnly(ctx, e) || (!Settings.supportAnalyze(ctx) && !e.aiAllowed && e.imageFile == null && looksLikeSupport(e.text))
}
