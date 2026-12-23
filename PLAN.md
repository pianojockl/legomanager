# Implementierungsplan: LEGO-Set-Manager

**Ziel:** Android-App (Kotlin, nativ), mit der alte LEGO-Sets wieder aufgebaut
werden können: Set suchen → vollständige Teileliste sehen → gefundene Teile
erfassen → fehlende Teile aggregieren und exportieren.

**Dieses Dokument ist die Arbeitsanweisung für den umsetzenden Agenten auf
FreeBSD.** Die priorisierte Abarbeitungs-Roadmap inkl. CI-Details
(Rolling-Release-Direktlink, Minify-Strategie) steht in
[`ROADMAP.md`](ROADMAP.md). Die Analyse des Vorbilds steht in
[`docs/analyse-apk.md`](docs/analyse-apk.md). Die Referenzdateien (`_vorbild/`:
XAPK und Screenshots) werden bewusst **nicht** ins Repository aufgenommen und
wurden nach der Analyse gelöscht. Alles Wissenswerte steht in den beiden
Dokumenten.

---

## 0. Grundregeln und Randbedingungen

- **Arbeitsumgebung:** Code, Doku und Python-Datenpipeline werden auf **FreeBSD**
  gepflegt. **Android-Builds, Lint und Kotlin-Tests laufen ausschließlich in
  GitHub Actions** auf `ubuntu-latest`. Auf FreeBSD kein Android-SDK/JDK
  installieren und nicht versuchen, `./gradlew` lokal auszuführen.
- **Keine Fremdinhalte/Fremdkeys:** Weder API-Keys noch Assets, Icons, Texte
  oder UI 1:1 aus dem Vorbild-APK übernehmen. Die im Analyse-Dokument
  maskierten Rebrickable-/Brickset-Keys sind **tabu**. Unser Ansatz braucht
  keine API-Keys zur Laufzeit (siehe Datenstrategie).
- **Rebrickable-Attribution:** Die App muss Rebrickable als Datenquelle nennen
  (About-/Info-Bereich). Lizenzbedingungen (Attribution, ggf. Share-Alike der
  Bulk-Dumps) vor einer Veröffentlichung prüfen.
- **Nichts Generiertes einchecken:** `app/src/main/assets/catalog.db.gz.bin`, CSVs,
  `.catalog-cache/`, Build-Ausgaben und IDE-Dateien bleiben ignoriert
  (`.gitignore` ist bereits vorhanden).
- **Sprache:** UI-Texte auf **Deutsch und Englisch** (`res/values/` = Englisch
  als Default, `res/values-de/` = Deutsch); interne Doku auf Deutsch;
  Code/Kommentare dürfen englisch sein.
- **Commits:** In sinnvollen Schritten auf `main` committen. Nach jedem
  Meilenstein muss der CI-Workflow grün sein.

### Aktueller Repo-Stand

M1 ist umgesetzt (siehe [`ROADMAP.md`](ROADMAP.md)):
- Dokumentation: `PLAN.md`, `ROADMAP.md`, `docs/analyse-apk.md`, `README.md`,
  `LICENSE` (Apache-2.0), `THIRD_PARTY_NOTICES.md`, `.gitignore`
- Katalogpipeline: `tools/build_catalog.py` + `tools/tests/test_build_catalog.py`
- Android-Projekt: `settings.gradle.kts`, `build.gradle.kts`,
  `gradle.properties`, `gradle/libs.versions.toml`, `app/` (Skeleton,
  Theme hell/dunkel, adaptives Launcher-Icon, Platzhalter-UI, Deutsch/Englisch)
- CI: `.github/workflows/android.yml` mit Rolling Release `latest`
- Gradle-Wrapper: `gradlew` (executable), `gradlew.bat`,
  `gradle/wrapper/gradle-wrapper.jar` (Gradle 9.9.3)

`git remote -v`:
- `origin` → `ssh://git@gitta.pianojockl.org:22222/jockl/legomanager.git`
  (Push mit dem SSH-Key `opencode-s1`, z. B. über Host-Alias
  `gitta-opencode` oder `GIT_SSH_COMMAND='ssh -F ~/.ssh/config -o IdentitiesOnly=yes -i ~/.ssh/opencode-s1'`)
- `github` → `https://github.com/pianojockl/legomanager.git`
  (öffentliches Repo; GitHub Actions ist die CI)

Der Workflow liegt als Standard-GitHub-Actions-Workflow unter
`.github/workflows/` und nutzt die in den Nachbarprojekten (`photoz`,
`giteahub`) bewährten Action-Versionen. Nach jedem Push auf `main` bzw.
`github` muss der CI-Lauf grün sein.

---

## 1. Architekturentscheidungen (verbindlich)

- **App:** eine Modulstruktur `:app`, Package/Namespace `com.legomanager.app`,
  App-Name „Lego Manager“, `minSdk = 26`, `compileSdk = 37.2` (Release 37,
  Minor 2), `targetSdk = 37`.
- **Stack:** Kotlin + Jetpack Compose + Material 3, Navigation Compose,
  ViewModel/StateFlow, Coroutines, Coil 3 (Bilder), Room + KSP (Nutzerdaten),
  `SQLiteDatabase` read-only für den Katalog.
