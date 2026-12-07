# Tyranor-Next-AGE

为 [`Tyranor-Next`](https://github.com/SIRENA-Core/Tyranor-Next) 提供 **AliceSoft System 4 / AGE**（[`OpenMaid/OpenMaidEngine`](https://github.com/OpenMaid/OpenMaidEngine)）Android 外置宿主 APK、Android 移植补丁系列与上游同步构建工具链。

## 仓库结构

```text
Tyranor-Next-AGE/
├── engine/openmaid/
│   ├── source-lock.json          # 锁定 OpenMaidEngine 上游提交、补丁 SHA-256 与宿主清单契约
│   ├── profiles.json             # 从上游 Profiles/*.json 导出的游戏识别清单（13 个内置 Profile）
│   ├── patches/                  # 上游补丁系列（series 与 .patch 文件，含完整 Android 实现）
│   └── host-apk/                 # Tyranor-Next 显式启动入口、Manifest、设置解析与 JVM 契约单测
├── tools/openmaid/               # 校验、补丁导出/应用、目录生成、上游同步、Manifest 检查与 APK 构建
├── .github/workflows/            # 工具与补丁 CI、按需上游同步 PR 与 Release 自动同步发版
├── LICENSE / NOTICE.md           # MIT 开源许可与第三方组件声明（含 FFmpeg LGPL / Noto Sans JP OFL）
└── AGENTS.md                     # AI / 协作者开发与验证规范
```

## 上游同步与补丁规则

- **不拷贝上游源码**：本仓库不包含 `OpenMaidEngine` 源码，而是通过 [`engine/openmaid/source-lock.json`](engine/openmaid/source-lock.json) 锁定上游 `develop` 提交（当前为 [`eca38ffeeca5`](https://github.com/OpenMaid/OpenMaidEngine/tree/eca38ffeeca50c4ff8fa4426520504d40c4ace9a)，标签 `v0.14.0`，MIT 协议）。
- **所有引擎与 Android 运行时新增/修改均以补丁维护**：当前全部 Android 实现（独立 `android/hosting`、`android/godot` 运行时、双 ABI FFmpeg 构建脚本、Godot SAF 插件、GBK/`ome-text` 汉化适配、断电存档容灾与 133 项专项单测）均以 `git format-patch` 补丁系列保存在 [`engine/openmaid/patches/`](engine/openmaid/patches/README.md)，每份补丁记录 SHA-256 于 `source-lock.json`。
- **发版自动同步上游**：推送 `v*` 标签或通过 `Build OpenMaid Host APK` 工作流传入 `release_tag` 触发发版时，会自动调用 [`tools/openmaid/sync-upstream.py`](tools/openmaid/sync-upstream.py) 拉取 `OpenMaidEngine` 最新提交、重放补丁系列、刷新 `profiles.json` 与 `source-lock.json` 并发布 [`Tyranor-Next-AGE.apk`](../../releases/latest/download/Tyranor-Next-AGE.apk)。

## 与 Tyranor-Next 的启动契约

宿主不注册桌面启动器入口（无 `LAUNCHER` / `MAIN`），仅暴露供 `Tyranor-Next` 显式拉起的组件并在独立的 `:game` 进程中运行游戏：

| 字段 | 约定值 / 说明 |
| :--- | :--- |
| 包名 / `applicationId` | `com.tyranor.next.age` |
| 启动 Activity（`exported=true`） | `com.tyranor.next.age.AgeLaunchActivity`（`singleTask`） |
| 运行 Activity（`exported=false`） | `com.tyranor.next.age.TyranorAgeActivity`（`process=":game"`，继承 `GodotApp`） |
| Intent Action | `com.tyranor.next.action.LAUNCH_AGE` |
| `com.tyranor.next.extra.PROTOCOL_VERSION` | `int`，固定为 `1` |
| `com.tyranor.next.extra.ENGINE` | `string`，固定为 `"age"` |
| `com.tyranor.next.extra.GAME_DIR` | `string`，游戏根目录绝对路径（禁止 `..` 与相对路径） |
| `com.tyranor.next.extra.LAUNCH_TARGET` | `string`（可选），匹配 `profiles.json` 中的 Profile ID（如 `bg0`、`verita`、`arterial`） |
| `com.tyranor.next.extra.GAME_KEY` | `string`（可选），`SHA-256("<profile>\n<canonicalDir>")` 64 位小写 Hex |
| `com.tyranor.next.extra.SETTINGS_JSON` | `string`（可选），UTF-8 JSON 运行配置 |
| `com.tyranor.next.extra.LOCALE` | `string`（可选），主程序语言（如 `zh-CN` / `ja` / `en`） |

### 下发设置项（`SETTINGS_JSON`）

宿主按每款游戏独立的 `<ExternalFilesDir>/games/<gameKey>/ome-data/tyn-launch.json` 落盘配置并传递命令行参数：

| JSON 键 | 类型与可选值 | 默认值 | 说明 |
| :--- | :--- | :--- | :--- |
| `renderBackend` | `"gl"` / `"software"` | `"gl"` | 渲染后端（OpenGL ES 3.2 GPU 加速或软件渲染） |
| `chineseText` | `"auto"` / `"on"` / `"off"` | `"auto"` | 汉化文本识别（自动探测 GBK 脚本覆盖、强制开启或关闭） |
| `language` | `""` / `"zh-hans"` / `"zh-hant"` / `"ja"` / `"en"` | `""` | `ome-text/` 语言包标签（留空随主程序 `LOCALE`） |
| `noMods` | `boolean` | `true` | 禁用外部 Mod 注入以保持原版兼容启动 |
| `allowBmpAsAgf` | `boolean` | `false` | 强制允许将伪装 `.AGF` 的 BMP 贴图作为图片加载 |
| `touchControls` | `boolean` | `true` | 是否在宽屏黑边区域显示悬浮触控快捷栏 |

## 游戏识别目录

- [`tools/openmaid/export-catalog.py`](tools/openmaid/export-catalog.py) 从上游 `engine/Ome.Engine/Profiles/*.json` 提取 **13 个内置 Profile** 与 `S4IC*` 目录头映射生成 [`engine/openmaid/profiles.json`](engine/openmaid/profiles.json)，打包至 APK `assets/tyn/profiles.json`。
- 运行时与扫描均支持任意包含 `SYS4INI.BIN`（忽略大小写）的目录识别，不会局限于特定目录名。

## 本地构建与验证

前置依赖为 **.NET 10 SDK（10.0.404+，含 `android` 工作负载）**、**Godot 4.7 (.NET / Mono) 与 Android 导出模板**、**JDK 17**、**Android SDK（含 API 36、Build Tools 36.1.0、NDK r29 `29.0.14206865`）** 和 **Python 3.10+**。

```bash
# 1. 在仓库外部克隆锁定版本的 OpenMaidEngine
git -c core.autocrlf=false clone https://github.com/OpenMaid/OpenMaidEngine.git ../openmaid-src
git -C ../openmaid-src checkout --detach eca38ffeeca50c4ff8fa4426520504d40c4ace9a

# 2. 运行 Python 工具单测、Manifest 校验、Java 宿主契约测试与上游补丁校验
python tools/openmaid/check-host-manifest.py
python tools/openmaid/test-host-manifest.py
python tools/openmaid/test-upstream-integrity.py
python tools/openmaid/test-patch-series.py
python tools/openmaid/test-export-catalog.py
python tools/openmaid/test-sync-upstream.py
python tools/openmaid/apply-patches.py --source ../openmaid-src
python tools/openmaid/verify-upstream.py --source ../openmaid-src --patched
python tools/openmaid/export-catalog.py --source ../openmaid-src --check
dotnet test ../openmaid-src/android/tests/Ome.Android.Tests.csproj -c Release

# 3. 构建并校验双 ABI 宿主 APK（中间文件输出到仓库外 --build-root）
python tools/openmaid/build-apk.py --dev --source ../openmaid-src --build-root ../openmaid-build --output-apk ../openmaid-build/Tyranor-Next-AGE.apk
```

Windows 环境若本地已预编译 `libome_movie_ffmpeg.so`，可传入 `--native-libs-dir <dir>` 复用双 ABI 原生库。

## 开源许可

本仓库与上游 `OpenMaidEngine` 均采用 **MIT** 协议（见 [LICENSE](LICENSE)）；APK 内含的 FFmpeg 遵循 LGPL-2.1-or-later，相关声明与源码复现方式见 [NOTICE.md](NOTICE.md)。
