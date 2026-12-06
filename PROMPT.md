# Auftrag: Android-App "Mind Space" (Eigengebrauch)

Baue eine native Android-App als Nachbau von Oppos "Mind Space". Die App sammelt Screenshots, Notizen, Texte und Links, analysiert sie per KI, legt sie sauber strukturiert ab und ist mit dem Kalender verknüpft. Nur für den Eigengebrauch: kein Play Store, Installation per APK (Sideload).

## Technik

- Kotlin, Jetpack Compose (Material 3), Single-Activity
- Room mit FTS4/FTS5 für die Volltextsuche
- Coroutines/Flow, Hilt oder manuelle DI (was schlanker ist)
- WorkManager für Analyse im Hintergrund (mit Retry)
- minSdk 29, targetSdk aktuell
- Deutsche Oberfläche, Zeitzone Europe/Zurich, Datumsformat dd.MM.yyyy, 24h

## Funktionen

### 1. Erfassen

- **Teilen-Ziel:** Die App erscheint im Android-Teilen-Menü für Bilder, Text und URLs.
- **Screenshot-Beobachtung (optional, in den Einstellungen ein/aus):** Ein ContentObserver auf MediaStore erkennt neue Screenshots. Die App zeigt eine Benachrichtigung "In Mind Space ablegen?" mit den Aktionen Ablegen und Ignorieren. Nichts wird ohne Rückfrage abgelegt.
- **Manuelle Notiz:** Schnelles Textfeld und Bild aus der Galerie.
- Bilder werden in den App-eigenen Speicher kopiert (komprimiert, Originale bleiben unberührt).

### 2. Analyse (austauschbarer Anbieter)

- Schnittstelle `AnalysisProvider` mit drei Implementierungen: **OpenAI**, **Gemini**, **Claude**.
- Auswahl des Anbieters und des Modells in den Einstellungen. Voreinstellung ist Gemini (Free Tier).
- Eingabe: Bild (falls vorhanden) und Text. Ausgabe: striktes JSON gemäss festem Schema:
  - `titel`, `zusammenfassung` (max. 3 Sätze), `kategorie` (feste Liste, z. B. Termin, Aufgabe, Idee, Rezept, Einkauf, Kontakt, Wissen, Beleg, Sonstiges), `tags[]`
  - `termine[]` mit `titel`, `start` (ISO 8601), `ende`, `ort`, `ganztaegig`, `confidence` (0 bis 1)
  - `aufgaben[]`, `kontakte[]` (Name, Telefon, E-Mail), `adressen[]`, `links[]`
- JSON validieren. Bei fehlerhafter Antwort einmal erneut versuchen, dann Status "Analyse fehlgeschlagen" mit Button "Erneut analysieren".
- Relative Angaben wie "nächsten Freitag" werden gegen das Erfassungsdatum aufgelöst. Das aktuelle Datum und die Zeitzone gehören in den Prompt.
- Bilder werden nur zur Analyse an den gewählten Anbieter gesendet. Das steht als Hinweis in den Einstellungen. Keine Telemetrie, keine Analytics.

### 3. Ablage und Anzeige

- Liste mit Karten (Vorschaubild, Titel, Kategorie, Tags, Datum).
- Filter nach Kategorie, Tag und Zeitraum. Volltextsuche über Titel, Zusammenfassung, Originaltext und erkannten Bildtext.
- Detailansicht mit Originalbild, Analyseergebnis und Bearbeitung aller Felder, Re-Analyse und Löschen.

#### Oberfläche im Detail

- **Startseite:** Oben eine Suchleiste, darunter horizontale Filter-Chips (Kategorien, "Heute", "Diese Woche", "Mit Termin", "Unsicher"). Darunter eine Liste von Karten, neueste zuerst. Unten rechts ein Button "+" für Notiz, Bild oder Link.
- **Karte:** Vorschaubild links, rechts Titel (max. 2 Zeilen), Kategorie als farbiges Label, bis zu 3 Tags und das Erfassungsdatum. Karten mit erkannten Terminen zeigen ein Kalender-Symbol mit dem Status (siehe unten). Karten mit laufender oder fehlgeschlagener Analyse zeigen einen Fortschrittsindikator bzw. eine Warnung mit "Erneut analysieren".
- **Detailansicht**, von oben nach unten:
  1. Originalbild (antippen für Vollbild mit Zoom)
  2. Titel, Kategorie und Tags (editierbar)
  3. Zusammenfassung
  4. Erkannte Teile als einzelne Blöcke: **Termine**, **Aufgaben**, **Kontakte** (mit Aktionen Anrufen, Mail, Kontakt speichern), **Adressen** (mit Karte öffnen), **Links** (öffnen)
  5. Originaltext bzw. erkannter Bildtext, eingeklappt
  6. Aktionen: Re-Analyse, Teilen, Löschen