- **Versionen (an die bewährten Nachbarprojekte `photoz`/`giteahub` angeglichen, Stand 2026-12):**
  - Gradle Wrapper: **9.9.3**
  - Android Gradle Plugin: **9.5.3** (mit integriertem Kotlin; kein separates
    `org.jetbrains.kotlin.android`-Plugin anwenden)
  - Kotlin (Compose-Compiler-Plugin): **2.5.0** — hebt über die
    Root-`plugins`-Zeile die Built-in-KGP-Version von AGP 9.5 an; nötig, weil
    Coil 3.7.0 `kotlin-stdlib` 2.5.0 verlangt (KGP 2.2.10 kann deren Metadaten
    nicht lesen)
  - KSP: **2.3.16** (KSP-2.3-Linie, unabhängig von der Kotlin-Version)
  - Compose BOM: **2026.12.00** (benötigt mindestens API 37.1, daher
    `compileSdk = 37.2`); `material3`, `material-icons-extended`,
    `ui-tooling-preview`, `debugImplementation ui-tooling`
  - `androidx.core:core-ktx`: **1.19.1**
  - `androidx.activity:activity-compose`: **1.13.0**
  - `androidx.lifecycle:lifecycle-runtime-ktx`,
    `lifecycle-viewmodel-compose`: **2.11.1**
  - `androidx.navigation:navigation-compose`: **2.10.2**
  - `androidx.room:room-runtime`, `room-ktx`: **2.8.5**;
    KSP `androidx.room:room-compiler:2.8.5`
  - `io.coil-kt.coil3:coil-compose`, `coil-network-okhttp`: **3.7.0**
  - JUnit 4 für Unit-Tests (4.13.2)
  - Java/Kotlin-Ziel: JVM 17; CI läuft mit Temurin JDK 21
- **Katalog:** Read-only-SQLite-Datei `catalog.db.gz.bin` als Asset (AAPT entfernt bei `.gz`-Assets Endung und entpackt sie, daher `.gz.bin`); wird beim
  ersten Start (oder nach App-Update) nach `filesDir/catalog.db` entpackt.
  Kein Room für den Katalog (zu groß, read-only).
- **Fortschritt:** Room-Datenbank `progress.db`, strikt getrennt vom Katalog,
  damit Katalog-Updates den Fortschritt nicht zerstören.
- **Datenquelle:** Rebrickable-Bulk-Downloads
  (`https://cdn.rebrickable.com/media/downloads/<name>.csv.gz`). Kein
  Laufzeit-API-Key, keine Online-Suche nötig. Bilder werden zur Laufzeit vom
  Rebrickable-CDN geladen (Coil-Cache, Platzhalter offline).

---

## 2. Datenpipeline: `tools/build_catalog.py`

**Sprache:** Python 3 (nur Standardbibliothek, FreeBSD- und CI-kompatibel).
Aufruf:

```sh
python3 tools/build_catalog.py \
  --cache-dir .catalog-cache \
  --output app/src/main/assets/catalog.db.gz.bin
```

Optionen: `--force-download` (Cache ignorieren), `--no-download` (nur Cache
verwenden; für Tests/Offline), `--max-sets N` optional für schnelle
Testläufe (nicht für CI-Artefakt nötig).

### 2.1 Download

Dateien (alle unter `https://cdn.rebrickable.com/media/downloads/`):

| Datei | Zweck |
|---|---|
| `sets.csv.gz` | Sets: `set_num,name,year,theme_id,num_parts,img_url` |
| `inventories.csv.gz` | `id,version,set_num` |
| `inventory_parts.csv.gz` | `inventory_id,part_num,color_id,quantity,is_spare,img_url` |
| `inventory_sets.csv.gz` | optional, nicht für MVP nötig |
| `parts.csv.gz` | `part_num,name,part_cat_id,part_material` |
| `part_categories.csv.gz` | `id,name` |
| `colors.csv.gz` | `id,name,rgb,is_trans,num_parts,...` |
| `themes.csv.gz` | `id,name,parent_id` |
| `elements.csv.gz` | `element_id,part_num,color_id,design_id` |

- Cache: Datei existiert und > 0 Bytes → nicht neu laden (außer
  `--force-download`). Download atomar in Temp-Datei und umbenennen.
- HTTP mit User-Agent (z. B. `LegoManagerCatalogBuilder/1.0`), Timeout,
  sinnvolle Fehlermeldung bei fehlendem Netz.
- `gzip.open(..., "rt", encoding="utf-8", newline="")` + `csv.reader`
  (schneller als `DictReader`).

### 2.2 Normalisierung

1. **Sets:** alle Zeilen aus `sets.csv` (ca. 28.989).
2. **Themes:** `themes.csv` in Map `id -> (name, parent_id)`; `full_name`
   rekursiv als `"Parent > Child"` (Zyklus-/fehlende Parent-Absicherung:
   einfach den vorhandenen Namen verwenden).
3. **Farben:** `colors.csv`: `id`, `name`, `rgb` (z. B. `05131D`),
   `is_trans` (`True`/`False` → 1/0).
4. **Teile:** `parts.csv` + Kategorien aus `part_categories.csv`:
   `part_num`, `name`, `category_id`, `category_name`, `material`.
5. **Inventare:** Nur `set_num` verwenden, die in `sets.csv` vorkommen
   (`inventories.csv` enthält auch `fig-…`-Minifiguren). Pro `set_num` das
   **neueste Inventar** wählen: Maximum nach `(int(version), int(id))`.
   Daraus Map `latest_inventory_id -> set_num`.
6. **Inventar-Teile:** `inventory_parts.csv` streamen:
   - nur `inventory_id` in `latest_inventory_id`
   - nur `is_spare == "False"` (Ersatzteile sind nicht für den Aufbau nötig)
   - Schlüssel `(set_num, part_num, color_id)`; Mengen addieren, falls
     Duplikate vorkommen (unique laut Daten, aber defensiv summieren)
   - Bild-URL `img_url` pro `(part_num, color_id)` merken, falls nicht leer
     (deterministisch: erste nicht-leere URL, oder lexikografisch kleinste)
   - Erwartete Größenordnung: ca. 1,34 Mio. Zeilen in `set_parts`.
7. **Element-IDs:** `elements.csv` streamen, Map
   `(part_num, color_id) -> sortierte Liste element_id`; in
   `part_colors.element_ids` als CSV-String speichern (z. B.
   `"300126,4109790"`). Für Teile ohne `part_colors`-Bild aber mit
   Element-ID trotzdem `part_colors`-Zeile anlegen (`img_url` NULL).
8. **Teile ohne `parts.csv`-Eintrag:** In `set_parts` belassen; App zeigt
   Fallback-Name = `part_num`. `part_colors` ggf. vorhanden.

### 2.3 SQLite-Zielschema (Version 1)

