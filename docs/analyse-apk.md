# Reverse-Engineering: Brick Manager 2.8.1 (Auszug)

Untersucht wurden `_vorbild/Brick+Manager_2.8.1_APKPure.xapk`, die enthaltenen
APK-Splits und die sechs Screenshots. Ziel der Analyse: verstehen, woher die App
Sets, Teile und Fortschritt bezieht und welche Funktionen für einen Nachbau
relevant sind.

## 1. Artefakt und Technik

- **Paket:** `com.psychosoft.brick_manager`
- **Version:** 2.8.1 (VersionCode 86), minSdk 23, targetSdk 36
- **XAPK-Inhalt:** Base-APK, `config.arm64_v8a`, `config.mdpi`, `config.en`,
  `config.fr`
- **Framework:** .NET MAUI auf .NET 10 (`net10.0-android36.0`), AOT-kompiliert
- **Wichtige Bibliotheken:** SQLite-net + SQLiteNetExtensions, AutoMapper,
  CommunityToolkit.Maui/Mvvm, FFImageLoading, Syncfusion-Maui-Controls,
  Firebase (Auth/Analytics/Crashlytics/Firestore als Abhängigkeiten),
  Google Play Billing, Iaphub, AdMob

Die Base-APK enthält keine App-Datenbank und keine Katalogdateien. Die
verwalteten .NET-Assemblies liegen XALZ/LZ4-komprimiert im
`libassembly-store.so` des Arm64-Splits. Daraus wurde `BrickManagerV2.dll`
extrahiert (784.896 Bytes, SHA-256
`4c19aaef270faf41ce232a2f1715a33a2216b1164812a33f7f8f974f14a19651`).

## 2. Woher kennt die App Sets und Bestandteile?

**Kurzfassung:** Die App bringt keinen Sets-/Teilekatalog mit. Sie lädt Setdaten
und Teilelisten bei Bedarf von **Rebrickable** und ergänzt Set-Metadaten über
**Brickset**. Nur die vom Nutzer hinzugefügten Sets werden lokal in einer
SQLite-Datei gespeichert.

### Rebrickable API v3 (Hauptquelle)

Aus `RebrickableApiClient` und den aufgerufenen State-Machine-Methoden:

- Base-URL: `https://rebrickable.com/api/v3/lego`
- API-Key ist **fest in der App eingebettet** (im Bericht maskiert:
  `85dd…f5db`), wird als Query-Parameter `key=` an jede Anfrage gehängt.
- Endpunkte:
  - `sets/{set_num}/` – Setdaten (`set_num`, `name`, `year`, `theme_id`,
    `num_parts`, `set_img_url`, `set_url`)
  - `sets/{set_num}/parts?key=…&page_size=1000&inc_minifig_parts=1&inc_color_details=1`
    – Teileliste inkl. Farbe, Bild-URL, Element-ID, Spare-Flag und
    BrickLink-External-IDs. Pagination folgt dem `next`-Feld, maximal
    50 Seiten (`PAGE_SIZE = 1000`, `MAX_PAGES = 50`).
  - `sets/{set_num}/alternates?key=…` – Alternativ-Builds
  - `minifigs?in_set_num={set_num}&key=…` – Minifiguren eines Sets
  - `minifigs?page_size=1000&in_theme_id={theme_id}&key=…`
  - `themes?page_size=1000&key=…`
  - `sets/?page_size=1000&theme_id={theme_id}&key=…`
  - `parts/{part_num}/colors/{color_id}/?key=…` – Nachladen von
    Teile-/Farbdetails bzw. Bild-Fallback, wenn ein Bild fehlt
- Die App drosselt Rebrickable-Anfragen (`THROTTLE_INTERVAL`, ca. 1 Sekunde
  Abstand) und behandelt HTTP 503 (Rate-Limit) mit Meldung.

### Brickset API v3 (Ergänzung)

Aus `BricksetApiClient`:

- URL: `https://brickset.com/api/v3.asmx/getSets` (POST,
  `FormUrlEncodedContent`)
- Parameter: `apiKey` (ebenfalls eingebettet, maskiert `3-fNX…uaK`),
  `userHash`, `params` im Format `{'setNumber':'<set_num>'}`
- Liefert zusätzliche Set-Metadaten (Theme/Subtheme, Teile-/Minifig-Anzahl,
  Bilder, LEGO.com-Infos, Altersangabe, Barcode, Bewertung, Reviews,
  Anleitungszahl usw.; `BricksetGetSetsResponse` → `BricksetSetViewModel`).
- Der Aufruf erfolgt beim Anlegen eines Sets nach dem Rebrickable-Aufruf und
  ist optional (Fehler werden getrennt geloggt:
  `brickset_set_loaded` / `brickset_set_not_loaded` / `brickset_set_exception`).
- **Nicht** Quelle der Teileliste; diese kommt ausschließlich von Rebrickable.

### Lokale SQLite-Datenbank

- Dateiname auf dem Gerät: `BrickManager.db3` (SQLite-net)
- Kein mitgelieferter Katalog; die DB wird beim ersten Start angelegt und
  wächst mit jedem hinzugefügten Set.
- Relevante Modelle/Tabellen:
  - `SetInfo`: Id, Number, Description, ImageUrl, PartCount, Year, Progress,
    DateAdded, DateChanged, FollowUpNumber, Note, ArchivedDate, Price,
    IsFavorite
  - `PartSetInfo`: Id, SetId, Id2, PartNumber, Quantity, ElementId, IsSpare,
    Part, Color, QuantityCollected (Fortschritt pro Set-Teil-Farbe)
  - `Part`: Id, Number, Name, Url, ImageUrl, External_Ids (inkl. BrickLink),
    PartSetInfoId
  - `Color`: Id, ColorId, Name, Rgb, IsTransparent, External_Ids, PartSetInfoId
  - weitere: Themes, Minifigs
