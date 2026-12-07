#!/usr/bin/env python3
"""跨平台可复现构建并校验 Tyranor-Next-AGE 外置宿主 APK，所有中间产物输出到仓库外部。"""

from __future__ import annotations

import argparse
import importlib.util
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path
from typing import Any

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from openmaid_common import (  # noqa: E402
    HOST_DIR,
    HOST_MANIFEST_PATH,
    LOCK_PATH,
    PROFILES_CATALOG_PATH,
    REPO_ROOT,
    load_lock,
    run_git,
)


def _load_tool(filename: str, module_name: str):
    spec = importlib.util.spec_from_file_location(module_name, TOOLS_DIR / filename)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


apply_patches_mod = _load_tool("apply-patches.py", "apply_patches_build")
verify_upstream_mod = _load_tool("verify-upstream.py", "verify_upstream_build")
export_catalog_mod = _load_tool("export-catalog.py", "export_catalog_build")
check_manifest_mod = _load_tool("check-host-manifest.py", "check_manifest_build")

ABI_TO_RID = {
    "arm64-v8a": "android-arm64",
    "x86_64": "android-x64",
}


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="构建并校验 Tyranor-Next-AGE 外置宿主 APK")
    parser.add_argument("--source", required=True, type=Path, help="外部 OpenMaidEngine 上游工作区路径")
    parser.add_argument("--build-root", required=True, type=Path, help="外部构建与产物输出目录（位于仓库外）")
    parser.add_argument("--output-apk", type=Path, default=None, help="可选：复制最终已签名 APK 到指定路径")
    parser.add_argument("--configuration", default="Release", choices=("Debug", "Release"), help="构建模式（默认 Release）")
    parser.add_argument("--abis", default="arm64-v8a,x86_64", help="目标 ABI（逗号分隔，默认 arm64-v8a,x86_64）")
    parser.add_argument("--native-libs-dir", type=Path, default=None, help="可选：预编译双 ABI libome_movie_ffmpeg.so 目录")
    parser.add_argument("--dev", action="store_true", help="使用临时调试密钥自动签名（仅开发测试）")
    parser.add_argument("--keystore", type=Path, default=None, help="Release 签名 keystore 路径")
    parser.add_argument("--store-pass", default=None, help="keystore 密码")
    parser.add_argument("--key-alias", default=None, help="签名 alias")
    parser.add_argument("--key-pass", default=None, help="key 密码")
    parser.add_argument("--godot", type=Path, default=None, help="显式指定 Godot 4.7 .NET 控制台可执行文件")
    parser.add_argument("--android-sdk", type=Path, default=None, help="显式指定 Android SDK 目录")
    parser.add_argument("--java-home", type=Path, default=None, help="显式指定 JDK 17 目录")
    parser.add_argument("--skip-apply-patches", action="store_true", help="假设外部工作区已干净打好补丁，跳过重置")
    return parser.parse_args(argv)


def find_godot(explicit: Path | None) -> Path:
    if explicit is not None:
        return explicit.resolve()
    for env_var in ("OME_GODOT_CONSOLE", "GODOT_CONSOLE", "GODOT_BIN"):
        val = os.environ.get(env_var)
        if val and Path(val).is_file():
            return Path(val).resolve()
    candidates = (
        ["Godot_v4.7-stable_mono_win64_console.exe", "Godot_v4.7-stable_mono_win64.exe"]
        if os.name == "nt"
        else ["Godot_v4.7-stable_mono_linux.x86_64", "godot"]
    )
    for name in candidates:
        found = shutil.which(name)
        if found:
            return Path(found).resolve()
    raise FileNotFoundError("找不到 Godot 4.7 .NET 控制台程序，请设置 OME_GODOT_CONSOLE 或传递 --godot")


def find_android_sdk(explicit: Path | None) -> Path:
    if explicit is not None:
        return explicit.resolve()
    for env_var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(env_var)
        if val and Path(val).is_dir():
            return Path(val).resolve()
    raise FileNotFoundError("找不到 Android SDK，请设置 ANDROID_HOME 或传递 --android-sdk")


