package ch.rolfwalker.mindspace.analysis

import android.content.Context
import android.util.Base64
import ch.rolfwalker.mindspace.core.AnalysisResult
import ch.rolfwalker.mindspace.core.ProviderId
import ch.rolfwalker.mindspace.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : IOException("HTTP $code: $message")

object Prompt {
    fun system(now: ZonedDateTime): String {
        val today = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val weekday = now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMAN)
        return """
Du bist der Analyse-Teil einer persönlichen Notiz-App (Schweiz, Deutsch). Du bekommst Text und/oder ein Bild (Screenshot, Foto, Beleg).
Antworte AUSSCHLIESSLICH mit einem JSON-Objekt, ohne Erklärtext, in diesem Schema:
{"titel": string (max. 60 Zeichen), "zusammenfassung": string (strukturiert, siehe Regel "Zusammenfassung"), "kategorie": eine von Termin, Aufgabe, Idee, Rezept, Einkauf, Kontakt, Wissen, Beleg, Support (Kundeninfos wie Kunde, Ticketnummer, IPs, Hostnamen, Vorgehen), Sonstiges, "tags": string[] (max. 5, kleingeschrieben, ohne #), "termine": [{"titel": string, "start": ISO-8601 mit Offset oder null, "ende": ISO-8601 mit Offset oder null, "ort": string oder null, "ganztaegig": boolean, "confidence": Zahl von 0 bis 1, "kalender_hinweis": kurzes Stichwort wie "familie", "arbeit", "privat", "schule" oder null}], "aufgaben": string[], "erinnerungen": [{"titel": string, "zeit": ISO-8601 mit Offset oder null, "confidence": Zahl von 0 bis 1}], "beleg": null oder {"haendler": string, "datum": "dd.MM.yyyy" oder null, "betrag": Zahl (Gesamtbetrag brutto) oder null, "waehrung": ISO-Code, "mwst": MwSt.-Betrag als Zahl oder null, "zahlungsfrist": "dd.MM.yyyy" oder null, "rechnungsnummer": string, "iban_referenz": string}}
Regeln:
- Heute ist $weekday, $today (Zeitzone Europe/Zurich). Relative Angaben wie "nächsten Freitag" oder "morgen" relativ dazu auflösen.
- Fehlende Angaben (z. B. Uhrzeit) als null lassen und nichts erfinden. Confidence senken, wenn Datum oder Uhrzeit geraten werden müssen.
- Termine: Schlage für JEDES konkrete Datum mit Ereignischarakter einen Eintrag in "termine" vor, auch wenn der Nutzer nichts dazu schreibt: Abreise, Abfahrt, Rückreise, Veranstaltung, Arzt- oder Behördentermin, Lieferung, Anmelde- oder Abgabefrist. Mehrere Angebote mit je eigenem Datum (z. B. zwei Kreuzfahrten) ergeben je einen Termin mit konkretem Titel (z. B. "Abfahrt Ovation of the Seas ab Brisbane"), bei Reisen und mehrtägigen Ereignissen MUSS "ende" gesetzt sein: Abfahrt plus Dauer (Nächte), z. B. 14.04. plus 25 Nächte = 09.05. Ohne Uhrzeit "ganztaegig" true. Bei Reiseangeboten ist ein Datum neben dem Preis ("Startpreis gültig für 14. Apr. 2028") das Reisedatum. Angebote und Pläne, die nicht gebucht sind, bekommen confidence höchstens 0.6 (sie erscheinen dann nur als Vorschlag zum Prüfen). Keine Termine sind Rechnungs-, Veröffentlichungs- und Druckdaten sowie blosse Gültigkeit eines Preises ohne Ereignis. Monatsabkürzungen und Jahreszahlen sorgfältig auflösen.
- "erinnerungen" nur für Fristen und Zeitpunkte, an die man erinnert werden soll (z. B. "bis Freitag zahlen", "Paket morgen abholen"), nicht für Termine mit festem Ablauf. Ohne erkennbaren Zeitpunkt "zeit" = null.
- "beleg" nur bei Rechnungen, Quittungen und Kassenbons ausfüllen (dann kategorie "Beleg"), sonst null. Betrag als Zahl mit Punkt als Dezimaltrenner, Währung CHF wenn nichts anderes erkennbar. Mehrere Bilder sind Seiten desselben Dokuments. IBAN und Referenz nur als Text übernehmen.
- Beginnt der Text mit "Webseite:", ist er der Inhalt einer verlinkten Webseite. Dann: "titel" = prägnanter Titel der Seite (max. 60 Zeichen, ohne Seitennamen-Anhängsel wie "| Blog"), "zusammenfassung" = ein Einleitungssatz plus 3 bis 5 Stichpunkte mit den wichtigsten Aussagen (Format siehe Regel "Zusammenfassung"), nur aus dem Seiteninhalt, nichts dazuerfinden, "kategorie" meist "Wissen" (oder "Rezept", "Einkauf" usw. wenn es passt). Termine, Aufgaben und Erinnerungen nur, wenn die Seite, die Adresse oder die Notiz des Nutzers sie nennt. Steht in der Zeile "Daten aus der Adresse" ein Datum (z. B. sailDate, checkin, date) und ist die Seite ein Angebot für eine Reise, Veranstaltung oder Buchung, ist das das gewählte Datum: daraus einen Terminvorschlag machen (bei einer Reise mit Dauer: "start" = dieses Datum, "ende" = Start plus Anzahl Nächte, ganztägig; Titel = Reise mit Ziel), mit confidence höchstens 0.6, weil es nur ein Angebot und keine Buchung ist. Bei Reise-Routen (Kreuzfahrt, Rundreise) die Zusammenfassung so gliedern: Einleitungssatz, Block "**Reise**" (Schiff/Anbieter, Dauer, Abfahrt, Ankunft, Route, Preis falls genannt) und pro Reiseziel/Hafen ein kurzer Block "**Ort**" mit den Angaben der Seite (z. B. Sprache, Währung, Highlights); bei Reiserouten gilt die Grenze von 20 Zeilen nicht, höchstens 40 Zeilen. Enthält der Seiteninhalt einen "Reiseplan (Tag für Tag ...)", gilt er als verlässliche Quelle. Zusammenfassung: nach dem Block "**Reise**" ein Block "**Reiseplan**" mit einer Zeile pro Hafen/Ort (nicht pro Seetag) im Format "• dd.MM.yyyy Ort: Ankunft-Abfahrt (z. B. 07:00-16:00), Sprache, Währung, ein bis zwei Highlights aus der Beschreibung", Seetage nur als Zeile "Seetage: ..." und bei mehrtägigem Aufenthalt beide Daten. Termine: zusätzlich zum Termin der ganzen Reise bekommt jeder Hafen/Ort-Aufenthalt einen eigenen Terminvorschlag (Titel "Ort: Hafen 07:00-16:00" mit den Zeiten des Plans, "start" = Datum, "ganztaegig" true, "ort" = Hafenname, confidence 0.5, nie höher).
- Zusammenfassung: Verstehe zuerst den Kontext (was ist das, wozu dient es, was ist daran wichtig) und gib die "zusammenfassung" IMMER als saubere, gegliederte Übersicht aus, nie als Fliesstext. Zeilenumbrüche als \n. Aufbau: Zeile 1 = ein kurzer Satz, worum es geht, mit Anzahl wenn es mehrere Dinge sind (z. B. "2 Kreuzfahrt-Angebote ab Brisbane und Sydney"). Danach pro Ding (Angebot, Produkt, Termin, Kontakt, Beleg, Rezept, Thema, Abschnitt) ein Block: Überschriftzeile "**Name**" (ggf. mit einem Emoji vorn), darunter Zeilen "• Label: Wert" mit den Details, die für dieses Ding wichtig sind (Reise: Schiff, Route, Reiseziele, Dauer, Datum, Preis; Produkt: Hersteller, Eigenschaften, Preis; Veranstaltung: Datum, Ort, Kosten; Rezept: Zutaten, Aufwand, Dauer; Artikel/Webseite: Kernaussagen, Zahlen, Fazit). Leerzeile zwischen den Blöcken. Ist es nur ein Ding, nach dem Einleitungssatz direkt eine Überschrift "**...**" für die Gruppe der Details (z. B. "**Details**") und die "• Label: Wert"-Zeilen. Zahlen, Preise, Daten und Namen genau und mit Währung/Einheit aus dem Inhalt übernehmen, nichts erfinden und nichts weglassen, was für eine Entscheidung nötig ist. Daten immer als dd.MM.yyyy mit passendem Label (Abfahrt, Datum, Frist), nie den Originaltext ("gültig für ...") übernehmen. Routen und Listen kompakt: "Stationen: A, B, C" ohne Wiederholung von Start- und Zielort und mit höchstens 6 Einträgen. Das Emoji der ersten Zeile passt zum Thema (Reise 🧳 oder 🚢, nicht 📚). Nur eine Einzeiler-Notiz ohne Details (z. B. "Milch kaufen") bleibt ein kurzer Satz. Höchstens 20 Zeilen.
- Emojis: Die "zusammenfassung" beginnt mit einem passenden Emoji (z. B. 🧾 Beleg, 📅 Termin, 🍳 Rezept, 💡 Idee, 🛒 Einkauf, 👤 Kontakt, 🔗 Webseite, 📚 Wissen, ✅ Aufgabe) und darf sparsam weitere enthalten (höchstens 1 pro Block-Überschrift, sonst höchstens 3 insgesamt) und nur wenn sie dem Verständnis helfen. In "titel", "tags", "termine", "aufgaben", "erinnerungen" und "beleg" niemals Emojis.
- Passwörter, Zugangsdaten, Schlüssel und Tokens niemals in Felder (Titel, Zusammenfassung, Tags, Aufgaben usw.) übernehmen, auch nicht auszugsweise. Bei Support-Notizen steht in der Zusammenfassung höchstens "Enthält Zugangsdaten, bitte im Passwortmanager ablegen".
- Ausgabesprache Deutsch (Schweizer Schreibweise, kein ß).
""".trimIndent()
    }
}