- **Dubletten-Bildschirm:** Liste von Gruppen. Jede Gruppe ist eine Karte mit den gleichartigen Terminen nebeneinander (Titel, Zeit, Ort, Kalender) und einer Auswahl, welcher bleibt. Unten pro Gruppe die Buttons "Löschen" und "Überspringen". Oben eine Zusammenfassung ("12 Gruppen gefunden").
- Design: Material 3 mit Dynamic Color, Hell- und Dunkelmodus, grosse Touch-Flächen. Leere Zustände mit kurzem Hinweis, was man tun kann.

#### Unsichere Ergebnisse markieren

- Jeder erkannte Termin hat einen Confidence-Wert von 0 bis 1. Einstellbarer Schwellwert, Voreinstellung **0.7**.
- Termine unter dem Schwellwert, oder solche mit relativer Datumsangabe ("nächsten Freitag", "morgen"), werden als **"Unsicher"** markiert: gelbes Label, Hinweis "Bitte Datum prüfen", und der Button "Zum Kalender hinzufügen" öffnet immer zuerst die bearbeitbare Vorschau. Nie direkt anlegen.
- Bei relativen Angaben zeigt die App das aufgelöste Datum zusammen mit dem Erfassungsdatum an ("Freitag, 12.12.2025, berechnet aus Erfassung am 06.12.2025"), damit man den Fehler sofort sieht.
- Der Filter-Chip "Unsicher" listet alle Einträge, die geprüft werden sollten.
- Fehlende Pflichtangaben (z. B. keine Uhrzeit) werden als leere, hervorgehobene Felder gezeigt und nicht von der KI erfunden. Die KI soll in diesem Fall `null` liefern.

#### Statusanzeige bei Terminen

| Status | Anzeige | Verhalten |
|---|---|---|
| Schon vorhanden | grünes Häkchen, "Schon im Kalender" | Link zum bestehenden Termin, kein Anlegen |
| Möglicher Konflikt | orange Warnung, "Überschneidet sich mit …" | Überlappende Termine anzeigen, Anlegen nur nach Rückfrage |
| Frei | blaues Plus | Button "Zum Kalender hinzufügen" |
| Unsicher | gelbes Label | Vorschau zur Prüfung, siehe oben |

Der Status "Schon vorhanden" beruht auf Ähnlichkeit von Zeit und Titel. Die App zeigt deshalb immer den gefundenen Termin an, damit man selbst prüfen kann, ob er wirklich gemeint ist.

### 4. Kalender-Integration

