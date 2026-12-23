import json
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS_DIR))

import build_minifig_codes  # noqa: E402


class BuildMinifigCodesTest(unittest.TestCase):
    def test_build_asset_normalizes_and_sorts(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            cache = Path(td) / "cache"
            cache.mkdir()
            payload = [
                {
                    "slug": "peacock",
                    "name": "Peacock",
                    "imagePath": "/assets/minifigures/series-28/peacock.jpg",
                    "identifiers": [
                        {"code": "6584394", "factory": "R", "year": "5"},
                        {"code": "6584381", "factory": "S", "year": "5"},
                    ],
                    "series": "series-28",
                    "displayName": "Series 28",
                    "releaseYear": 2026,
                },
                {
                    "slug": "cat",
                    "name": "Fluffy Cat",
                    "imagePath": "",
                    "identifiers": [{"code": "6584395", "factory": "R", "year": "5"}],
                    "series": "series-28",
                    "displayName": "Series 28",
                    "releaseYear": 2026,
                },
            ]
            (cache / "series-28.json").write_text(json.dumps(payload), encoding="utf-8")
            # Make all other slugs empty cached files so --no-download works.
            for slug in build_minifig_codes.SERIES_SLUGS:
                path = cache / f"{slug}.json"
                if not path.exists():
                    path.write_text("[]", encoding="utf-8")

            output = Path(td) / "minifig_codes.json"
            summary = build_minifig_codes.build_asset(cache, output, allow_download=False)
            data = json.loads(output.read_text(encoding="utf-8"))

            self.assertEqual(summary["series"], 1)
            self.assertEqual(summary["minifigures"], 2)
            self.assertEqual(summary["codes"], 3)
            figures = data["series"][0]["minifigures"]
            self.assertEqual([f["name"] for f in figures], ["Fluffy Cat", "Peacock"])
            peacock = figures[1]
            self.assertEqual(
                peacock["imageUrl"],
                "https://lego-scanner.leopard.in.ua/assets/minifigures/series-28/peacock.jpg",
            )
            self.assertEqual([c["code"] for c in peacock["codes"]], ["6584381", "6584394"])
            self.assertIsNone(figures[0]["imageUrl"])


if __name__ == "__main__":
    unittest.main()