def find_java_home(explicit: Path | None) -> Path:
    if explicit is not None:
        return explicit.resolve()
    if os.environ.get("JAVA_HOME") and Path(os.environ["JAVA_HOME"]).is_dir():
        return Path(os.environ["JAVA_HOME"]).resolve()
    javac = shutil.which("javac")
    if javac:
        return Path(javac).resolve().parent.parent
    raise FileNotFoundError("找不到 JDK 17，请设置 JAVA_HOME 或传递 --java-home")


def find_sdk_tool(android_sdk: Path, build_tools_version: str, name: str) -> Path:
    bt_dir = android_sdk / "build-tools" / build_tools_version
    if not bt_dir.is_dir():
        bt_root = android_sdk / "build-tools"
        dirs = sorted(bt_root.iterdir(), reverse=True) if bt_root.is_dir() else []
        if not dirs:
            raise FileNotFoundError(f"找不到 Android build-tools：{bt_dir}")
        bt_dir = dirs[0]
    exts = (".bat", ".exe", "") if os.name == "nt" else ("",)
    for ext in exts:
        candidate = bt_dir / f"{name}{ext}"
        if candidate.is_file():
            return candidate
    raise FileNotFoundError(f"在 {bt_dir} 中找不到 {name}")


def find_ndk_dir(android_sdk: Path, expected_ndk: str) -> Path:
    pinned = android_sdk / "ndk" / expected_ndk
    if (pinned / "source.properties").is_file():
        return pinned.resolve()
    for env_var in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT"):
        val = os.environ.get(env_var)
        if val and (Path(val) / "source.properties").is_file():
            return Path(val).resolve()
    ndk_root = android_sdk / "ndk"
    if ndk_root.is_dir():
        for entry in sorted(ndk_root.iterdir(), reverse=True):
            if (entry / "source.properties").is_file():
                return entry.resolve()
    raise FileNotFoundError(f"找不到 Android NDK（期望 {expected_ndk}）")


def resolve_godot_editor_data(godot_bin: Path) -> Path:
    godot_dir = godot_bin.parent
    if (godot_dir / "_sc_").exists() or (godot_dir / "._sc_").exists():
        return godot_dir / "editor_data"
    if os.name == "nt":
        return Path(os.environ["APPDATA"]) / "Godot"
    xdg_data = Path(os.environ.get("XDG_DATA_HOME", Path.home() / ".local" / "share"))
    return xdg_data / "godot"


def ensure_dev_keystore(build_root: Path, java_home: Path) -> tuple[Path, str, str, str]:
    keystore = build_root / "dev-debug.keystore"
    store_pass = "tyranor-dev-debug"
    key_alias = "tyranor-dev"
    key_pass = "tyranor-dev-debug"
    if keystore.is_file():
        return keystore, store_pass, key_alias, key_pass

    keytool_name = "keytool.exe" if os.name == "nt" else "keytool"
    keytool = java_home / "bin" / keytool_name
    if not keytool.is_file():
        which_kt = shutil.which("keytool")
        if not which_kt:
            raise FileNotFoundError(f"找不到 keytool：{keytool}")
        keytool = Path(which_kt)

    keystore.parent.mkdir(parents=True, exist_ok=True)
    proc = subprocess.run(
        [
            str(keytool),
            "-genkeypair",
            "-keystore", str(keystore),
            "-storepass", store_pass,
            "-alias", key_alias,
            "-keypass", key_pass,
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "3650",
            "-dname", "CN=Tyranor Dev Debug, O=Tyranor-Next, C=CN",
        ],
        check=False,
        text=True,
        encoding="utf-8",
        errors="replace",
        capture_output=True,
    )
    if proc.returncode != 0:
        raise RuntimeError(f"生成开发调试 keystore 失败：{proc.stderr or proc.stdout}")
    return keystore, store_pass, key_alias, key_pass