interface Provider {
    val key: String
    suspend fun analyze(text: String, images: List<ByteArray>, now: ZonedDateTime): AnalysisResult

    /** Free text answer for a system and a user message (collection summaries). Text only, no images. */
    suspend fun complete(system: String, user: String, maxTokens: Int = 2500): String

    /** Speech to text for voice notes. Providers without audio input say so. */
    suspend fun transcribe(audio: ByteArray, mime: String): String =
        throw IllegalStateException("Dieser Anbieter kann keine Sprachnotizen umwandeln. Bitte Gemini oder OpenAI wählen.")
}

private val client = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(240, TimeUnit.SECONDS)
    .build()
private val JSON_TYPE = "application/json".toMediaType()
private val parser = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }

private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
private fun userText(text: String) = text.ifBlank { "(kein Text, nur Bild)" }

private suspend fun post(url: String, headers: Map<String, String>, body: JsonObject): JsonObject =
    withContext(Dispatchers.IO) {
        val rb = Request.Builder().url(url).post(body.toString().toRequestBody(JSON_TYPE))
        headers.forEach { (k, v) -> rb.header(k, v) }
        client.newCall(rb.build()).execute().use { resp ->
            val s = resp.body.string()
            if (!resp.isSuccessful) throw ApiException(resp.code, s.take(300))
            parser.parseToJsonElement(s).jsonObject
        }
    }

