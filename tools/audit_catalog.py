#!/usr/bin/env python3
"""Offline audit of the built catalog asset (no network, no secrets)."""

from __future__ import annotations

import argparse
import gzip
import sqlite3
import sys
import tempfile
from pathlib import Path


def audit(catalog: Path, min_sets: int, min_mappings: int) -> list[str]:
    errors: list[str] = []
    if not catalog.exists() or catalog.stat().st_size == 0:
        return [f"Catalog asset missing or empty: {catalog}"]

    with tempfile.TemporaryDirectory() as td:
        db_path = Path(td) / "catalog.db"
        with gzip.open(catalog, "rb") as source:
            db_path.write_bytes(source.read())
        connection = sqlite3.connect(db_path)
        try:
            integrity = connection.execute("PRAGMA integrity_check").fetchone()[0]
            if integrity != "ok":
                errors.append(f"integrity_check failed: {integrity}")

            meta = dict(connection.execute("SELECT key, value FROM meta"))
            if meta.get("schema_version") != "3":
                errors.append(f"unexpected schema_version: {meta.get('schema_version')}")
            if meta.get("source") != "rebrickable-downloads":
                errors.append(f"unexpected source: {meta.get('source')}")
            if not meta.get("source_updated_at"):
                errors.append("meta.source_updated_at missing")

            set_count = connection.execute("SELECT COUNT(*) FROM sets").fetchone()[0]
            if set_count < min_sets:
                errors.append(f"too few sets: {set_count} < {min_sets}")

            row = connection.execute(
                "SELECT name FROM sets WHERE set_num = '6939-1'"
            ).fetchone()
            if row is None or row[0] != "Saucer Centurion":
                errors.append(f"sample set 6939-1 mismatch: {row}")

            set_parts = connection.execute("SELECT COUNT(*) FROM set_parts").fetchone()[0]
            if set_parts <= 1_000_000:
                errors.append(f"too few set_parts rows: {set_parts}")

            tables = {
                row[0]
                for row in connection.execute(
                    "SELECT name FROM sqlite_master WHERE type = 'table'"
                )
            }
            for table in ("part_mappings", "color_mappings", "set_mappings"):
                if table not in tables:
                    errors.append(f"missing mapping table: {table}")
                    continue
                count = connection.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
                if count < min_mappings:
                    errors.append(f"too few rows in {table}: {count} < {min_mappings}")
                if count == 0:
                    errors.append(f"empty mapping table: {table}")

            for table in ("minifigs", "set_minifigs"):
                if table not in tables:
                    errors.append(f"missing minifig table: {table}")
                    continue
                count = connection.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
                if count == 0:
                    errors.append(f"empty minifig table: {table}")
            minifig_sample = connection.execute(
                "SELECT COUNT(*) FROM set_minifigs WHERE set_num = '6939-1'"
            ).fetchone()[0]
            if minifig_sample < 1:
                errors.append("sample set 6939-1 has no minifigs")

            indexes = {
                row[0]
                for row in connection.execute(
                    "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'set_parts'"
                )
            }
            for index in ("idx_set_parts_part_color",):
                if index not in indexes:
                    errors.append(f"missing index: {index}")

            print(
                f"catalog audit: sets={set_count} set_parts={set_parts} "
                f"meta={meta}"
            )
        finally:
            connection.close()
    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Audit catalog.db.gz.bin offline.")
    parser.add_argument("--catalog", default="app/src/main/assets/catalog.db.gz.bin")
    parser.add_argument("--min-sets", type=int, default=25_000)
    parser.add_argument("--min-mappings", type=int, default=1)
    args = parser.parse_args(argv)
    errors = audit(Path(args.catalog), args.min_sets, args.min_mappings)
    if errors:
        for error in errors:
            print(f"audit error: {error}", file=sys.stderr)
        return 1
    print("catalog audit passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