- Der Kalender wird per CalDAV auf dem Gerät synchronisiert (z. B. über DAVx5). **Implementiere deshalb kein eigenes CalDAV**, sondern nutze `CalendarContract` mit den Berechtigungen `READ_CALENDAR` und `WRITE_CALENDAR`. Die Berechtigungen werden erst bei der ersten Nutzung angefragt.
- In den Einstellungen wählt man, welche Kalender gelesen werden und in welchen neue Termine geschrieben werden.
- **Kalender-Rollen (Etappe 5a):** Jeder Kalender hat drei getrennte Schalter: *Lesen* (Abgleich, Anzeige), *Schreiben* (darf Ziel neuer Termine sein) und *Für KI freigeben*. Voreinstellung der KI-Freigabe ist **aus**. Inhalte (Titel, Ort, Beschreibung) eines nicht freigegebenen Kalenders gehen nie an einen KI-Anbieter, weder bei "Fragen an den Bestand" noch bei optionalen KI-Zusammenfassungen. Abgleich, Konfliktprüfung, Dubletten-Scan und die Anzeige in "Heute" laufen weiter lokal und brauchen die Freigabe nicht.
- **Zielkalender automatisch wählen (Etappe 5a):** Zu jedem erkannten Termin schlägt die App den passenden Schreibkalender vor, z. B. "Elternabend" in den Familienkalender und "Kundentermin" in den Arbeitskalender. Grundlage sind (a) ein Hinweis der KI (Feld `kalender_hinweis`, nur ein Stichwort wie "familie" oder "arbeit", nie eine Kalender-ID), (b) die Regeln aus Etappe 11 (Kategorie oder Stichwort → Kalender) und (c) als Rückfall der in den Einstellungen gewählte Standard-Schreibkalender. Der Vorschlag steht in der bearbeitbaren Vorschau und lässt sich dort ändern. Nie ohne Vorschau anlegen.
- **Eintrag und Termin verknüpfen (Etappe 8a):** Ein Eintrag merkt sich den zugehörigen Termin (Event-ID, Kalender, Titel, Start). Weil sich Event-IDs per CalDAV-Synchronisation ändern können, wird die Verknüpfung bei Bedarf über Titel und Startzeit neu gefunden und sonst als "Termin nicht mehr gefunden" angezeigt, nie stillschweigend verworfen. Die Verknüpfung entsteht automatisch beim Anlegen oder beim Treffer "Schon vorhanden", und man kann sie von Hand setzen und lösen. Die Detailansicht zeigt den verknüpften Termin, und "Heute" zeigt jeden Termin mit seinen Unterlagen (Einträgen).
- **Termin-Abgleich:** Wenn die Analyse einen Termin erkennt, sucht die App im gewählten Kalender nach Einträgen im Zeitfenster (±2 Stunden) mit ähnlichem Titel (Fuzzy-Match). Es gibt drei Ergebnisse:
  - **Schon vorhanden:** Hinweis mit Link zum bestehenden Termin, kein Vorschlag zum Anlegen.
  - **Möglicher Konflikt:** Anzeige der überlappenden Termine und Frage, ob trotzdem angelegt werden soll.
  - **Frei:** Button "Zum Kalender hinzufügen" mit Vorschau und Bearbeitung vor dem Speichern.
- **Dubletten-Bereinigung:** Ein Scan über einen wählbaren Zeitraum (Standard: die nächsten 6 Monate) findet Gruppen von Terminen mit gleichem Start und ähnlichem Titel. Die Ergebnisse erscheinen als Liste von Gruppen.
  - Pro Gruppe wählt man, welcher Eintrag bleibt.
  - **Gelöscht wird nie automatisch**, nur nach ausdrücklicher Bestätigung pro Gruppe.
  - Vor dem Löschen wird der Termin (Titel, Zeit, Ort, Beschreibung, Kalender) in einem lokalen Protokoll gespeichert und lässt sich daraus wiederherstellen.
  - Hinweis in der App: Löschungen werden per Synchronisation auch auf dem CalDAV-Server ausgeführt.
- Wiederkehrende Termine werden nicht angefasst (nur einzelne Termine vergleichen), um versehentliche Serienlöschungen zu vermeiden.

### 5. Erweiterte Funktionen

#### 5.1 Erinnern und Wiederfinden

