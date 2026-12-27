#!/usr/bin/env python3
"""Build the read-only Rebrickable catalog used by Lego Manager.

Only the Python standard library is used so the script runs on FreeBSD and in
GitHub Actions without extra setup.

Usage:
    python3 tools/build_catalog.py \
        --cache-dir .catalog-cache \
        --output app/src/main/assets/catalog.db.gz.bin
"""

from __future__ import annotations

import argparse
import csv
import datetime
import gzip
import os
import shutil
import sqlite3
import sys
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path

BASE_URL = "https://cdn.rebrickable.com/media/downloads/"
USER_AGENT = "LegoManagerCatalogBuilder/1.0"
DOWNLOAD_TIMEOUT_SECONDS = 60

REQUIRED_TABLES = (
    "sets",
    "inventories",
    "inventory_parts",
    "parts",
    "part_categories",
    "colors",
    "themes",
    "elements",
    "part_mappings",
    "color_mappings",
    "set_mappings",
    "minifigs",
    "inventory_minifigs",
)

SCHEMA_VERSION = 3
MAPPING_SYSTEMS = {"BL", "BO", "LE", "LD"}
BATCH_SIZE = 20_000

SCHEMA_SQL = """
CREATE TABLE meta (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL
);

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

CREATE TABLE part_mappings (
  part_num TEXT NOT NULL,
  system TEXT NOT NULL,
  external_id TEXT NOT NULL,
  PRIMARY KEY (part_num, system, external_id)
) WITHOUT ROWID;

CREATE TABLE color_mappings (
  color_id INTEGER NOT NULL,
  system TEXT NOT NULL,
  external_id TEXT NOT NULL,
  PRIMARY KEY (color_id, system, external_id)
) WITHOUT ROWID;

CREATE TABLE set_mappings (
  set_num TEXT NOT NULL,
  system TEXT NOT NULL,
  external_id TEXT NOT NULL,
  PRIMARY KEY (set_num, system, external_id)
) WITHOUT ROWID;

CREATE TABLE minifigs (
  fig_num TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  num_parts INTEGER,
  img_url TEXT
);

CREATE TABLE set_minifigs (
  set_num TEXT NOT NULL,
  fig_num TEXT NOT NULL,
  quantity INTEGER NOT NULL,
  PRIMARY KEY (set_num, fig_num)
) WITHOUT ROWID;

CREATE INDEX idx_set_minifigs_fig ON set_minifigs(fig_num);

-- M7 "Appears in": look up sets containing a part (with or without color).
-- The (part_num, color_id) index also serves part_num-only ("all colors") queries.
CREATE INDEX idx_set_parts_part_color ON set_parts(part_num, color_id);
"""


def parse_int(value: str | None, default: int | None = None) -> int | None:
    if value is None:
        return default
    text = value.strip()
    if not text:
        return default
    try:
        return int(text)
    except ValueError:
        try:
            return int(float(text))
        except ValueError:
            return default


def parse_bool(value: str | None) -> bool:
    if value is None:
        return False
    return value.strip().lower() in {"true", "1", "yes"}


def cache_path(cache_dir: Path, table: str) -> Path:
    return cache_dir / f"{table}.csv.gz"


def download_file(table: str, cache_dir: Path, force_download: bool) -> Path:
    destination = cache_path(cache_dir, table)
    if destination.exists() and destination.stat().st_size > 0 and not force_download:
        return destination

    url = f"{BASE_URL}{table}.csv.gz"
    temp_destination = destination.with_name(destination.name + ".tmp")
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=DOWNLOAD_TIMEOUT_SECONDS) as response:
            with open(temp_destination, "wb") as out:
                shutil.copyfileobj(response, out, length=1024 * 1024)
        if temp_destination.stat().st_size == 0:
            raise RuntimeError(f"Downloaded empty file from {url}")
        os.replace(temp_destination, destination)
    except urllib.error.URLError as exc:
        if temp_destination.exists():
            temp_destination.unlink()
        raise RuntimeError(f"Could not download {url}: {exc}") from exc
    except Exception:
        if temp_destination.exists():
            temp_destination.unlink()
        raise
    return destination


