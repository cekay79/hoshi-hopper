# NADIR · Tiefenflug

**Unter dem Eis sendet noch jemand.** Im Jahr 2186 fängt der Bergungsflieger Kestrel den Ruf einer verschollenen Sonde auf. Fliege durch vier Höhlensysteme und lande am Ende jedes Sektors auf der grünen Plattform.

[Signierte Android-APK](https://github.com/cekay79/hoshi-hopper/raw/ota/hoshi-hopper.apk) · [Aktuelles Release](https://github.com/cekay79/hoshi-hopper/releases/tag/ota-latest) · [Build-Verlauf](https://github.com/cekay79/hoshi-hopper/actions/workflows/build-and-publish-ota.yml)

## Fliegen

Halte dein Telefon quer. Wähle den Sektor über die Pfeile aus und tippe auf **Flug starten**. Die Kestrel wartet auf den ersten Schub. Jede Bildschirmhälfte steuert eine Düse. Wenn dein Daumen über die Mitte rutscht, bleibt er bis zum Loslassen derselben Düse zugeordnet.

| Berührung | Flugverhalten | Tastatur |
|---|---|---|
| Links halten | Die linke Düse kippt das Schiff nach rechts. | A oder ← |
| Rechts halten | Die rechte Düse kippt das Schiff nach links. | D oder → |
| Beide halten | Das Schiff richtet sich auf und steigt. | Leertaste, ↑ oder A + D |
| Beide loslassen | Das Schiff sinkt und behält seinen Schwung. | Tasten loslassen |
| Pause | Weiterfliegen, neu starten oder Sektor wählen. | P oder Esc |

**Für den ersten Flug** halte links und tippe mit dem rechten Daumen kurz dazu, sobald du Höhe brauchst. Gib vor einer Kuppe früh Gegenschub. Passierst du eine Bake, sichert sie deinen Fortschritt für den aktuellen Flug. Nach einer Kollision kannst du dort direkt wieder abheben. Ein Neustart setzt Flugzeit, Kollisionen und Baken zurück.

**Zum Landen** bringe die Schiffsmitte über die Plattform. Ab 32 Metern zeigt das Cockpit die seitliche Geschwindigkeit X und die Sinkgeschwindigkeit Y in m/s sowie die Neigung an. Türkis bedeutet, dass der Wert im sicheren Bereich liegt. Beim Aufsetzen gelten höchstens 9 m/s seitlich, 0 bis 11 m/s abwärts und 22° Neigung. Eine Landung ohne Kollisionen bringt Rang 3, mit einer Kollision Rang 2 und mit weiteren Kollisionen Rang 1.

| Sektor | Schwierigkeit | Route | Baken |
|---|---|---|---|
| 01 Orpheus | Einfach | Zwei weite Bögen durch die Erzmine | 2 |
| 02 Glasorgel | Mittel | Steile Höhenwechsel zwischen Eiszähnen | 3 |
| 03 Kaldera | Schwer | Drei Gabelungen am geothermischen Reaktor | 3 |
| 04 Sporendom | Experte | Vier Felskerne zwischen hohen und tiefen Schleusen | 3 |

## Installation und Updates

Eine vorhandene Hoshi-Hopper-Installation kann NADIR als reguläres Update installieren. Paketname, Signierung, APK-Dateiname und OTA-Kanal bleiben erhalten. Im bisherigen Spiel öffnet der Build-Hinweis oben links den Updater. In NADIR sitzt **Build #…** oder **Update** oben rechts im Haupt- und Pausenmenü. Die App prüft beim Start automatisch auf Updates. Nach deiner Bestätigung öffnet sie die Android-Installation.

Du kannst offline spielen. Über **Cloud & Logs** lässt sich die vorhandene Google-Anmeldung für Rekorde und Diagnoseprotokolle nutzen. Die vier NADIR-Rekorde liegen lokal in `nadir_progress` und in Firestore unter `users/{uid}/cave_progress/nadir_{index}`. Die bisherigen Hoshi-Hopper-Rekorde bleiben separat. Die bestehende Datenbankspalte `bestCrystals` zählt bei NADIR die passierten Baken.

## Entwicklung

Das bestehende Android-Projekt nutzt Kotlin, LibGDX mit OpenGL ES 2.0 und Jetpack Compose. Die App benötigt Android 8.0 oder neuer. Für lokale Builds mit JDK 21 und Android SDK 35 wird die zum Projekt gehörende `app/google-services.json` benötigt. Firebase-Konfiguration und Signierschlüssel gehören nicht ins Repository.

```sh
./gradlew testDebugUnitTest assembleDebug
```

- `CaveModels.kt` definiert vier Sektoren im Koordinatensystem der Vordergründe. Die Höhe beträgt 540 Einheiten, positive Y-Werte zeigen nach unten.
- `CavePhysicsEngine.kt` berechnet die Bewegung in festen 1/120-Sekunden-Schritten. `FlightSession.kt` verwaltet Eingaben, Pausen, Baken, Kollisionen und Landungen.
- `NadirRenderer.kt` lädt nur den aktiven Sektor und die gemeinsam genutzten Sprites. Große Bildstreifen werden bei Bedarf an den Texturgrenzen des Geräts aufgeteilt.
- `Cockpit.kt` und `HoshiHopperOverlayScreen.kt` enthalten die Touch-Steuerung, die Landeinstrumente und die Menüs. `UpdatePanel.kt` öffnet den bestehenden OTA-Manager und die Cloud-Funktionen.
- Die JVM-Tests prüfen die Flugkräfte, Kollisionsgrenzen, Phasenwechsel und das OTA-Manifest. Ein Testpilot nutzt nur die beiden Düsen und fliegt von vier Starts und elf Baken sowie über zwei Alternativrouten zum Ziel.

Der bestehende Workflow [Build & Publish Signed APK](.github/workflows/build-and-publish-ota.yml) läuft bei jedem Push auf `main`. Er bestimmt den Versionscode aus `100 + Commit-Anzahl`, führt die Tests aus, baut die signierte Release-APK und veröffentlicht Manifest und APK auf dem Branch `ota` sowie unter `ota-latest`.

Die Schriften Barlow Condensed, DM Mono und Space Grotesk sind unter der SIL Open Font License eingebunden. Die Lizenztexte liegen in [assets/nadir](app/src/main/assets/nadir).
