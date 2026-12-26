# 🚀 Hoshi-Hopper! (Android • Kotlin 2.0 + Jetpack Compose + LibGDX)

Vollbild-Hochformat-Android-Spiel im Kinder-Anime-Cel-Shading-Stil: Steuere mit **Sternen-Kadettin Mika & Piko** die Zwillingsdüsen des **Sternen-Flitzers MK-II** per **2-Daumen-Touch-Bedienung** gegen die Schwerkraft fremder Planeten durch verwinkelte Höhlen!

## ✨ Features

- **Echte 60/120-FPS LibGDX OpenGL ES 2.0 Engine + Jetpack Compose UI-Overlays**
  - **2-Daumen-Split-Screen Multi-Touch:** Linke Hälfte / Rechte Hälfte einzeln zum Lenken oder **beide Daumen gleichzeitig** für vollen Aufwärtsschub gegen die Schwerkraft.
  - **2 umschaltbare 2-Finger-Modi (`⇄ L=Links` / `⇄ Echt-Düse`):**
    - *Direkt-Lenkung:* Linker Daumen lenkt nach links, rechter Daumen nach rechts.
    - *Echt-Düsen-Physik:* Linker Daumen zündet die linke Flügeldüse (kippt nach rechts), rechter Daumen die rechte Flügeldüse (kippt nach links).
  - **3 Planeten-Höhlen-Biome:** *Funkel-Kristallgrotte* (`0.45 G`), *Bernstein-Thermalkamin* (`0.72 G` mit warmen Aufwinden) und *Smaragd-Wasserfallschlucht* (`0.95 G` mit Seitenwind).
  - **Reaktives Pilotin-Mika-HUD:** Vektor-gezeichnetes Anime-Porträt mit 5 Live-Gesichtsausdrücken, Schutzschild-Herzen, Energie-Anzeige, Sinkflug-Assistent (`✓ SANFT LANDEN`) und Live-Physik-Tuner.
- **Automatische APK-Bereitstellung bei jedem Commit (GitHub Actions + 1-Tap In-App OTA):**
  - Jeder neue Commit auf `main` (auch manuelle Änderungen direkt im GitHub-Web-Editor!) erhöht `versionCode` automatisch (`100 + Commit-Anzahl`), baut und signiert die Release-APK via `.github/workflows/build-and-publish-ota.yml` und aktualisiert:
    1. den **`ota`-Branch** (`ota-manifest.json` + `hoshi-hopper.apk`) für den **1-Tap In-App OTA Updater**,
    2. das GitHub Release **`ota-latest`**,
    3. die GitHub Actions Build-Artifacts.
- **Isolierte Cloud-Anbindung (`cekay-322611` / `hoshi-hopper-db` in `europe-west1`):**
  - Optionaler 1-Tap Google-Login synchronisiert 3-Sterne-Höhlenrekorde sowie Smartphone-Debug-/Crash-Logs.

## 📲 Direkt-Download (Aktuellstes signiertes APK)

- **1-Tap Direkt-Link (`ota`-Branch):** [`https://github.com/cekay79/hoshi-hopper/raw/ota/hoshi-hopper.apk`](https://github.com/cekay79/hoshi-hopper/raw/ota/hoshi-hopper.apk)
- **Rolling GitHub Release:** [`https://github.com/cekay79/hoshi-hopper/releases/tag/ota-latest`](https://github.com/cekay79/hoshi-hopper/releases/tag/ota-latest)

## 🛠️ Manuelle Code-Änderungen & Auto-Build

1. Datei auf `main` ändern & committen (lokal per `git push` oder direkt auf GitHub im Browser).
2. GitHub Actions baut in ~2 Minuten automatisch die neu signierte APK mit erhöhter Build-Nummer.
3. In der App oben links auf **`cekay79 • Build #...` → `🔄 Auf neues Build prüfen` → `🚀 Jetzt installieren`** tippen!
