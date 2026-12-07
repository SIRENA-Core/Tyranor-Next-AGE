#!/usr/bin/env python3
"""从 OpenMaidEngine 上游 engine/Ome.Engine/Profiles/*.json 导出确定性 profiles.json。"""

from __future__ import annotations

import argparse
import json
import sys
from collections import defaultdict
from pathlib import Path
from typing import Any

sys.path.insert(0, str(Path(__file__).resolve().parent))
from openmaid_common import LOCK_PATH, PROFILES_CATALOG_PATH, load_lock, write_lf_utf8  # noqa: E402


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="从 OpenMaidEngine Profiles/*.json 生成 profiles.json")
    parser.add_argument("--source", required=True, type=Path, help="外部 OpenMaidEngine 上游源码根目录")
    parser.add_argument("--lock", type=Path, default=LOCK_PATH, help="source-lock.json 路径")
    parser.add_argument("--output", type=Path, default=PROFILES_CATALOG_PATH, help="profiles.json 输出路径")
    parser.add_argument("--check", action="store_true", help="仅校验现有 profiles.json 与上游导出结果字节一致")
    return parser.parse_args(argv)


def build_catalog_payload(profiles_dir: Path, lock: dict[str, Any]) -> dict[str, Any]:
    if not profiles_dir.is_dir():
        raise FileNotFoundError(f"找不到上游 Profiles 目录：{profiles_dir}")

    json_files = sorted(profiles_dir.glob("*.json"), key=lambda p: p.name.lower())
    if not json_files:
        raise ValueError(f"Profiles 目录中未找到任何 .json 文件：{profiles_dir}")

    profiles_out: list[dict[str, Any]] = []
    rev_map: dict[str, list[dict[str, str]]] = defaultdict(list)

    for json_file in json_files:
        raw = json.loads(json_file.read_text(encoding="utf-8"))
        pid = raw.get("id")
        display_title = raw.get("displayTitle")
        identities = raw.get("catalogIdentities") or []
        script_revisions = raw.get("scriptRevisions") or []
        boot_script = raw.get("naturalBootScript") or "SYSTEM4.BIN"
        if not pid or not display_title or not identities:
            raise ValueError(f"Profile 文件缺少必要字段：{json_file}")

        norm_identities = [
            {
                "catalogRevision": str(entry["catalogRevision"]).strip(),
                "title": str(entry["title"]).strip(),
            }
            for entry in identities
        ]
        for entry in norm_identities:
            rev_map[entry["catalogRevision"]].append({"profileId": pid, "title": entry["title"]})

        profiles_out.append(
            {
                "id": pid,
                "displayTitle": display_title,
                "catalogIdentities": norm_identities,
                "scriptRevisions": [str(r) for r in script_revisions],
                "engineBuild": raw.get("engineBuild"),
                "engineAbiId": raw.get("engineAbiId"),
                "naturalBootScript": boot_script,
                "support": raw.get("support") or {},
            }
        )

    profiles_out.sort(key=lambda item: item["id"].lower())
    sorted_rev_map = {
        rev: sorted(entries, key=lambda item: (item["profileId"], item["title"]))
        for rev, entries in sorted(rev_map.items())
    }

    upstream = lock.get("upstream", {})
    return {
        "schemaVersion": 1,
        "engine": "age",
        "upstreamCommit": upstream.get("commit", ""),
        "upstreamTag": upstream.get("tag", ""),
        "detect": {
            "catalogFile": "SYS4INI.BIN",
            "caseInsensitive": True,
            "headerEncoding": "cp932",
        },
        "profiles": profiles_out,
        "catalogRevisionMap": sorted_rev_map,
    }


def serialize_catalog(payload: dict[str, Any]) -> str:
    return json.dumps(payload, ensure_ascii=False, indent=2) + "\n"


def export_catalog(
    source_dir: Path,
    *,
    lock_path: Path = LOCK_PATH,
    output_path: Path = PROFILES_CATALOG_PATH,
    check_only: bool = False,
) -> dict[str, Any]:
    lock = load_lock(lock_path)
    rel_dir = lock.get("catalog", {}).get("sourceDir", "engine/Ome.Engine/Profiles")
    payload = build_catalog_payload(source_dir / rel_dir, lock)
    expected_text = serialize_catalog(payload)

    if check_only:
        if not output_path.is_file():
            raise FileNotFoundError(f"缺少游戏识别目录文件：{output_path}")
        actual_text = output_path.read_text(encoding="utf-8")
        if actual_text != expected_text:
            raise RuntimeError(
                f"{output_path} 与上游 Profiles 不一致，请运行 python tools/openmaid/export-catalog.py --source <OpenMaid> 重新生成。"
            )
    else:
        write_lf_utf8(output_path, expected_text)
    return payload


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    try:
        payload = export_catalog(
            args.source.resolve(),
            lock_path=args.lock.resolve(),
            output_path=args.output.resolve(),
            check_only=args.check,
        )
    except Exception as exc:  # noqa: BLE001
        print(f"[export-catalog] FAILED: {exc}", file=sys.stderr)
        return 1

    mode = "CHECK OK" if args.check else "GENERATED"
    print(f"[export-catalog] {mode}: {len(payload['profiles'])} profile(s).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