```sql
CREATE TABLE meta (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL
);
-- meta: schema_version=1, source=rebrickable-downloads

CREATE TABLE themes (
  id INTEGER PRIMARY KEY,
  name TEXT NOT NULL,
  parent_id INTEGER,
  full_name TEXT NOT NULL
);

CREATE TABLE sets (
  set_num TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  year INTEGER,
  theme_id INTEGER,
  theme_name TEXT,
  num_parts INTEGER,
  img_url TEXT
);

CREATE TABLE colors (
  id INTEGER PRIMARY KEY,
  name TEXT NOT NULL,
  rgb TEXT NOT NULL,
  is_trans INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE parts (
  part_num TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  category_id INTEGER,
  category_name TEXT,
  material TEXT
);

CREATE TABLE part_colors (
  part_num TEXT NOT NULL,
  color_id INTEGER NOT NULL,
  img_url TEXT,
  element_ids TEXT,
  PRIMARY KEY (part_num, color_id)
) WITHOUT ROWID;

CREATE TABLE set_parts (
  set_num TEXT NOT NULL,
  part_num TEXT NOT NULL,
  color_id INTEGER NOT NULL,
  quantity INTEGER NOT NULL,
  PRIMARY KEY (set_num, part_num, color_id)
) WITHOUT ROWID;

CREATE INDEX idx_sets_name ON sets(name COLLATE NOCASE);
```

- Aufbau mit `PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;
  PRAGMA temp_store=MEMORY;` in einer Transaktion; `executemany` in Batches
  (z. B. 20.000 Zeilen).
- `parts.name`/`colors.name` NOT NULL sicherstellen (Fallbacks).
- Ausgabe: erst unkomprimierte Temp-SQLite, dann deterministisch gzippen mit
  `gzip.GzipFile(filename="", mode="wb", fileobj=out, mtime=0)` (Level 9).
  Danach Temp-Datei löschen. Ausgabe-Verzeichnis anlegen.
- Abschluss-Log (stdout): Anzahl Sets, `set_parts`, `part_colors`, Größe
  unkomprimiert/komprimiert, Laufzeit.
- Sanity-Checks im Skript: `PRAGMA integrity_check` == `ok`;
  `set_parts`-Anzahl > 1.000.000; komprimierte Datei nicht leer; sonst Exit 1.

### 2.4 Tests: `tools/tests/test_build_catalog.py`

`unittest` mit kleinen Fixture-CSVs (in `tempfile.TemporaryDirectory`, als
`.csv.gz` schreiben; Test kann Funktionen aus `build_catalog.py` direkt
importieren oder Script mit `--no-download --cache-dir ...` aufrufen):
- Neueste Inventarversion gewinnt (Version 2 schlägt Version 1).
- `fig-…`-Inventare werden ignoriert.
- `is_spare=True` wird ausgeschlossen.
- Doppelte `(set, part, color)` werden summiert.
- Element-IDs mehrerer Zeilen landen sortiert/kommagetrennt in `part_colors`.
- Theme-`full_name`-Pfad funktioniert.
- Schema/Determinismus: zweimal bauen ergibt identische Bytes (gzip
  `mtime=0`, sortierte Inserts).

Tests müssen auf FreeBSD mit `python3 -m unittest discover -s tools/tests -v`
laufen. Keine externen Python-Pakete.

**Messpunkt M1:** Tatsächliche Größe von `catalog.db.gz.bin` messen und im
Abschlussbericht notieren. Ziel < 35 MB. Falls deutlich größer: zuerst prüfen,
ob `part_colors`-Bilder/Element-IDs unnötig groß sind (nur Zeilen mit
Bild/Element-ID speichern); erst dann über weitere Normalisierung nachdenken.

---

## 3. Android-Projekt

### 3.1 Gradle-Dateien

**`settings.gradle.kts`**
- `pluginManagement`/`dependencyResolutionManagement` mit `google()`,
  `mavenCentral()`, `gradlePluginPortal()`;
  `repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)`;
  `rootProject.name = "LegoManager"`, `include(":app")`.

**Root `build.gradle.kts`**
- Plugins mit `apply false` (analog `photoz`): `com.android.application` 9.5.3,
  `org.jetbrains.kotlin.plugin.compose` 2.5.0,
  `com.google.devtools.ksp` 2.3.16.
  Kein `org.jetbrains.kotlin.android` (AGP 9 bringt Kotlin integriert mit).

**`gradle.properties`**
```properties
org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

**`app/build.gradle.kts`**
- `namespace = "com.legomanager.app"`, `applicationId = "com.legomanager.app"`,
  `versionCode = 1`, `versionName = "0.1.0"`, `minSdk = 26`, `targetSdk = 37`,
  `compileSdk = 37` mit `minorApiLevel = 2` (AGP-9-DSL wie in `photoz`).
- `compileOptions` JVM 17 (AGP-9-eigene Kotlin-Konfiguration analog `photoz`).
- **Release-Build von Beginn an minifiziert** (`isMinifyEnabled = true`,
  `isShrinkResources = true`, Default-Proguard-File +
  `proguard-rules.pro`), in CI mit dem Debug-Keystore signiert, damit die
  Test-APKs über alte Installationen aktualisieren; `debug`-Build bleibt
  unminified. `mapping.txt` immer als Artifact/Release-Asset mitliefern
  (Details: `ROADMAP.md` Abschnitt 2.2).
- `buildFeatures { compose = true; buildConfig = true }` (BuildConfig für
  Katalog-Extraktionsversion).
- Abhängigkeiten wie in Abschnitt 1; `implementation(platform("androidx.compose:compose-bom:2026.12.00"))`.
- `packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"`.
- Keine `local.properties` einchecken.

### 3.2 Manifest, Theme, Icon

- `AndroidManifest.xml`: `INTERNET`-Permission; `MainActivity` als
  Launcher (`exported=true`), Theme `@style/Theme.LegoManager`.
- `res/values/themes.xml`: Parent `@android:style/Theme.Material.Light.NoActionBar`,
  Statusbar/Navigationsbar passend; Compose-Theme in `ui/theme/Theme.kt`
  (Material 3, eigenständige Farbwelt z. B. Dunkelblau/Gelb/Weiß, Light-Mode
  für MVP; Dark Mode optional).
