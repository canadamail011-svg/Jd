# SYSTEM_GLITCH

Native Android-App (Kotlin + Jetpack Compose): eine **fiktive** Horror-Virus-Simulation.
Es wird nichts wirklich gesperrt, gelöscht, gesendet oder gesammelt.

## Funktionen

- **Medienordner per Storage Access Framework**: Beim ersten Start öffnet sich die Ordnerauswahl.
  Die Auswahl wird dauerhaft gespeichert, ist jederzeit änderbar; Bilder (JPG, JPEG, PNG, WEBP, GIF, BMP, HEIC, AVIF)
  und Videos (MP4, M4V, 3GP, MKV, WEBM, MOV) werden samt Unterordnern erkannt und gezählt. Dateien werden nur gelesen.
- **Pop-ups**: Bilder (klein oder Vollbild-Schock), Videos mit Ton, Fake-Systemwarnungen
  („SYSTEM COMPROMISED“, „UNKNOWN PROCESS DETECTED“ …), Nachrichten-Banner, Glitch, Flackern, synthetische Sounds.
- **Kontrollverlust (nur in der App)**: Fake-Sperrbildschirm mit Countdown und Fehlermeldungen,
  Satz muss abgetippt werden; Berührungen in der Simulation werden „verweigert“.
- **Weitere Effekte**: Aufgabenmanager mit Fake-Prozessen, Fake-Ladebalken, Fake-Neustart,
  Terminal mit laufender Ausgabe, wechselnde Hintergründe (Matrix, Rauschen, Rotpuls, Scan, Augen, Geisterbild).
- **Hintergrundbild**: Bild aus dem Ordner wählen und als Android-Hintergrund setzen (Start-/Sperrbildschirm/beide).
  Das vorherige Bild wird – soweit Android es zulässt – intern gesichert und kann wiederhergestellt werden.
- **Einstellungen**: Ordner, Bilder an/aus, Videos an/aus, Lautstärke, Häufigkeit, Effekte an/aus, Start/Stopp.

## Sicherheit

- Keine Root-Rechte, kein Hintergrunddienst, keine Netzwerkberechtigung, keine Datensammlung.
- Zurück-Taste und der **BEENDEN**-Knopf (immer oben sichtbar) stoppen die Simulation jederzeit.
  Android-Navigation und Notruf werden nie blockiert (kein Kiosk-/Lock-Task-Modus, keine Geräteadmin-Rechte).
- Verlässt du die App (Home, Wechsel zu einer anderen App), wird die Simulation automatisch beendet.
  Beim Beenden werden Coroutines, Sounds, Pop-ups und Terminal vollständig aufgeräumt.
- Einzige Berechtigung: `SET_WALLPAPER` (normale Berechtigung), nur genutzt auf deinen ausdrücklichen Klick.

## Overlay-Modus (über allen Apps)

Auf dem Startbildschirm: **⚡ ÜBER ALLE APPS STARTEN**. Beim ersten Mal erlaubst du in den Systemeinstellungen
„Über anderen Apps einblenden“ und Benachrichtigungen. Danach erscheinen Bilder, Videos mit Ton, Fake-Meldungen,
Glitch/Flackern, Terminal, Fake-Ladebalken, Fake-Neustart und der Fake-Sperrbildschirm über allen Apps.

- **Beenden**: Benachrichtigung → BEENDEN (immer sichtbar), oder in der App „OVERLAY BEENDEN“.
- Jedes Vollbild-Overlay hat ein ✕; die Zurück-Taste schließt es. Home, Navigation, Notruf, Ausschalten bleiben unberührt.
- **Hintergrund ändern**: Einstellungen → „Overlay-Modus: Hintergrundbild zufällig ändern“. Das Original wird vorher gesichert
  und beim Beenden wiederhergestellt. Kann Android das Original nicht herausgeben, wird nichts geändert –
  dann auf dem Startbildschirm den „Alle-Dateien-Zugriff“ erlauben.

## APK erstellen

Voraussetzungen: **Android Studio** (Koala/Ladybug oder neuer) mit Android SDK 34 und JDK 17 (in Android Studio enthalten).

### Variante A – Android Studio

1. Android Studio öffnen → *Open* → Ordner `SYSTEM_GLITCH` wählen.
2. Warten, bis der Gradle-Sync fertig ist (lädt Gradle 8.9 und Abhängigkeiten, Internet nötig).
3. Direkt aufs Handy: Gerät per USB anschließen (Entwickleroptionen + USB-Debugging) → grüner **Run**-Pfeil.
4. APK-Datei: *Build → Build Bundle(s) / APK(s) → Build APK(s)*.
   Die Datei liegt danach unter `app/build/outputs/apk/debug/app-debug.apk`.

### Variante B – Kommandozeile

```bash
# einmalig (falls gradlew fehlt):  gradle wrapper --gradle-version 8.9
export ANDROID_HOME=$HOME/Android/Sdk        # Pfad zu deinem Android SDK
./gradlew assembleDebug                      # → app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease                    # → app/build/outputs/apk/release/app-release.apk (Debug-Schlüssel, installierbar)
```

### Variante C – APK automatisch auf GitHub bauen

1. Neues GitHub-Repository anlegen und den Projektinhalt hochladen (Branch `main`).
2. Reiter **Actions** → Workflow „Build APK“ läuft automatisch (oder *Run workflow*).
3. Nach ca. 3–5 Minuten: Lauf öffnen → unten bei **Artifacts** `SYSTEM_GLITCH-apk` herunterladen, ZIP entpacken → `app-debug.apk`.
4. Optional: Tag `v1.0` pushen (`git tag v1.0 && git push --tags`) – dann hängt die APK zusätzlich unter **Releases**.

### APK installieren

APK aufs Handy kopieren, antippen und „Installation aus unbekannten Quellen“ für den Dateimanager erlauben –
oder per `adb install app/build/outputs/apk/debug/app-debug.apk`.

## Hinweise

- **Ordner wählen**: Im Android-Ordner-Dialog zum gewünschten Ordner navigieren und „Diesen Ordner verwenden“ tippen.
  Einige Systemordner (z. B. „Download“-Root, „Android/data“) erlaubt Android aus Sicherheitsgründen nicht – dann einen Unterordner wählen.
- **Hintergrundbild-Sicherung**: Ab Android 13/14 darf eine App das aktuelle Hintergrundbild oft nicht auslesen.
  Dann kann „Original wiederherstellen“ nur auf den System-Standard zurücksetzen (die App meldet das beim Setzen).
- Videos laufen mit dem Systemplayer (`VideoView`); Format-Unterstützung hängt vom Gerät ab. Nicht abspielbare Videos werden übersprungen.
- Der Quellcode liegt in `app/src/main/java/de/systemglitch/app/`.