def prepare_native_ffmpeg(
    source_dir: Path,
    build_root: Path,
    abis: list[str],
    native_libs_dir: Path | None,
    ndk_dir: Path,
) -> dict[str, Path]:
    if native_libs_dir is None:
        if os.name == "nt":
            raise RuntimeError("Windows 环境请通过 --native-libs-dir 提供已交叉编译的 libome_movie_ffmpeg.so 目录")
        native_out = build_root / "native-ffmpeg"
        env = os.environ.copy()
        env["ANDROID_NDK_ROOT"] = str(ndk_dir)
        env["OME_ANDROID_OUTPUT"] = str(native_out)
        script = source_dir / "android" / "native" / "ffmpeg" / "build-android.sh"
        target_arg = "all" if len(abis) > 1 else abis[0]
        subprocess.run(["bash", str(script), target_arg], env=env, check=True)
        native_libs_dir = native_out

    resolved: dict[str, Path] = {}
    for abi in abis:
        rid = ABI_TO_RID[abi]
        for candidate in (
            native_libs_dir / rid / "libome_movie_ffmpeg.so",
            native_libs_dir / abi / "libome_movie_ffmpeg.so",
        ):
            if candidate.is_file() and candidate.stat().st_size > 0:
                resolved[abi] = candidate
                break
        else:
            raise FileNotFoundError(f"缺少 {abi} 架构的 libome_movie_ffmpeg.so（查找目录：{native_libs_dir}）")
    return resolved


def stage_patched_source(source_dir: Path, stage_dir: Path) -> None:
    """将已打补丁的 OpenMaidEngine 工作区复制至仓库外 stage 目录。"""
    tracked = run_git(source_dir, ["-c", "core.quotePath=false", "ls-files"]).stdout.splitlines()
    for rel in tracked:
        src = source_dir / rel
        if not src.is_file():
            continue
        dst = stage_dir / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dst)
    # 同步已暂存但尚未 commit 的补丁新增文件
    staged = run_git(source_dir, ["-c", "core.quotePath=false", "diff", "--cached", "--name-only", "--diff-filter=AM"]).stdout.splitlines()
    for rel in staged:
        src = source_dir / rel
        if not src.is_file():
            continue
        dst = stage_dir / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dst)


def build_saf_aar(
    stage_dir: Path,
    build_root: Path,
    godot_aar: Path,
    gradle_project: Path,
    configuration: str,
) -> Path:
    saf_src = stage_dir / "android" / "plugins" / "ome-saf"
    saf_ws = build_root / "saf-workspace"
    if saf_ws.exists():
        shutil.rmtree(saf_ws)
    shutil.copytree(saf_src, saf_ws)

    jar_path = saf_ws / "godot-template-classes.jar"
    with zipfile.ZipFile(godot_aar, "r") as zf:
        jar_path.write_bytes(zf.read("classes.jar"))

    wrapper = gradle_project / ("gradlew.bat" if os.name == "nt" else "gradlew")
    if os.name != "nt":
        os.chmod(wrapper, 0o755)

    task = ":saf:assembleDebug" if configuration == "Debug" else ":saf:assembleRelease"
    cmd = [str(wrapper), "-p", str(saf_ws), "--no-daemon", task, f"-PgodotClasses={jar_path}"]
    offline = subprocess.run([*cmd, "--offline"], check=False)
    if offline.returncode != 0:
        subprocess.run(cmd, check=True)

    aar_name = "saf-debug.aar" if configuration == "Debug" else "saf-release.aar"
    built = saf_ws / "saf" / "build" / "outputs" / "aar" / aar_name
    if not built.is_file():
        raise FileNotFoundError(f"未生成 SAF AAR：{built}")
    return built