- Launcher-Icon: adaptives Vektor-Icon (`mipmap-anydpi-v26/ic_launcher.xml`,
  `drawable/ic_launcher_foreground.xml`, Hintergrundfarbe) – keine PNGs nötig
  (minSdk 26).
- App-Name-String „Lego Manager“; alle UI-Strings in `res/values/strings.xml`.

### 3.3 Paketstruktur (`app/src/main/java/com/legomanager/app/`)

```
MainActivity.kt
LegoManagerApp.kt          # Scaffold/NavHost/VMs, Theme
data/catalog/
  CatalogDatabase.kt       # Asset entpacken, open read-only, Queries
  CatalogModels.kt         # SetSummary, SetPartRow
data/progress/
  ProgressDatabase.kt      # RoomDatabase
  TrackedSetEntity.kt, PartProgressEntity.kt, ProgressDao.kt
data/LegoRepository.kt     # verbindet Katalog + Fortschritt, Flows
domain/
  Models.kt                # SetPart, TrackedSet, MissingPart, MissingOccurrence
  ProgressCalculator.kt    # reine Berechnungen (testbar)
ui/theme/Theme.kt
ui/AppViewModel.kt         # oder getrennte Home/Detail/Missing VMs
ui/home/HomeScreen.kt
ui/detail/SetDetailScreen.kt
ui/missing/MissingPartsScreen.kt
ui/components/...          # SetCard, PartRow, ColorDot, EmptyState
```

### 3.4 Katalog zur Laufzeit

**`CatalogDatabase.kt`:**
- Konstanten: `ASSET_NAME = "catalog.db.gz"`, `DB_NAME = "catalog.db"`,
  `CATALOG_SCHEMA_VERSION = 1`.
- `suspend fun ensurePrepared()` (auf `Dispatchers.IO`):
  - Datei `File(context.filesDir, "catalog.db")`.
  - SharedPreferences `"catalog"`: `catalog_version_code` und
    `catalog_schema_version`.
  - Wenn Datei fehlt ODER gespeicherte Version !=
    `BuildConfig.VERSION_CODE`/Schema: aus `assets.open("catalog.db.gz")`
    via `GZIPInputStream` in Temp-Datei entpacken, atomar umbenennen
    (`File.renameTo`), Prefs aktualisieren.
  - `SQLiteDatabase.openDatabase(path, null, OPEN_READONLY)` cachen (Lazy,
    thread-sicher).
- Query-Methoden (`suspend`, `Dispatchers.IO`):
  - `searchSets(query: String, limit: Int = 200): List<SetSummary>`
    - Trimmen; leer → leere Liste.
    - `%query%` für `set_num` und `name` (`LIKE ? COLLATE NOCASE`);
      Sortierung: exakte `set_num`-Übereinstimmung zuerst, dann Präfix
      `set_num LIKE 'query%'`, dann `year DESC, name COLLATE NOCASE`.
    - optional Tokens (durch Leerzeichen getrennt, AND-Verknüpfung über
      `(set_num LIKE ? OR name LIKE ?)`) – wenn einfach, direkt umsetzen.
  - `getSet(setNum): SetSummary?`
  - `getSetParts(setNum): List<CatalogPart>` mit SQL:
    ```sql
    SELECT sp.part_num,
           COALESCE(p.name, sp.part_num) AS part_name,
           sp.color_id,
           COALESCE(c.name, '?') AS color_name,
           COALESCE(c.rgb, '808080') AS rgb,
           COALESCE(c.is_trans, 0) AS is_trans,
           sp.quantity,
           pc.img_url,
           pc.element_ids
    FROM set_parts sp
    LEFT JOIN parts p ON p.part_num = sp.part_num
    LEFT JOIN colors c ON c.id = sp.color_id
    LEFT JOIN part_colors pc
      ON pc.part_num = sp.part_num AND pc.color_id = sp.color_id
    WHERE sp.set_num = ?
    ORDER BY part_name COLLATE NOCASE, color_name COLLATE NOCASE
    ```
  - Optional `getPartOccurrences(setNum)` später; für MVP nicht nötig.

**Datenklassen:** `SetSummary(setNum, name, year, themeName, numParts, imgUrl)`,
`CatalogPart(partNum, partName, colorId, colorName, rgb, isTrans, quantity,
imgUrl, elementIds)`.

### 3.5 Fortschritt (Room)

Entities/Tabellen:
```kotlin
@Entity(tableName = "tracked_sets")
data class TrackedSetEntity(
  @PrimaryKey val setNum: String,
  val addedAt: Long
)

@Entity(
  tableName = "part_progress",
  primaryKeys = ["setNum", "partNum", "colorId"]
)
data class PartProgressEntity(
  val setNum: String,
  val partNum: String,
  val colorId: Int,
  val foundQty: Int,
  val updatedAt: Long
)
```
`ProgressDao` (`@Dao`, suspend/Flow):
- `observeTrackedSetNums(): Flow<List<String>>`
- `observeAllProgress(): Flow<List<PartProgressEntity>>`
- `getProgressForSet(setNum): List<PartProgressEntity>`
- `upsertTracked(setNum, addedAt)`
- `deleteTracked(setNum)`
- `upsertProgress(entity)` / `deleteProgress(setNum, partNum, colorId)`
- `deleteAllProgressForSet(setNum)`
- `@Transaction suspend fun untrackSet(setNum)` (beides löschen)

`ProgressDatabase : RoomDatabase` (`progress.db`, Version 1, `exportSchema=false`),
Singleton im Repository/Application.

### 3.6 Repository & Domain

**Room-Modelle:** `SetPart(partNum, name, colorId, colorName, rgb, isTrans,
required, imgUrl, elementIds, found)` mit `missing = (required - found)
.coerceAtLeast(0)`, `complete = found >= required`.
`TrackedSet(set: SetSummary, totalRequired: Int, totalFound: Int,
missingQty: Int)`; `MissingOccurrence(setNum, setName, missingQty)`;
`MissingPart(partNum, name, colorId, colorName, rgb, isTrans, imgUrl,
missingQty, occurrences: List<MissingOccurrence>)`.