def ensure_inputs(cache_dir: Path, force_download: bool, allow_download: bool) -> None:
    cache_dir.mkdir(parents=True, exist_ok=True)
    for table in REQUIRED_TABLES:
        path = cache_path(cache_dir, table)
        if path.exists() and path.stat().st_size > 0 and not force_download:
            continue
        if not allow_download:
            raise FileNotFoundError(
                f"Missing cached input {path} and --no-download was requested"
            )
        download_file(table, cache_dir, force_download)


def open_csv(path: Path):
    return gzip.open(path, "rt", encoding="utf-8", newline="")


def index_header(header: list[str]) -> dict[str, int]:
    return {name.strip(): index for index, name in enumerate(header)}


def cell(row: list[str], index: int | None) -> str:
    if index is None or index >= len(row):
        return ""
    return row[index]


def resolve_theme_full_name(
    theme_id: int,
    themes: dict[int, tuple[str, int | None]],
    memo: dict[int, str],
    visiting: set[int],
) -> str:
    if theme_id in memo:
        return memo[theme_id]
    name, parent_id = themes.get(theme_id, (str(theme_id), None))
    if theme_id in visiting:
        return name
    visiting.add(theme_id)
    try:
        if parent_id is not None and parent_id in themes and parent_id != theme_id:
            parent_name = resolve_theme_full_name(parent_id, themes, memo, visiting)
            full_name = f"{parent_name} > {name}"
        else:
            full_name = name
    finally:
        visiting.discard(theme_id)
    memo[theme_id] = full_name
    return full_name


def insert_many(
    connection: sqlite3.Connection,
    sql: str,
    rows,
    batch_size: int = BATCH_SIZE,
) -> None:
    batch = []
    for row in rows:
        batch.append(row)
        if len(batch) >= batch_size:
            connection.executemany(sql, batch)
            batch.clear()
    if batch:
        connection.executemany(sql, batch)