- Ablauf beim Hinzufügen eines Sets (`SetSummaryViewModel.RetrieveAndStoreSet`):
  1. Set in DB einfügen (`DatabaseHelper.AddSet`)
  2. Rebrickable-Teileliste laden (`GetPartListBySetNumber`)
  3. Antwort auf `PartSetInfo` mappen (Part + Color + Bild + ElementId)
  4. Spare-Teile behandeln / Duplikate gruppieren (`PartHelper`)
  5. Teile gebündelt speichern (`AddPartSetInfoList`)
- Fortschritt: `QuantityCollected` pro `PartSetInfo`; fehlende Stückzahl wird
  per SQL berechnet:
  `SELECT SUM(Quantity - QuantityCollected) FROM PartSetInfos WHERE SetId = ? AND QuantityCollected < Quantity`
- Import/Export ist ein Teilen der SQLite-Datei (`application/x-sqlite3`).

### BrickLink-Export

`MissingPiecesViewModel.GenerateBricklinkXml` / `BuildBricklinkItems` erzeugt
lokal eine XML-Wanted-List:

```xml
<Inventory>
  <Item>
    <ItemType>P</ItemType>
    <ItemID>...</ItemID>
    <Color>...</Color>
    <MinQty>...</MinQty>
  </Item>
</Inventory>
```

Verwendet werden die von Rebrickable mitgelieferten BrickLink-External-IDs
(`part.external_ids.bricklink`, `color.external_ids.bricklink.ext_ids`), die
Bildung ist im Free-Tarif offenbar hinter einem Premium-Dialog
(`ShowUnlockFeatureDialog`).

## 3. Weitere relevante Fakten

- **Bilder:** Set- und Teilebilder werden direkt vom Rebrickable-CDN geladen
  (`set_img_url`, `part_img_url`); bei Fehlern wird das Teilebild über
  `parts/{part_num}/colors/{color_id}/` nachgeladen und lokal in
  `Part.ImageUrl` aktualisiert.
- **Externe Links:**
  - BrickLink-Suche: `https://www.bricklink.com/v2/search.page?q=`
  - LEGO-Bauanleitungen: `https://www.lego.com/service/buildinginstructions/`
  - Brick Manager Website/News/Update-Check:
    `brickmanagerapp.com`, `jabbah76.github.io/news.json`,
    `jabbah76.github.io/minversion.txt`
- **„Appears in“-Ansicht:** lokale Abfrage über alle gespeicherten Sets
  (`WHERE p.ElementId = ?` bzw. Teil/Farbe), keine zusätzliche API.
- **Minifiguren:** eigener lokaler Bestand, Daten von Rebrickable
  (`GetMinifigsBySetNumber`, `GetMinifigsByThemeId`, Themes).
- **Monetarisierung/Sonstiges:** AdMob-Werbung, Google Play Billing/Iaphub für
  Premium, Firebase Auth/Analytics/Crashlytics, Begrenzung der Set-Anzahl im
  Free-Tarif.
- **Sicherheitsnotiz:** Die eingebetteten Rebrickable-/Brickset-API-Keys sind
  aus dem APK auslesbar. Für unseren Nachbau werden sie **nicht** verwendet.

## 4. Screenshots (Funktionsumfang, nicht Design-Vorbild)

| Screenshot | Erkennbare Funktion |
|---|---|
| `…180522.png` / `…180526.png` | Meine-Sets-Liste mit Suche, Filter, Setbild, Nummer/Name/Jahr, Fortschrittsbalken, Info-/Menü-Aktionen, „+“ zum Hinzufügen |
| `…180559.png` | Set-Übersicht: Teilliste mit Bild, Name, Farbe, `gefunden / benötigt`, +/−, Häkchen, Schalter „Nur unvollständige Teile“, Farb-/Sortiericons |
| `…180606.png` | Teile-Detail: Bild, Name, Farbe, „Copy element ID“, BrickLink-Button |
| `…180610.png` | „Appears in“-Tab: Teilevorkommen in anderen gespeicherten Sets |
| `…180626.png` | Navigation-Drawer: Home, My minifigs, Collect set parts, List of all missing parts, Import/export data, Settings, About, Premium |

## 5. Evidenz (REA)

- Managed-Artefakt `BrickManagerV2.dll`:
  `ev_99364396ec138e84650aa9e2dd4225184e89e5c651f30e00e1afc339acada53d`
- `RebrickableApiClient`/`BricksetApiClient` (Methoden, Felder, Konstanten,
  String-Literale):
  `ev_86e6bcdc0f3274ca9625f5bd9031bd3a8f5e90d982a07b461f6cb232d462f596`
- `DatabaseHelper`/Modelle/State-Machines: geprüft mit
  `inspect_managed_members`; Zitate oben sind aus den IL-Call-Edges,
  Feldzugriffen und `#US`-String-Literalen abgeleitet.
- Grenzen: statische Analyse; App wurde nicht auf einem Gerät ausgeführt.
  Die genaue Verwendung aller Brickset-Felder in der UI wurde nicht vollständig
  nachverfolgt; die Teilequelle (Rebrickable) ist dagegen eindeutig belegt.