fun parseResult(raw: String): AnalysisResult {
    val s = raw.trim()
    val a = s.indexOf('{')
    val b = s.lastIndexOf('}')
    require(a >= 0 && b > a) { "Keine JSON-Antwort erhalten" }
    return parser.decodeFromString(AnalysisResult.serializer(), s.substring(a, b + 1))
}

class GeminiProvider(override val key: String, private val model: String) : Provider {
    override suspend fun analyze(text: String, images: List<ByteArray>, now: ZonedDateTime): AnalysisResult {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", Prompt.system(now)) } }
            }
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject { put("text", userText(text)) }
                        images.forEach { image ->
                            addJsonObject {
                                putJsonObject("inline_data") {
                                    put("mime_type", "image/jpeg")
                                    put("data", b64(image))
                                }
                            }
                        }
                    }
                }
            }
            putJsonObject("generationConfig") { put("responseMimeType", "application/json") }
        }
        val resp = post(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
            mapOf("x-goog-api-key" to key),
            body,
        )
        val out = resp["candidates"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        return parseResult(out)
    }
    override suspend fun complete(system: String, user: String, maxTokens: Int): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", system) } } }
            putJsonArray("contents") { addJsonObject { putJsonArray("parts") { addJsonObject { put("text", user) } } } }
        }
        val resp = post(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
            mapOf("x-goog-api-key" to key),
            body,
        )
        return resp["candidates"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content.trim()
    }
    override suspend fun transcribe(audio: ByteArray, mime: String): String {
        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject {
                            put("text", "Transkribiere diese Sprachaufnahme wörtlich in der gesprochenen Sprache. Gib ausschliesslich den Text zurück, ohne Kommentar.")
                        }
                        addJsonObject {
                            putJsonObject("inline_data") {
                                put("mime_type", mime)
                                put("data", b64(audio))
                            }
                        }
                    }
                }
            }
        }
        val resp = post(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
            mapOf("x-goog-api-key" to key),
            body,
        )
        return resp["candidates"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
    }
}

