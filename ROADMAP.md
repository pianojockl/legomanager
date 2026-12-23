# Lego Manager — Roadmap für den umsetzenden Agenten

Dieses Dokument ist die **priorisierte Arbeitsanweisung** für den Agenten, der
die App als Nächstes umsetzt. Baseline: Commit `dbd26e9` (2026-12-23), Stand
„nur Doku, kein Code“.

- **Technik-Spezifikation (Datenpipeline, SQL-Schema, Queries, Room, UI-Logik):**
  [`PLAN.md`](PLAN.md) — vollständig lesen, dort ist alles verbindlich.
- **Hintergrund/Funktionsvorbild (Reverse-Engineering):**
  [`docs/analyse-apk.md`](docs/analyse-apk.md) — nur als Referenz, **nichts**
  daraus übernehmen (Keys/Assets/UI sind tabu).
- **Übergeordnete Projektregeln:** `~/git/android/AGENTS.md`.

Ziel in einem Satz: alte LEGO-Sets wieder aufbauen — Set suchen, Teileliste
sehen, gefundene Teile zählen, fehlende Teile aggregiert exportieren — als
schöne, offline-first Android-App (Kotlin/Compose, Material 3).

---

## 0. Arbeitsregeln (zuerst lesen)

1. **Kein Android-SDK auf FreeBSD.** Niemals `./gradlew` lokal ausführen.
   Builds/Tests/Lint laufen ausschließlich in GitHub Actions. Fehlerprüfung:
   `gh run view <run-id> --log-failed`.
2. **Zwei Remotes, beide pflegen:**
   - `github` → `https://github.com/pianojockl/legomanager.git` (public, CI)
   - `origin` → gitta; Push **nur** mit dem Key `opencode-s1`:
     ```sh
     GIT_SSH_COMMAND='ssh -F ~/.ssh/config -o IdentitiesOnly=yes -i ~/.ssh/opencode-s1' git push origin main
     ```
3. **Kleine Commits** auf `main`; nach jedem Meilenstein CI grün abwarten,
   bevor der nächste beginnt.
4. **Nichts Generiertes committen:** `catalog.db.gz.bin`, `.catalog-cache/`,
   `dist/`, Build-Ausgaben, Keystores, `local.properties`.
5. **Sprache:** UI-Texte Deutsch **und** Englisch (`values/` = Englisch,
   `values-de/` = Deutsch); Doku Deutsch; Code/Kommentare englisch ok.
6. **Version pro Iteration:** vor jedem Meilenstein-Abschluss `versionCode`
   um 1 erhöhen (`versionName` nach Gefühl, z. B. `0.2.0` für M2) — so
   installieren Updates sauber über alte Test-Builds.
7. **Keine Fremdinhalte:** keine Keys, Icons, Texte, Layouts aus dem
   Vorbild-APK; keine Ads/Analytics/Login; nur Rebrickable-Bulk-Daten
   (Attribution, siehe PLAN.md).

### Explizit nicht geplant (nicht wieder aufgriffen)

- Laufzeit-API-Calls gegen Rebrickable/Brickset oder fremde API-Keys
  (unser Katalog ist gebundelt und offline).
- Ads, Firebase, Login, Cloud-Sync — das Vorbild hat das; wir nicht.
- BrickLink-XML-Export mit BL-IDs: blockiert, solange kein eigenes
  Rebrickable-API-Key-Mapping existiert (siehe PLAN.md M5).
- 1:1-Kopie der Vorbild-UI (Farben/Layout nur als Funktionsreferenz).

---

## 1. Stand des Repos (M1–M4 umgesetzt, 2026-12-23)

| Bereich | Status |
|---|---|
| Doku | `PLAN.md`, `ROADMAP.md`, `docs/analyse-apk.md`, `README.md`, `LICENSE`, `THIRD_PARTY_NOTICES.md` |
| Katalogpipeline | `tools/build_catalog.py` + 8 Unit-Tests, deterministisch, echte Daten 13,88 MiB (29.001 Sets, 1.261.142 Teilezeilen) |
| App (MVP komplett) | Suche, „Meine Sets“, Set-Detail mit +/−/✓-Zählern, Filter, Bookmark, aggregierte „Fehlende Teile“ mit Kopieren/Teilen, chronologischer Set-Browser (Kategorien), Minifig-Scanner (WebView), About, Hell/Dunkel, Deutsch/Englisch |
| Persistenz | Room `progress.db` (getrennt vom gebundelten Katalog `catalog.db.gz.bin`) |
| CI | Katalog-Build, Python-Tests, Smoke-Checks, `assembleRelease testDebugUnitTest lintDebug`, Minify + Mapping, Rolling-Release `latest` |

Toolchain: AGP 9.5.3 (integriertes Kotlin, **kein**
`org.jetbrains.kotlin.android`), Kotlin 2.5.0 über das Compose-Plugin (hebt
die Built-in-KGP-Version an, weil Coil 3.7.0 `kotlin-stdlib` 2.5.0 verlangt),
KSP 2.3.16, Compose BOM 2026.12.00, compileSdk 37.2, targetSdk 37,
minSdk 26, Room 2.8.5, Coil 3.7.0, JVM 17, CI mit Temurin 21.

---

## 1.1 Code-Review 2026-12-23 (nach M4)

**Gesamteindruck:** solide MVP-Basis — saubere Schichtung
(data/domain/ui), deterministische Pipeline, R8 ab Beginn, CI-Qualitätsgate,
beide Sprachen, keine kritischen Fehler gefunden. Die folgenden Punkte wurden
gefunden; die ersten fünf sind bereits behoben (Commit „code review fixes“).