**`LegoRepository`** (Application-weit geteilt, `Context`):
- `suspend fun searchSets(query)` → Katalog.
- `suspend fun getSetDetail(setNum): SetDetail?` → Set + Teile aus Katalog +
  Fortschritt (found = progress oder 0, clamped auf `required`).
- `suspend fun setFound(setNum, partNum, colorId, found: Int)`:
  - clamp 0..required (required aus Katalog, oder im UI-State prüfen)
  - automatisch `tracked_sets`-Eintrag anlegen, falls noch nicht vorhanden
  - found == 0 → Progress-Zeile löschen, sonst upserten
- `suspend fun setTracked(setNum, tracked: Boolean)`:
  - true: nur tracked_sets anlegen
  - false: `untrackSet` (löscht auch Fortschritt!)
- `fun observeTrackedSets(): Flow<List<TrackedSet>>`: `observeTrackedSetNums`
  + `observeAllProgress`; pro Set Katalog-Set + `getSetParts` (IO) laden,
    Fortschritt anwenden, Fortschritt/Missing berechnen. Ergebnis sortieren
    nach `addedAt` absteigend (addedAt aus Entity mitnehmen).
- `fun observeMissingParts(): Flow<List<MissingPart>>`: alle tracked Sets +
  ihre Teile laden, für jede Zeile mit `missing > 0` nach
  `(partNum, colorId)` aggregieren:
  - `missingQty` summieren
  - `occurrences` pro Set mit dessen Missing-Menge füllen
  - Sortierung `name.lowercase()`, dann `colorName.lowercase()`
- `suspend fun missingAsText(): String` (z. B.
  ```
  Fehlende LEGO-Teile (12 Stück)
  - 2× Brick 2 x 2, Schwarz [6939-1: 2]
  ...
  ```) – oder reine Funktion in `domain` + Test.

**Wichtig:** Keine Query-Ergebnisse in der UI-Thread blockieren; alle
Katalog-/Room-Zugriffe in `Dispatchers.IO` bzw. Room-eigenem Dispatcher.
Bei schnellen +/−-Klicks: UI-State optimistisch aktualisieren und Schreibvorgänge
serialisieren (z. B. `Mutex` im ViewModel), damit die Reihenfolge stimmt.

**Reine Domänenfunktionen (`ProgressCalculator.kt`):**
- `calculateSetProgress(required: Int, found: Int): Float`
- `applyFoundCounts(parts, progressMap)`
- `aggregateMissing(trackedSets: List<Pair<SetSummary, List<SetPart>>>): List<MissingPart>`
- Unit-Tests in `app/src/test/java/...` (JUnit 4): normale Fälle,
  Übererfassung clamped, mehrere Sets mit gleichem Teil/Farbe, Sets mit 0
  Pflichtteilen (7 Sets ohne Inventar → Fortschritt 0, keine Division durch 0).

### 3.7 UI-Spezifikation

Navigation (`NavHost`): Routen `home`, `missing`, `set/{setNum}`
(`setNum` URL-encoden/decodieren, `NavType.StringType`).
Bottom Navigation nur auf `home`/`missing` (Tabs „Sets“, „Fehlende Teile“).

**StartCatalogGate:** Beim App-Start `repo.prepareCatalog()` (IO) ausführen.
Solange nicht fertig: zentrierter Spinner + „Katalog wird vorbereitet …“.
Fehler: Fehlertext + Retry-Button.

**HomeScreen:**
- TopAppBar (Titel „Lego Manager“, Farben Primary/White).
- Suchfeld (`OutlinedTextField`, Leading Search-Icon, Clear-Button,
  Placeholder „Set-Nummer oder Name suchen …“), Query im ViewModel als
  `StateFlow`; Suche debounced (~250 ms) via `flatMapLatest` oder bei jeder
  Änderung auf IO (29k Sets sind schnell; debounce reicht).
- Query leer:
  - Überschrift „Meine Sets“; Liste der `TrackedSet`s: Karte mit Setbild
    (Coil `AsyncImage`, 96×72 dp, `ContentScale.Fit`, grauer Platzhalter),
    Set-Nummer fett, Name, „Jahr · Theme · X Teile“, lineare
    Fortschrittsanzeige + `%` und „N fehlen“ bzw. „Vollständig“.
  - Wenn keine Sets verfolgt: Empty-State mit Icon + Hinweis
    „Suche nach einer Set-Nummer (z. B. 6939-1) oder einem Namen.“
- Query nicht leer:
  - Ergebnisliste (max. 200) mit gleicher Karte; falls verfolgt:
    Fortschritt/Markierung anzeigen; sonst „X Teile“.
  - Keine Treffer: „Keine Sets gefunden“.
- Tap auf Karte → `set/{encoded}`.

**SetDetailScreen:**
- `LaunchedEffect(setNum) { vm.load(setNum) }`; ViewModel hält
  `SetDetailUiState(setNum, loading, error, set, tracked, parts, filter)`.
- TopAppBar: Zurück-Pfeil, Titel `setNum` (groß) + Name (klein, ellipsiert),
  Action-Icon Lesezeichen (Bookmark/BookmarkBorder) zum expliziten
  Verfolgen/Entfernen; bei Entfernen `AlertDialog` („Fortschritt wird
  gelöscht“) bestätigen.
- Kopfkarte: Bild 120×90 dp, Name, `setNum · Jahr · Theme`, lineare
  Fortschrittsanzeige, „X von Y Teilen gefunden · Z %“, darunter
  Fehlende Anzahl bzw. „Alle Teile gefunden 🎉“ (ohne Emoji ok).
- Filterzeile: `Switch` „Nur unvollständige Teile“ + Zähler
  „N komplett / M Positionen“.
