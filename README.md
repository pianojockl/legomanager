# Lego Manager

Android-App (Kotlin, Jetpack Compose), mit der alte LEGO-Sets wieder aufgebaut
werden können: Set suchen → vollständige Teileliste sehen → gefundene Teile
erfassen → fehlende Teile aggregieren und exportieren.

**Status:** M8 umgesetzt. Enthalten: Suche, Set-Browser mit Favoriten,
Teilezähler mit Undo und gemerktem Filter, Minifiguren-Tracking,
interaktive Fehlende-Teile-Liste mit Suche und Set-Steppern, Backup/Restore,
nativer Minifig-Scanner (L-Scan), „Wo kaufen?“-Exporte/BrickOwl-Schätzung,
„Appears in“ und Fullscreen-Bildzoom.

## APK herunterladen

Nach jedem grünen Build auf `main` wird ein Rolling Release `latest`
aktualisiert. Der Link bleibt immer gleich:

**[legomanager.apk herunterladen](https://github.com/pianojockl/legomanager/releases/download/latest/legomanager.apk)**

- Minifizierter Release-Build (R8 + Resource-Shrinking), signiert mit dem
  CI-Debug-Keystore, damit Test-APKs über bestehende Installationen
  aktualisieren.
- `mapping.txt.gz` liegt als Release-Asset bei.
- Installation: Datei aufs Gerät kopieren und öffnen, oder
  `adb install -r legomanager.apk`.

## Features

- **Offline-Katalog:** alle Rebrickable-Sets und Teilelisten sind gebundelt
  (`catalog.db.gz.bin`, ca. 14 MiB komprimiert); beim Erststart wird der
  Katalog einmalig entpackt. Keine API-Keys zur Laufzeit.
- **Set-Suche:** nach Set-Nummer oder Name, mehrere Wörter AND-verknüpft,
  exakte und Präfix-Treffer zuerst.
- **Set-Browser:** Kategorien (Blacktron I, M:Tron, Pirates I, …) chronologisch
  nach Erscheinungsjahr; Kategorie-Suche, Kategorie-Favoriten (Stern) und
  Sets je Kategorie aufsteigend nach Jahr.
- **Set-Detail:** alle Pflichtteile mit Bild, Name, Farbe und Menge;
  `−`/`+`-Zähler, Häkchen (voll/leer), Long-Press `+` = +10,
  Filter (Alle/Fehlend/Vollständig) und Sortierung (Name/Menge/Farbe).
- **„Meine Sets“:** verfolgte Sets mit Fortschrittsbalken, fehlender Menge und
  Sortierung (zuletzt hinzugefügt/Jahr/Fortschritt).
- **Minifiguren:** Set-Detail zeigt die enthaltenen Minifiguren mit Bild,
  eigenem Zähler (+/−/✓) und „Alle Minifiguren vorhanden“; Fortschritt wird
  in Room gespeichert und ist im Backup enthalten.
- **Fehlende Teile:** über alle verfolgten Sets aggregiert, mit Suche,
  aufklappbaren Set-Vorkommen und direkten −/+/✓-Steppern pro Set; Herkunft
  je Set, kopieren oder teilen; zusätzlich fehlende Minifiguren.
- **Undo & Merken:** mehrstufiges Undo im Set-Detail (Toolbar + Snackbar bei
  Häkchen/„Alle vorhanden“), zuletzt gewählter Teile-Filter/-Sortierung und
  „Meine Sets“-Sortierung/Filter bleiben gespeichert.
- **Backup/Restore:** Fortschritt, Minifiguren und Kategorie-Favoriten als
  versioniertes JSON (v2, v1 bleibt importierbar).
- **Teil-Aktionen:** Long-Press auf eine Teilezeile → Element-ID kopieren
  (falls vorhanden) und BrickLink-Suche öffnen; Set-Menü → LEGO-Bauanleitungen.
- **Minifig-Scanner:** nativer Offline-Scan mit CameraX + ML Kit
  (QR/Data-Matrix) und gebündelten L-Scan-Codes (MIT, Series 25–30, D&D,
  Spider-Verse, F1, Shrek, Mighty Machines u. a.), manuelle Codeeingabe;
  Figurbild wird bei Erfolg online geladen (Platzhalter offline);
  Jay’s Brick Blog bleibt als Browser-/WebView-Fallback erreichbar.
- **Externe IDs & Anleitungen:** BrickLink-/BrickOwl-/LEGO-/LDraw-Mappings
  aus den Rebrickable-Downloads; Teil-Aktionen öffnen BrickLink/BrickOwl mit
  gemappten IDs, Set-Menü verlinkt LEGO-, Rebrickable- und Brickset-Seiten.
- **„Wo kaufen?“:** fehlende Teile als BrickLink-Wunschliste (XML) oder
  Pick-a-Brick-CSV exportieren; optional BrickOwl-API-Key + Versandland in
  den Einstellungen für eine Preis-/Versandschätzung inkl. Warenkorb-Link.
- **„Appears in“:** vom Teil aus in allen Sets, in favorisierten Kategorien
  oder in „Meinen Sets“ suchen (optional alle Farben), offline mit
  Fortschrittsanzeige.
- **Daten verbessern:** Links zu Rebrickable-Change-Requests, LDraw-Parts-
  Tracker und L-Scan auf GitHub; vollständige Quellen-/Lizenzhinweise in
  `THIRD_PARTY_NOTICES.md`.
- **Design:** Material 3, LEGO-Blau/Gelb-Akzent, Hell-/Dunkelmodus, Deutsch
  und Englisch.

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

Tests in CI: 8 Python-Pipeline-Tests, 6 Domänen-Tests
(`ProgressCalculator`), 3 Backup-Tests und 1 Room-Migrationstest
(v1 → v2, Robolectric).

Toolchain: AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, kotlinx.serialization 1.13.0,
Compose BOM 2026.12.00, Room 2.8.5, Coil 3.7.0, CameraX 1.7.0, ML Kit
Barcode 17.3.0, `minSdk = 26`, `compileSdk = 37.2` / `targetSdk = 37`.

## Daten verbessern

Datenfehler können direkt bei den offenen Datenquellen gemeldet werden:

- **Rebrickable:** Change Requests für Sets/Teile/Inventare
  (<https://rebrickable.com/help/changerequests/>), Sets/Inventare
  einreichen (<https://rebrickable.com/help/sets-submit/>), neue Teile
  (<https://rebrickable.com/help/parts-submit/>)
- **LDraw:** Teile über den Parts Tracker beitragen
  (<https://library.ldraw.org/tracker>, CC BY 4.0/CC0)
- **L-Scan:** Minifig-Code-Mappings per Pull Request ergänzen
  (<https://github.com/le0pard/lego-scanner>, MIT)
- **BrickLink:** Katalog-/Inventaränderungen über die BrickLink-Formulare
  (API-Terms, kein Scraping)

Der Katalog wird lokal per `python3 tools/audit_catalog.py` geprüft
(Schema, Integrität, Stichprobe `6939-1`, Mappings, Indizes).

## Datenquelle & Attribut

Katalogdaten stammen aus den Rebrickable-Bulk-Downloads
(<https://rebrickable.com>). Minifig-Scanner:
Jay’s Brick Blog (<https://jaysbrickblog.com/minifig-scanner/>). Kein
offizielles LEGO-Produkt; LEGO ist eine Marke der LEGO Group. Details in
[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## Lizenz

Apache License 2.0 — siehe [`LICENSE`](LICENSE).
