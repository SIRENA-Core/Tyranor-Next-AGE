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

- **不拷贝上游源码**：本仓库不包含 `OpenMaidEngine` 源码，而是通过 [`engine/openmaid/source-lock.json`](engine/openmaid/source-lock.json) 锁定上游 `develop` 提交（当前为 [`31bd942017dc`](https://github.com/OpenMaid/OpenMaidEngine/tree/31bd942017dc954804cf2ecc17d885ead4d2213e)，最近标签 `v0.14.1`，MIT 协议）。
- **所有引擎与 Android 运行时新增/修改均以补丁维护**：当前全部 Android 实现（独立 `android/hosting`、`android/godot` 运行时、中英双语悬浮快捷栏/菜单/弹窗 UI、可自定义虚拟按键、双 ABI FFmpeg 构建脚本、Godot SAF 插件、GBK/`ome-text` 汉化适配、断电存档容灾与 226 项专项单测）均以 `git format-patch` 补丁系列保存在 [`engine/openmaid/patches/`](engine/openmaid/patches/README.md)，每份补丁记录 SHA-256 于 `source-lock.json`。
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
| `com.tyranor.next.extra.GAME_KEY` | `string`（可选），16～64 位十六进制，用于查找旧档。省略时使用 `SHA-256("<profile>\n<canonicalDir>")` |
| `com.tyranor.next.extra.SETTINGS_JSON` | `string`（可选），UTF-8 JSON 运行配置 |
| `com.tyranor.next.extra.LOCALE` | `string`（可选），主程序语言（如 `zh-CN` / `ja` / `en`） |

### 存档与旧版迁移

宿主将 `<GAME_DIR>/ome-data/` 作为 `--data-root`。存档通常位于 `ome-data/SAVE/`，具体子目录由游戏的 `SAVEPATH` 和 `REGFILEPATH` 决定。移动或备份游戏时，请保留整个 `ome-data/`。同一游戏目录下的不同启动配置共用这份数据。

- 首次启动时，若目标目录不存在或为空，宿主按原来的 `gameKey` 查找 `<ExternalFilesDir>/games/<gameKey>/ome-data/`，复制存档、恢复快照和运行设置，保留旧目录。旧配置无法确认游戏路径时会询问是否复制。
- 目标目录非空时直接使用其中的数据，不合并旧档。复制失败时停止启动，可在恢复写入权限或释放空间后重试。
- 如果升级前已移动游戏，同时 `gameKey` 也发生变化，宿主无法自动匹配旧档。请在游戏关闭时将对应旧目录的内容备份后复制到空的 `<GAME_DIR>/ome-data/`。

### 下发设置项（`SETTINGS_JSON`）

宿主每次启动时写入 `<GAME_DIR>/ome-data/tyn-launch.json`，并传递命令行参数。

| JSON 键 | 类型与可选值 | 默认值 | 说明 |
| :--- | :--- | :--- | :--- |
| `renderBackend` | `"gl"` / `"software"` | `"gl"` | 渲染后端（OpenGL ES 3.2 GPU 加速或软件渲染） |
| `chineseText` | `"auto"` / `"on"` / `"off"` | `"auto"` | 汉化文本识别（自动探测 GBK 脚本覆盖、强制开启或关闭） |
| `language` | `""` / `"zh-hans"` / `"zh-hant"` / `"ja"` / `"en"` | `""` | `ome-text/` 语言包标签（留空随主程序 `LOCALE`） |
| `noMods` | `boolean` | `true` | 禁用外部 Mod 注入以保持原版兼容启动 |
| `allowBmpAsAgf` | `boolean` | `false` | 强制允许将伪装 `.AGF` 的 BMP 贴图作为图片加载 |
| `touchControls` | `boolean` | `true` | 是否显示悬浮快捷栏与虚拟按键（`false` 时两者都不显示） |

### 补丁分层：通用运行时与 TYN 专属

补丁 `0006`–`0009` 是与上游 [OpenMaidEngine PR #5](https://github.com/OpenMaid/OpenMaidEngine/pull/5) 对齐的通用 Android 运行时（`0006` 使 `android/` 与 PR #5 的独立构建一致，`0007`–`0009` 为模态挂起修复、宿主扩展点 `AndroidHostOptions` 与虚拟按键），其中不含任何 TYN 相关内容；`0010` 是唯一的 TYN 专属补丁，只新增 `AndroidMain.TynHost.cs`、`TynLaunchOptions.cs` 及其单测，经 `ConfigureHost` 扩展点读取 `tyn-launch.json` 的 `tynHost` / `touchControls` / `language`。补丁 `0011` 适配上游的音频缓存、GPU 渲染和共享字体接口。以后改通用运行时时，请在补丁分支上与 TYN 专属改动分开提交。

## 游戏内悬浮按键与虚拟按键

- **快捷栏**：左侧「右键 / 历史 / 菜单 / 设置」，右侧「自动 / 快进 / 截图 / 按键 / 隐藏」，图标+文字，开启中的功能高亮。「隐藏」会收起全部悬浮按钮，只在右上角留一个「···」小把手，点它恢复。界面文字跟随启动配置的 `language`（中文或英文），没有时跟随系统，也可在游戏菜单里切换。
- **虚拟按键**：默认关闭，不挡纯剧情游戏的画面；点「按键」或在「设置」里开启。按键发送的是 AGE 引擎认的 Win32 键盘键，所以对各款 AGE 游戏通用：方向键（八方向）、`Z` 决定、`X` 取消、`C` 按住快进、`Shift` 特殊、`PgUp`/`PgDn` 前后切换、`Tab` / `Q` / `Space` 副键。支持按住、多指同按和滑动换键，弹窗、切后台、隐藏或进入编辑时会静默松开所有按键，不会卡键。
- **自定义布局**：「设置 → 自定义按键布局」进入编辑模式，此时游戏暂停且不接收输入。可以拖动位置、放大缩小、添加按键或方向键、删除，以及从列表中给按键改键（含 `Enter` / `Esc` / `Backspace` / `Ctrl`）。可以保存、取消或恢复默认。
- **保存位置**：开关、隐藏状态、不透明度与布局按游戏分别保存在该游戏数据目录的 `android-overlay.json` 中。坐标按屏幕比例保存，换分辨率也不会跑出屏幕；文件损坏时回退默认布局。
- **为何走键盘而不是手柄通道**：游戏自带的「ボタン設定」页改的是**手柄按钮到逻辑动作**的映射（op `0x107`），键盘键由脚本固定（op `0x10c`，界面上标注的 `[Z]`、`[X]` 等），游戏还会直接轮询键盘（op `0x10e`）。Android 端目前也不转发手柄输入，所以虚拟按键统一走键盘通道。

## 游戏识别目录

- [`tools/openmaid/export-catalog.py`](tools/openmaid/export-catalog.py) 从上游 `engine/Ome.Engine/Profiles/*.json` 提取 **13 个内置 Profile** 与 `S4IC*` 目录头映射生成 [`engine/openmaid/profiles.json`](engine/openmaid/profiles.json)，打包至 APK `assets/tyn/profiles.json`。
- 运行时与扫描均支持任意包含 `SYS4INI.BIN`（忽略大小写）的目录识别，不会局限于特定目录名；未命中内置 13 作品但同目录存在 `S4IC` 头 `SYS4INI.BIN` 与 `.alf` 封包的游戏也可由 `Tyranor-Next` 识别并在通用路径尝试运行。

## 已测试可游玩游戏与引擎支持清单

按验证层级区分：**Android 实测可游玩**指已在 Android / MuMu 模拟器实机环境完成启动并推进至游玩/存读档流程；**P3 / M3 引擎完整支持**指上游 `OpenMaidEngine`（当前锁定 [`31bd942017dc`](https://github.com/OpenMaid/OpenMaidEngine/tree/31bd942017dc954804cf2ecc17d885ead4d2213e)）已实现该作脚本全部指令并具备完整存档兼容与 `drive` 自动化场景回归（桌面端实测对照，部分作品尚待补齐 Android 端实测）。

### Android 端实测可游玩（5 部，含多种汉化形态）

| 作品（中文 / 原名） | Profile ID | 目录头 / ABI（引擎版本） | 测试环境 | 已实测通过内容与备注 |
| :--- | :--- | :--- | :--- | :--- |
| 神采炼金大师<br>（神採りアルケミーマイスター） | `kamidori` | `S4IC433` / `SYS4433`<br>（AGE `4.33G`） | `Tyranor-Next` + 宿主 APK<br>（MuMu Android 12 / 真机 `arm64-v8a`） | SAF 扫描与真机目录入库并由 TYN 拉起；Logo/OP 视频播放、标题与开新游戏、内置 GBK 汉化文本正常渲染、中文悬浮快捷栏与菜单/截图交互、立绘/工坊/系统菜单切换、手动存档写入（`SAVE00.DAT` / `SAVE00.STH` / `RT.DAT` / `SAVE.DAT`）、强杀冷重启 `Load Data` 读档恢复及退出返回 TYN。 |
| 魔导巧壳 ～暗之月女神在导国咏唱～<br>（魔導巧殻 ～闇の月女神は導国で詠う～） | `koukaku` | `S4IC443` / `SYS4443`<br>（AGE `4.43B`） | `Tyranor-Next` + 宿主 APK<br>（MuMu Android 12） | SAF 扫描入库并由 TYN 拉起；Logo/OP 视频播放、标题与开新游戏、事件 CG 与立绘 Cut-in、对话推进、环形右键菜单及退出返回 TYN。注：基于 Win32 `ZodGame.DLL` 的 V3 外挂汉化在 Android 端自动回退原版 v1.03 日文脚本运行；需配合 `ome-text/` 外部文本包或内嵌脚本汉化以显示中文。 |
| 创刻的动脉<br>（創刻のアテリアル） | `arterial` | `S4IC438` / `SYS4438`<br>（AGE `4.38D`） | Android 宿主<br>（MuMu Android 12，`1024×576`） | 覆盖日文原版、内置 GBK 汉化（`chs-arterial`）及外部 `ome-text/` 文本包多目录并存隔离；`LOGO.MPG` / `OP.MPG` / `PRO.MPG` 等音视频播放与跳过、中/日文对话、历史记录（Backlog）、环形菜单、状态界面、工具栏隐藏/恢复、存档写入与跨版本读档（`SAVE00.DAT`）。 |
| 战女神 ZERO<br>（戦女神ZERO） | `bg0` | `S4IC415` / `SYS4415`<br>（AGE `4.15D`） | Android 宿主<br>（MuMu Android 12，`800×600`） | `LOGO.AGF` / `OP.AGF` 及战斗特效 `.AGF` 音视频播放、标题、对话与自动推进、历史记录、地图操作、完整战斗与战后结算、SAF 授权与断电/强杀恢复及存档写入读取（`SAVE.DAT` / `RT.DAT` / `SAVE00.DAT` / `SAVE00.STH`）。 |
| 战女神 VERITA<br>（戦女神VERITA） | `verita` | `S4IC424` / `SYS4424`<br>（AGE `4.24N`） | Android 宿主<br>（MuMu Android 12，`1024×576`） | `LOGO.AGF` / `OP.AGF` 播放及跳过/重播、标题、开新游戏、对话推进、历史记录、环形右键菜单、存读档确认与存档恢复、工具栏隐藏及退出确认。 |

### 全部 13 部内置支持作品总表（`OpenMaidEngine` P3 / M3）

上游所有内置作品均已达到 **Play `P3 (complete)`**（全指令覆盖 + 存档读写兼容）与 **Modding `M3 (base mod)`** 标准，并附有自动化场景回归测试（`tools/drive/scenarios/`）：

| # | Profile ID | 作品名称（日文 / 英文） | `S4IC` / `SYS4`（引擎） | 引擎级支持 | 自动化回归与实测情况 | Android 端状态 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | `bg0` | 戦女神ZERO<br>（Ikusa Megami ZERO） | `S4IC415` / `SYS4415`（`4.15D`） | `P3` / `M3` | `bg0` 4 组自动化场景 + Android 含战斗/断电恢复专项回归 | **Android 实测可玩** |
| 2 | `himegari` | 姫狩りダンジョンマイスター<br>（Himegari Dungeon Meister） | `S4IC422` / `SYS4422`（`4.24J`） | `P3` / `M3` | `himegari` 25 组自动化场景（开场、UI、特效、快捷键、存读档等） | 引擎已支持，待 Android 实测 |
| 3 | `verita` | 戦女神VERITA<br>（Ikusa Megami VERITA） | `S4IC424` / `SYS4424`（`4.24N`） | `P3` / `M3` | `verita` 2 组自动化场景 + Android 启动/视频/菜单/存读档验证 | **Android 实测可玩** |
| 4 | `kamidori` | 神採りアルケミーマイスター<br>（Kamidori Alchemy Meister） | `S4IC433` / `SYS4433`（`4.33G`） | `P3` / `M3` | `kamidori` 6 组场景 + 多章实机对比扫描（Sweep）+ TYN 联动验证 | **Android 实测可玩** |
| 5 | `arterial` | 創刻のアテリアル<br>（Soukoku no Arterial） | `S4IC438` / `SYS4438`（`4.38D`） | `P3` / `M3` | `arterial` 6 组自动化场景 + Android 日文/GBK汉化/`ome-text` 验证 | **Android 实测可玩** |
| 6 | `koukaku` | 魔導巧殻 ～闇の月女神は導国で詠う～<br>（Madou Koukaku） | `S4IC443` / `SYS4443`（`4.43B`） | `P3` / `M3` | `koukaku` 5 组自动化场景 + TYN 联动与原生脚本运行验证 | **Android 实测可玩** |
| 7 | `ladea` | 天秤のLa DEA。 ～戦女神MEMORIA～<br>（Tenbin no La DEA） | `S4IC445` / `SYS4445`（`4.45D`） | `P3` / `M3` | `ladea` 6 组自动化场景（含序章、选项、字体、存读档） | 引擎已支持，待 Android 实测 |
| 8 | `rhapsody` | 神のラプソディ<br>（Kami no Rhapsody） | `S4IC446` / `SYS4446`（`4.46E`） | `P3` / `M3` | `rhapsody` 4 组自动化场景（开场、选项、序章台词、存读档） | 引擎已支持，待 Android 实测 |
| 9 | `sankai` | 珊海王の円環<br>（Sankaiou no Yubiwa） | `S4IC448` / `SYS4448`（`4.48I`） | `P3` / `M3` | `sankai` 5 组自动化场景（含教程、剧情开场、存读档） | 引擎已支持，待 Android 实测 |
| 10 | `amayui` | 天結いキャッスルマイスター<br>（Amayui Castle Meister） | `S4IC450` / `SYS4450`（`4.60B`） | `P3` / `M3` | `amayui` 5 组自动化场景（含 Debug 战斗、开场、存读档） | 引擎已支持，待 Android 实测 |
| 11 | `fuukan` | 封緘のグラセスタ<br>（Fuukan no Grasesta） | `S4IC472` / `SYS4472`（`4.72`） | `P3` / `M3` | `fuukan` 4 组自动化场景（开场、选项、序章台词、存读档） | 引擎已支持，待 Android 实测 |
| 12 | `tenmei` | 天冥のコンキスタ<br>（Tenmei no Conquista） | `S4IC482` / `SYS4482`（`4.82J`） | `P3` / `M3` | `tenmei` 4 组自动化场景（开场、选项、序章台词、存读档） | 引擎已支持，待 Android 实测 |
| 13 | `labyrinth` | 天結いラビリンスマイスター<br>（Amayui Labyrinth Meister） | `S4IC485` / `SYS4485`（`4.85Q`） | `P3` / `M3` | `labyrinth` 4 组自动化场景 + Live2D Cubism 3 验证 | 引擎已支持，待 Android 实测 |

## 本地构建与验证

前置依赖为 **.NET 10 SDK（10.0.404+，含 `android` 工作负载）**、**Godot 4.7 (.NET / Mono) 与 Android 导出模板**、**JDK 17**、**Android SDK（含 API 36、Build Tools 36.1.0、NDK r29 `29.0.14206865`）** 和 **Python 3.10+**。

```bash
# 1. 在仓库外部克隆锁定版本的 OpenMaidEngine
git -c core.autocrlf=false clone https://github.com/OpenMaid/OpenMaidEngine.git ../openmaid-src
git -C ../openmaid-src checkout --detach 31bd942017dc954804cf2ecc17d885ead4d2213e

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
