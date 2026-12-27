import csv
import gzip
import sqlite3
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS_DIR))

import build_catalog  # noqa: E402


def write_csv_gz(path: Path, header: list[str], rows: list[list[str]]) -> None:
    with gzip.open(path, "wt", encoding="utf-8", newline="") as fh:
        writer = csv.writer(fh)
        writer.writerow(header)
        writer.writerows(rows)


def create_fixture(cache_dir: Path) -> None:
    cache_dir.mkdir(parents=True, exist_ok=True)
    write_csv_gz(
        cache_dir / "themes.csv.gz",
        ["id", "name", "parent_id"],
        [
            ["1", "Space", ""],
            ["2", "Classic Space", "1"],
        ],
    )
    write_csv_gz(
        cache_dir / "sets.csv.gz",
        ["set_num", "name", "year", "theme_id", "num_parts", "img_url"],
        [
            ["100-1", "Test Set", "1980", "2", "4", "https://img/set100.png"],
            ["200-1", "Second Set", "1995", "1", "2", ""],
        ],
    )
    write_csv_gz(
        cache_dir / "inventories.csv.gz",
        ["id", "version", "set_num"],
        [
            ["10", "1", "100-1"],
            ["11", "2", "100-1"],
            ["12", "1", "200-1"],
            ["20", "1", "fig-0001"],
        ],
    )
    write_csv_gz(
        cache_dir / "inventory_parts.csv.gz",
        ["inventory_id", "part_num", "color_id", "quantity", "is_spare", "img_url"],
        [
            # Old inventory version: must be ignored.
            ["10", "3001", "1", "99", "False", "https://img/old.png"],
            ["10", "3010", "1", "4", "False", ""],
            # Latest inventory: duplicate lines add up, spare line is ignored.
            ["11", "3001", "1", "2", "False", "https://img/z.png"],
            ["11", "3001", "1", "3", "False", "https://img/a.png"],
            ["11", "3001", "1", "7", "True", "https://img/spare.png"],
            ["11", "3002", "2", "1", "False", ""],
            # Minifigure inventory: must be ignored.
            ["20", "3001", "1", "5", "False", "https://img/fig.png"],
            # Second set uses its own inventory.
            ["12", "3001", "1", "1", "False", ""],
        ],
    )
    write_csv_gz(
        cache_dir / "parts.csv.gz",
        ["part_num", "name", "part_cat_id", "part_material"],
        [["3001", "Brick 2 x 2", "5", "plastic"]],
    )
    write_csv_gz(
        cache_dir / "part_categories.csv.gz",
        ["id", "name"],
        [["5", "Bricks"]],
    )
    write_csv_gz(
        cache_dir / "colors.csv.gz",
        ["id", "name", "rgb", "is_trans"],
        [
            ["1", "Black", "05131D", "False"],
            ["2", "Trans-Clear", "FCFCFC", "True"],
        ],
    )
    write_csv_gz(
        cache_dir / "elements.csv.gz",
        ["element_id", "part_num", "color_id", "design_id"],
        [
            ["4109790", "3001", "1", "3001"],
            ["300126", "3001", "1", "3001"],
            ["4000001", "3003", "1", "3003"],
        ],
    )
    write_csv_gz(
        cache_dir / "part_mappings.csv.gz",
        ["part_num", "ext_system", "ext_id", "is_export_id", "is_import_id"],
        [
            ["3001", "BL", "3001", "True", "True"],
            ["3001", "BO", "771344", "True", "True"],
            ["3001", "LE", "72841", "True", "True"],
            ["3001", "BS", "ignored", "True", "True"],
            ["9999", "BL", "filtered-out", "True", "True"],
        ],
    )
    write_csv_gz(
        cache_dir / "color_mappings.csv.gz",
        ["id", "ext_system", "ext_id", "ext_descr", "is_export_id", "is_import_id"],
        [
            ["1", "BL", "11", '"[""Black""]"', "True", "True"],
            ["1", "BO", "38", '"[""Black""]"', "True", "True"],
        ],
    )
    write_csv_gz(
        cache_dir / "set_mappings.csv.gz",
        ["set_num", "ext_system", "ext_id"],
        [
            ["100-1", "BO", "401584"],
            ["fig-0001", "BO", "612078"],
        ],
    )
    write_csv_gz(
        cache_dir / "minifigs.csv.gz",
        ["fig_num", "name", "num_parts", "img_url"],
        [
            ["fig-0001", "Test Pilot", "4", "https://img/fig1.png"],
            ["fig-0002", "Robot", "3", ""],
        ],
    )
    write_csv_gz(
        cache_dir / "inventory_minifigs.csv.gz",
        ["inventory_id", "fig_num", "quantity"],
        [
            ["10", "fig-0002", "5",],
            ["11", "fig-0001", "2"],
            ["11", "fig-0001", "1"],
            ["11", "fig-0003", "1"],
            ["12", "fig-0002", "1"],
        ],
    )


def open_output_database(output_path: Path, temp_dir: Path) -> sqlite3.Connection:
    db_path = temp_dir / "catalog.db"
    with gzip.open(output_path, "rb") as source:
        db_path.write_bytes(source.read())
    return sqlite3.connect(db_path)


class BuildCatalogTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temp = tempfile.TemporaryDirectory()
        self.temp_dir = Path(self._temp.name)
        self.cache_dir = self.temp_dir / "cache"
        create_fixture(self.cache_dir)
        self.output = self.temp_dir / "out" / "catalog.db.gz"
        self.summary = build_catalog.build_catalog(
            self.cache_dir,
            self.output,
            allow_download=False,
            min_sets=0,
            min_set_parts=0,
        )

    def tearDown(self) -> None:
        self._temp.cleanup()

    def query(self, sql: str, parameters=()):
        with tempfile.TemporaryDirectory() as td:
            connection = open_output_database(self.output, Path(td))
            try:
                return connection.execute(sql, parameters).fetchall()
            finally:
                connection.close()

    def test_latest_inventory_version_wins(self) -> None:
        rows = self.query(
            "SELECT set_num, part_num, color_id, quantity FROM set_parts ORDER BY set_num, part_num, color_id"
        )
        self.assertEqual(
            rows,
            [
                ("100-1", "3001", 1, 5),
                ("100-1", "3002", 2, 1),
                ("200-1", "3001", 1, 1),
            ],
        )

    def test_minifig_inventories_are_ignored(self) -> None:
        self.assertEqual(self.query("SELECT COUNT(*) FROM sets WHERE set_num LIKE 'fig-%'"), [(0,)])
        self.assertEqual(
            self.query("SELECT COUNT(*) FROM set_parts WHERE set_num = 'fig-0001'"),
            [(0,)],
        )

    def test_spare_parts_are_excluded(self) -> None:
        # 2 + 3 found/included, the spare row with quantity 7 must not be added.
        self.assertEqual(
            self.query(
                "SELECT quantity FROM set_parts WHERE set_num = '100-1' AND part_num = '3001' AND color_id = 1"
            ),
            [(5,)],
        )

    def test_duplicate_part_lines_are_summed(self) -> None:
        self.assertEqual(
            self.query(
                "SELECT quantity FROM set_parts WHERE set_num = '100-1' AND part_num = '3001' AND color_id = 1"
            ),
            [(5,)],
        )
        self.assertEqual(self.summary["set_parts"], 3)

    def test_element_ids_are_sorted_and_part_colors_include_element_only_rows(self) -> None:
        rows = self.query(
            "SELECT part_num, color_id, element_ids FROM part_colors ORDER BY part_num, color_id"
        )
        self.assertEqual(
            rows,
            [
                ("3001", 1, "300126,4109790"),
                ("3003", 1, "4000001"),
            ],
        )

    def test_image_url_is_smallest_non_empty_and_schema_meta_is_set(self) -> None:
        self.assertEqual(
            self.query(
                "SELECT img_url FROM part_colors WHERE part_num = '3001' AND color_id = 1"
            ),
            [("https://img/a.png",)],
        )
        meta = dict(self.query("SELECT key, value FROM meta"))
        self.assertEqual(meta["schema_version"], "3")
        self.assertEqual(meta["source"], "rebrickable-downloads")
        self.assertIn("source_updated_at", meta)

    def test_minifig_inventories_use_latest_inventory_and_fallback_names(self) -> None:
        self.assertEqual(
            self.query(
                "SELECT set_num, fig_num, quantity FROM set_minifigs "
                "ORDER BY set_num, fig_num"
            ),
            [
                ("100-1", "fig-0001", 3),
                ("100-1", "fig-0003", 1),
                ("200-1", "fig-0002", 1),
            ],
        )
        self.assertEqual(
            self.query("SELECT name FROM minifigs WHERE fig_num = 'fig-0003'"),
            [("fig-0003",)],
        )

    def test_external_mappings_are_filtered_and_sorted(self) -> None:
        self.assertEqual(
            self.query(
                "SELECT part_num, system, external_id FROM part_mappings "
                "WHERE part_num = '3001' ORDER BY system, external_id"
            ),
            [
                ("3001", "BL", "3001"),
                ("3001", "BO", "771344"),
                ("3001", "LE", "72841"),
            ],
        )
        self.assertEqual(
            self.query(
                "SELECT color_id, system, external_id FROM color_mappings "
                "WHERE color_id = 1 ORDER BY system"
            ),
            [(1, "BL", "11"), (1, "BO", "38")],
        )
        self.assertEqual(
            self.query(
                "SELECT set_num, system, external_id FROM set_mappings ORDER BY set_num"
            ),
            [("100-1", "BO", "401584")],
        )

    def test_theme_full_name_path(self) -> None:
        self.assertEqual(
            self.query("SELECT full_name FROM themes WHERE id = 2"),
            [("Space > Classic Space",)],
        )
        self.assertEqual(
            self.query("SELECT theme_name FROM sets WHERE set_num = '100-1'"),
            [("Space > Classic Space",)],
        )

    def test_appears_in_indexes_exist(self) -> None:
        indexes = {
            row[0]
            for row in self.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'set_parts'"
            )
        }
        self.assertIn("idx_set_parts_part_color", indexes)
        self.assertNotIn("idx_set_parts_part", indexes)

    def test_build_twice_is_byte_identical(self) -> None:
        second_output = self.temp_dir / "out" / "catalog2.db.gz"
        build_catalog.build_catalog(
            self.cache_dir,
            second_output,
            allow_download=False,
            min_sets=0,
            min_set_parts=0,
        )
        self.assertEqual(self.output.read_bytes(), second_output.read_bytes())


if __name__ == "__main__":
    unittest.main()