- **Erinnerungen:** Erkennt die KI eine Frist oder einen Zeitpunkt ("bis Freitag zahlen", "Paket morgen abholen"), schlägt die App eine Erinnerung vor. Sie wird als lokale Benachrichtigung über den AlarmManager bzw. WorkManager ausgelöst, ohne Kalendertermin. Die Benachrichtigung hat die Aktionen Erledigt und Verschieben (+1 Std., Morgen, Datum wählen). Auch hier gilt: unsichere Fristen werden vorher zur Prüfung angezeigt. Berechtigung `POST_NOTIFICATIONS` und, falls nötig, `SCHEDULE_EXACT_ALARM` erst bei der ersten Nutzung anfragen.
- **Freie Zeit für Fristen und Aufgaben (Etappe 8a):** Zu einer Erinnerung oder Aufgabe mit Frist bietet die App "Freie Zeit finden" an. Sie schlägt bis zu drei freie Zeitfenster (Mindestdauer einstellbar, Voreinstellung 30 Minuten, nur zwischen 08:00 und 20:00) vor, berechnet lokal aus allen gelesenen Kalendern, und legt nach Antippen eine Erinnerung oder, mit Vorschau, einen Termin an. Dafür ist keine KI-Freigabe nötig.
- **Tägliche Zusammenfassung:** Zu einer einstellbaren Uhrzeit (Voreinstellung 07:30) erscheint eine Benachrichtigung bzw. ein Bildschirm "Heute" mit offenen Aufgaben, fälligen Erinnerungen, neuen Einträgen seit gestern und den Terminen des Tages aus dem gewählten Kalender. Die Zusammenfassung wird lokal aus den Daten gebaut. Ein KI-Aufruf ist optional (Schalter in den Einstellungen).
- **Fragen an den eigenen Bestand:** Ein Chat-Bildschirm, in dem man Fragen in natürlicher Sprache stellt ("Wo habe ich die WLAN-Daten vom Ferienhaus gespeichert?"). Ablauf: Die App sucht per FTS passende Einträge, übergibt die besten Treffer (Titel, Zusammenfassung, Text) an den KI-Anbieter und zeigt die Antwort **mit Quellenangaben**, also antippbaren Karten der verwendeten Einträge. Die KI darf nur aus den übergebenen Einträgen antworten. Findet sie nichts, sagt sie das, statt zu raten. Bilder werden dabei nicht erneut gesendet, nur Text. **Mit Kalender (Etappe 12):** Zusätzlich zu den Einträgen durchsucht die App Termine aus den für die KI freigegebenen Kalendern (zeitlich eingegrenzt, z. B. die nächsten und letzten 12 Monate) und übergibt nur passende Treffer. So lassen sich auch "Wann ist der Zahnarzt?", "Habe ich am Donnerstag Zeit?" oder "Welche Belege hängen an der Reise im März?" beantworten. Quellen sind antippbare Einträge und Termine. Fragen nach freier Zeit werden lokal aus den Kalendern berechnet, ohne Termininhalte an die KI zu senden.
- **Ähnliche Einträge:** In der Detailansicht ein Abschnitt "Ähnlich" mit verwandten Einträgen (über Tags, Kategorie und Textähnlichkeit, optional über Embeddings). Beim Speichern warnt die App: "Sieht aus wie ein bereits gespeicherter Eintrag" mit Optionen Trotzdem speichern, Zusammenführen oder Verwerfen.

#### 5.2 Automatisch sortieren

- **Belege und Rechnungen:** Neue Kategorie "Beleg" mit zusätzlichen Feldern: Händler, Datum, Betrag, Währung (Voreinstellung CHF), MwSt., Zahlungsfrist, Rechnungsnummer, IBAN bzw. Referenz (nur als Text zur Anzeige, nichts wird automatisch bezahlt). Fehlende Angaben bleiben leer. Ein Bildschirm "Belege" listet sie mit Summe pro Monat und bietet einen CSV-Export (Spalten im Kopf definiert, UTF-8, Semikolon als Trenner). Eine Zahlungsfrist erzeugt automatisch einen Erinnerungsvorschlag.
- **Regeln:** Einfache Wenn-Dann-Regeln, die man in den Einstellungen erstellt: Bedingung (Kategorie, Tag, Stichwort im Text, Quell-App) und Aktion (Zielkalender zuweisen, Sammlung zuweisen, Tag hinzufügen, Erinnerung vorschlagen, als wichtig markieren). Regeln laufen nach jeder Analyse und lassen sich einzeln ein- und ausschalten. Es gibt eine Vorschau, wie viele bestehende Einträge eine neue Regel treffen würde.
- **Sammlungen:** Einträge lassen sich zu Sammlungen (Projekten) bündeln, z. B. "Reise" oder "Hauskauf". Ein Eintrag kann in mehreren Sammlungen sein. **Mit Kalender (Etappe 11):** Einer Sammlung lassen sich ein oder mehrere Kalender zuordnen (z. B. der Reisekalender). Ihre Ansicht zeigt deren Termine zeitlich geordnet neben den Einträgen, Belegen und Notizen. Jede Sammlung hat eine eigene Ansicht mit Suche, Fortschritt der Aufgaben und einem Export als ZIP bzw. PDF-Zusammenfassung.

#### 5.3 Schneller erfassen

- **Widget und Schnellkachel:** Ein Homescreen-Widget (Glance) mit den Buttons Notiz, Foto und Sprachmemo sowie Anzahl offener Aufgaben. Dazu eine Quick-Settings-Kachel "Neue Notiz".
- **Sprachnotizen:** Aufnahme per `MediaRecorder`, Transkription über den gewählten Anbieter (alternativ Android SpeechRecognizer on-device) und anschliessend Strukturierung wie bei jedem anderen Eintrag. Die Audiodatei kann nach der Transkription automatisch gelöscht werden (Einstellung). Berechtigung `RECORD_AUDIO` erst bei der ersten Nutzung anfragen.
- **Zwischenablage:** Eine Aktion "Aus Zwischenablage ablegen" im "+"-Menü und im Widget. Es wird nur auf ausdrücklichen Tipp gelesen, nie im Hintergrund.
- **Dokumenten-Scan:** Kamera mit automatischer Randerkennung, Perspektivkorrektur und mehrseitigen Scans (Google ML Kit Document Scanner). Das Ergebnis wird wie ein Screenshot analysiert, mehrseitige Scans als ein Eintrag mit Seiten.

