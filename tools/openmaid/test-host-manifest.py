#!/usr/bin/env python3
"""测试 check-host-manifest.py 对宿主清单与禁用桌面入口约束的校验。"""

from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
import sys

sys.path.insert(0, str(TOOLS_DIR))
from openmaid_common import HOST_MANIFEST_PATH, LOCK_PATH  # noqa: E402

_spec = importlib.util.spec_from_file_location("check_manifest_test", TOOLS_DIR / "check-host-manifest.py")
assert _spec and _spec.loader
check_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(check_mod)


class HostManifestTests(unittest.TestCase):
    def test_repository_manifest_passes(self) -> None:
        check_mod.check_manifest_xml(HOST_MANIFEST_PATH, LOCK_PATH)

    def test_rejects_launcher_category(self) -> None:
        raw = HOST_MANIFEST_PATH.read_text(encoding="utf-8")
        broken = raw.replace(
            '<category android:name="android.intent.category.DEFAULT" />',
            '<category android:name="android.intent.category.DEFAULT" />\n        <category android:name="android.intent.category.LAUNCHER" />',
        )
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "AndroidManifest.xml"
            p.write_text(broken, encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "LAUNCHER"):
                check_mod.check_manifest_xml(p, LOCK_PATH)

    def test_rejects_exported_runtime_activity(self) -> None:
        raw = HOST_MANIFEST_PATH.read_text(encoding="utf-8")
        broken = raw.replace(
            'android:name="com.tyranor.next.age.TyranorAgeActivity"\n        android:configChanges',
            'android:name="com.tyranor.next.age.TyranorAgeActivity"\n        android:exported="true"\n        android:configChanges',
        ).replace('android:exported="false"\n        android:launchMode="singleInstancePerTask"', 'android:launchMode="singleInstancePerTask"')
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "AndroidManifest.xml"
            p.write_text(broken, encoding="utf-8")
            with self.assertRaisesRegex(ValueError, 'exported="false"'):
                check_mod.check_manifest_xml(p, LOCK_PATH)


if __name__ == "__main__":
    unittest.main()
