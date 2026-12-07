#!/usr/bin/env python3
"""测试 export-patches.py、apply-patches.py 与 verify-upstream.py 完整回环及仓库锁一致性。"""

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
from openmaid_common import (  # noqa: E402
    LOCK_PATH,
    PATCHES_DIR,
    SERIES_PATH,
    git_environment,
    load_lock,
    save_lock,
    save_series_file,
    validate_patch_series_sync,
)


def _load(name: str, alias: str):
    spec = importlib.util.spec_from_file_location(alias, TOOLS_DIR / name)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


verify_mod = _load("verify-upstream.py", "ps_verify")
apply_mod = _load("apply-patches.py", "ps_apply")
export_mod = _load("export-patches.py", "ps_export")


def _git(repo: Path, *args: str) -> str:
    return subprocess.check_output(
        ["git", "-C", str(repo), *args],
        text=True,
        encoding="utf-8",
        env=git_environment(),
    ).strip()


class PatchSeriesTests(unittest.TestCase):
    def setUp(self) -> None:
        tmp = tempfile.TemporaryDirectory(prefix="openmaid-series-")
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.upstream = self.root / "upstream"
        self.upstream.mkdir()
        _git(self.upstream, "init", "-b", "develop")
        _git(self.upstream, "config", "user.email", "test@example.invalid")
        _git(self.upstream, "config", "user.name", "Test")
        (self.upstream / "engine.cs").write_text("class Engine {}\n", encoding="utf-8", newline="\n")
        _git(self.upstream, "add", ".")
        _git(self.upstream, "commit", "-m", "base")
        self.revision = _git(self.upstream, "rev-parse", "HEAD")

        self.patches_dir = self.root / "patches"
        self.series_file = self.patches_dir / "series"
        self.lock_path = self.root / "source-lock.json"
        save_series_file([], self.series_file)
        save_lock(
            {
                "schemaVersion": 1,
                "engine": "openmaid",
                "upstream": {
                    "repo": str(self.upstream),
                    "branch": "develop",
                    "commit": self.revision,
                    "tag": "v0.14.0",
                    "license": "MIT",
                },
                "patches": {"dir": "patches", "seriesFile": "patches/series", "series": []},
            },
            self.lock_path,
        )

    def test_export_apply_idempotent_and_tamper_rejection(self) -> None:
        dev = self.root / "dev"
        subprocess.run(
            ["git", "clone", "--quiet", "--config", "core.autocrlf=false", str(self.upstream), str(dev)],
            check=True,
            env=git_environment(),
        )
        _git(dev, "config", "user.email", "test@example.invalid")
        _git(dev, "config", "user.name", "Test")
        _git(dev, "checkout", "-b", "tyn", self.revision)
        (dev / "android").mkdir()
        (dev / "android" / "Main.cs").write_text("class Main {}\n", encoding="utf-8", newline="\n")
        _git(dev, "add", ".")
        _git(dev, "commit", "-m", "tyn: add android runtime")

        exported = export_mod.export_patches(
            dev, branch="tyn", lock_path=self.lock_path, patches_dir=self.patches_dir, series_file=self.series_file
        )
        self.assertEqual(len(exported["patches"]), 1)

        work = self.root / "work"
        subprocess.run(
            ["git", "clone", "--quiet", "--config", "core.autocrlf=false", str(self.upstream), str(work)],
            check=True,
            env=git_environment(),
        )
        _git(work, "checkout", "--detach", self.revision)

        res1 = apply_mod.apply_patches(
            work, lock_path=self.lock_path, patches_dir=self.patches_dir, series_file=self.series_file
        )
        self.assertEqual(res1["state"], "applied")
        self.assertTrue((work / "android" / "Main.cs").is_file())

        # 幂等重复应用
        res2 = apply_mod.apply_patches(
            work, lock_path=self.lock_path, patches_dir=self.patches_dir, series_file=self.series_file
        )
        self.assertEqual(res2["state"], "already-applied")

        # 篡改补丁文件必须因 SHA-256 不匹配而拒绝
        patch_file = self.patches_dir / exported["patches"][0]["file"]
        patch_file.write_bytes(patch_file.read_bytes() + b"\n")
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            validate_patch_series_sync(load_lock(self.lock_path), patches_dir=self.patches_dir, series_path=self.series_file)

    def test_committed_repository_series_matches_lock(self) -> None:
        lock = load_lock(LOCK_PATH)
        entries = validate_patch_series_sync(lock, patches_dir=PATCHES_DIR, series_path=SERIES_PATH)
        self.assertGreaterEqual(len(entries), 1)


if __name__ == "__main__":
    unittest.main()