#### 5.4 Verknüpfen und absichern

- **Aufgaben exportieren:** Aufgaben lassen sich über das Teilen-Menü weitergeben, per Mail an sich selbst senden oder als Text in die Zwischenablage kopieren. Optional wird eine Aufgabe als VTODO in den Kalender geschrieben, falls der CalDAV-Kalender Aufgaben unterstützt (sonst weglassen).
- **Verschlüsseltes Backup:** Export der Datenbank und Bilder als verschlüsseltes ZIP (AES, Passwort vom Nutzer) in einen frei wählbaren Ordner über den Storage Access Framework (lokal, Nextcloud oder WebDAV-Ordner, soweit als Dokumentenanbieter eingebunden). Optional ein automatisches Backup per WorkManager (täglich oder wöchentlich) mit Anzeige des letzten Erfolgs. Der Import prüft das Passwort und fragt vor dem Überschreiben nach.
- **App-Sperre:** Optionale Sperre mit Fingerabdruck bzw. Geräte-PIN (`BiometricPrompt`). Sie greift beim Start und nach einstellbarer Zeit im Hintergrund. Der App-Switcher zeigt keine Vorschau (`FLAG_SECURE`, einstellbar), und Einträge der Kategorie "Support" können zusätzlich einzeln gesperrt werden.

#### 5.5 Support-Notizen

- Neue Kategorie **"Support"** für Kundeninfos (Kunde, Ticketnummer, IPs, Hostnamen, Vorgehen, Ansprechpartner). Die Kategorie lässt sich in den Einstellungen mit der App-Sperre einzeln schützen. Eine Notiz kann einem Kunden zugeordnet werden, und es gibt eine Ansicht pro Kunde.
- **Wichtig:** Keine Zugangsdaten speichern. Die KI-Instruktion lautet, Passwörter, Tokens und Schlüssel **nicht** in Felder zu übernehmen, und die App warnt, wenn ein Eintrag danach aussieht ("Sieht nach einem Passwort aus, bitte im Passwortmanager speichern"). Einträge dieser Kategorie werden nur an die KI gesendet, wenn die Einstellung "Support-Notizen analysieren" aktiv ist. Voreinstellung: **aus**, die Notizen bleiben dann lokal und ohne KI-Auswertung.

### 6. Einstellungen

- Anbieter, Modell und API-Key. Der Key wird verschlüsselt gespeichert (Android Keystore bzw. EncryptedSharedPreferences) und kommt nie in den Code oder ins Log.
- Screenshot-Beobachtung ein/aus, Kalenderauswahl, Export aller Einträge als JSON/ZIP und Import.
- Schwellwert für unsichere Termine, Uhrzeit der täglichen Zusammenfassung, Regeln, Backup-Ziel und -Rhythmus, App-Sperre, Schalter "Support-Notizen analysieren", Audio nach Transkription löschen.
- Daten löschen.

## Nicht-Ziele

- Kein Play-Store-Release, keine Fremdcloud. Bis Etappe 13 gab es auch kein Backend und keinen Sync; ab Etappe 14 gibt es einen **eigenen** PocketBase-Server (Proxmox) als zentralen Datenbestand. Ohne eingerichteten Server arbeitet die App wie bisher rein lokal (Backups gehen weiter in einen gewählten Ordner).
- Kein eigener CalDAV-Client.
- Kein Passwortmanager: Zugangsdaten werden nicht gespeichert.
- Keine automatische Zahlung von Rechnungen.

## Abnahmekriterien

