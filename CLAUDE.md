# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

# Mind Space (Android)

Eigene Android-App als Nachbau von Oppos "Mind Space", nur für den Eigengebrauch (Sideload, kein Play Store). Sammelt Screenshots, Notizen und Texte, analysiert sie per KI und verknüpft sie mit dem Kalender.

- **`PROMPT.md` ist die Quelle der Wahrheit** für Funktionen, Oberfläche, Nicht-Ziele und Abnahmekriterien. Vor jeder neuen Funktion dort nachlesen. Gearbeitet wird in den 13 Etappen am Ende der Datei; nach jeder Etappe ein lauffähiger Stand mit kurzer Testanleitung.
- Stack: Kotlin, Jetpack Compose (Material 3), WorkManager, OkHttp, kotlinx.serialization. Keine DI-Bibliothek, kein Room (siehe unten).
- Oberfläche und KI-Prompts sind deutsch (Schweizer Schreibweise, kein "ß"), Zeitzone `Europe/Zurich`.
- Kalender: nur über `CalendarContract` (der CalDAV-Kalender wird per DAVx5 aufs Gerät synchronisiert). Kein eigener CalDAV-Client.
- Löschen im Kalender nie automatisch, immer nur nach Bestätigung pro Gruppe, vorher ins lokale Protokoll sichern.
- Termine nie direkt anlegen, wenn sie unsicher sind (Confidence < `UNCERTAIN_THRESHOLD` oder relative Datumsangabe): immer erst die bearbeitbare Vorschau.
- API-Keys nie im Code oder Log. Support-Notizen (Etappe 13) gehen nur mit eingeschaltetem Schalter an die KI.

## Befehle