| # | Befund | Status |
|---|---|---|
| 1 | Suchergebnisse zeigten bei bereits verfolgten Sets keinen Fortschritt/Hinweis (PLAN.md 3.7 verlangt das) | ✅ behoben: `SetCard` bekommt optionales `TrackedSet` und zeigt Fortschrittsbalken + „X fehlen/Vollständig“ |
| 2 | Missing-Screen hatte keinen Fehlerzustand; nach einem Flow-Fehler blieb „Noch keine Sets verfolgt“ stehen | ✅ behoben: `MissingViewModel.retry()` + Fehler-UI mit Retry-Button |
| 3 | Auto-Backup würde versuchen, die ~52 MiB `catalog.db` zu sichern (Android-Backup-Limit 25 MiB) | ✅ behoben: `backup_rules.xml` / `data_extraction_rules.xml` schließen Katalog (+ `.tmp`) aus, `progress.db` bleibt gesichert |
| 4 | `ProgressDao.upsertTracked` war ungenutzt (totes API-Risiko) | ✅ behoben: entfernt |
| 5 | `aggregateMissing`-Sortierung war ungetestet | ✅ behoben: JUnit-Test Name→Farbe ergänzt (6 Tests gesamt) |
| 6 | Detail-VM loggt fehlgeschlagene Writes nur; UI kann von Room abweichen | ✅ M5 behoben: Snackbar + „Neu laden“ |
| 7 | Home-VM ignoriert Fehler im `observeTrackedSets`-Flow still (letzter Stand bleibt) | ✅ M5 behoben: Fehlerkarte + Retry |
| 8 | `missingAsText` liefert immer deutschen Text, auch bei englischer UI | ✅ M5 behoben: Header/Wort über Ressourcen |
| 9 | `ProgressDatabase` exportiert kein Schema; Migrationen sind bei Version 2 blind | ✅ M5 behoben: Schema v1+v2 + Robolectric-Migrationstest |
| 10 | Coil nutzt Default-Caches; bei sehr langen Listen keine explizite Cache-Größe/Fehler-Placeholder-Politik | ⏳ M6: eigenen `ImageLoader` mit definierten Limits konfigurieren |
| 11 | Beobachtungs-Flows laden bei jedem Klick alle verfolgten Sets neu (durch Katalog-Cache abgefedert) | ⏳ M6: feinkörnigeres Update/Debounce messen, nur optimieren wenn nötig |

---

## 1.2 Neue Features 2026-12-23: Set-Browser & Minifig-Scanner

**Set-Browser (Tab „Stöbern“):**
- Neue Route `browse` mit Kategorienliste aus dem Katalog (`ThemeCategory`):
  direkte Rebrickable-Subthemes (z. B. Blacktron I/II, M:Tron, Pirates I),
  **chronologisch nach frühestem Erscheinungsjahr** sortiert, dann Name.
- Kategoriesuche (Tokens AND über Name/`full_name`), Jahr-Badge,
  `full_name`-Pfad, Jahrspanne und Set-Anzahl pro Karte.
- Route `browse/{themeId}` zeigt die Sets der Kategorie aufsteigend nach Jahr
  (dann Name), mit den bekannten Set-Karten inkl. Fortschritt bei verfolgten
  Sets; Klick führt ins Set-Detail.
- Queries: `CatalogDatabase.getThemeCategories()` / `getThemeSets()`;
  lokal gegen den echten Katalog geprüft (493 Kategorien, Blacktron I 1987,
  Blacktron II 1991, M:Tron 1990, Pirates I 1989 …).

**Minifig-Scanner (Jay’s Brick Blog):**
- Route `scanner`, erreichbar über QR-Icon im Browser-TopAppBar und
  Scanner-Karte oben in der Kategorienliste.
- In-App-`WebView` auf
  `https://jaysbrickblog.com/minifig-scanner/` mit JS/DOM-Storage;
  Kamera wird nur für `RESOURCE_VIDEO_CAPTURE` freigegeben
  (`CAMERA`-Permission, `uses-feature camera required=false`).
- Browser-Fallback über „Im Browser öffnen“; WebView-Back-Handling für
  Web-History. Attribution in Scanner-Hinweis, About und
  `THIRD_PARTY_NOTICES.md`.

**Bewusste Grenze:** Das Code-Mapping der Blind-Boxen liegt in der Web-App
von Jay’s Brick Blog (keine offene API/Datendatei). Der Scanner läuft daher
als eingebettete Web-App online; ein nativer Offline-Scanner wäre nur mit
einer geklärten Mapping-Datenquelle/-Lizenz sinnvoll (M6-Option).

### Offene Follow-ups aus 1.2
- [ ] Nutzer-Feedback vom Gerät: WebView-Kamera-Freigabe funktioniert auf
      Zielgerät (ansonsten Browser-Fallback nutzen und WebView-Debugging).
- [ ] Optional M6: nativer Scanner (ML Kit + eigene Mapping-Tabelle), nur
      wenn Codes/Datenquelle und Lizenz geklärt sind.

---

## 2. Neue Anforderungen (verbindlich ab jetzt)

### 2.1 Direktlink aufs APK nach jeder Iteration

Der Nutzer möchte nach **jeder** Iteration einen klickbaren Link zum fertigen
APK, ohne GitHub-Login/Artifact-Menü. Umsetzung: **Rolling-Release `latest`**
(prerelease) mit **festen Dateinamen**, bei jedem grünen Push auf `main`
neu erstellt. Der Link bleibt dadurch immer identisch:

```
https://github.com/pianojockl/legomanager/releases/download/latest/legomanager.apk
```

- `gh release delete latest --yes --cleanup-tag || true`, danach
  `gh release create latest dist/legomanager.apk dist/mapping.txt.gz
  --title "Continuous build" --prerelease` (Details/YAML: Abschnitt 6).
- **Prerelease** ist wichtig: `releases/latest` bleibt dann auf echte
  `v*`-Releases zeigt; unser Direktlink nutzt die Tag-URL (`download/latest/`)
  und ist davon unabhängig.
- Berichtspflicht: Nach jeder Iteration dem Nutzer den Link + Kurzfassung
  „Neu / bitte testen“ posten (Template in Abschnitt 5.7).

### 2.2 Minify ab Beginn (Entscheidung)

**Ja, ab dem ersten Build** — aber richtig getrennt:

- Ausgeliefertes APK = **`release`-BuildType** mit
  `isMinifyEnabled = true` + `isShrinkResources = true` (R8), signiert in CI
  mit dem gecachten **Debug-Keystore** (kein Secret nötig; installiert über
  vorherige Test-Builds).
- `debug`-BuildType bleibt **unminified** (schnelle Entwicklungs-Iteration,
  lesbare Stacktraces beim Debuggen).
- `mapping.txt` **immer** mit ausliefern (Artifact + als `mapping.txt.gz` im
  Rolling-Release), damit Crash-Stacktraces deobfuszierbar sind.
- Signing-Snippet für `app/build.gradle.kts`:
  ```kotlin
  buildTypes {
      release {
          isMinifyEnabled = true
          isShrinkResources = true
          proguardFiles(
              getDefaultProguardFile("proguard-android-optimize.txt"),
              "proguard-rules.pro",
          )
          // CI ships the test APK signed with the debug key so it installs
          // over previous test builds. Switch to a real keystore via CI
          // secrets before any store release.
          signingConfig = signingConfigs.getByName("debug")
      }
  }
  ```

**Pro:** kleinerer Code-Anteil (Compose-Apps schrumpfen gut), Keep-Rule-Fallen
fallen am Anfang auf statt kurz vor einem „echten“ Release, kleinere
Downloads. **Contra:** +30–60 s Buildzeit, obfuszierte Stacktraces (→ mapping
hochladen, damit behoben). Wichtig für die Erwartung: Die APK-Größe wird vom
Katalog-Asset (~20–35 MB `catalog.db.gz.bin`) dominiert — R8 macht den **Code**
deutlich kleiner, die Gesamtapk nur mäßig. Echte `proguard-rules.pro`-Regeln
brauchen Room/Compose/Coil unter AGP 9 erfahrungsgemäß nicht; falls R8 dennoch
meckert, gezielt `keep` ergänzen und begründen.

---

## 3. Verbesserungen gegenüber PLAN.md (bereits eingearbeitet)

1. **Rolling Release `latest`** (2.1) statt „Artifact per Push“ — Artifacts
   brauchen GitHub-Login; Releases nicht.
2. **Minify-Strategie** (2.2) statt Debug-APK als Test-Build.
3. **Workflow auf release-Build umgestellt:** `assembleRelease` statt
   `assembleDebug`; Tests/Lint laufen weiter auf dem Debug-Variant
   (`testDebugUnitTest lintDebug`).
4. **Mapping-Upload** (neu): `mapping.txt.gz` als Artifact + Release-Asset.
5. **README.md ab M1** anlegen (AGENTS.md-Konvention), mit Download-Link
   auf das Rolling-Release.
6. **`THIRD_PARTY_NOTICES.md`** inkl. Rebrickable-Bulk-Downloads, AndroidX/
   Compose/Room/Coil/Kotlin, JUnit — Vorbild: `giteahub`.
7. **Lizenz-Check als Aufgabe:** Rebrickable-Bulk-Daten-Lizenz prüfen, bevor
   der Katalog in einem **öffentlichen** APK verteilt wird (Attribution in
   App + Notices ist Pflicht; Ergebnis im README dokumentieren).
8. **Katalog-Größen-Messpunkt M1** (aus PLAN.md übernommen, Ziel < 35 MB
   komprimiert; sonst `part_colors`-Sparsamkeit prüfen).
9. **Concurrency-Gruppe** im Workflow verhindert sich überschneidende
   `latest`-Releases.
10. **Robolectric-DAO-Tests optional in M5** ( JVM-Tests für
    `ProgressCalculator` sind Pflicht und billig; DAO-Tests erst wenn wirklich
    gebraucht).
11. **UI-/Design-Abteilung** (Abschnitt 4) als verbindliche Gestaltungs-
    richtlinie ergänzt — PLAN.md beschreibt Logik, hier steht wie es aussieht.

---

## 4. UI/UX-Design (wie „schön“ aussehen soll)

Gestaltungsleitbild: **ruhig, warm, LEGO-Anklänge ohne markenrechtliche
Probleme** — viel Fläche, kräftiges LEGO-Blau als Primärfarbe, Gelb nur als
sparsamer Akzent, LEGO-Farbpunkte als farbige Mikro-Elemente. Keine
„Kindergarten-Buntheit“, sondern ein aufgeräumtes Werkzeug mit Charakter.
Dark Mode **ab Tag 1** (Compose macht das billig, Nutzer erwarten es).

### 4.1 Theme & Tokens (Vorschlag, an Catppuccin Latte/Mocha angelehnt)