- Teileliste (`LazyColumn`, Key = `partNum + ":" + colorId`):
  - Bild 56 dp (`AsyncImage`, Platzhalter-Icon `Extension`)
  - Name (max. 2 Zeilen, ellipsis), Farbpunkt (12 dp Kreis, Hex aus `rgb`,
    bei transparent ggf. Alpha 0.6 + Rand) + Farbname
  - rechts: runder −-Button (disabled bei 0), Text
    `found / required` (orange/braun wenn unvollständig, grün wenn komplett),
    runder +-Button (disabled bei required), Häkchen-Button: wenn
    unvollständig → setzt auf `required` (`Outlined.CheckCircle`); wenn
    komplett → setzt auf 0 (`Filled.CheckCircle`, grün).
  - Accessible contentDescriptions auf Deutsch.
  - Farben: `rgb` 6-stellig hex → `Color(0xFF000000 or parseLong(rgb,16))`,
    bei Parsing-Fehler grau.
- Änderung: ViewModel `onFoundChange(partNum, colorId, newFound)` →
  optimistisches State-Update + Repository `setFound` (serialisiert) +
  `tracked = true`.
- „Nur unvollständige“ filtert auf `missing > 0`; wenn leer → Hinweis
  „Alle Teile dieses Sets sind vollständig.“

**MissingPartsScreen:**
- Beobachtet `observeMissingParts()`.
- TopAppBar „Fehlende Teile“; Action Copy-Icon, wenn Liste nicht leer:
  Clipboard-Text via `missingAsText()` + Toast „Liste kopiert“.
- Kopfzeile/Karte: „X fehlende Teile in Y Positionen“ (Summe `missingQty`,
  Anzahl Zeilen) + Hinweis „N Sets verfolgt“.
- Zeilen wie Teileliste, aber read-only: Bild, Name, Farbpunkt + Farbe,
  rechts `X×` (groß, orange) und „fehlt“; darunter
  „Fehlt in: 6939-1 (2×), 6989-1 (1×)“.
- Empty States: keine verfolgten Sets → Hinweis + Button zu „Sets“;
  verfolgte Sets, aber nichts fehlt → „Alle Teile deiner Sets sind
  vollständig.“