Gradle-Projekt ohne Android Studio, Aufbau wie `../AndroidNutrisight`. Java 21, Android-SDK unter `~/Library/Android/sdk` (`local.properties`, nicht im Repo).

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew assembleDebug                       # Debug-APK: app/build/outputs/apk/debug/
./gradlew installDebug                        # auf verbundenes Gerät/Emulator
./gradlew test                                # Unit-Tests (es gibt noch keine)
./gradlew test --tests "ch.rolfwalker.mindspace.SomeTest"   # einzelner Test
```

- Version steht in `app/build.gradle.kts` (`versionName`, `versionCode` = `yyyymmddNN`). Config Cache ist aktiv.
- APK-Ablage: fertige APKs kommen in den Projektordner `apk/` (nicht lose in den übergeordneten `Android/`-Ordner), Name `<Name>-<Version>-<versionCode>.apk`, z. B. `androidMindSpace-0.1-2026120601.apk`. Vorlagen: `../androidLeafdoc/scripts/release.sh` (Build, APK nach `apk/`, Tag, GitHub-Release mit APK + `icon.png`) und `../AndroidNutrisight/scripts/build-apk.sh`. In diesem Projekt gibt es `scripts/` und eine Signierung (`keystore.properties`) noch nicht.

## Architektur

Single-Activity-App. Datenfluss: **Erfassen → `Store` → `Analysis`/`AnalysisWorker` → `Store` → UI** (die UI beobachtet `Store.entries`).

- `core/Store` ist ein Singleton (`object`), initialisiert in `MindSpaceApp.onCreate`. Alle Einträge liegen als `mutableStateListOf<Entry>` im Speicher und werden bei jeder Änderung atomar (tmp-Datei + rename) nach `files/data.json` geschrieben; Bilder unter `files/images/<id>.jpg`. Die Compose-UI liest direkt aus `Store.entries`, es gibt keine ViewModels oder Repositories. Suche und Filter laufen im Speicher (`HomeScreen`).
- `core/Capture.add(...)` ist der einzige Einstiegspunkt zum Anlegen: Bild auf max. 1600 px skalieren und als JPEG kopieren (Original bleibt unberührt), `Entry` speichern, Analyse einreihen. Aufrufer sind `ShareActivity` (Teilen-Ziel für `image/*` und `text/plain`, translucent, beendet sich sofort) und der "+"-Button in `HomeScreen`.
- `analysis/Analysis.enqueue` setzt den Eintrag auf `pending` und startet einen eindeutigen `AnalysisWorker` (`analysis-<id>`, `REPLACE`, nur mit Netz). Der Worker lädt den Eintrag, ruft `Providers.current(ctx).analyze(...)` auf und schreibt das Ergebnis zurück. Fehlerbehandlung: HTTP 429/5xx und `IOException` → `Result.retry()` bis `runAttemptCount < 3`, alles andere setzt den Eintrag auf `failed` mit Fehlertext (der Worker liefert dann trotzdem `success`, der Zustand steckt im `Entry.status`). Ohne API-Key: sofort `failed`, ohne Netzaufruf. Neu analysieren = erneut `Analysis.enqueue`.
- `analysis/Providers.kt`: Interface `Provider` mit Implementierungen für Gemini, OpenAI und Claude über rohes OkHttp (kein SDK). Gemeinsam: derselbe System-Prompt (`Prompt.system(now)` mit aktuellem Datum und Zeitzone, Schema und Regeln auf Deutsch), JSON-Modus soweit der Anbieter ihn kennt, `parseResult` schneidet das äusserste `{...}` aus der Antwort und dekodiert tolerant (`ignoreUnknownKeys`, `coerceInputValues`). Den Prompt und das Schema nur an einer Stelle ändern; `core/Models.kt` (`AnalysisResult`, `EventSuggestion`) muss zum Schema im Prompt passen.
- `core/Settings` (SharedPreferences) hält Anbieter und Modell pro Anbieter; API-Keys laufen über `core/Secrets` (AES-GCM, Schlüssel im Android Keystore, Base64 in SharedPreferences `secrets`). Modellnamen sind pro Anbieter in den Einstellungen editierbar, `ProviderId.defaultModel` ist nur der Standard.
- `core/CalendarAccess` ist der einzige Zugang zum Kalender (`CalendarContract`, Berechtigungen `READ_CALENDAR`/`WRITE_CALENDAR`, erst bei der ersten Nutzung angefragt: in `SettingsScreen` und im `EventBlock` der `DetailScreen`). `match()` vergleicht einen vorgeschlagenen Termin im Fenster ±2 h per Fuzzy-Titel (`EXISTING`, `CONFLICT`, `FREE`), `insert()` legt einzelne Termine an und wird nur aus dem Vorschau-Dialog `EventEditDialog` aufgerufen. Kalender-Rollen pro Kalender liegen in `Settings`: Lesen (Abgleich/Anzeige), Schreiben (Ziel, mit Standard und Stichwörtern) und "Für KI freigeben" (`aiCalendarIds`, Voreinstellung leer). Kalenderinhalte dürfen nur über freigegebene Kalender an einen KI-Anbieter gehen; bisher sendet nichts Termine an die KI, die Freigabe ist die Grundlage für Etappe 12. `suggestTarget()` schlägt den Zielkalender aus `kalender_hinweis` der KI, Stichwörtern und Kalendernamen vor, der Vorschau-Dialog lässt ihn ändern. Gelöscht wird nur in `core/Duplicates` (`deleteLogged`): zuerst ins Protokoll `files/deleted_events.json` (`DeletionLog`), erst dann `ContentResolver.delete`; ohne Protokolleintrag wird nichts gelöscht. `Duplicates.scan` nimmt nur einzelne Termine (kein RRULE/RDATE/ORIGINAL_ID), gruppiert nach gleichem Start und ähnlichem Titel; `DuplicatesScreen` (aus den Einstellungen erreichbar) bestätigt pro Gruppe und kann Termine aus dem Protokoll wiederherstellen.
- `system/` enthält alles, was ausserhalb der UI läuft: `Notifier` (drei Kanäle: Screenshots, Erinnerungen, Tagesübersicht), `ScreenshotWatch` (JobScheduler-Job mit MediaStore-Content-Trigger statt Foreground-Service; Trigger-Jobs feuern nur einmal und dürfen nicht persistiert werden, daher `schedule()` nach jedem Lauf, bei App-Start und im `BootReceiver`) und die Receiver. Ein neuer Screenshot erzeugt nur eine Benachrichtigung "Ablegen / Ignorieren", gespeichert wird erst nach "Ablegen" (`Capture.add`). Der Schalter liegt in den Einstellungen und fragt die Medien-Berechtigung erst beim Einschalten.
- Erinnerungen (`system/Reminders`): `Entry.reminderSuggestions` kommen aus der Analyse (Feld `erinnerungen` im Prompt-Schema), erst `Reminders.add` nach der bearbeitbaren Vorschau im Detail macht daraus eine `Reminder` und stellt den AlarmManager (exakt nur mit dem System-Recht, sonst ungenau mit `setAndAllowWhileIdle`; `BootReceiver` stellt neu). Die Benachrichtigung bietet Erledigt, +1 Std., Morgen und öffnet den Eintrag (`MainActivity.EXTRA_OPEN`). `DailySummary` baut die Tagesübersicht lokal (kein KI-Aufruf) für Benachrichtigung und `TodayScreen`; Uhrzeit und Schalter in den Einstellungen.
- Verknüpfung Eintrag↔Termin (Etappe 8a): `Entry.linkedEvents` (`LinkedEvent` mit Event-ID, Kalender, Titel, Start) entsteht beim Anlegen im Vorschau-Dialog, bei "Schon vorhanden" oder von Hand ("Termin verknüpfen"). `CalendarAccess.resolve()` findet den Termin per ID, sonst über Titel und Start (Sync kann IDs ändern) und zeigt sonst "Termin nicht mehr gefunden"; verworfen wird nie still. `TodayScreen` zeigt Termine mit den verknüpften Einträgen. `CalendarAccess.freeSlots()` rechnet freie Fenster (08:00 bis 20:00, Mindestdauer in den Einstellungen) lokal aus den gelesenen Kalendern, ohne KI.
- Navigation: kein NavHost. `MainActivity.App()` schaltet mit einem `rememberSaveable`-String (`home`/`detail`/`settings`) und `BackHandler` zwischen `HomeScreen`, `DetailScreen`, `SettingsScreen` um. Für neue Bildschirme dieses Muster erweitern, bis es zu eng wird.
- `Entry` (Roh-Eingabe plus Analyseergebnis plus `status` = `pending|done|failed`) ist das einzige Datenmodell. Beim Erweitern neue Felder mit Default-Werten anlegen, damit bestehende `data.json`-Dateien lesbar bleiben (`ignoreUnknownKeys` ist an, Felder entfernen ist unkritisch).

## Abweichungen von `PROMPT.md`

- Datenhaltung als JSON-Datei statt Room/FTS. Room mit FTS erst nachrüsten, wenn die Datenmenge es verlangt (dann `Store` als Fassade behalten und migrieren).
- Keine DI (Singletons `Store`, `Settings`, `Secrets`, `Providers`).
- Das `Entry`-Schema ist noch schlank: es fehlen `kontakte`, `adressen`, `links`, Beleg-Felder, Termin-Status.

## Stand (2026-12-06)

Etappen 1 bis 8, 5a und 8a aus `PROMPT.md` sind als Code geschrieben (Etappe 4: alle drei Anbieter waren schon in Etappe 3 drin; Etappe 5: Kalender-Abgleich mit Status, Vorschau und Kalenderauswahl; Etappe 6: Dubletten-Bereinigung mit Protokoll; Etappe 7: Screenshot-Beobachtung; Etappe 8: Erinnerungen und Tagesübersicht; Etappe 5a: Kalender-Rollen und Zielkalender; Etappe 8a: Verknüpfung und freie Zeit). `./gradlew assembleDebug` läuft seit 06.12.2026 fehlerfrei durch (nur eine Deprecation-Warnung für `PasswordVisualTransformation` in `SettingsScreen.kt`), auf Gerät oder Emulator aber noch NICHT getestet. Git-Repo (Branch `main`): https://github.com/rolfwalker71-commits/MindSpace (öffentlich seit 06.12.2026, nötig für den Update-Mechanismus über Releases; nie Schlüssel oder `keystore.properties` committen).

- Paket `ch.rolfwalker.mindspace`, Pakete `core/`, `analysis/`, `ui/`, dazu `ShareActivity` und `MainActivity`. Im Manifest nur `INTERNET` und `POST_NOTIFICATIONS`; Kalender-, Mikrofon- und weitere Rechte erst mit der jeweiligen Etappe und erst bei der ersten Nutzung anfragen.
- Vor dem ersten Test prüfen, ob die Standard-Modellnamen (`gemini-flash-latest`, `gpt-5.4-mini`, `claude-sonnet-5-5`) bei den Anbietern existieren.
- Die vier Infokarten-Bilder `app/src/main/res/drawable-nodpi/info_*.png` (`heute`, `faellig`, `kalender`, `tipp`, ElevenLabs, 1280x720) sind die echten Grafiken seit 06.12.2026.
- App-Icon: adaptives Icon (`ic_launcher_foreground.xml`, Hintergrund `#534AB7`), Logo in der App-Leiste: `ic_mindspace_logo.xml`.
- Noch offen: Etappen 9 bis 13. Auf dem Gerät noch ungetestet: Screenshot-Job, Alarme, Boot-Receiver. Kalender-Wünsche stehen in `PROMPT.md` bei den jeweiligen Abschnitten (Kalender-Rollen, Fragen an den Bestand mit Kalender, Sammlungen mit Kalender) und in den Abnahmekriterien 11 bis 14. Kalender-Abgleich und Dubletten-Bereinigung sind gebaut, aber nicht auf einem Gerät mit synchronisiertem Kalender getestet. Die Infokarte "Kalender" zeigt nur, ob der Zugriff erlaubt ist.
- Neue Apps brauchen laut globaler Regel einen Update-Mechanismus über GitHub-Releases (Vorlage `../AndroidTravelbuddy/.../update/`); hier noch nicht eingebaut.
