#!/usr/bin/env python3
"""Build the offline minifigure code mapping from the open L-Scan dataset.

Source: https://github.com/le0pard/lego-scanner (MIT).
Only names and codes are bundled; figure images are referenced by URL and
loaded online by the app.
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import sys
import urllib.error
import urllib.request
from pathlib import Path

BASE_URL = "https://lego-scanner.leopard.in.ua/api/collections/"
SITE_BASE = "https://lego-scanner.leopard.in.ua"
SOURCE_URL = "https://github.com/le0pard/lego-scanner"
USER_AGENT = "LegoManagerMinifigCodeBuilder/1.0"

SERIES_SLUGS = (
    "series-25",
    "series-26",
    "dungeons-and-dragons",
    "series-27",
    "f1-race-cars",
    "spiderman-spiderverse",
    "shrek-series",
    "series-28",
    "series-29",
    "mighty-machines-series-1",
    "series-30",
)


def download_json(slug: str, cache_dir: Path) -> list:
    destination = cache_dir / f"{slug}.json"
    if destination.exists() and destination.stat().st_size > 0:
        return json.loads(destination.read_text(encoding="utf-8"))
    url = f"{BASE_URL}{slug}.json"
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    temp = destination.with_name(destination.name + ".tmp")
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            with open(temp, "wb") as out:
                shutil.copyfileobj(response, out, length=1024 * 1024)
        data = json.loads(temp.read_text(encoding="utf-8"))
        os.replace(temp, destination)
        return data
    except urllib.error.URLError as exc:
        if temp.exists():
            temp.unlink()
        raise RuntimeError(f"Could not download {url}: {exc}") from exc
    except Exception:
        if temp.exists():
            temp.unlink()
        raise


def normalize_series(slug: str, payload: list) -> dict:
    figures = []
    for item in payload:
        if not isinstance(item, dict):
            continue
        name = str(item.get("name", "")).strip()
        if not name:
            continue
        image_path = str(item.get("imagePath", "")).strip()
        image_url = None
        if image_path:
            image_url = image_path if image_path.startswith("http") else f"{SITE_BASE}{image_path}"
        codes = []
        for identifier in item.get("identifiers", []) or []:
            code = str(identifier.get("code", "")).strip()
            if not code:
                continue
            codes.append(
                {
                    "code": code,
                    "factory": str(identifier.get("factory", "")).strip() or None,
                    "year": str(identifier.get("year", "")).strip() or None,
                }
            )
        if not codes:
            continue
        figures.append(
            {
                "slug": str(item.get("slug", "")).strip() or f"{slug}-{len(figures)}",
                "name": name,
                "seriesSlug": str(item.get("series", slug)).strip() or slug,
                "seriesName": str(item.get("displayName", slug)).strip() or slug,
                "releaseYear": item.get("releaseYear"),
                "imageUrl": image_url,
                "codes": sorted(codes, key=lambda c: (c["code"], c["factory"] or "", c["year"] or "")),
            }
        )
    figures.sort(key=lambda f: (f["name"].lower(), f["slug"]))
    return {
        "slug": slug,
        "name": str(payload[0].get("displayName", slug)) if payload else slug,
        "releaseYear": payload[0].get("releaseYear") if payload else None,
        "minifigures": figures,
    }


def build_asset(cache_dir: Path, output_path: Path, allow_download: bool = True) -> dict:
    cache_dir = Path(cache_dir)
    output_path = Path(output_path)
    cache_dir.mkdir(parents=True, exist_ok=True)
    series_entries = []
    for slug in SERIES_SLUGS:
        cached = cache_dir / f"{slug}.json"
        if not cached.exists() or cached.stat().st_size == 0:
            if not allow_download:
                raise FileNotFoundError(f"Missing cached L-Scan file {cached}")
            download_json(slug, cache_dir)
        payload = json.loads(cached.read_text(encoding="utf-8"))
        normalized = normalize_series(slug, payload)
        if normalized["minifigures"]:
            series_entries.append(normalized)

    series_entries.sort(
        key=lambda s: (
            s.get("releaseYear") if isinstance(s.get("releaseYear"), int) else 9999,
            s["slug"],
        )
    )
    asset = {
        "source": "L-Scan (Jay's Brick Blog alternative; MIT)",
        "license": "MIT",
        "sourceUrl": SOURCE_URL,
        "series": series_entries,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    temp = output_path.with_name(output_path.name + ".tmp")
    temp.write_text(
        json.dumps(asset, ensure_ascii=False, separators=(",", ":"), sort_keys=True),
        encoding="utf-8",
    )
    if temp.stat().st_size == 0:
        raise RuntimeError("Minifig code asset is empty")
    os.replace(temp, output_path)
    figure_count = sum(len(s["minifigures"]) for s in series_entries)
    code_count = sum(
        len(f["codes"]) for s in series_entries for f in s["minifigures"]
    )
    return {
        "series": len(series_entries),
        "minifigures": figure_count,
        "codes": code_count,
        "bytes": output_path.stat().st_size,
    }


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Build minifig_codes.json from L-Scan data.")
    parser.add_argument("--cache-dir", default=".catalog-cache/minifig-codes")
    parser.add_argument("--output", default="app/src/main/assets/minifig_codes.json")
    parser.add_argument("--no-download", action="store_true")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    try:
        summary = build_asset(
            Path(args.cache_dir),
            Path(args.output),
            allow_download=not args.no_download,
        )
    except Exception as exc:  # noqa: BLE001
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(
        f"Built {args.output}: series={summary['series']} "
        f"minifigs={summary['minifigures']} codes={summary['codes']} "
        f"size={summary['bytes']} bytes"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