def apply_tyranor_host_overlay(
    gradle_project: Path,
    catalog_path: Path,
) -> None:
    """将 Tyranor-Next 宿主 Manifest、Java 启动入口、资源与 profiles.json 覆盖写入 Godot Gradle 工程。"""
    src_main = gradle_project / "src" / "main"
    manifest_text = HOST_MANIFEST_PATH.read_text(encoding="utf-8")
    # AGP 8+ 在 build.gradle 中声明 namespace，禁止 manifest 保留 package 属性
    manifest_text = re.sub(r'\s+package="[^"]+"', "", manifest_text, count=1)
    (src_main / "AndroidManifest.xml").write_text(manifest_text, encoding="utf-8", newline="\n")

    java_src = HOST_DIR / "src" / "main" / "java"
    java_dst = src_main / "java"
    for path in java_src.rglob("*.java"):
        rel = path.relative_to(java_src)
        target = java_dst / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, target)

    res_src = HOST_DIR / "res"
    res_dst = src_main / "res"
    for path in res_src.rglob("*"):
        if not path.is_file():
            continue
        rel = path.relative_to(res_src)
        target = res_dst / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, target)

    profiles_dst = gradle_project / "tyn-assets" / "tyn" / "profiles.json"
    profiles_dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(catalog_path, profiles_dst)

    # Godot --export-debug / --export-release 会在调用 gradlew 前生成 src/{debug,release}/AndroidManifest.xml
    # 并清理默认 assets 目录；使用独立 sourceSet 保留 tyn/profiles.json，并在 manifest 合并前移除 .GodotAppLauncher。
    build_gradle = gradle_project / "build.gradle"
    hook = r"""
// --- Tyranor-Next-AGE host overlay ---
android {
    sourceSets {
        main.assets.srcDirs += ['tyn-assets']
    }
}
tasks.matching { it.name.startsWith("process") && it.name.endsWith("MainManifest") }.configureEach {
    doFirst {
        ["debug", "release"].each { bt ->
            def genManifest = file("src/${bt}/AndroidManifest.xml")
            if (genManifest.exists()) {
                def text = genManifest.getText("UTF-8")
                def metas = text.readLines().findAll { it.contains("org.godotengine.") && it.trim().startsWith("<meta-data") }.collect { it.trim() }.join("\n        ")
                genManifest.setText('''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">
    <application>
        ''' + metas + '''
    </application>
</manifest>
''', "UTF-8")
            }
        }
    }
}
"""
    build_gradle.write_text(build_gradle.read_text(encoding="utf-8") + hook, encoding="utf-8", newline="\n")


def write_export_presets(
    project_dir: Path,
    template_path: Path,
    lock: dict[str, Any],
    abis: list[str],
    keystore: Path,
    store_pass: str,
    key_alias: str,
    key_pass: str,
    configuration: str,
) -> str:
    host = lock["host"]
    preset_name = f"Tyranor-Next-AGE {configuration}"
    base = template_path.read_text(encoding="utf-8")
    base = (
        base.replace("@ARCH@", configuration)
        .replace("@X64@", str("x86_64" in abis).lower())
        .replace("@ARM64@", str("arm64-v8a" in abis).lower())
        .replace('name="Android ', f'name="{preset_name} (')
        .replace('package/unique_name="org.openmaid.engine"', f'package/unique_name="{host["packageName"]}"')
        .replace('gradle_build/min_sdk="24"', f'gradle_build/min_sdk="{host["minSdk"]}"')
        .replace('gradle_build/target_sdk="36"', f'gradle_build/target_sdk="{host["targetSdk"]}"')
    )
    # 显式修正 preset 名称并注入版本与签名选项
    base = re.sub(r'^name=".*"', f'name="{preset_name}"', base, count=1, flags=re.MULTILINE)
    ks_escaped = str(keystore).replace("\\", "/")
    extra_lines = [
        f'version/code={int(host["versionCode"])}',
        f'version/name="{host["versionName"]}"',
    ]
    if configuration == "Debug":
        extra_lines.extend(
            [
                f'keystore/debug="{ks_escaped}"',
                f'keystore/debug_user="{key_alias}"',
                f'keystore/debug_password="{store_pass}"',
            ]
        )
    else:
        extra_lines.extend(
            [
                f'keystore/release="{ks_escaped}"',
                f'keystore/release_user="{key_alias}"',
                f'keystore/release_password="{store_pass}"',
            ]
        )
    text = base.rstrip() + "\n" + "\n".join(extra_lines) + "\n"
    (project_dir / "export_presets.cfg").write_text(text, encoding="utf-8", newline="\n")
    return preset_name


