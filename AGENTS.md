# Repository Guidelines

本文档面向协作者与 AI Agent，规定 `Tyranor-Next-AGE` 的架构边界、上游补丁规范、安全契约、验收标准与按改动范围检查流程。对话回复、代码注释和文档默认使用简体中文，代码标识符、命令行与 API 名保持英文原名。

相关文档：[README](README.md) · [游戏适配与排查指南](docs/porting-guide.md) · [补丁维护](engine/openmaid/patches/README.md) · [宿主叠加层](engine/openmaid/host-apk/README.md)

## 1. 仓库定位与边界

本仓库是 [Tyranor Next](https://github.com/SIRENA-Core/Tyranor-Next)（TYN）的 **Eushully AGE 引擎（SYS4）外置宿主**：构建输入 = 锁定的上游 [OpenMaid/OpenMaidEngine](https://github.com/OpenMaid/OpenMaidEngine) 提交 + 本仓库的补丁系列，产物为独立 Android APK。本仓库不维护桌面端发行目标。

| 内容 | 维护位置 |
| --- | --- |
| Intent 协议、路径与输入校验、旧档迁移、`:game` 进程启动、Manifest 与纯 JVM 契约单测 | [`engine/openmaid/host-apk/`](engine/openmaid/host-apk/README.md) |
| 上游提交、补丁 SHA-256、宿主版本与 Android 工具链锁定 | `engine/openmaid/source-lock.json` |
| 从上游导出的 13 个内置 Profile 与 `SYS4INI.BIN` 识别映射 | `engine/openmaid/profiles.json` |
| Android 运行时、宿主库、SAF 插件、FFmpeg 构建脚本与 Android 专项单测 | [`engine/openmaid/patches/`](engine/openmaid/patches/README.md)（补丁系列） |
| 补丁导出/应用、上游校验、目录同步、Manifest/APK 检查与构建脚本 | `tools/openmaid/`、`.github/workflows/` |
| 主应用扫描界面、游戏库与引擎设置界面 | TYN 主仓库（本仓不拷入主 App 源码） |

- **严禁拷入上游源码**：不得将 `OpenMaidEngine` 源码或修改后的上游文件直接提交进本仓库；上游版本仅通过 `engine/openmaid/source-lock.json` 的 `upstream.commit` 锁定。
- **宿主自有代码可直接修改**：`engine/openmaid/host-apk/`、`tools/openmaid/`、`docs/`、`.github/workflows/`、`README.md`、`CHANGELOG.md` 等直接在本仓库维护。能在宿主侧解决的问题，不轻易扩大上游补丁面。
- **数据与敏感物红线**：除文档必要截图外，不得提交任何游戏资源、存档、解包产物、签名密钥或本机个人路径。

## 2. 上游补丁与同步规则

### 补丁维护与导出

1. **所有对 `OpenMaidEngine` 的新增或修改都只能存在于补丁系列中**：包括 `android/` 与 `tools/android/` 下的全部 Android 运行时、宿主库、SAF 插件、FFmpeg 构建脚本与单测，均以 `git format-patch` 形式维护在 [`engine/openmaid/patches/`](engine/openmaid/patches/README.md)。
2. **禁止手改补丁与校验清单**：不得手工编辑 `*.patch`、`engine/openmaid/patches/series` 或 `source-lock.json` 中的补丁 `sha256`；必须先在外部上游补丁分支上提交，再运行 [`tools/openmaid/export-patches.py`](tools/openmaid/export-patches.py) 导出。
3. **完整性门禁不可绕过**：`verify-upstream.py`、`apply-patches.py`、`build-apk.py` 与 CI 均校验上游工作区恰好等于「锁定提交 + 补丁系列」，不得放宽或跳过校验。

### 补丁分层与演进原则

为了让补丁易于跟随上游 `develop` 分支演进，保持以下职责分层与提交约定（当前具体序号清单见 [`engine/openmaid/patches/README.md`](engine/openmaid/patches/README.md#补丁分层)）：

- **通用 Android 运行时层与 TYN 专属层严格分离**：
  - **通用 Android 运行时层**：包含 `android/hosting`（GBK 解码、断电存档恢复等）、Godot 运行时与对齐上游 [OpenMaidEngine PR #5](https://github.com/OpenMaid/OpenMaidEngine/pull/5) 的主题/双语、模态挂起修复、`AndroidHostOptions` 扩展点、可自定义虚拟按键、SAF 插件、双 ABI FFmpeg 构建脚本、Android 专项单测，以及跟进上游音频/渲染/字体接口的兼容适配；**不得混入任何 TYN 专属字段或逻辑**。
  - **TYN 专属桥接层**：保持最小隔离，仅经 `ConfigureHost` 读取 `tyn-launch.json`（`tynHost` / `touchControls` / `language`），并在 release 构建保留 `saf-release.aar`。
- **最小化与纯增量**：优先新增文件，尽量不改动桌面既有源码；修改通用逻辑时保持向后兼容，不夹带与任务无关的重构或格式化。
- **单补丁单职责**：一个提交对应一个补丁，标题使用 `tyn: <ASCII 描述>`。修改通用运行时时，与 TYN 专属改动分开提交。

### 同步上游

可通过 [`tools/openmaid/sync-upstream.py`](tools/openmaid/sync-upstream.py) 或 `.github/workflows/openmaid-sync-upstream.yml` 拉取上游更新、重放补丁并刷新 `profiles.json` 与 `source-lock.json`。发生冲突时一律在外部上游补丁分支上 `rebase` 解决后重新导出，不手改补丁文件。

## 3. 宿主契约与安全边界

### Android 入口与沙盒

- **禁止桌面图标与非授权入口**：`engine/openmaid/host-apk/AndroidManifest.xml` 与编译后 APK 严禁包含 `android.intent.category.LAUNCHER`、`android.intent.category.LEANBACK_LAUNCHER`、`android.intent.action.MAIN` 或启动器 `activity-alias`。
- **进程隔离**：唯一外部入口为 `AgeLaunchActivity`（`exported="true"`，`launchMode="singleTask"`，Action `com.tyranor.next.action.LAUNCH_AGE`）；游戏运行窗口 `TyranorAgeActivity` 必须保持 `exported="false"` 与 `process=":game"`，并在退出时终止 `:game` 进程。
- **不信任输入边界**：
  - `AgeRequest.tryParse` 必须校验 `PROTOCOL_VERSION`（`1`）、`ENGINE`（`"age"`）、绝对路径，拒绝 `.`/`..`/控制字符穿越，拒绝指向其他应用 `Android/data` 或 `Android/obb` 的路径，并校验 `launchTarget`（若非空）存在于 `profiles.json`。
  - `AgeSettings.parse` 必须限制 `SETTINGS_JSON` 大小不超过 32 KiB，并规范化全部枚举值。
  - `AgeRequest.computeGameKey` 公式（`SHA-256("<profileOrTarget>\n<canonicalDir>")`）不得擅自变更，否则将破坏旧存档自动迁移匹配。
- **数据目录与旧档迁移**：运行数据固定保存于 `<GAME_DIR>/ome-data/`；`AgeDataRoot.prepare` 迁移旧 `<ExternalFilesDir>/games/<gameKey>/ome-data/` 时须保留原件、同文件系统原子发布，且在无法核对原目录时弹窗确认。

### 目录同步与零污染构建

- [`engine/openmaid/profiles.json`](engine/openmaid/profiles.json) 必须与锁定上游 `engine/Ome.Engine/Profiles/*.json` 导出结果字节等价，并作为 `assets/tyn/profiles.json` 原样打入 APK。
- 构建中间目录（`stage`、`saf-workspace`、`native-ffmpeg`、`dev-debug.keystore`）一律输出到本仓库与上游克隆之外的 `--build-root`，确保双方工作区干净。

### 编码与换行

- 全仓库文本使用 UTF-8（无 BOM）与 `LF` 行尾；`engine/openmaid/patches/*.patch` 在 `.gitattributes` 中设为 `-text`，禁止行尾转换。

## 4. 兼容性与验收原则

适配、修复与验收实操步骤见 [`docs/porting-guide.md`](docs/porting-guide.md)。

### 验收要求

1. **上游 `P3 / M3` 与 Android 宿主实测严格分开**：上游 `OpenMaidEngine` 的桌面端 `P3 / M3` 评级和 `drive` 场景回归仅证明核心脚本与桌面端兼容，不等于 Android 宿主实测通过。文档中必须分别标明两者状态。
2. **以中文版为重点，按原版适用组件逐项核验**：优先覆盖玩家常用的中文版本（内置 GBK、`ome-text/` 外部文本包、伪装 `.AGF` 的 BMP 贴图等），并按原版适用功能核对音视频、UI 布局、文字显示与动画、交互热区与虚拟按键、战斗/地图/专属玩法、手动存档与强杀冷启读档恢复。
3. **实事求是记录版本、环境与缺口**：注明实测的发行版本、语言或汉化形态、设备与系统及手机/平板布局；查不到版本号或汉化组名时明确写「未登记」，不得编造。未测试项目单列为「未验证」，局部修复不能自动提高整部作品的适配等级。

### 例外与判定词

单项结论统一使用五词：**`一致`** / **`平台例外`**（Android 平台不适用或替代项，如 Win32 DLL 外挂汉化不可执行、原生手柄按钮映射改走键盘通道，须说明原因与玩家影响） / **`缺陷`**（附复现步骤） / **`未验证`**（注明待测范围） / **`不适用`**。

### 适配等级（四级定义）

与 [`README.md`](README.md#支持的游戏) 保持完全一致：

- **未验证**：缺少该作品在 Android 宿主上的运行与实测记录（即使上游桌面端已达 `P3 / M3`）。
- **实验**：仅在 Android 宿主上验证了识别、资源加载、启动或进入标题画面。
- **部分**：已验证部分游戏内实际游玩流程，仍有适用组件、玩法、语言形态、设备或路线未覆盖或存在已知缺陷。
- **完整**：在声明的版本、语言与设备范围内，原版全部适用组件与正常游玩流程均已逐项核对通过，包括影响通关的战斗或专属玩法及强杀冷重启读档恢复。

## 5. 仓库导航

- `engine/openmaid/source-lock.json`：锁定上游提交、补丁 SHA-256、宿主版本/包名与 Android 工具链版本。
- `engine/openmaid/profiles.json`：从上游导出的 13 个内置 Profile 与 `SYS4INI.BIN` 识别映射（打入 APK `assets/tyn/profiles.json`）。
- `engine/openmaid/patches/`：上游补丁系列与维护说明（见 [`patches/README.md`](engine/openmaid/patches/README.md)）。
- `engine/openmaid/host-apk/`：宿主 Manifest、Java 启动入口、数据迁移、资源与纯 JVM 契约单测（见 [`host-apk/README.md`](engine/openmaid/host-apk/README.md)）。
- `tools/openmaid/`：补丁导出/应用、上游完整性校验、目录生成、Manifest/APK 检查、上游同步与 APK 构建脚本及对应单元测试。
- `docs/porting-guide.md`：游戏适配、排查与验收实战指南。
- `.github/workflows/`：`openmaid-host-tools.yml`（工具与补丁 CI）、`openmaid-sync-upstream.yml`（按需上游同步 PR）、`openmaid-host-release.yml`（发版同步与签名构建）。

## 6. 按改动范围检查与交付

所有命令均在仓库根目录执行，退出码均须为 `0`；`<OpenMaidDir>` 与 `<TmpClasses>` 必须位于仓库外部（Windows 下放 D 盘外部目录）。外部补丁导出、上游同步与 APK 构建步骤见 [`docs/porting-guide.md`](docs/porting-guide.md#3-补丁导出目录对齐与无设备回归检查)。

| 改动范围 | 必跑检查 |
| --- | --- |
| 只改文档 | 核对文档内的路径、链接锚点与命令参数；运行 `git diff --check` 与 `git diff --cached --check` |
| 改宿主 Java / Manifest / 资源 | Python Manifest 与工具测试 + Java 宿主契约测试；涉及运行行为时构建 APK 并在设备上验证 |
| 改补丁系列（`engine/openmaid/patches/`） | 导出补丁 → Python 全套检查 → 上游补丁应用与目录对齐 → `opcodes_build.py` + `dotnet test` + `dotnet build`；影响运行效果时构建 APK 并在设备上做手机/平板回归 |
| 改 `tools/openmaid/` 或工作流 | 运行全部 Python 工具校验与单元测试；涉及构建流程时跑通完整构建验证 |
| 同步上游（`source-lock.json` / `profiles.json`） | `sync-upstream.py` + 全部 Python/Java/.NET 校验；有改动涉及运行时接口时补齐构建与设备回归 |

### 标准校验命令

```bash
# 1. Python 工具链、补丁系列与 Manifest 静态校验（无需上游克隆）
python tools/openmaid/check-host-manifest.py
python tools/openmaid/test-host-manifest.py
python tools/openmaid/test-upstream-integrity.py
python tools/openmaid/test-patch-series.py
python tools/openmaid/test-export-catalog.py
python tools/openmaid/test-sync-upstream.py
python tools/openmaid/verify-upstream.py --series-only

# 2. Java 宿主契约单元测试（将 <TmpClasses> 设为仓库外临时目录）
javac --release 17 -encoding UTF-8 -d <TmpClasses> \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeContract.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeCatalog.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeSettings.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeRequest.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeDataRoot.java \
  engine/openmaid/host-apk/src/test/java/com/tyranor/next/age/AgeHostTests.java
java -cp <TmpClasses> com.tyranor.next.age.AgeHostTests engine/openmaid/profiles.json

# 3. 干净上游目录的补丁应用、目录对齐与 Android 专项单测
python tools/openmaid/apply-patches.py --source <OpenMaidDir>
python tools/openmaid/verify-upstream.py --source <OpenMaidDir> --patched
python tools/openmaid/export-catalog.py --source <OpenMaidDir> --check
(cd <OpenMaidDir> && python -X utf8 tools/opcodes_build.py --build)
dotnet test <OpenMaidDir>/android/tests/Ome.Android.Tests.csproj -c Release
dotnet build <OpenMaidDir>/android/godot/OME.csproj -c Release
```

### 提交与交付规则

- 提交信息使用小写英文前缀（`feat:`、`fix:`、`docs:`、`chore:`、`build:` 等），一次提交聚焦一类改动。
- 功能或兼容性变更需同步更新 [`CHANGELOG.md`](CHANGELOG.md)、[`README.md`](README.md)（仅更新玩家入口、契约或已验证支持表，不堆砌排查流水账）及必要时的 [`docs/porting-guide.md`](docs/porting-guide.md)。
- 交付汇报写明改动内容、依据、已跑检查与结果、未验证范围及遗留风险。
- 除用户明确要求外，不擅自推送、开 PR、发版、修改正式签名密钥配置或覆盖远端已发布 Tag。正式发布统一走 `.github/workflows/openmaid-host-release.yml`。