| Rolle | Light | Dark (Mocha-Anlehnung) |
|---|---|---|
| `primary` (LEGO-Blau) | `#0055BF` | `#8AB4F8` |
| `onPrimary` | `#FFFFFF` | `#0B1F3A` |
| `primaryContainer` | `#D6E7FF` | `#1E3A5F` |
| `background` / `surface` | `#FAFAF8` / `#FFFFFF` | `#11111B` / `#181825` |
| `secondary` (LEGO-Gelb, **nur Akzent**: aktive Chips, Badges, Markierungen) | `#FFCF00` | `#F9E2AF` |
| Fortschritt „gefunden“ | `#1E7E34` | `#A6E3A1` |
| „fehlend“ (Amber) | `#B26A00` | `#FAB387` |
| `error` | `#B3261E` | `#F38BA8` |

- `MaterialTheme` mit expliziten Paletten; **dynamische Farbe (Material You)
  standardmäßig aus**, optionaler Toggle in M6 (Markenkonsistenz).
- Shapes: Karten `RoundedCornerShape(16.dp)`, BottomSheets 24 dp oben,
  Buttons/Chips vollrund.
- Typografie: M3-Defaults; Mengen mit `tabular figures` (Zahlen zittern
  nicht beim Tippen: `fontFeatureSettings = "tnum"` auf den Mengen-Text).
- Statusbar/Edge-to-Edge wie PLAN.md 3.8; TopAppBar in `primary` mit weißen
  Icons wirkt „LEGO“, ohne Kitsch.

### 4.2 Screens (Skizzen)

**Home** — Suche oben, darunter „Meine Sets“:

```
┌──────────────────────────────────────┐
│ Lego Manager                   ⓘ     │
├──────────────────────────────────────┤
│ 🔍  Set-Nummer oder Name suchen …  ✕ │
│                                      │
│ MEINE SETS                           │
│ ┌──────────────────────────────────┐ │
│ │ [Setbild]  6986-1                │ │
│ │            Space Cruiser         │ │
│ │            1987 · Space · 173     │ │
│ │            ▓▓▓▓▓▓▓░░░░  58 %     │ │
│ │            12 Teile fehlen        │ │
│ └──────────────────────────────────┘ │
│                                      │
│   📦 Sets        🧩 Fehlende (12)    │  ← NavigationBar, Badge = Summe fehlt
└──────────────────────────────────────┘
```

- Set-Karte: Bild 96×72 dp (Coil, grauer Platzhalter), Fortschrittsbalken
  animiert, „Vollständig“-Zustand grün + Häkchen statt Fehltext.
- Suche: 250 ms debounce (PLAN.md 3.7), max. 200 Treffer, bei verfolgtem Set
  Chip „im Aufbau“ auf der Karte.
- Leerzustand (keine Sets verfolgt): freundlicher Hinweis
  „Suche nach einer Set-Nummer (z. B. 6939-1) oder einem Namen.“
- Suchfeld leer + keine verfolgten Sets = Empty State; Suchfeld leer +
  verfolgte Sets = „Meine Sets“.

**Set-Detail** — Hero kollabiert beim Scrollen in die TopAppBar:

```
┌──────────────────────────────────────┐
│ ←  6986-1  Space Cruiser      ⭐  ⧉   │
├──────────────────────────────────────┤
│ [   Setbild 16:9, abgerundet 16 dp ] │
│ Space Cruiser · 1987 · Space          │
│ ▓▓▓▓▓▓▓░░░░░░░  34 / 173 · 20 %      │
│ 139 Teile fehlen                      │
├──────────────────────────────────────┤
│ (Alle) (Fehlend) (Vollständig)   12/34│  ← FilterChips, sticky
├──────────────────────────────────────┤
│ [🖼] Brick 2 x 2                      │
│      ● Schwarz        (−) 3/4 (+) ✓  │
│ [🖼] Plate 2 x 6                      │
│      ● Weiß           (−) 2/2 (+) ✓  │  ← komplett = grün + gefülltes ✓
└──────────────────────────────────────┘
```

- Mengen-Stepper: runde `FilledTonalIconButton` 40 dp, `−` disabled bei 0,
  `+` disabled bei `required`; **Haptik-Tick** pro Tipp
  (`LocalHapticFeedback`); Long-Press `+` = +10 (Nice-to-have, M5).
- Check-Button: unvollständig → springt auf `required` (Outline-Icon);
  komplett → setzt auf 0 (Filled-Icon, grün); mit `AnimatedContent`
  (Scale+Fade) und starkem Haptik.
- Farbdot 12 dp: `rgb` hex; transparente Farben mit Alpha 0.6 + 1 dp Rand.
- Filter „Fehlend“ = `missing > 0`; Zähler „N komplett / M Positionen“.
- Sets ohne Inventar: Karte zeigt „Keine Teileliste verfügbar“.

**Fehlende Teile** — aggregation über alle verfolgten Sets:

```
┌──────────────────────────────────────┐
│ Fehlende Teile                ⧉      │
├──────────────────────────────────────┤
│ 24 Teile fehlen · in 3 Sets          │
├──────────────────────────────────────┤
│ [🖼] Brick 2 x 2                     │
│      ● Schwarz              5× fehlt │
│      Fehlt in: 6986-1 (3×), 6939-1(2×)│
│ [🖼] Plate 2 x 6                     │
│      ● Weiß                2× fehlt  │
│      Fehlt in: 6986-1 (2×)           │
└──────────────────────────────────────┘
```

- `⧉` kopiert `missingAsText()` in die Zwischenablage + Toast
  „Liste kopiert“ (Textformat PLAN.md 3.6); alternativ Share-Intent.