def verify_apk_artifacts(
    apk_path: Path,
    stage_dir: Path,
    abis: list[str],
    apksigner: Path,
    zipalign: Path,
    aapt2: Path,
    readelf: Path,
    dexdump: Path,
    catalog_path: Path,
) -> None:
    sig = subprocess.run(
        [str(apksigner), "verify", "--verbose", str(apk_path)],
        check=False,
        text=True,
        encoding="utf-8",
        errors="replace",
        capture_output=True,
    )
    if sig.returncode != 0 or not re.search(
        r"Verified using v[23] scheme .*: true", sig.stdout + sig.stderr
    ):
        raise RuntimeError(f"APK 签名校验失败：\n{sig.stdout}\n{sig.stderr}")

    align = subprocess.run([str(zipalign), "-c", "-P", "16", "4", str(apk_path)], check=False)
    if align.returncode != 0:
        raise RuntimeError("APK 16 KiB ZIP 对齐校验失败")

    check_manifest_mod.check_apk_with_aapt2(apk_path, aapt2, LOCK_PATH)

    header_text = (stage_dir / "native" / "ome_movie_ffmpeg" / "ome_movie.h").read_text(encoding="utf-8")
    expected_exports = sorted(re.findall(r"\bOME_MOVIE_CALL\s+((?:ome_movie|ome_sound)_\w+)\s*\(", header_text))
    expected_catalog = catalog_path.read_bytes()

    with zipfile.ZipFile(apk_path, "r") as zf:
        names = set(zf.namelist())
        if "assets/tyn/profiles.json" not in names:
            raise RuntimeError("APK 缺少 assets/tyn/profiles.json")
        if zf.read("assets/tyn/profiles.json") != expected_catalog:
            raise RuntimeError("APK 内 assets/tyn/profiles.json 与仓库 engine/openmaid/profiles.json 不一致")
        if "assets/config/japanese-text-rendering.json" not in names:
            raise RuntimeError("APK 缺少 assets/config/japanese-text-rendering.json")

        for abi in abis:
            lib_entry = f"lib/{abi}/libome_movie_ffmpeg.so"
            if lib_entry not in names:
                raise RuntimeError(f"APK 缺少 FFmpeg 原生库：{lib_entry}")
            tmp_so = stage_dir / f"verify-{abi}.so"
            tmp_so.write_bytes(zf.read(lib_entry))
            elf_out = subprocess.check_output(
                [str(readelf), "-h", "-l", "--dyn-syms", "--wide", str(tmp_so)],
                text=True,
                encoding="utf-8",
                errors="replace",
            )
            machine = "X86-64" if abi == "x86_64" else "AArch64"
            if not re.search(rf"Machine:.*{machine}$", elf_out, re.M):
                raise RuntimeError(f"{abi} FFmpeg ELF Machine 校验失败")
            loads = [ln for ln in elf_out.splitlines() if re.match(r"^\s*LOAD\s", ln)]
            if not loads or any(not ln.rstrip().endswith("0x4000") for ln in loads):
                raise RuntimeError(f"{abi} FFmpeg 未通过 16 KiB ELF 对齐校验")
            actual_exports = sorted(re.findall(r"FUNC\s+GLOBAL\s+DEFAULT\s+\d+\s+(ome_(?:movie|sound)_\w+)$", elf_out, re.M))
            if actual_exports != expected_exports:
                raise RuntimeError(f"{abi} FFmpeg 导出符号不匹配：expected={expected_exports}, actual={actual_exports}")

        required_classes = {
            "Lorg/openmaid/saf/OmeSafPlugin;": False,
            "Lcom/tyranor/next/age/AgeLaunchActivity;": False,
            "Lcom/tyranor/next/age/TyranorAgeActivity;": False,
        }
        for entry_name in sorted(n for n in names if re.fullmatch(r"classes\d*\.dex", n)):
            dex_path = stage_dir / entry_name
            dex_path.write_bytes(zf.read(entry_name))
            dex_out = subprocess.check_output(
                [str(dexdump), "-f", str(dex_path)],
                text=True,
                encoding="utf-8",
                errors="replace",
            )
            for desc in list(required_classes):
                if re.search(rf"Class descriptor\s*:\s*'{re.escape(desc)}'", dex_out):
                    required_classes[desc] = True
        missing = [k for k, found in required_classes.items() if not found]
        if missing:
            raise RuntimeError(f"APK DEX 缺少必需宿主类：{missing}")


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    source_dir = args.source.resolve()
    build_root = args.build_root.resolve()

    if REPO_ROOT in build_root.parents or build_root == REPO_ROOT:
        print(f"[build-apk] FAILED: --build-root 必须位于仓库外部：{build_root}", file=sys.stderr)
        return 1
    if source_dir in build_root.parents or build_root == source_dir:
        print(f"[build-apk] FAILED: --build-root 必须位于上游外部：{build_root}", file=sys.stderr)
        return 1

    try:
        lock = load_lock(LOCK_PATH)
        if not args.skip_apply_patches:
            apply_patches_mod.apply_patches(source_dir)
        verify_upstream_mod.verify_upstream_checkout(source_dir, patched=True)
        export_catalog_mod.export_catalog(source_dir, check_only=True)
        check_manifest_mod.check_manifest_xml(HOST_MANIFEST_PATH, LOCK_PATH)

        abis = [item.strip() for item in args.abis.split(",") if item.strip()]
        if not abis or any(abi not in ABI_TO_RID for abi in abis):
            raise ValueError(f"非法 ABI 列表：{args.abis!r}")

        godot_bin = find_godot(args.godot)
        android_sdk = find_android_sdk(args.android_sdk)
        java_home = find_java_home(args.java_home)
        android_cfg = lock["android"]
        apksigner = find_sdk_tool(android_sdk, android_cfg["buildTools"], "apksigner")
        zipalign = find_sdk_tool(android_sdk, android_cfg["buildTools"], "zipalign")
        aapt2 = find_sdk_tool(android_sdk, android_cfg["buildTools"], "aapt2")
        dexdump = find_sdk_tool(android_sdk, android_cfg["buildTools"], "dexdump")
        ndk_dir = find_ndk_dir(android_sdk, android_cfg["ndk"])
        prebuilt = next((ndk_dir / "toolchains" / "llvm" / "prebuilt").iterdir())
        readelf_name = "llvm-readelf.exe" if os.name == "nt" else "llvm-readelf"
        readelf = prebuilt / "bin" / readelf_name
        if not readelf.is_file():
            raise FileNotFoundError(f"找不到 llvm-readelf：{readelf}")

        keystore = args.keystore or (
            Path(os.environ["ANDROID_KEYSTORE_FILE"]) if os.environ.get("ANDROID_KEYSTORE_FILE") else None
        )
        store_pass = args.store_pass or os.environ.get("ANDROID_KEYSTORE_PASSWORD")
        key_alias = args.key_alias or os.environ.get("ANDROID_KEY_ALIAS")
        key_pass = args.key_pass or os.environ.get("ANDROID_KEY_PASSWORD")

        if args.dev:
            keystore, store_pass, key_alias, key_pass = ensure_dev_keystore(build_root, java_home)
        elif not all([keystore, store_pass, key_alias, key_pass]):
            raise ValueError("非 --dev 模式必须提供正式签名 keystore 参数或环境变量")

        build_root.mkdir(parents=True, exist_ok=True)
        native_libs = prepare_native_ffmpeg(source_dir, build_root, abis, args.native_libs_dir, ndk_dir)

        stage_dir = build_root / "stage"
        if stage_dir.exists():
            shutil.rmtree(stage_dir)
        stage_dir.mkdir(parents=True)
        stage_patched_source(source_dir, stage_dir)

        env = os.environ.copy()
        env["ANDROID_HOME"] = str(android_sdk)
        env["ANDROID_SDK_ROOT"] = str(android_sdk)
        env["JAVA_HOME"] = str(java_home)
        env["GRADLE_OPTS"] = f"{env.get('GRADLE_OPTS', '')} -Dorg.gradle.daemon=false".strip()
        env["MSBUILDDISABLENODEREUSE"] = "1"
        env["UseSharedCompilation"] = "false"
        env["OmeVersion"] = lock["upstream"].get("tag") or lock["upstream"]["commit"][:12]
        env["OmeCommit"] = lock["upstream"]["commit"][:12]

        subprocess.run([sys.executable, "-X", "utf8", str(stage_dir / "tools" / "opcodes_build.py"), "--build"], cwd=stage_dir, env=env, check=True)

        editor_data = resolve_godot_editor_data(godot_bin)
        template_ver = lock["host"]["godotVersion"]
        template_zip = editor_data / "export_templates" / template_ver / "android_source.zip"
        if not template_zip.is_file():
            raise FileNotFoundError(f"找不到 Godot Android 源模板：{template_zip}")

        godot_project = stage_dir / "android" / "godot"
        gradle_project = godot_project / "android" / "build"
        gradle_project.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(template_zip, "r") as zf:
            zf.extractall(gradle_project)
        (godot_project / "android" / ".gdignore").write_text("", encoding="utf-8")
        (godot_project / "android" / ".build_version").write_text(template_ver, encoding="utf-8")

        build_type_dir = "debug" if args.configuration == "Debug" else "release"
        for abi, lib_path in native_libs.items():
            jni_dir = gradle_project / "libs" / build_type_dir / abi
            jni_dir.mkdir(parents=True, exist_ok=True)
            shutil.copy2(lib_path, jni_dir / "libome_movie_ffmpeg.so")

        godot_aar_name = f"godot-lib.template_{build_type_dir}.aar"
        aar_path = build_saf_aar(stage_dir, build_root, gradle_project / "libs" / build_type_dir / godot_aar_name, gradle_project, args.configuration)
        addon_dir = godot_project / "addons" / "ome_saf"
        shutil.copy2(aar_path, addon_dir / aar_path.name)

        apply_tyranor_host_overlay(gradle_project, PROFILES_CATALOG_PATH)

        preset_name = write_export_presets(
            godot_project,
            stage_dir / "tools" / "android" / "export_presets.cfg.in",
            lock,
            abis,
            keystore.resolve(),
            str(store_pass),
            str(key_alias),
            str(key_pass),
            args.configuration,
        )

        subprocess.run([str(godot_bin), "--headless", "--path", str(godot_project), "--editor", "--import"], env=env, check=True)
        raw_apk = build_root / f"Tyranor-Next-AGE-{build_type_dir}-raw.apk"
        export_flag = "--export-debug" if args.configuration == "Debug" else "--export-release"
        subprocess.run([str(godot_bin), "--headless", "--path", str(godot_project), export_flag, preset_name, str(raw_apk)], env=env, check=True)
        if not raw_apk.is_file():
            raise FileNotFoundError(f"Godot 未产出 APK：{raw_apk}")

        # 确保使用传入 keystore 完成最终 v2/v3 签名（避免 Godot Release 模式未自动签名情况）
        final_apk = build_root / f"Tyranor-Next-AGE-{build_type_dir}.apk"
        aligned_apk = build_root / f"Tyranor-Next-AGE-{build_type_dir}-aligned.apk"
        subprocess.run([str(zipalign), "-f", "-P", "16", "4", str(raw_apk), str(aligned_apk)], check=True)
        subprocess.run(
            [
                str(apksigner),
                "sign",
                "--ks", str(keystore.resolve()),
                "--ks-pass", f"pass:{store_pass}",
                "--ks-key-alias", str(key_alias),
                "--key-pass", f"pass:{key_pass}",
                "--out", str(final_apk),
                str(aligned_apk),
            ],
            check=True,
        )

        verify_apk_artifacts(
            final_apk, stage_dir, abis, apksigner, zipalign, aapt2, readelf, dexdump, PROFILES_CATALOG_PATH
        )

        upstream_status = run_git(source_dir, ["status", "--porcelain"]).stdout.strip()
        # 若使用 --skip-apply-patches 且已应用暂存补丁，确保没有未暂存改动
        worktree_diff = run_git(source_dir, ["diff-files", "--name-status"]).stdout.strip()
        if worktree_diff:
            raise RuntimeError(f"构建污染了上游工作区：\n{worktree_diff}")

        if args.output_apk is not None:
            out_path = args.output_apk.resolve()
            out_path.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(final_apk, out_path)
            final_apk = out_path

        print(f"[build-apk] OK: {final_apk}")
        return 0
    except Exception as exc:  # noqa: BLE001
        print(f"[build-apk] FAILED: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