def read_data(cache_dir: Path, max_sets: int | None):
    # Themes
    themes: dict[int, tuple[str, int | None]] = {}
    with open_csv(cache_path(cache_dir, "themes")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            theme_id = parse_int(cell(row, idx.get("id")))
            if theme_id is None:
                continue
            name = cell(row, idx.get("name")).strip() or str(theme_id)
            parent_id = parse_int(cell(row, idx.get("parent_id")))
            themes[theme_id] = (name, parent_id)

    theme_memo: dict[int, str] = {}
    theme_full_names = {
        theme_id: resolve_theme_full_name(theme_id, themes, theme_memo, set())
        for theme_id in sorted(themes)
    }

    # Sets (optionally truncated deterministically for quick test runs)
    sets: dict[str, tuple] = {}
    with open_csv(cache_path(cache_dir, "sets")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            set_num = cell(row, idx.get("set_num")).strip()
            if not set_num or set_num in sets:
                continue
            name = cell(row, idx.get("name")).strip() or set_num
            year = parse_int(cell(row, idx.get("year")))
            theme_id = parse_int(cell(row, idx.get("theme_id")))
            theme_name = theme_full_names.get(theme_id) if theme_id is not None else None
            num_parts = parse_int(cell(row, idx.get("num_parts")))
            img_url = cell(row, idx.get("img_url")).strip() or None
            sets[set_num] = (set_num, name, year, theme_id, theme_name, num_parts, img_url)

    if max_sets is not None:
        if max_sets < 1:
            raise ValueError("--max-sets must be >= 1")
        selected_set_nums = sorted(sets)[:max_sets]
        sets = {set_num: sets[set_num] for set_num in selected_set_nums}

    # Colors
    colors: dict[int, tuple] = {}
    with open_csv(cache_path(cache_dir, "colors")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            color_id = parse_int(cell(row, idx.get("id")))
            if color_id is None:
                continue
            name = cell(row, idx.get("name")).strip() or str(color_id)
            rgb = cell(row, idx.get("rgb")).strip() or "808080"
            is_trans = 1 if parse_bool(cell(row, idx.get("is_trans"))) else 0
            colors[color_id] = (color_id, name, rgb, is_trans)

    # Part categories and parts
    categories: dict[int, str] = {}
    with open_csv(cache_path(cache_dir, "part_categories")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            category_id = parse_int(cell(row, idx.get("id")))
            if category_id is None:
                continue
            categories[category_id] = cell(row, idx.get("name")).strip() or str(category_id)

    parts: dict[str, tuple] = {}
    with open_csv(cache_path(cache_dir, "parts")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            part_num = cell(row, idx.get("part_num")).strip()
            if not part_num or part_num in parts:
                continue
            name = cell(row, idx.get("name")).strip() or part_num
            category_id = parse_int(cell(row, idx.get("part_cat_id")))
            category_name = categories.get(category_id) if category_id is not None else None
            material = cell(row, idx.get("part_material")).strip() or None
            parts[part_num] = (part_num, name, category_id, category_name, material)

    # Inventories: latest inventory per set, restricted to catalog sets.
    latest_inventory: dict[int, tuple[int, int, str]] = {}
    with open_csv(cache_path(cache_dir, "inventories")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            inventory_id = parse_int(cell(row, idx.get("id")))
            set_num = cell(row, idx.get("set_num")).strip()
            if inventory_id is None or set_num not in sets:
                continue
            version = parse_int(cell(row, idx.get("version")), 0) or 0
            candidate = (version, inventory_id, set_num)
            current = latest_inventory.get(inventory_id)
            if current is None or (version, inventory_id) > (current[0], current[1]):
                latest_inventory[inventory_id] = candidate

    latest_inventory_to_set: dict[int, str] = {}
    best_per_set: dict[str, tuple[int, int]] = {}
    for inventory_id, (version, _inv_id, set_num) in latest_inventory.items():
        key = (version, inventory_id)
        if set_num not in best_per_set or key > best_per_set[set_num]:
            best_per_set[set_num] = key
    for inventory_id, (version, _inv_id, set_num) in latest_inventory.items():
        if (version, inventory_id) == best_per_set[set_num]:
            latest_inventory_to_set[inventory_id] = set_num

    # Minifig metadata
    minifigs: dict[str, tuple] = {}
    with open_csv(cache_path(cache_dir, "minifigs")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            fig_num = cell(row, idx.get("fig_num")).strip()
            if not fig_num or fig_num in minifigs:
                continue
            name = cell(row, idx.get("name")).strip() or fig_num
            num_parts = parse_int(cell(row, idx.get("num_parts")))
            img_url = cell(row, idx.get("img_url")).strip() or None
            minifigs[fig_num] = (fig_num, name, num_parts, img_url)

    # Inventory parts
    set_parts: dict[tuple[str, str, int], int] = {}
    part_images: dict[tuple[str, int], str] = {}
    with open_csv(cache_path(cache_dir, "inventory_parts")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            inventory_id = parse_int(cell(row, idx.get("inventory_id")))
            set_num = latest_inventory_to_set.get(inventory_id) if inventory_id is not None else None
            if set_num is None:
                continue
            if parse_bool(cell(row, idx.get("is_spare"))):
                continue
            part_num = cell(row, idx.get("part_num")).strip()
            color_id = parse_int(cell(row, idx.get("color_id")))
            if not part_num or color_id is None:
                continue
            quantity = parse_int(cell(row, idx.get("quantity")), 0) or 0
            if quantity <= 0:
                continue
            key = (set_num, part_num, color_id)
            set_parts[key] = set_parts.get(key, 0) + quantity

            img_url = cell(row, idx.get("img_url")).strip()
            image_key = (part_num, color_id)
            if img_url:
                existing = part_images.get(image_key)
                if existing is None or img_url < existing:
                    part_images[image_key] = img_url

    # Element IDs per part/color
    element_ids: dict[tuple[str, int], set[str]] = {}
    with open_csv(cache_path(cache_dir, "elements")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            element_id = cell(row, idx.get("element_id")).strip()
            part_num = cell(row, idx.get("part_num")).strip()
            color_id = parse_int(cell(row, idx.get("color_id")))
            if not element_id or not part_num or color_id is None:
                continue
            element_ids.setdefault((part_num, color_id), set()).add(element_id)

    # Minifigures included in the latest inventories of selected sets
    set_minifigs: dict[tuple[str, str], int] = {}
    with open_csv(cache_path(cache_dir, "inventory_minifigs")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            inventory_id = parse_int(cell(row, idx.get("inventory_id")))
            set_num = latest_inventory_to_set.get(inventory_id) if inventory_id is not None else None
            if set_num is None:
                continue
            fig_num = cell(row, idx.get("fig_num")).strip()
            if not fig_num:
                continue
            quantity = parse_int(cell(row, idx.get("quantity")), 0) or 0
            if quantity <= 0:
                continue
            key = (set_num, fig_num)
            set_minifigs[key] = set_minifigs.get(key, 0) + quantity
            if fig_num not in minifigs:
                minifigs[fig_num] = (fig_num, fig_num, None, None)

    part_color_keys = sorted(set(part_images) | set(element_ids))
    part_colors = []
    for part_num, color_id in part_color_keys:
        ids = sorted(element_ids.get((part_num, color_id), set()))
        part_colors.append(
            (
                part_num,
                color_id,
                part_images.get((part_num, color_id)),
                ",".join(ids) if ids else None,
            )
        )

    mappings = read_mappings(
        cache_dir=cache_dir,
        known_part_nums=set(parts) | {key[1] for key in set_parts},
        known_color_ids=set(colors),
        known_set_nums=set(sets),
    )

    latest_mtime = max(
        cache_path(cache_dir, table).stat().st_mtime for table in REQUIRED_TABLES
    )
    source_updated_at = datetime.datetime.fromtimestamp(
        latest_mtime, datetime.timezone.utc
    ).strftime("%Y-%m-%dT%H:%M:%SZ")

    return {
        "meta": {
            "schema_version": str(SCHEMA_VERSION),
            "source": "rebrickable-downloads",
            "source_updated_at": source_updated_at,
        },
        "themes": [
            (theme_id, themes[theme_id][0], themes[theme_id][1], theme_full_names[theme_id])
            for theme_id in sorted(themes)
        ],
        "sets": [sets[set_num] for set_num in sorted(sets)],
        "colors": [colors[color_id] for color_id in sorted(colors)],
        "parts": [parts[part_num] for part_num in sorted(parts)],
        "part_colors": part_colors,
        "set_parts": [
            (set_num, part_num, color_id, quantity)
            for (set_num, part_num, color_id), quantity in sorted(set_parts.items())
        ],
        "minifigs": [minifigs[fig_num] for fig_num in sorted(minifigs)],
        "set_minifigs": [
            (set_num, fig_num, quantity)
            for (set_num, fig_num), quantity in sorted(set_minifigs.items())
        ],
        **mappings,
    }


def read_mappings(
    cache_dir: Path,
    known_part_nums: set[str],
    known_color_ids: set[int],
    known_set_nums: set[str],
) -> dict:
    part_mappings: set[tuple[str, str, str]] = set()
    with open_csv(cache_path(cache_dir, "part_mappings")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            part_num = cell(row, idx.get("part_num")).strip()
            system = cell(row, idx.get("ext_system")).strip().upper()
            external_id = cell(row, idx.get("ext_id")).strip()
            if (
                part_num in known_part_nums
                and system in MAPPING_SYSTEMS
                and external_id
                and parse_bool(cell(row, idx.get("is_export_id")))
            ):
                part_mappings.add((part_num, system, external_id))

    color_mappings: set[tuple[int, str, str]] = set()
    with open_csv(cache_path(cache_dir, "color_mappings")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            color_id = parse_int(cell(row, idx.get("id")))
            system = cell(row, idx.get("ext_system")).strip().upper()
            external_id = cell(row, idx.get("ext_id")).strip()
            if (
                color_id is not None
                and color_id in known_color_ids
                and system in MAPPING_SYSTEMS
                and external_id
                and parse_bool(cell(row, idx.get("is_export_id")))
            ):
                color_mappings.add((color_id, system, external_id))

    set_mappings: set[tuple[str, str, str]] = set()
    with open_csv(cache_path(cache_dir, "set_mappings")) as fh:
        reader = csv.reader(fh)
        idx = index_header(next(reader))
        for row in reader:
            if not row:
                continue
            set_num = cell(row, idx.get("set_num")).strip()
            system = cell(row, idx.get("ext_system")).strip().upper()
            external_id = cell(row, idx.get("ext_id")).strip()
            if set_num in known_set_nums and system in MAPPING_SYSTEMS and external_id:
                set_mappings.add((set_num, system, external_id))

    return {
        "part_mappings": sorted(part_mappings),
        "color_mappings": sorted(color_mappings),
        "set_mappings": sorted(set_mappings),
    }


def write_sqlite(db_path: Path, data: dict) -> None:
    connection = sqlite3.connect(db_path)
    try:
        connection.execute("PRAGMA journal_mode=OFF")
        connection.execute("PRAGMA synchronous=OFF")
        connection.execute("PRAGMA temp_store=MEMORY")
        connection.executescript(SCHEMA_SQL)

        connection.execute("BEGIN")
        insert_many(
            connection,
            "INSERT INTO meta(key, value) VALUES (?, ?)",
            sorted(data["meta"].items()),
        )
        insert_many(
            connection,
            "INSERT INTO themes(id, name, parent_id, full_name) VALUES (?, ?, ?, ?)",
            data["themes"],
        )
        insert_many(
            connection,
            "INSERT INTO sets(set_num, name, year, theme_id, theme_name, num_parts, img_url)"
            " VALUES (?, ?, ?, ?, ?, ?, ?)",
            data["sets"],
        )
        insert_many(
            connection,
            "INSERT INTO colors(id, name, rgb, is_trans) VALUES (?, ?, ?, ?)",
            data["colors"],
        )
        insert_many(
            connection,
            "INSERT INTO parts(part_num, name, category_id, category_name, material)"
            " VALUES (?, ?, ?, ?, ?)",
            data["parts"],
        )
        insert_many(
            connection,
            "INSERT INTO part_colors(part_num, color_id, img_url, element_ids)"
            " VALUES (?, ?, ?, ?)",
            data["part_colors"],
        )
        insert_many(
            connection,
            "INSERT INTO set_parts(set_num, part_num, color_id, quantity)"
            " VALUES (?, ?, ?, ?)",
            data["set_parts"],
        )
        insert_many(
            connection,
            "INSERT INTO part_mappings(part_num, system, external_id) VALUES (?, ?, ?)",
            data["part_mappings"],
        )
        insert_many(
            connection,
            "INSERT INTO color_mappings(color_id, system, external_id) VALUES (?, ?, ?)",
            data["color_mappings"],
        )
        insert_many(
            connection,
            "INSERT INTO set_mappings(set_num, system, external_id) VALUES (?, ?, ?)",
            data["set_mappings"],
        )
        insert_many(
            connection,
            "INSERT INTO minifigs(fig_num, name, num_parts, img_url) VALUES (?, ?, ?, ?)",
            data["minifigs"],
        )
        insert_many(
            connection,
            "INSERT INTO set_minifigs(set_num, fig_num, quantity) VALUES (?, ?, ?)",
            data["set_minifigs"],
        )
        connection.commit()
    finally:
        connection.close()


def write_gzip_deterministic(source: Path, destination: Path) -> None:
    temp_destination = destination.with_name(destination.name + ".tmp")
    try:
        with open(temp_destination, "wb") as raw_out:
            with gzip.GzipFile(
                filename="",
                mode="wb",
                fileobj=raw_out,
                compresslevel=9,
                mtime=0,
            ) as gzip_out:
                with open(source, "rb") as raw_in:
                    shutil.copyfileobj(raw_in, gzip_out, length=1024 * 1024)
        if temp_destination.stat().st_size == 0:
            raise RuntimeError("Compressed catalog is empty")
        os.replace(temp_destination, destination)
    except Exception:
        if temp_destination.exists():
            temp_destination.unlink()
        raise


def build_catalog(
    cache_dir: Path,
    output_path: Path,
    *,
    force_download: bool = False,
    allow_download: bool = True,
    max_sets: int | None = None,
    min_sets: int = 25_000,
    min_set_parts: int = 1_000_000,
) -> dict:
    started = time.monotonic()
    cache_dir = Path(cache_dir)
    output_path = Path(output_path)
    ensure_inputs(cache_dir, force_download, allow_download)
    data = read_data(cache_dir, max_sets)

    output_path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output_path.parent) as temp_dir:
        db_path = Path(temp_dir) / "catalog.db"
        write_sqlite(db_path, data)

        connection = sqlite3.connect(db_path)
        try:
            integrity = connection.execute("PRAGMA integrity_check").fetchone()[0]
            set_count = connection.execute("SELECT COUNT(*) FROM sets").fetchone()[0]
            set_parts_count = connection.execute(
                "SELECT COUNT(*) FROM set_parts"
            ).fetchone()[0]
            part_colors_count = connection.execute(
                "SELECT COUNT(*) FROM part_colors"
            ).fetchone()[0]
        finally:
            connection.close()

        if integrity != "ok":
            raise RuntimeError(f"SQLite integrity_check failed: {integrity}")
        if set_count < min_sets:
            raise RuntimeError(f"Too few sets: {set_count} < {min_sets}")
        if set_parts_count < min_set_parts:
            raise RuntimeError(
                f"Too few set_parts rows: {set_parts_count} < {min_set_parts}"
            )

        uncompressed_size = db_path.stat().st_size
        write_gzip_deterministic(db_path, output_path)

    compressed_size = output_path.stat().st_size
    if compressed_size == 0:
        raise RuntimeError("Compressed catalog is empty")

    return {
        "sets": set_count,
        "set_parts": set_parts_count,
        "part_colors": part_colors_count,
        "uncompressed_bytes": uncompressed_size,
        "compressed_bytes": compressed_size,
        "elapsed_seconds": time.monotonic() - started,
        "output": str(output_path),
    }


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Build catalog.db.gz.bin from Rebrickable bulk CSV downloads."
    )
    parser.add_argument(
        "--cache-dir",
        default=".catalog-cache",
        help="Directory for downloaded CSV.GZ files (default: .catalog-cache)",
    )
    parser.add_argument(
        "--output",
        default="app/src/main/assets/catalog.db.gz.bin",
        help="Output catalog path (default: app/src/main/assets/catalog.db.gz.bin)",
    )
    parser.add_argument(
        "--force-download",
        action="store_true",
        help="Ignore existing cached files and download again",
    )
    parser.add_argument(
        "--no-download",
        action="store_true",
        help="Only use cached files; fail if an input is missing",
    )
    parser.add_argument(
        "--max-sets",
        type=int,
        default=None,
        help="Only include the first N sorted sets (quick test runs)",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    if args.force_download and args.no_download:
        print("error: --force-download and --no-download are mutually exclusive", file=sys.stderr)
        return 1
    quick_run = args.max_sets is not None
    try:
        summary = build_catalog(
            Path(args.cache_dir),
            Path(args.output),
            force_download=args.force_download,
            allow_download=not args.no_download,
            max_sets=args.max_sets,
            min_sets=0 if quick_run else 25_000,
            min_set_parts=0 if quick_run else 1_000_000,
        )
    except Exception as exc:  # noqa: BLE001 - CLI should print a clear message
        print(f"error: {exc}", file=sys.stderr)
        return 1

    print(
        f"Built {summary['output']}: sets={summary['sets']} "
        f"set_parts={summary['set_parts']} part_colors={summary['part_colors']} "
        f"size={summary['uncompressed_bytes'] / (1024 * 1024):.1f} MiB -> "
        f"{summary['compressed_bytes'] / (1024 * 1024):.2f} MiB "
        f"in {summary['elapsed_seconds']:.1f}s"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