- Mengen groß in Amber; Sortierung Name → Farbe (PLAN.md).
- Leerzustände: „keine Sets verfolgt“ (Button → Tab Sets) vs.
  „Alle Teile deiner Sets sind vollständig 🎉“.

**About/Attribution** (Info-Icon `ⓘ` im Home): Rebrickable-Link +
Katalogversion + „Kein offizielles LEGO-Produkt.“ — klein und unaufgeregt.

### 4.3 Mikrointeraktionen & Motion

- `LazyColumn`: `animateItem()` beim Einfügen/Sortieren, stabile Keys
  (PLAN.md).
- Fortschrittsbalken weich animiert; Mengen-Text mit tabular figures.
- Bild-Crossfade (Coil), kein Blinken; Fehler still tolerieren (grauer Kasten
  mit `Extension`-Icon bleibt).
- Keine übertriebenen Animationen: alles ≤ 200 ms, kein Bounce-Überschuss.
- Optional (M6): Predictive Back, `SharedTransitionLayout` Bildübergang.

### 4.4 Lade-/Fehlerzustände

- Katalog-Entpacken beim Erststart: zentrierter Spinner +
  „Katalog wird vorbereitet … (einmalig, ~10–60 s)“ + Retry bei Fehler
  (PLAN.md StartCatalogGate).
- Listen: dezente Skeletons statt endloser Spinner.
- Suchfehler/Bildfehler still (Offline-Fall ist normal — Katalog ist
  gebundelt, nur Bilder brauchen Netz).

### 4.5 Barrierefreiheit & Performance

- `contentDescription` auf Deutsch für alle ikonischen Buttons („Menge
  erhöhen“, „Als vollständig markieren“, …).
- Touch-Ziele ≥ 48 dp; Kontrast ≥ 4.5:1 (Gelb nur dekorativ/Label dunkel
  drauf); Zustände nie nur über Farbe (Text „fehlt“/„vollständig“ zusätzlich).
- `LazyColumn`-Keys, `derivedStateOf` für Filter/Aggregation, Debounce der
  Suche, Coil-Disk-Cache (default), keine O(n²)-Berechnungen im Composable
  (PLAN.md 3.8 „Große Sets flüssig“).

---

## 5. Meilensteine (Reihenfolge verbindlich)

Jeder Meilenstein: Implementieren → Committen → beide Remotes pushen →
CI grün abwarten → Rolling-Release `latest` ist automatisch aktuell →
Nutzer-Bericht mit Link. **Vor Abschluss** `versionCode` +1 und
ggf. `versionName` bumpen.

### M1 — Fundament: Pipeline, Projekt-Skeleton, CI, Rolling Release

Aufgaben:
1. `tools/build_catalog.py` + `tools/tests/test_build_catalog.py` exakt nach
   PLAN.md §2 (Download-Cache, Normalisierung, SQLite-Schema v1,
   Determinismus, Sanity-Checks). Lokal:
   `python3 -m unittest discover -s tools/tests -v` muss grün sein.
2. Gradle-Projekt: `settings.gradle.kts`, root `build.gradle.kts`
   (`com.android.application` 9.5.3, `org.jetbrains.kotlin.plugin.compose`
   2.5.0, KSP 2.3.16, alle `apply false`), `gradle.properties`,
   `gradle/libs.versions.toml` (Vorbild: photoz), `app/build.gradle.kts`
   (namespace `com.legomanager.app`, minSdk 26, target 37, compileSdk 37 mit
   `minorApiLevel = 2`, JVM 17, `buildConfig = true`, Release-Minify +
   Debug-Signing wie Abschnitt 2.2).
3. App-Skeleton: Manifest (`INTERNET`, Launcher-Activity), Themes,
   Launcher-Icon (adaptives Vektor-Icon, LEGO-Stein-Silhouette in Eigenkunst),
   `MainActivity` + Platzhalter-Composable „Lego Manager“, `ui/theme/Theme.kt`
   mit Paletten aus Abschnitt 4.1 (Light+Dark).
4. `.github/workflows/android.yml` nach Abschnitt 6 (inkl. Rolling Release).
5. `README.md` (Kurzbeschreibung, Download-Link Rolling-Release, CI-Badge),
   `LICENSE` (Apache-2.0, analog Nachbarprojekte — falls der Nutzer nicht
   anders entscheidet), `THIRD_PARTY_NOTICES.md` (inkl. Rebrickable).
6. Push auf beide Remotes, CI grün, `latest`-Release prüfen.

Abnahme:
- [x] Python-Tests lokal grün; `build_catalog.py` läuft in CI durch
      (`catalog.db.gz.bin` = 13,88 MiB komprimiert / 51,2 MiB unkomprimiert;
      29.001 Sets, 1.261.142 `set_parts`-Zeilen; Ziel < 35 MB erfüllt).
- [x] CI: Katalog gebaut, Smoke-Checks ok, `assembleRelease
      testDebugUnitTest lintDebug` grün (Run 51427183014).
- [x] Rolling-Release existiert;
      `https://github.com/pianojockl/legomanager/releases/download/latest/legomanager.apk`
      liefert eine installierbare APK mit Platzhalter-UI (15,6 MB inkl.
      Katalog; `mapping.txt.gz` liegt bei).
- [x] `git status` sauber; README/LICENSE/Notices vorhanden.