1. Screenshot teilen: Die App legt ihn ab und liefert in unter 30 Sekunden Titel, Kategorie, Tags und erkannte Termine.
2. Ein erkannter Termin, der schon im Kalender steht, wird als "schon vorhanden" markiert und nicht doppelt angelegt.
3. Der Dubletten-Scan löscht ohne Bestätigung nie etwas, und ein gelöschter Termin lässt sich aus dem Protokoll wiederherstellen.
4. Ein Wechsel des Anbieters in den Einstellungen funktioniert ohne Neuinstallation und ohne Datenverlust.
5. Die App läuft ohne API-Key im Offline-Modus: Erfassen und Suchen funktionieren, die Analyse wartet auf Netz und Key.
6. Eine erkannte Frist erzeugt eine Erinnerung, die zur eingestellten Zeit als Benachrichtigung erscheint und sich verschieben oder erledigen lässt.
7. Die Frage "Wo habe ich X gespeichert?" liefert eine Antwort mit antippbaren Quell-Einträgen. Findet sich nichts, sagt die App das und erfindet nichts.
8. Ein Beleg-Screenshot ergibt einen Eintrag mit Händler, Betrag und Frist, und der CSV-Export enthält ihn.
9. Das Backup lässt sich mit Passwort erstellen und auf einem frisch installierten Gerät wiederherstellen.
10. Mit aktiver App-Sperre ist ohne Fingerabdruck bzw. PIN kein Inhalt sichtbar, auch nicht im App-Switcher. Support-Notizen werden ohne den Schalter "Support-Notizen analysieren" nie an die KI gesendet.
11. Ein erkannter "Elternabend" wird in der Vorschau mit dem Familienkalender als Ziel vorgeschlagen, ein "Kundentermin" mit dem Arbeitskalender. Der Vorschlag lässt sich ändern, und ohne Bestätigung wird nichts angelegt.
12. Mit ausgeschalteter KI-Freigabe für den Arbeitskalender erscheinen dessen Termine nie in einer Anfrage an den KI-Anbieter (prüfbar am gesendeten Text). Abgleich und Dubletten-Scan funktionieren trotzdem.
13. Ein angelegter Termin bleibt mit seinem Eintrag verknüpft, auch nach einer Synchronisation. Geht er verloren, steht in der Detailansicht "Termin nicht mehr gefunden".
14. Die Frage "Habe ich am Donnerstag Zeit?" wird aus allen gelesenen Kalendern beantwortet, und "Freie Zeit finden" schlägt nur wirklich freie Fenster vor.
15. Ein am Handy abgelegter Eintrag erscheint nach dem Abgleich auf dem Tablet und in der Web-App, samt Bild. Ein am Mac im Browser abgelegter Eintrag erscheint auf dem Handy, wird dort oder auf dem Server analysiert und hat danach dieselben Felder wie ein am Handy erfasster.
16. Ohne Netz oder bei ausgeschaltetem Server funktionieren Erfassen, Suchen und Ändern auf dem Handy wie bisher; die Änderungen gehen später hinaus. Ein Löschen auf einem Gerät löscht den Eintrag überall, und zwei Änderungen am selben Eintrag ergeben nie stillschweigend Datenverlust (jüngere gewinnt, die ältere Fassung bleibt im Konfliktprotokoll).
17. Support-Notizen verlassen das Gerät nur verschlüsselt (Etappe 14e) bzw. gar nicht, solange der Schalter dafür aus ist. API-Schlüssel und Einstellungen werden nie synchronisiert.


## Etappe 14: Sync und Web (PocketBase)

Ziel: Mind Space wird das zentrale "Brain". Derselbe Bestand auf Handy, Tablet und im Browser/Mac, Ablegen auch vom Mac aus. Der Server ist ein eigener **PocketBase** auf Proxmox, kein Fremdanbieter. Die Android-App bleibt "offline first": der lokale Speicher (`Store`) bleibt die Arbeitsgrundlage, der Server ist die gemeinsame Wahrheit und der Abgleich läuft im Hintergrund.

### Entscheide (festgelegt, Änderung nur mit Rückfrage)

