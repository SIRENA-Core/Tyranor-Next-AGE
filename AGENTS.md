# AGENTS.md

本文件面向协作者与 AI Agent，约定 `Tyranor-Next-AGE` 仓库的架构边界、补丁规范与必过校验。所有对话回复、代码注释与文档默认使用简体中文（技术标识与 API 名保持英文原名）。

## 1. 仓库定位与边界

- **唯一职责**：将上游 [`OpenMaid/OpenMaidEngine`](https://github.com/OpenMaid/OpenMaidEngine) 包装为供 `Tyranor-Next` 显式调用的 Android 外置宿主 APK，维护 Android 运行时补丁系列、游戏识别目录与上游同步工具链。
- **不跨仓越界**：`Tyranor-Next` 主工程代码位于主仓库，不在本仓库复制主 App 源码；本仓库不维护桌面端发行目标。
- **严禁拷入上游源码**：不得将 `OpenMaidEngine` 源码直接复制提交进本仓库。上游版本完全通过 [`engine/openmaid/source-lock.json`](engine/openmaid/source-lock.json) 锁定。

## 2. 不可违背的技术约束

1. **上游改动能且仅能以补丁形式存在**
   - 所有针对 `OpenMaidEngine` 的新增或修改（当前包括 `android/` 与 `tools/android/` 下的全部 Android 实现）必须以 `git format-patch` 补丁形式维护在 [`engine/openmaid/patches/`](engine/openmaid/patches/README.md)。
   - 补丁应保持纯增量与最小化，优先新增文件、不改动桌面既有源码，方便随上游 `develop` 自动同步。
   - **禁止手改** `*.patch`、`series` 或 `source-lock.json` 中的补丁 `sha256`；必须由 [`tools/openmaid/export-patches.py`](tools/openmaid/export-patches.py) 从外部上游补丁分支导出。
2. **禁止桌面图标与非授权入口**
   - `AndroidManifest.xml` 与编译后 APK 严禁包含 `android.intent.category.LAUNCHER`、`LEANBACK_LAUNCHER` 或 `android.intent.action.MAIN`。
   - 唯一外部入口为 `AgeLaunchActivity`（`exported="true"`，`launchMode="singleTask"`），游戏运行窗口 `TyranorAgeActivity` 必须保持 `exported="false"` 与 `process=":game"`。
3. **不信任输入边界与沙盒**
   - `AgeRequest.tryParse` 必须校验协议版本号、引擎标识、绝对路径并拒绝 `.`/`..`/控制字符穿越以及指向其他应用 `Android/data` / `Android/obb` 的路径。
   - `AgeSettings.parse` 必须限制 JSON 大小（32 KiB）并规范化全部枚举值。
   - `AgeRequest.computeGameKey` 公式（`SHA-256("<profileOrTarget>\n<canonicalDir>")`）不得擅自变更，否则将影响旧存档匹配。新数据位于各游戏根目录下的 `ome-data/`。
4. **目录同步、零污染构建与发版自动同步**
   - [`engine/openmaid/profiles.json`](engine/openmaid/profiles.json) 必须与锁定上游 `engine/Ome.Engine/Profiles/*.json` 导出结果字节等价。
   - 构建中间目录（`stage`、`saf-workspace`、`native-ffmpeg`、`dev-debug.keystore`）一律输出到仓库与上游外部目录，确保双方工作区干净。
5. **编码规范**
   - 全仓库文本使用 UTF-8（无 BOM）与 `LF` 行尾（`*.patch` 在 `.gitattributes` 中设为 `-text`）。

## 3. 标准作业与验证命令

```bash
# Python 工具链与 Manifest 静态校验
python tools/openmaid/check-host-manifest.py
python tools/openmaid/test-host-manifest.py
python tools/openmaid/test-upstream-integrity.py
python tools/openmaid/test-patch-series.py
python tools/openmaid/test-export-catalog.py
python tools/openmaid/test-sync-upstream.py
python tools/openmaid/verify-upstream.py --series-only

# Java 宿主契约单元测试
javac --release 17 -encoding UTF-8 -d /tmp/age-host-tests \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeContract.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeCatalog.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeSettings.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeRequest.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeDataRoot.java \
  engine/openmaid/host-apk/src/test/java/com/tyranor/next/age/AgeHostTests.java
java -cp /tmp/age-host-tests com.tyranor.next.age.AgeHostTests engine/openmaid/profiles.json

# 上游工作区补丁应用、目录对齐与 Android 专项单测
python tools/openmaid/apply-patches.py --source <OpenMaidDir>
python tools/openmaid/verify-upstream.py --source <OpenMaidDir> --patched
python tools/openmaid/export-catalog.py --source <OpenMaidDir> --check
dotnet test <OpenMaidDir>/android/tests/Ome.Android.Tests.csproj -c Release

# 全链路构建并校验 APK
python tools/openmaid/build-apk.py --dev --source <OpenMaidDir> --build-root <OutDir>
```

## 4. 文档维护原则

- [`README.md`](README.md) 与本文件须保持清晰、精简、与实际代码及 CI 门禁一致。
- 如无用户明确指令，禁止擅自修改签名密钥配置或强制覆盖远端已发布 Tag。