**Hinweis M1:** Kotlin musste von 2.2.10 auf **2.5.0** angehoben werden
(Compose-Plugin-Version in der Root-`plugins`-Zeile hebt die AGP-9.5-Built-in-
KGP-Version an), weil Coil 3.7.0 `kotlin-stdlib` 2.5.0 verlangt; KSP dazu auf
**2.3.16**. Außerdem ist `android.disallowKotlinSourceSets=false` in
`gradle.properties` nötig (KSP 2.x + AGP-9-Built-in-Kotlin).

### M2 — Katalog laden & Sets suchen

Aufgaben:
1. `data/catalog/CatalogDatabase.kt` + `CatalogModels.kt` (PLAN.md §3.4):
   Asset-Entpacken atomar, Versionierung via SharedPreferences +
   `BuildConfig.VERSION_CODE`, `SQLiteDatabase` read-only, Queries
   (`searchSets`, `getSet`, `getSetParts`).
2. `data/LegoRepository.kt`-Grundgerüst (nur Katalog-Teil),
   `domain/Models.kt`.
3. HomeScreen nach Abschnitt 4.2: Suchfeld (debounced), Ergebnisliste
   (max. 200), Set-Karten mit Coil-Bild + Platzhalter, Empty-/Ladezustände,
   StartCatalogGate.
4. Bottom-Navigation („Sets“, „Fehlende Teile“ — Badge erst M4) — auf M4
   verschoben, damit dort der echte Ziel-Tab existiert (M2 hat Navigation
   `home` + Platzhalter-Detail `set/{setNum}`).

Abnahme:
- [x] Erststart entpackt Katalog einmalig (Hinweis-UI), App danach offline
      nutzbar; Suche „6939-1“ und „Saucer“ liefern Treffer.
- [x] CI grün (Run 51429198704); Nutzer kann APK via Direktlink installieren
      und suchen (16,3 MB).

**Hinweis M2:** Einstieg über `LegoManagerApplication.repository`,
`StartCatalogGate`, `HomeScreen` + `HomeViewModel` (250 ms Debounce),
`SetCard`/`SetImage` (Coil 3 mit Crossfade), `SetDetailPlaceholderScreen`
(Route `set/{setNum}`, URL-codiert). `CatalogDatabase.getSetParts` ist bereits
implementiert und getestet-fähig für M3.

### M3 — Fortschritt & Set-Detail

Aufgaben:
1. Room: `ProgressDatabase`, `TrackedSetEntity`, `PartProgressEntity`,
   `ProgressDao` (PLAN.md §3.5) inkl. `untrackSet`-Transaktion.
2. `domain/ProgressCalculator.kt` (reine Funktionen) + JUnit-Tests
   (`0/0 → 0.0`, Clamping, Aggregation, fehlende Summen).
3. `LegoRepository` komplett: `setFound` (auto-track, clamp, delete bei 0),
   `setTracked`, `observeTrackedSets`, optimistic UI + serialisierte Writes
   (Mutex im ViewModel, PLAN.md §3.6).
4. `SetDetailScreen` nach Abschnitt 4.2: Hero-Karte, FilterChips + Zähler,
   Teileliste mit Stepper (−/+/✓), Haptik, Häkchen-Toggle, Bookmark +
   Lösch-Dialog, „Meine Sets“ auf Home mit Fortschritt.

Abnahme:
- [x] Teile zählen, App killen/neustarten → Zustand bleibt (Room).
- [x] Erster Counter-Klick tracked das Set automatisch; Filter funktioniert
      (FilterChips Alle/Fehlend/Vollständig statt Switch); große Sets nutzen
      `LazyColumn` mit stabilen Keys und gecachten Katalogteilen.
- [x] Unit-Tests in CI grün (5 `ProgressCalculatorTest`-Fälle); CI gesamt grün
      (Run 51433267036, APK 16,2 MB).

**Hinweis M3:** `ProgressDao` als abstrakte Klasse mit `@Transaction`-
`untrackSet`; `LegoRepository` cached `getSetParts` pro Set
(`ConcurrentHashMap`) und liefert `observeTrackedSets()` via combine aus
Tracked-Entities + Progress. Detail-VM schreibt seriell über `Mutex`,
optimistisches UI-Update, Auto-Track via `insertTrackedIfAbsent`; Entfernen
löscht Fortschritt nach Bestätigungsdialog. Haptik auf −/+/✓.

### M4 — Fehlende Teile + About

Aufgaben:
1. `observeMissingParts()` (PLAN.md §3.6) + Tests für `aggregateMissing`
   und `missingAsText` (deterministische Reihenfolge).
2. `MissingPartsScreen` nach Abschnitt 4.2: Kopf-Karte, Zeilen mit
   „Fehlt in …“, Copy-Action (Clipboard + Toast), Share-Alternative,
   beide Empty States, Badge in der Bottom Navigation.
3. About/Attribution (Info-Icon): Rebrickable + Version + Disclaimer.

Abnahme:
- [x] Zwei Sets teilweise erfassen → fehlende Teile aggregiert über beide,
      Herkunft je Set korrekt, kopierter Text brauchbar.
- [x] CI grün (Run 51436617679); Roadmap/README aktualisiert.

**Hinweis M4:** `observeMissingParts()` + `observeTrackedSetCount()` im
Repository; `MissingViewModel` kombiniert beide Flows und wird Activity-weit
in `LegoManagerApp` gehalten (Badge in der `LegoBottomBar` =
Summe `missingQty`). `MissingPartsScreen` hat Kopieren (Clipboard + Toast)
und Teilen (ACTION_SEND-Chooser), beide Empty States; About als AlertDialog
im Home-TopAppBar mit Rebrickable-Link, Katalogschema-Version und Disclaimer.
Lint-Regel `LocalContextGetResourceValueCall` beachtet: Strings werden in
Composables per `stringResource` gelesen, nicht per `context.getString`.

