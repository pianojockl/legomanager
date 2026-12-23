# Lego Manager

Android-App (Kotlin, Jetpack Compose), mit der alte LEGO-Sets wieder aufgebaut
werden können: Set suchen → vollständige Teileliste sehen → gefundene Teile
erfassen → fehlende Teile aggregieren und exportieren.

**Status:** M5-Zusatz (Set-Browser & Minifig-Scanner). Der Katalog wird beim
Erststart entpackt; Sets lassen sich suchen und nach Kategorien
chronologisch durchstöbern, Teile zählen (+/−/✓), fehlende Teile aggregieren.
Der Minifig-Scanner von Jay’s Brick Blog ist als WebView mit Kamera-Freigabe
integriert (Browser-Fallback vorhanden).

## APK herunterladen

Nach jedem grünen Build auf `main` wird ein Rolling Release `latest`
aktualisiert. Der Link bleibt immer gleich:

**[legomanager.apk herunterladen](https://github.com/pianojockl/legomanager/releases/download/latest/legomanager.apk)**

- Minifizierter Release-Build (R8), signiert mit dem CI-Debug-Keystore, damit
  Test-APKs über bestehende Installationen aktualisieren.
- `mapping.txt.gz` liegt als Release-Asset bei.
- Installation: Datei aufs Gerät kopieren und öffnen, oder
  `adb install -r legomanager.apk`.

## Features (geplant)

- Offline-Katalog aller Rebrickable-Sets und Teilelisten (gebundelt als
  `catalog.db.gz.bin`, keine API-Keys zur Laufzeit)
- Set-Suche nach Nummer oder Name
- Set-Browser: Kategorien (Blacktron, M-Tron, Piraten …) chronologisch nach
  Erscheinungsjahr, Sets je Kategorie nach Jahr
- Teilezähler pro Set mit automatischer Verfolgung
- „Meine Sets“ mit Fortschritt
- Aggregierte Liste fehlender Teile über mehrere Sets, kopierbar
- Minifig-Scanner (Jay’s Brick Blog) für Blind-Box-Codes, als WebView
- Hell-/Dunkel-Design, Deutsch und Englisch

## Entwicklung

- Spezifikation: [`PLAN.md`](PLAN.md)
- Roadmap für den umsetzenden Agenten: [`ROADMAP.md`](ROADMAP.md)
- Analyse des Funktionsvorbilds: [`docs/analyse-apk.md`](docs/analyse-apk.md)

Auf FreeBSD ist kein Android-SDK installiert; Builds, Tests und Lint laufen
ausschließlich über GitHub Actions. Lokal laufen nur die Python-Tests und die
Katalogpipeline:

```sh
python3 -m unittest discover -s tools/tests -v
python3 tools/build_catalog.py \
  --cache-dir .catalog-cache \
  --output app/src/main/assets/catalog.db.gz.bin
```

Toolchain: AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, Compose BOM
2026.12.00, Room 2.8.5, Coil 3.7.0, `minSdk = 26`,
`compileSdk = 37.2` / `targetSdk = 37`.

## Datenquelle & Attribut

Katalogdaten stammen aus den Rebrickable-Bulk-Downloads
(<https://rebrickable.com>). Kein offizielles LEGO-Produkt; LEGO ist eine
Marke der LEGO Group. Details in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## Lizenz

Apache License 2.0 — siehe [`LICENSE`](LICENSE).