- **Server:** PocketBase (ein Programm, SQLite, Login, Dateispeicher, Echtzeit). Läuft in einem LXC-Container oder einer VM auf Proxmox, per Docker oder als Binärdatei, hinter dem Nginx Proxy Manager mit HTTPS und eigener (Sub-)Domain. HTTPS ist Pflicht (PWA, Login, Android blockiert Klartext). Erreichbarkeit von unterwegs über die öffentliche Domain; alternativ nur im Heimnetz/VPN, dann gleicht das Handy unterwegs nicht ab.
- **Konto:** ein Nutzer in der PocketBase-Sammlung `users`, Registrierung abgeschaltet. Alle Sammlungen sind nur für diesen angemeldeten Nutzer lesbar und schreibbar (API-Regeln). Das Handy hält den Token, das Passwort liegt verschlüsselt in `Secrets`.
- **Web-App:** **PWA** als statische Seite, von PocketBase selbst ausgeliefert (`pb_public`, gleiche Herkunft, kein CORS, ein Container). Installierbar auf Mac (Chrome "Installieren", Safari "Zum Dock"), Tablet und Handy. Eine native Mac-App ist nur der Plan B, falls die PWA an einer der Grenzen unten scheitert; sie würde dieselbe Server-Schnittstelle nutzen.
- **Was synchronisiert wird:** Einträge (samt Bildern, Seiten, Audio), Sammlungen, Regeln. **Nie:** API-Schlüssel, Einstellungen, App-Sperre, Backup-Passwort, Kalender-Rollen, Protokoll gelöschter Kalendertermine (alles geräteeigen).
- **Analyse:** Am Handy erfasste Einträge analysiert weiterhin das Handy mit seinem Schlüssel (Etappe 3 bleibt unverändert). Im Browser erfasste Einträge analysiert der **Server** (PocketBase-Hook, Schlüssel nur in der Server-Umgebung, nie im Web-Client), damit der Mac nicht vom Handy abhängt. Der Prompt steht dann an zwei Stellen (Kotlin `Prompt.system` und Server `prompt.txt`) und muss bei Änderungen in beiden angepasst werden; das Ergebnis-Schema ist dasselbe.
- **Kalender** bleibt Sache des Handys (CalendarContract/DAVx5). Die Web-App zeigt erkannte Termine, bietet "Als .ics laden" und legt selbst nichts an. Freie-Zeit-Abfragen und "Fragen an den Bestand" mit Kalender laufen nur am Handy; im Web zunächst nur Suche (die Frage-Funktion kann später serverseitig folgen).
- **Erinnerungen:** Alarme sind pro Gerät. Einstellung "Erinnerungen auf diesem Gerät" (Standard an am Handy, aus am Tablet), damit nicht jedes Gerät klingelt.

### Datenmodell und Abgleich

- Neue Felder in `Entry`: `updatedAt` (ms, bei jeder Änderung in `Store.add/update` gesetzt), `rev` (Zähler). Löschen schreibt einen **Grabstein** (`id`, `deletedAt`) in `files/tombstones.json`; Grabsteine werden nach 60 Tagen auf dem Server entfernt. Dasselbe für Sammlungen und Regeln.
- PocketBase-Sammlung `entries`: `id` (= Entry-ID), `data` (JSON des ganzen Entry ohne Dateien), `updatedAt`, `deleted` (bool), `images` (Dateien, Seite 1 zuerst), `audio` (Datei), `source` (`android`|`web`). Zusätzlich `collections`, `rules` (je `data`, `updatedAt`, `deleted`) und `conflicts` (verlorene Fassungen, 30 Tage).
- **Regel:** pro Datensatz gewinnt der höhere `updatedAt`; bei Gleichstand der Server. Die unterlegene Fassung geht ins Konfliktprotokoll, nicht verloren. Felder wie `doneTasks` werden nicht feldweise gemischt (bewusst einfach).
- **Ablauf (`sync/SyncEngine`, OkHttp, PocketBase-REST):** 1. Anmelden (`auth-with-password`, Token erneuern). 2. Server-Änderungen seit `lastPull` holen (`filter=updatedAt>…`), zusammenführen. 3. Lokale Änderungen seit `lastPush` und Grabsteine hochladen (Bilder zuerst als Multipart). 4. Fehler lassen die Warteschlange stehen, nächster Lauf macht weiter (idempotent über die ID). Auslöser: nach jeder lokalen Änderung (entprellt, WorkManager mit Netzbedingung), beim Start/Zurückkehren, periodisch alle 15 Minuten. Optional Echtzeit (SSE) nur im Vordergrund.
- **Erster Abgleich:** Assistent mit Bestätigung ("Server leer: alles hochladen" oder "Server hat Daten: zusammenführen"); nie stillschweigend überschreiben. Vorher ein automatisches verschlüsseltes Backup (Etappe 13).
- Bilder: beim Abgleich komplett laden (max. 1600 px JPEG, ca. 300 KB), damit Offline-Nutzung bleibt.
- Das `.msbackup` bleibt als unabhängige Sicherung; Server-seitig zusätzlich PocketBase-Backup und Proxmox-Snapshot.

### Unteretappen (jeweils lauffähiger Stand und Testanleitung)