### M5 — Polierung & Nutzerkomfort (abgeschlossen)

**Zusätzlich umgesetzt (Nutzerwunsch):** Kategorie-Favoriten — Room-Tabelle
`category_favorites` (Schema v2 mit Migration 1→2), Stern auf Browse-Karte und
Kategorieseite; Favoriten stehen in der Browse-Liste oben (innerhalb weiterhin
chronologisch) und sind Teil des Backups.

Aufgaben (priorisiert):
1. [x] Backup/Restore des Fortschritts als JSON (SAF, versioniert; PLAN.md M5).
   - `ProgressBackup` (kotlinx.serialization 1.13.0), Export/Import über
     `CreateDocument`/`OpenDocument`, Home-Menü, Toast-Feedback.
   - Inhalt: tracked sets, part progress, category favorites; Import merged
     per Upsert und toleriert unbekannte Felder (`ignoreUnknownKeys`).
   - Tests: Roundtrip, Forward-Kompatibilität, Entity-Mapping.
2. [x] „Element-ID kopieren“ pro Teil, BrickLink-Suche-Link und
   LEGO-Anleitungen-Link.
   - Long-Press auf Teilezeile öffnet BottomSheet: Element-ID kopieren
     (nur falls vorhanden), BrickLink-Suche (Element-ID, sonst Teilenummer).
   - Set-Menü öffnet LEGO-Bauanleitungen. Kein BL-XML (siehe „nicht geplant“).
3. [x] Sortier-/Filteroptionen und Long-Press `+` = +10.
   - „Meine Sets“: zuletzt hinzugefügt / Jahr (neueste zuerst) / Fortschritt.
   - Teile: Name / Menge (meiste zuerst) / Farbe; Long-Press `+` = +10.
4. [x] Review-Nacharbeiten (Abschnitt 1.1): Detail-Writes mit Snackbar +
   „Neu laden“, Home-Flow-Fehler mit Retry, `missingAsText` lokalisiert
   (Header/Wort über Ressourcen), Room-Schema v1+v2 exportiert und
   Migrationstest (Robolectric) grün.
5. [x] README komplett (Features, Installation, CI, Tests, Attribution).
6. [ ] Optional offen: Katalog-Rebuild per CI-Schedule (cron). Robolectric
   ist jetzt eingerichtet; DAO-Erweiterungstests können followen.

Abnahme:
- [x] Je Feature grüne CI (finaler Run `51452930512`).
- [ ] Nutzer-Feedback ausstehend: Backup rundum auf dem Gerät
      (Export → App-Daten löschen → Import → Fortschritt identisch) und
      Kategorie-Favoriten im Alltag.

**Build-Stolperstein dokumentiert:** KSP 2.3.16 + Room-Schema-Export
produzierte in CI intermittierend einen leeren JSON-Fehler
(`Expected start of the object '{', but had 'EOF'`). Behoben durch
`ksp.incremental=false`, `ksp.classloader.cache.processors=false` und
`org.gradle.parallel=false`; Builds sind seitdem deterministisch (etwa
1 Minute langsamer, akzeptabel). Room-Schemas werden zusätzlich als
CI-Artefakt `room-schemas` hochgeladen.

### M6 — Optional / langfristig

- „Appears in“: in welchen verfolgten Sets ein Teil vorkommt (lokale Query).
- Set-Browser-Verfeinerung: optional Kategorien nach Jahrzehnten gruppieren
  oder Geschwister-Kategorien (Blacktron I/II) unter einem Sammelbegriff.
- Nativer Minifig-Scanner (ML Kit + eigene Mapping-Tabelle) — nur mit
  geklärter Datenquelle/Lizenz; bis dahin WebView von Jay’s Brick Blog.
- Review-Nacharbeiten (Abschnitt 1.1): eigenen `ImageLoader` mit definierten
  Speicher-/Disk-Cache-Limits; Beobachtungs-Flows nur messbar optimieren,
  wenn Listen spürbar ruckeln.
- FTS5/Katalogsuche-Verfeinerung, dynamische Farbe als Settings-Toggle,
  Tablet-Zweispalten-Layout, geteilte Element-Übergänge.
- Minifiguren, Alternativ-Builds (Daten wären im Katalog ergänzbar).
- Echtes Release-Signing + Play/F-Droid — nur wenn der Nutzer es will.

### 5.7 Iterationsbericht (Template)

Nach jedem Meilenstein an den Nutzer:

```
✅ M<NR> abgeschlossen — CI grün (Run <id>)
APK (immer derselbe Link):
https://github.com/pianojockl/legomanager/releases/download/latest/legomanager.apk

Neu in dieser Version:
- …
Bitte testen:
- …
Nächster Schritt: M<NR+1> — …
```

---

## 6. Workflow-Skelett (`.github/workflows/android.yml`)

Konkrete Vorlage (Action-Versionen wie photoz/giteahub; Katalog-Cache und
Minified-Release ergänzt):