**About/Attribution:** Erreichbar über Info-Icon im Home-TopAppBar (oder
Menü): Text „Katalogdaten: Rebrickable (https://rebrickable.com). Kein
offizielles LEGO-Produkt.“ + Katalogversion (`catalogSchemaVersion` aus
`meta`/Konstante). Minimal halten, aber Attribution muss sichtbar sein.

### 3.8 Ressourcen und Qualität

- Coil: `AsyncImage(model = ImageRequest.Builder(context).data(url)
  .crossfade(true).build(), ...)`; bei `imgUrl == null` direkt Icon zeigen.
- Keine harten Fehler bei Bildladefehlern (Coil zeigt Fehler/leer; grauer
  Hintergrund bleibt).
- Strings aus `strings.xml`; Formatierungen über `stringResource` mit Args
  (oder `context.getString`).
- Edge-to-Edge mit `enableEdgeToEdge()`; Scaffold-Insets berücksichtigen
  (Material 3 macht das weitgehend). Statusbar zum dunkelblauen TopAppBar
  passend (helle Icons).
- `LazyColumn` mit stabilen Keys, `contentPadding`; keine verschachtelten
  scrollbaren Container.
- Große Sets (1000+ Positionen) flüssig: keine teuren O(n²)-Berechnungen im
  Composable; Berechnung im ViewModel/Repository.

---

## 4. Tests

### Python (auf FreeBSD und CI)
```sh
python3 -m unittest discover -s tools/tests -v
```

### Kotlin/JVM (in CI, ggf. auch lokal falls JDK vorhanden – nicht nötig)
- `ProgressCalculatorTest`: 
  - Fortschritt 0/0 → 0.0
  - komplette/unvollständige Teile, Missing-Summe
  - Aggregation mehrerer Sets mit gleicher `(partNum, colorId)`
  - `found` clamping
  - Textformat `missingAsText` (deterministische Reihenfolge)

### Smoke-Test des Katalogs (CI)
Nach `build_catalog.py` im CI optional per Python:
- `sqlite3` Datei öffnen, `integrity_check` = ok
- `SELECT COUNT(*) FROM sets` > 25000
- `SELECT part_num, name FROM sets WHERE set_num='6939-1'` liefert
  `Saucer Centurion`
- `SELECT COUNT(*) FROM set_parts WHERE set_num='6939-1'` > 0

---

## 5. GitHub Actions Workflow (`.github/workflows/android.yml`)

Trigger: `push` auf `main` und Tags `v*`, `pull_request`, `workflow_dispatch`.
Job `build` auf `ubuntu-latest`, `timeout-minutes: 30`,
`permissions: contents: write` (für Releases bei Tags), Concurrency-Gruppe
wie in den Nachbarprojekten (`cancel-in-progress: true`).
Schritte (Reihenfolge, Action-Versionen wie in `photoz`/`giteahub`):

1. `actions/checkout@v7`
2. `actions/setup-java@v6` mit `distribution: temurin`, `java-version: "21"`
3. `gradle/actions/setup-gradle@v6`
4. `android-actions/setup-android@v4`
5. SDK-Komponenten: `sdkmanager --install "platforms;android-37.2"
   "build-tools;36.0.0" "platform-tools"`
6. Cache für den Debug-Keystore (`actions/cache@v6`, Pfad
   `~/.android/debug.keystore`, Key `debug-keystore-v1`), damit Debug-APKs
   über bestehende Installationen aktualisiert werden können.
7. Cache für `.catalog-cache` (`actions/cache@v6`), Key z. B.
   `catalog-v1-${{ runner.os }}-${{ github.run_id }}` mit Restore-Key
   `catalog-v1-${{ runner.os }}-` (oder key nach Kalenderwoche/Tag; Cache
   darf veralten, `build_catalog.py` lädt fehlende Dateien nach).
8. `python3 tools/build_catalog.py --cache-dir .catalog-cache --output app/src/main/assets/catalog.db.gz.bin`
9. `python3 -m unittest discover -s tools/tests -v`
10. Katalog-Smoke-Checks (siehe Abschnitt 4) – z. B. inline `python3 - <<'PY'`.
11. `./gradlew assembleRelease testDebugUnitTest lintDebug` — das ausgelieferte
    APK ist der **minifizierte Release-Build** (R8 + Resource-Shrinking,
    in CI mit dem gecachten Debug-Keystore signiert); der `debug`-Build
    bleibt für die Entwicklung unminified (Wrapper bleibt die Quelle der
    Gradle-Version).
12. Artefakte sammeln:
    - `dist/legomanager-<version>.apk` (versioniert, aus
      `app/build/outputs/apk/release/app-release.apk`)
    - `dist/legomanager.apk` (fester Name für den Rolling-Release-Direktlink)
    - `dist/mapping.txt.gz` (aus `app/build/outputs/mapping/release/mapping.txt`)
13. `actions/upload-artifact@v7`:
    - Name `legomanager-apk`
    - Pfad `dist/*`
    - `if-no-files-found: error`, `retention-days: 30`
14. **Rolling Release `latest`** bei jedem Push auf `main`:
    `gh release delete latest --yes --cleanup-tag || true`, danach
    `gh release create latest dist/legomanager.apk dist/mapping.txt.gz
    --title "Continuous build" --prerelease` → stabiler Direktlink:
    `https://github.com/pianojockl/legomanager/releases/download/latest/legomanager.apk`
    (konkrete YAML-Vorlage: `ROADMAP.md` Abschnitt 6).
15. Bei Tags `v*`: `gh release create "$GITHUB_REF_NAME"
    dist/legomanager-<version>.apk dist/mapping.txt.gz
    --title "Lego Manager $GITHUB_REF_NAME" --generate-notes`
    (`GH_TOKEN: ${{ github.token }}`); Release-Signing über Secrets erst später.

### Rolling Release „latest“ (Direktlink je Iteration)
- Nach **jeder Iteration** soll der Nutzer das APK ohne GitHub-Login
  herunterladen können: prerelease-Tag `latest`, feste Dateinamen, dadurch
  immer derselbe Link (siehe oben).
- `--prerelease` hält `releases/latest` für echte `v*`-Releases frei; der
  Direktlink nutzt die Tag-URL und ist davon unabhängig.
- Pflicht für den Agenten: den Link nach jeder Iteration im Bericht nennen
  (Template `ROADMAP.md` 5.7).

### Minify ab Beginn (Entscheidung)
- Release-Variant minifiziert (R8 + `isShrinkResources`), debug-Variante
  unminified; `mapping.txt.gz` immer mit ausliefern (Stacktraces bleiben
  deobfuszierbar).
- Pro: kleinerer Code-Anteil, Keep-Rule-Probleme fallen früh auf, kleinere
  Downloads. Contra: +30–60 s Buildzeit, obfuszierte Traces (durch Mapping
  behoben). Die APK-Größe dominiert der Katalog (`catalog.db.gz.bin`) — R8
  schrumpft vor allem den Code-Teil.

**Wichtig für den Agenten:** Nach dem Anlegen des Workflows sofort nach
GitHub pushen (Remote `github`) und CI-Ergebnis abwarten/prüfen. Zusätzlich
wird `main` nach gitta gepusht (`origin`, SSH-Key `opencode-s1`). Keine
lokale Android-Toolchain auf FreeBSD erzwingen.

### Lizenz und Attribution (öffentliches Repo)
- `LICENSE` (analog Nachbarprojekte Apache-2.0, falls nicht anders gewünscht)
  und `THIRD_PARTY_NOTICES.md` anlegen; darin Rebrickable-Bulk-Downloads,
  AndroidX/Compose/Room/Coil/Kotlin und JUnit aufführen.
- In der App sichtbare Rebrickable-Attribution und Disclaimer „Kein offizielles
  LEGO-Produkt.“ (siehe Abschnitt 3.7).

---

## 6. Meilensteine mit Abnahmekriterien

### M1 – CI-Grundgerüst + Katalogpipeline (abgeschlossen)
- [x] `tools/build_catalog.py` + `tools/tests/test_build_catalog.py`
- [x] `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`,
      `app/build.gradle.kts`, Manifest, Theme, Launcher-Icon,
      `MainActivity` mit Platzhalter-Composable („Lego Manager“)
- [x] `.github/workflows/android.yml` (inkl. Rolling Release `latest`)
- [x] Python-Tests lokal auf FreeBSD grün
- [x] CI grün auf GitHub: Katalog wird gebaut, Smoke-Checks ok,
      `assembleRelease testDebugUnitTest lintDebug` laufen, Artifact
      `legomanager-apk` vorhanden
- [x] Rolling-Release `latest` existiert und der Direktlink
      `https://github.com/pianojockl/legomanager/releases/download/latest/legomanager.apk`
      liefert eine installierbare (minifizierte, debug-signierte) APK
- [x] `git status` sauber (keine `catalog.db.gz.bin`, keine `.catalog-cache`)

**Messpunkt M1:** `catalog.db.gz.bin` = 13,88 MiB (51,2 MiB roh), 29.001 Sets,
1.261.142 `set_parts`-Zeilen; APK 15,6 MB inkl. Katalog und Mapping.

**Abnahme:** APK über den Rolling-Release-Direktlink herunterladbar und
installierbar; App startet mit Platzhalter-UI.

### M2 – Katalog laden & Sets suchen (abgeschlossen)
- [x] `CatalogDatabase` inkl. Asset-Extraktion/Versionierung + Queries
- [x] Datenklassen, Repository-Grundgerüst
- [x] HomeScreen mit Suchfeld, Ergebnisliste (Coil-Bilder, Platzhalter),
      Lade-/Fehler-/Empty-Zustände
- [x] Klick öffnet Platzhalter-Detail (oder Detail kommt direkt in M3)
- [x] CI grün; Suchergebnisse für `6939-1`/„Saucer“ sichtbar

**Hinweis:** Bottom-Navigation („Fehlende Teile“-Tab) wurde bewusst auf M4
verschoben, wenn der echte Missing-Screen existiert.

**Abnahme:** App entpackt Katalog beim Erststart, Suche liefert Sets
(offline, ohne Netz), Setbilder laden online.

### M3 – Fortschritt & Set-Detail (abgeschlossen)
- [x] Room-DB/DAO/Repository + `ProgressCalculator` + Unit-Tests
- [x] SetDetailScreen mit Kopfkarte, Teileliste, +/−, Häkchen,
      FilterChips (Alle/Fehlend/Vollständig statt Switch), Verfolgen/Entfernen
- [x] Automatisches Verfolgen beim ersten Zähler-Klick; Persistenz über
      Neustart (Room)
- [x] „Meine Sets“ auf Home mit Fortschritt/Missing
- [x] CI grün

**Hinweis:** Haptik auf −/+/✓; Detail-VM schreibt optimistisch + seriell
(`Mutex`); `getSetParts` wird pro Set im Repository gecacht.

**Abnahme:** Teilezähler ändern, App beenden/öffnen → Zustand bleibt;
Filter funktioniert; Set erscheint in „Meine Sets“.

### M4 – Fehlende Teile + Info (abgeschlossen)
- [x] MissingPartsScreen mit Aggregation, „Fehlt in“-Angaben,
      „Liste kopieren“ (Clipboard + Toast), Empty States
- [x] About/Attribution (Rebrickable, Katalogversion, Disclaimer)
- [x] Unit-Tests für Text/Aggregation ergänzt
- [x] CI grün

**Hinweis:** Bottom-Navigation (Sets / Fehlende Teile mit Badge) und
Share-Chooser ergänzt; About als AlertDialog im Home-TopAppBar.

**Abnahme:** Zwei Sets teilweise erfassen → Missing-Screen zeigt
summierte Mengen und Set-Herkunft; Kopierfunktion liefert lesbaren Text.

### M5 – Feinschliff / optionale v1-Features (abgeschlossen)
- [x] Backup/Restore Fortschritt als JSON (Export über Storage Access
      Framework, Import; versioniert; inkl. `set_num/part/color/qty` und
      Kategorie-Favoriten)
- [x] Sortier-/Filteroptionen (Meine Sets, Teile), „Element-ID kopieren“,
      BrickLink-Suche/LEGO-Anleitungen öffnen, Long-Press `+` = +10
- [x] Kategorie-Favoriten für den Set-Browser (Nutzerwunsch)
- [ ] BrickLink-XML-Export: **weiterhin blockiert**, da Bulk-CSVs keine
      BrickLink-IDs enthalten; Optionen: Mapping über eigenen Rebrickable-
      API-Key (nur für verfolgte Sets) oder zunächst nur Textliste/CSV;
      keine fremden Keys verwenden. → M6-Option
- [ ] optional Katalog-Rebuild per CI-Schedule/Cron (M6-Option)
- [x] README mit Nutzung/CI/Attribution
- [x] Notizen pro Set: **nicht umgesetzt**, verschoben nach M6 (kein
      Nutzerwunsch in M5)

---

## 7. Bekannte Stolpersteine

- **Erststart-Extraktion:** 20–100 MB Dekompression kann kurz dauern →
  Immutable-State `loading` mit Hinweis; Datei atomar schreiben und bei
  Abbruch nicht halbe DB liegen lassen.
- **Katalogversion:** Nach App-Update ggf. neues Asset; Vergleich über
  `BuildConfig.VERSION_CODE` (plus Schema-Version) in SharedPreferences.
- **Room/Flow + große Setlisten:** `getSetParts` pro Set nur einmal laden und
  cachen (z. B. `Map<String, List<CatalogPart>>` im Repository/ViewModel),
  nicht bei jedem Counter-Klick neu abfragen. Für „Missing“ über alle Sets
  einmalig laden und im Flow bei Progress-Änderungen neu kombinieren.
- **Threading:** Katalog-/Room-Queries nie auf Main; `LazyColumn`-Items
  stabil keyen.
- **Bild-URLs:** können leer sein; `AsyncImage` mit `null` vermeiden, lieber
  Platzhalter-Box mit Icon.
- **Rebrickable-Farben:** `rgb` 6-stellig hex; manche Werte komisch/leer →
  Parsing absichern.
- **Sets ohne Inventar:** In `sets` vorhanden, aber `getSetParts` leer →
  Detailseite zeigt „Keine Teileliste verfügbar“ und Division durch 0
  vermeiden.
- **Gradle-Wrapper:** `gradlew` muss im Git-Modus `100755` bleiben
  (`git ls-files -s gradlew` prüfen).
- **CI-Größe/Zeit:** Katalog-CSV-Downloads (~16 MB) cachen; Build-Zeit im
  Blick behalten.
- **Lizenz:** Attribution ist Pflicht; vor Veröffentlichung
  Rebrickable-Downloads-Lizenz prüfen.

---

## 8. Definition of Done (MVP)

1. CI auf GitHub Actions (`pianojockl/legomanager`, public) baut bei jedem
   Push ein versioniertes, minifiziertes Debug-signiertes APK als Artifact
   **und** aktualisiert das Rolling-Release `latest` (stabiler Direktlink
   ohne Login); Arbeit auf FreeBSD erfordert kein lokales Android-SDK.
2. App startet, entpackt Katalog, Suche funktioniert offline; Bilder laden
   mit Cache/Platzhalter.
3. Set-Detail zeigt alle Pflichtteile (keine Ersatzteile) mit Farbe, Bild,
   Menge; +/−/Häkchen/Filter funktionieren und werden persistent gespeichert.
4. „Meine Sets“ und „Fehlende Teile“ funktionieren über mehrere Sets;
   Kopierfunktion erzeugt brauchbaren Text (inkl. Mengen und Set-Herkunft).
5. Attribution an Rebrickable sichtbar; keine Fremdkeys/Fremdinhalte aus dem
   Vorbild-APK im Repo oder APK.
6. `git status` sauber; `_vorbild/`, `catalog.db.gz.bin` und Caches sind nicht
   versioniert.
