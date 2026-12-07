#!/usr/bin/env python3
"""在临时 git 仓库上测试上游纯净检出、防篡改与 --patched 校验（无需联网）。"""

from __future__ import annotations

import importlib.util
import subprocess
import tempfile
import unittest
from pathlib import Path
import sys

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from openmaid_common import git_environment, save_lock, save_series_file  # noqa: E402

_spec = importlib.util.spec_from_file_location("verify_mod_t", TOOLS_DIR / "verify-upstream.py")
assert _spec and _spec.loader
verify_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(verify_mod)


def _git(repo: Path, *args: str) -> str:
    return subprocess.check_output(
        ["git", "-C", str(repo), *args],
        text=True,
        encoding="utf-8",
        env=git_environment(),
    ).strip()


class UpstreamIntegrityTests(unittest.TestCase):
    def setUp(self) -> None:
        tmp = tempfile.TemporaryDirectory(prefix="openmaid-integrity-")
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.source = self.root / "upstream"
        self.source.mkdir()
        _git(self.source, "init", "-b", "develop")
        _git(self.source, "config", "user.email", "test@example.invalid")
        _git(self.source, "config", "user.name", "Test")
        (self.source / "README.md").write_text("base\n", encoding="utf-8", newline="\n")
        (self.source / ".gitignore").write_text("build/\n", encoding="utf-8", newline="\n")
        _git(self.source, "add", ".")
        _git(self.source, "commit", "-m", "base")
        self.commit = _git(self.source, "rev-parse", "HEAD")

        self.patches_dir = self.root / "patches"
        self.series_file = self.patches_dir / "series"
        save_series_file([], self.series_file)
        self.lock_path = self.root / "source-lock.json"
        save_lock(
            {
                "schemaVersion": 1,
                "engine": "openmaid",
                "upstream": {
                    "repo": str(self.source),
                    "branch": "develop",
                    "commit": self.commit,
                    "tag": "v0.14.0",
                    "license": "MIT",
                },
                "patches": {"dir": "patches", "seriesFile": "patches/series", "series": []},
            },
            self.lock_path,
        )

    def test_clean_checkout_passes(self) -> None:
        res = verify_mod.verify_upstream_checkout(
            self.source, lock_path=self.lock_path, patches_dir=self.patches_dir, series_file=self.series_file
        )
        self.assertEqual(res["head"], self.commit)
        self.assertEqual(res["patchCount"], 0)

    def test_rejects_unstaged_and_ignored_files(self) -> None:
        (self.source / "README.md").write_text("dirty\n", encoding="utf-8")
        with self.assertRaises(RuntimeError):
            verify_mod.verify_upstream_checkout(
                self.source, lock_path=self.lock_path, patches_dir=self.patches_dir, series_file=self.series_file
            )
        _git(self.source, "checkout", "--", "README.md")
        (self.source / "build").mkdir()
        (self.source / "build" / "stray.txt").write_text("x\n", encoding="utf-8")
        with self.assertRaises(RuntimeError):
            verify_mod.verify_upstream_checkout(
                self.source, lock_path=self.lock_path, patches_dir=self.patches_dir, series_file=self.series_file
            )

    def test_rejects_replace_ref(self) -> None:
        (self.source / "README.md").write_text("tamper\n", encoding="utf-8")
        _git(self.source, "commit", "-am", "tamper")
        tamper = _git(self.source, "rev-parse", "HEAD")
        _git(self.source, "checkout", "--detach", self.commit)
        _git(self.source, "replace", self.commit, tamper)
        with self.assertRaisesRegex(RuntimeError, "replace"):
            verify_mod.verify_upstream_checkout(
                self.source, lock_path=self.lock_path, patches_dir=self.patches_dir, series_file=self.series_file
            )


if __name__ == "__main__":
    unittest.main()