```yaml
name: Android CI

on:
  push:
    branches: [main]
    tags: ["v*"]
  pull_request:
  workflow_dispatch:

permissions:
  contents: write

concurrency:
  group: ${{ github.workflow }}-${{ github.ref }}
  cancel-in-progress: true

jobs:
  build:
    runs-on: ubuntu-latest
    timeout-minutes: 30

    steps:
      - name: Checkout
        uses: actions/checkout@v7

      - name: Set up JDK 21
        uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: "21"

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v6

      - name: Set up Android SDK
        uses: android-actions/setup-android@v4

      - name: Install SDK packages
        run: sdkmanager --install "platforms;android-37.2" "build-tools;36.0.0" "platform-tools"

      - name: Cache debug keystore
        uses: actions/cache@v6
        with:
          path: ~/.android/debug.keystore
          key: debug-keystore-v1

      - name: Cache Rebrickable CSVs
        uses: actions/cache@v6
        with:
          path: .catalog-cache
          key: catalog-v1-${{ runner.os }}-${{ github.run_id }}
          restore-keys: catalog-v1-${{ runner.os }}-

      - name: Build catalog
        run: python3 tools/build_catalog.py --cache-dir .catalog-cache --output app/src/main/assets/catalog.db.gz.bin

      - name: Python tests
        run: python3 -m unittest discover -s tools/tests -v

      - name: Catalog smoke checks
        run: |
          python3 - <<'PY'
          import gzip, sqlite3, tempfile, pathlib
          with tempfile.TemporaryDirectory() as td:
              db = pathlib.Path(td) / "catalog.db"
              with gzip.open("app/src/main/assets/catalog.db.gz.bin", "rb") as f:
                  db.write_bytes(f.read())
              con = sqlite3.connect(db)
              assert con.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
              assert con.execute("SELECT COUNT(*) FROM sets").fetchone()[0] > 25000
              assert con.execute("SELECT name FROM sets WHERE set_num='6939-1'").fetchone()[0] == "Saucer Centurion"
              assert con.execute("SELECT COUNT(*) FROM set_parts WHERE set_num='6939-1'").fetchone()[0] > 0
              print("catalog smoke checks passed")
          PY

      - name: Build, test and lint
        run: ./gradlew assembleRelease testDebugUnitTest lintDebug

      - name: Collect APK and mapping
        run: |
          version=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)
          mkdir -p dist
          cp app/build/outputs/apk/release/app-release.apk "dist/legomanager-${version}.apk"
          cp app/build/outputs/apk/release/app-release.apk dist/legomanager.apk
          gzip -c app/build/outputs/mapping/release/mapping.txt > dist/mapping.txt.gz
          echo "APK version: ${version}"

      - name: Upload artifacts
        uses: actions/upload-artifact@v7
        with:
          name: legomanager-apk
          path: dist/*
          if-no-files-found: error
          retention-days: 30

      - name: Rolling release (direct APK link)
        if: github.ref == 'refs/heads/main'
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          gh release delete latest --yes --cleanup-tag || true
          gh release create latest dist/legomanager.apk dist/mapping.txt.gz \
            --title "Continuous build" \
            --notes "Automatischer Build von main (${GITHUB_SHA}). Nur zum Testen; Mapping liegt bei." \
            --prerelease

      - name: Publish tagged release
        if: startsWith(github.ref, 'refs/tags/v')
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          gh release create "$GITHUB_REF_NAME" dist/legomanager-*.apk dist/mapping.txt.gz \
            --title "Lego Manager $GITHUB_REF_NAME" \
            --generate-notes
```

Hinweise: `assembleRelease` braucht das Debug-Keystore **vor** dem Gradle-Step
(daher Cache-Step). Bei Parallel-Pushes verhindert die Concurrency-Gruppe
kollidierende `latest`-Releases.

---

## 7. Risiken & Stolpersteine (kondensiert + neu)

- **Katalog-Extraktion beim Erststart:** atomar schreiben, Version in Prefs,
  halbe DB nie liegen lassen (PLAN.md §7) — UI-Hinweis mit „einmalig“.
- **APK-Größe:** `catalog.db.gz.bin` dominiert; M1-Messpunkt < 35 MB, sonst
  `part_colors` ausdünnen (nur Zeilen mit Bild/Element-ID) bevor weiter
  normalisiert wird.
- **R8:** im Zweifel mapping prüfen und gezielt keepen; nie blind
  `-dontobfuscate` setzen.
- **Rolling `latest`:** prerelease + Tag-URL nutzen; `releases/latest` bleibt
  damit für echte `v*`-Releases frei.
- **`latest`-Tag löschen/neu erstellen** braucht `contents: write` und
  `--cleanup-tag`; gelegentliches `|| true` ist bewusst (erster Lauf hat
  keinen alten Release).
- **Rebrickable-Lizenz:** vor Veröffentlichung der Katalogdaten im APK prüfen
  und Ergebnis dokumentieren (Attribution ist Pflicht, steht in App +
  Notices + README).
- **Wrapper:** `gradlew` muss `100755` bleiben (`git ls-files -s gradlew`).
- **Große Sets (1000+ Positionen):** keine O(n²) im Composable; Teileliste
  pro Set nur einmal laden und im Flow kombinieren (PLAN.md §7).
- **Suche:** LIKE über 29k Sets reicht locker; FTS5 erst wenn messbar träge.

---

## 8. Entschiedene Punkte (2026-12-23)

1. **Lizenz:** Apache-2.0 (wie `photoz`/`giteahub`), in M1 umgesetzt.
2. **Rebrickable-Bulk-Downloads:** dürfen in ein öffentliches APK eingebunden
   werden; Attribution ist in App, `THIRD_PARTY_NOTICES.md` und README
   sichtbar.
3. **Dynamic Color (Material You):** ja, als optionaler Toggle in M6.
4. **UI-Sprachen:** Deutsch **und** Englisch — `res/values/` = Englisch
   (Default), `res/values-de/` = Deutsch.
