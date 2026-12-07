#!/usr/bin/env python3
"""测试 sync-upstream.py 同步上游提交、重放补丁队列与更新 source-lock.json 和 profiles.json。"""

from __future__ import annotations

import importlib.util
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from openmaid_common import git_environment, save_lock, save_series_file  # noqa: E402

_spec = importlib.util.spec_from_file_location("sync_upstream_t", TOOLS_DIR / "sync-upstream.py")
assert _spec and _spec.loader
sync_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(sync_mod)


def _git(repo: Path, *args: str) -> str:
    return subprocess.check_output(
        ["git", "-C", str(repo), *args],
        text=True,
        encoding="utf-8",
        env=git_environment(),
    ).strip()


class SyncUpstreamTests(unittest.TestCase):
    def test_syncs_new_commit_tag_and_profiles(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            remote = root / "remote"
            remote.mkdir()
            _git(remote, "init", "-b", "develop")
            _git(remote, "config", "user.email", "test@example.invalid")
            _git(remote, "config", "user.name", "Test")
            prof_dir = remote / "engine" / "Ome.Engine" / "Profiles"
            prof_dir.mkdir(parents=True)
            (prof_dir / "bg0.json").write_text(
                json.dumps(
                    {
                        "id": "bg0",
                        "displayTitle": "Ikusa Megami ZERO",
                        "catalogIdentities": [{"catalogRevision": "S4IC415", "title": "戦女神ZERO"}],
                        "scriptRevisions": ["SYS4415"],
                        "naturalBootScript": "SYSTEM4.BIN",
                    },
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )
            _git(remote, "add", ".")
            _git(remote, "commit", "-m", "v0.14.0")
            _git(remote, "tag", "v0.14.0")
            old_sha = _git(remote, "rev-parse", "HEAD")

            (prof_dir / "verita.json").write_text(
                json.dumps(
                    {
                        "id": "verita",
                        "displayTitle": "Ikusa Megami VERITA",
                        "catalogIdentities": [{"catalogRevision": "S4IC424", "title": "戦女神VERITA"}],
                        "scriptRevisions": ["SYS4424"],
                        "naturalBootScript": "SYSTEM4.BIN",
                    },
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )
            _git(remote, "add", ".")
            _git(remote, "commit", "-m", "v0.15.0")
            _git(remote, "tag", "v0.15.0")
            new_sha = _git(remote, "rev-parse", "HEAD")

            patches_dir = root / "patches"
            series_file = patches_dir / "series"
            save_series_file([], series_file)
            lock_path = root / "source-lock.json"
            save_lock(
                {
                    "schemaVersion": 1,
                    "engine": "openmaid",
                    "upstream": {
                        "repo": str(remote),
                        "branch": "develop",
                        "commit": old_sha,
                        "tag": "v0.14.0",
                        "license": "MIT",
                    },
                    "patches": {"dir": "patches", "seriesFile": "patches/series", "series": []},
                    "host": {"versionCode": 1, "versionName": "0.1.0"},
                    "catalog": {"sourceDir": "engine/Ome.Engine/Profiles"},
                },
                lock_path,
            )
            catalog_path = root / "profiles.json"
            checkout = root / "checkout"

            summary = sync_mod.sync_upstream(
                checkout,
                lock_path=lock_path,
                patches_dir=patches_dir,
                series_file=series_file,
                catalog_path=catalog_path,
                release_tag="v0.2.0",
            )
            self.assertTrue(summary["changed"])
            self.assertEqual(summary["newCommit"], new_sha)
            self.assertEqual(summary["newTag"], "v0.15.0")
            self.assertEqual(summary["profileCount"], 2)
            self.assertEqual(summary["versionCode"], 2)
            self.assertEqual(summary["versionName"], "0.2.0")


if __name__ == "__main__":
    unittest.main()
