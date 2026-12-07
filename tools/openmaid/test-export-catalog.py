#!/usr/bin/env python3
"""测试 export-catalog.py 从 Profiles/*.json 导出与校验 profiles.json。"""

from __future__ import annotations

import importlib.util
import json
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from openmaid_common import LOCK_PATH, PROFILES_CATALOG_PATH, save_lock  # noqa: E402

_spec = importlib.util.spec_from_file_location("export_catalog_t", TOOLS_DIR / "export-catalog.py")
assert _spec and _spec.loader
catalog_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(catalog_mod)


class ExportCatalogTests(unittest.TestCase):
    def test_repository_catalog_has_expected_profiles(self) -> None:
        data = json.loads(PROFILES_CATALOG_PATH.read_text(encoding="utf-8"))
        self.assertEqual(data["engine"], "age")
        ids = {p["id"] for p in data["profiles"]}
        self.assertTrue({"bg0", "verita", "arterial"} <= ids)
        self.assertGreaterEqual(len(ids), 13)

    def test_generates_and_checks_catalog_round_trip(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            src = root / "src"
            prof_dir = src / "engine" / "Ome.Engine" / "Profiles"
            prof_dir.mkdir(parents=True)
            (prof_dir / "bg0.json").write_text(
                json.dumps(
                    {
                        "id": "bg0",
                        "displayTitle": "Ikusa Megami ZERO",
                        "catalogIdentities": [{"catalogRevision": "S4IC415", "title": "戦女神ZERO"}],
                        "scriptRevisions": ["SYS4415"],
                        "engineBuild": "4.15D",
                        "engineAbiId": "SYS4415",
                        "naturalBootScript": "SYSTEM4.BIN",
                        "support": {"play": "P3", "modding": "M3"},
                    },
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )
            lock_path = root / "source-lock.json"
            save_lock(
                {
                    "schemaVersion": 1,
                    "engine": "openmaid",
                    "upstream": {
                        "repo": "https://example.invalid/repo.git",
                        "branch": "develop",
                        "commit": "a" * 40,
                        "tag": "v0.14.0",
                        "license": "MIT",
                    },
                    "catalog": {"sourceDir": "engine/Ome.Engine/Profiles"},
                },
                lock_path,
            )
            out_path = root / "profiles.json"
            payload = catalog_mod.export_catalog(src, lock_path=lock_path, output_path=out_path, check_only=False)
            self.assertEqual(len(payload["profiles"]), 1)
            catalog_mod.export_catalog(src, lock_path=lock_path, output_path=out_path, check_only=True)


if __name__ == "__main__":
    unittest.main()