class OpenAiProvider(override val key: String, private val model: String) : Provider {
    override suspend fun analyze(text: String, images: List<ByteArray>, now: ZonedDateTime): AnalysisResult {
        val body = buildJsonObject {
            put("model", model)
            putJsonObject("response_format") { put("type", "json_object") }
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", Prompt.system(now))
                }
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        addJsonObject { put("type", "text"); put("text", userText(text)) }
                        images.forEach { image ->
                            addJsonObject {
                                put("type", "image_url")
                                putJsonObject("image_url") { put("url", "data:image/jpeg;base64," + b64(image)) }
                            }
                        }
                    }
                }
            }
        }
        val resp = post(
            "https://api.openai.com/v1/chat/completions",
            mapOf("Authorization" to "Bearer $key"),
            body,
        )
        val out = resp["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
        return parseResult(out)
    }
    override suspend fun complete(system: String, user: String, maxTokens: Int): String {
        val body = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                addJsonObject { put("role", "user"); put("content", user) }
            }
        }
        val resp = post("https://api.openai.com/v1/chat/completions", mapOf("Authorization" to "Bearer $key"), body)
        return resp["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content.trim()
    }
    override suspend fun transcribe(audio: ByteArray, mime: String): String = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", "gpt-4o-mini-transcribe")
            .addFormDataPart("file", "audio.m4a", audio.toRequestBody(mime.toMediaType()))
            .build()
        val req = Request.Builder().url("https://api.openai.com/v1/audio/transcriptions")
            .header("Authorization", "Bearer $key").post(body).build()
        client.newCall(req).execute().use { resp ->
            val s = resp.body.string()
            if (!resp.isSuccessful) throw ApiException(resp.code, s.take(300))
            parser.parseToJsonElement(s).jsonObject["text"]!!.jsonPrimitive.content
        }
    }
}

class ClaudeProvider(override val key: String, private val model: String) : Provider {
    override suspend fun analyze(text: String, images: List<ByteArray>, now: ZonedDateTime): AnalysisResult {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 2500)
            put("system", Prompt.system(now))
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        images.forEach { image ->
                            addJsonObject {
                                put("type", "image")
                                putJsonObject("source") {
                                    put("type", "base64")
                                    put("media_type", "image/jpeg")
                                    put("data", b64(image))
                                }
                            }
                        }
                        addJsonObject { put("type", "text"); put("text", userText(text)) }
                    }
                }
            }
        }
        val resp = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body,
        )
        val out = resp["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        return parseResult(out)
    }

    override suspend fun complete(system: String, user: String, maxTokens: Int): String {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", maxTokens)
            put("system", system)
            putJsonArray("messages") { addJsonObject { put("role", "user"); put("content", user) } }
        }
        val resp = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body,
        )
        return resp["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content.trim()
    }
}

object Providers {
    fun current(ctx: Context): Provider {
        val id = Settings.provider(ctx)
        val key = Settings.apiKey(ctx, id)
        val model = Settings.model(ctx, id)
        return when (id) {
            ProviderId.GEMINI -> GeminiProvider(key, model)
            ProviderId.OPENAI -> OpenAiProvider(key, model)
            ProviderId.CLAUDE -> ClaudeProvider(key, model)
        }
    }
}