- **14a Server:** `server/` im Repo: `docker-compose.yml`, PocketBase-Migrationen für die Sammlungen und API-Regeln, `pb_hooks` (Grundgerüst), README mit Proxmox-LXC-Anleitung, NPM-Eintrag, Erstbenutzer, Backup. Prüfen mit `curl` (anmelden, Datensatz anlegen und lesen, fremder Zugriff abgelehnt).
- **14b Android-Sync:** `sync/`-Paket, `updatedAt` und Grabsteine, Einstellungen "Sync" (Server-Adresse, Konto, Status, "Jetzt abgleichen", Konflikte ansehen), Erst-Abgleich-Assistent, Schalter "Erinnerungen auf diesem Gerät". JVM-Unit-Tests für die Zusammenführung (Konflikt, Löschen gegen Ändern, Gleichstand). Prüfen mit zwei Emulatoren (Handy und Tablet) gegen einen lokalen PocketBase.
- **14c Web-PWA:** `web/` (Vite, TypeScript, schlank; Build in `server/pb_public`). Anmelden, Liste mit Suche und Filtern wie am Handy, Detail mit Bild und Vollbild, Notiz tippen, Bild/Screenshot per Einfügen (Cmd+V) oder Ziehen ablegen, Aufgaben abhaken, wichtig, Kategorie, Löschen mit Rückgängig, "Heute", Sammlungen ansehen, Support-Ansicht, Termine als .ics. Service Worker für die App-Hülle (Start offline), Daten nur online (Lesecache in IndexedDB als spätere Ausbaustufe). Gestaltung wie die App (Farben, Kacheln, Hell/Dunkel).
- **14d Server-Analyse:** `pb_hooks` ruft den gewählten Anbieter für `source=web`-Einträge auf, schreibt dieselben Felder wie die App (inkl. Beleg, Regeln laufen weiter am Handy beim nächsten Abgleich oder serverseitig in einfacher Form). Schlüssel in der Server-Umgebung.
- **14e Verschlüsselung (optional, vor der Nutzung mit Kundendaten entscheiden):** `data` der Einträge der Kategorie Support (später auf Wunsch alle) wird vor dem Hochladen mit einem Schlüssel aus einer Passphrase verschlüsselt (AES-GCM, PBKDF2; Android und Web-Client getrennt eingegeben, der Server sieht nur Chiffretext). Folge: keine serverseitige Analyse für diese Einträge, passend zum Schalter "Support-Notizen analysieren".

### Grenzen der PWA (bewusst)

Kein globaler Tastenkürzel zum Ablegen, kein Beobachten von Screenshots, kein Zugriff auf den Mac-Kalender, auf Safari kein Hintergrund-Abgleich. Reicht das nicht, kommt eine kleine Mac-Menüleisten-App (Kürzel, Screenshot-Ordner beobachten, Teilen-Menü) dazu, die dieselbe Server-Schnittstelle nutzt.

### Offene Punkte für den Start

Domain/Subdomain und ob die Erreichbarkeit öffentlich oder per VPN sein soll; Proxmox-Variante (LXC mit Docker oder VM); ob Etappe 14e (Verschlüsselung) von Anfang an dabei ist.

## Vorgehen

Arbeite in Etappen: (1) Datenmodell, Ablage und UI, (2) Erfassen per Teilen-Menü, (3) Analyse mit dem ersten Anbieter, (4) weitere Anbieter, (5) Kalender-Abgleich, **(5a) Kalender-Rollen: Lesen/Schreiben/KI-Freigabe pro Kalender und automatischer Zielkalender, nachgezogen nach Etappe 8**, (6) Dubletten-Bereinigung, (7) Screenshot-Beobachtung, (8) Erinnerungen und tägliche Zusammenfassung, **(8a) Eintrag und Termin verknüpfen, "Heute" mit Terminen und Unterlagen, freie Zeit finden**, (9) Widget, Quick-Kachel, Zwischenablage und Sprachnotizen, (10) Dokumenten-Scan und Belege mit CSV-Export, (11) Sammlungen (mit Kalender), Regeln (mit Zielkalender) und ähnliche Einträge, (12) Fragen an den eigenen Bestand (mit Kalender), (13) App-Sperre, Support-Notizen und verschlüsseltes Backup, (14) Sync mit eigenem PocketBase-Server und Web-PWA (14a Server, 14b Android-Sync, 14c Web-App, 14d Server-Analyse, 14e Verschlüsselung). Liefere nach jeder Etappe einen lauffähigen Stand und eine kurze Testanleitung.
