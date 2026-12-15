# Tyranor Next · AGE

[Tyranor Next](https://github.com/SIRENA-Core/Tyranor-Next)（TYN）的 **Eushully（エウシュリー）AGE 引擎（SYS4）外置宿主**：独立的 Android APK，由 TYN 通过 Intent 显式启动，运行基于 AGE 引擎的视觉小说与 RPG 作品。

引擎核心来自开源项目 [OpenMaid/OpenMaidEngine](https://github.com/OpenMaid/OpenMaidEngine)（MIT 许可）。构建输入 = 锁定的上游提交 + 本仓库经审计的补丁系列（[`engine/openmaid/patches/`](engine/openmaid/patches/README.md)）+ 宿主入口叠加层（[`engine/openmaid/host-apk/`](engine/openmaid/host-apk/README.md)）。

| 项 | 说明 |
| --- | --- |
| 下载 | [`Tyranor-Next-AGE.apk`](https://github.com/SIRENA-Core/Tyranor-Next-AGE/releases/latest/download/Tyranor-Next-AGE.apk)（固定地址，TYN 直接使用）；历史版本与校验文件见 [Releases](https://github.com/SIRENA-Core/Tyranor-Next-AGE/releases)（标签 `v<版本>`） |
| 系统要求 | Android 7.0（API 24）及以上，`arm64-v8a` / `x86_64`，支持 OpenGL ES 3.0+ |
| 引擎来源 | 锁定上游提交 + 补丁系列，详见 [`source-lock.json`](engine/openmaid/source-lock.json) |
| 变更记录 | [`CHANGELOG.md`](CHANGELOG.md) |

玩家可只看[安装与启动](#安装与启动)到[常见问题](#常见问题)。协作者与开发者请先读[仓库规范](AGENTS.md)和[游戏适配与排查指南](docs/porting-guide.md)。

## 安装与启动

1. 在 Tyranor Next 的引擎页选择 AGE 跳转下载，或直接下载上方 `Tyranor-Next-AGE.apk` 安装。宿主**没有桌面图标**，必须从 TYN 启动。
2. 将合法取得的完整游戏目录放入手机共享存储（不要放在其他应用的 `Android/data` 或 `Android/obb` 中）。
3. 在 TYN 中添加游戏目录并扫描，点击识别出的 AGE 游戏启动。
4. 首次启动按提示授予存储权限（Android 11 及以上为「所有文件访问」），返回后继续启动。

宿主会在游戏根目录下创建 `ome-data/` 保存存档与运行配置，不会修改原游戏资源文件。

### 游戏目录要求

TYN 根据已安装宿主内置的 [`profiles.json`](engine/openmaid/profiles.json) 读取游戏根目录中的 `SYS4INI.BIN`（不区分大小写，CP932 头）与对应 `.alf` 封包进行识别；未命中 13 个内置 Profile 但同目录存在 `S4IC` 头 `SYS4INI.BIN` 与 `.alf` 封包的 AGE 作品，也可由 TYN 识别并尝试以通用路径运行。

### 游戏内悬浮快捷栏与虚拟按键

- **快捷栏**：左侧提供「右键 / 历史 / 菜单 / 设置」，右侧提供「自动 / 快进 / 截图 / 按键 / 隐藏」，激活状态会高亮显示。点击「隐藏」会收起全部悬浮控件，仅在右上角保留「···」小把手用于恢复。界面语言默认跟随启动配置 `language`（中文或英文），未指定时跟随系统，也可在游戏菜单中切换。
- **虚拟按键**：默认关闭，以免遮挡纯剧情画面；可通过快捷栏「按键」或「设置」开启。开启后快捷栏自动切换为顶部紧凑排列并避开刘海/挖孔区域。按键发送 AGE 引擎识别的 Win32 键盘键，对各作通用：八方向键、`Z` 决定、`X` 取消、`C` 按住快进、`Shift` 特殊、`PgUp`/`PgDn` 前后切换、`Tab` / `Q` / `Space` 副键。支持按住、多指同按与滑动换键；弹窗、切后台、隐藏或进入编辑模式时会自动松开所有按键，防止卡键。
- **自定义布局**：在「设置 → 自定义按键布局」中可拖动位置、缩放大小、增删按键或方向键、改键（含 `Enter` / `Esc` / `Backspace` / `Ctrl`），支持保存、取消或恢复默认。编辑模式下脚本暂停且不接收输入（正在播放的动画会继续）。坐标按屏幕比例保存到 `ome-data/android-overlay.json`，更换分辨率不会越界，文件损坏时回退默认布局。
- **按键通道说明**：游戏内自带的「ボタン設定」修改的是手柄按键到逻辑动作的映射（op `0x107`），而键盘键由脚本固定（op `0x10c`）且游戏会直接轮询键盘（op `0x10e`）；Android 端目前不转发手柄输入，因此虚拟按键统一走键盘通道。

## 中文支持与存档

### 中文与汉化支持

宿主不附带游戏本体或汉化补丁，不修改游戏目录中的文件。不同汉化形态在 Android 宿主上的表现如下：

| 汉化形态 | 宿主处理方式 | 注意事项 |
| --- | --- | --- |
| 内置 GBK 脚本汉化（原地修改脚本文本） | 默认 `chineseText: "auto"` 自动检测 GBK 字节并在绘制阶段解码，保持原始脚本字节与存档兼容 | 若自动检测误判，可在设置中将 `chineseText` 设为 `"on"` 或 `"off"` |
| 外部文本包 `ome-text/` | 将文本包放在游戏目录旁的 `ome-text/<tag>/*.toml`，设置 `language`（如 `zh-hans`、`zh-hant`）或跟随系统语言 | 可与日文原版并存，无需修改原游戏封包 |
| 伪装 `.AGF` 的 BMP 汉化贴图 | 部分汉化版将界面图片替换为 BMP 并保留 `.AGF` 扩展名；开启设置项 `allowBmpAsAgf`（`true`）后可加载 | 默认关闭；界面图片未显示汉化贴图时可开启此项排查 |
| 基于 Win32 DLL 的外挂汉化（如 `ZodGame.DLL`） | Android 端无法加载 Windows DLL，自动回退原版日文脚本运行 | 需改用内嵌脚本汉化或 `ome-text/` 外部文本包以显示中文 |

### 存档、数据与旧版迁移

宿主将 `<游戏目录>/ome-data/` 作为运行数据根（`--data-root`）：

- **存档位置**：通常在 `ome-data/SAVE/`，具体子目录由游戏的 `SAVEPATH` 与 `REGFILEPATH` 决定。移动或备份游戏时请保留整个 `ome-data/`。同一游戏目录下的不同启动配置共用该目录。
- **运行配置**：启动配置写入 `ome-data/tyn-launch.json`；每款游戏的悬浮栏与虚拟按键布局保存在 `ome-data/android-overlay.json`；诊断输出位于 `ome-data/diagnostics/`。
- **断电与强杀恢复**：存档目录内的 `.ome-recovery/` 会在写入时保留最近 5 份带校验清单的完整快照；若主存档在强杀或异常退出中损坏，优先按原生 `.BAK` 恢复，其次从最近完整快照恢复，并将损坏文件隔离为 `.unreadable-*` 而非直接删除。
- **从旧版宿主（`v1.1.0` 及以前）自动迁移**：
  - 首次启动且 `<游戏目录>/ome-data/` 不存在或为空时，宿主按 `gameKey` 查找旧路径 `<ExternalFilesDir>/games/<gameKey>/ome-data/`，复制存档、恢复快照与设置，同时保留旧目录原件（跳过 `tyn-launch.json`、`diagnostics` 与 `run.lock`）。
  - 若旧配置无法确认对应的原游戏路径，会弹窗请玩家确认后再复制。
  - 若目标 `ome-data/` 已有内容，宿主直接使用现有数据，不合并旧档。若升级前已移动游戏目录导致 `gameKey` 变化，请在游戏关闭时将旧目录内容手动备份并复制到空的 `<游戏目录>/ome-data/`。

## 支持的游戏

可识别、上游支持和 Android 宿主实测通过是不同结论。下表严格区分**上游引擎支持**与**Android 宿主实测**，结论仅适用于列出的版本与实测范围：

- **未验证**：缺少该作品在 Android 宿主上的运行与实测记录（即使上游桌面端已达 `P3 / M3`）。
- **实验**：仅在 Android 宿主上验证了识别、资源加载、启动或进入标题画面。
- **部分**：已在 Android 宿主上验证游戏内实际游玩流程，但仍有适用组件、路线、语言形态、机型或存读档未覆盖，或存在已知缺陷。
- **完整**：在声明的版本、语言与设备范围内，原版全部适用组件（UI、文字动画、热区与虚拟按键、战斗/专属玩法、音视频、存读档及强杀冷重启恢复）均已逐项对照原版验证通过。

### 宿主实测（5 部）

| 作品（中文 / 英文 / 日文）与实测版本 | Profile ID | 宿主实测等级 | 已验证范围 | 已知限制与未测项目 |
| --- | --- | --- | --- | --- |
| 神采炼金大师 / Kamidori Alchemy Meister / 神採りアルケミーマイスター<br>内置 GBK 汉化版（具体发行版本号与汉化组名未登记） | `kamidori` | **部分** | 在 MuMu Android 12 与 `arm64-v8a` 真机通过 TYN 联动验证：SAF 扫描与目录入库、拉起、Logo/OP 视频、标题与开新游戏、内置 GBK 汉化渲染、中文悬浮栏与菜单/截图、立绘/工坊/系统菜单切换、手动存档（`SAVE00.DAT` / `SAVE00.STH` / `RT.DAT` / `SAVE.DAT`）、强杀冷重启读档与退出返回 TYN | 未完成全路线、完整战斗与全组件逐项核对；日文原版与 `ome-text/` 形态未在 Android 端单独留档 |
| 魔导巧壳 ～暗之月女神在导国咏唱～ / Madou Koukaku / 魔導巧殻 ～闇の月女神は導国で詠う～<br>日文原版 v1.03（含 Win32 `ZodGame.DLL` V3 外挂汉化回退测试） | `koukaku` | **部分** | 在 MuMu Android 12 通过 TYN 联动验证：SAF 扫描入库、拉起、Logo/OP 视频、标题与开新游戏、事件 CG 与立绘 Cut-in、对话推进、环形右键菜单及退出返回 TYN | Win32 `ZodGame.DLL` 外挂汉化在 Android 端自动回退日文原版 v1.03；未记录真机测试、策略/战斗流程、存读档冷启及 `ome-text/` 中文实测 |
| 创刻的动脉 / Soukoku no Arterial / 創刻のアテリアル<br>日文原版、内置 GBK 汉化（`chs-arterial`，具体版本号与汉化组名未登记）、外部 `ome-text/` 文本包 | `arterial` | **部分** | 在 MuMu Android 12（`1024×576`）验证三种版本多目录并存隔离、`LOGO.MPG` / `OP.MPG` / `PRO.MPG` 播放与跳过、中/日文对话、历史记录、环形菜单、状态界面、工具栏隐藏/恢复、存档写入与跨版本读档（`SAVE00.DAT`） | 未记录真机测试、完整卡牌战斗流程、全路线及 TYN 扫描联动记录 |
| 战女神 ZERO / Ikusa Megami ZERO / 戦女神ZERO<br>实测版本与语言形态未在记录中登记 | `bg0` | **部分** | 在 MuMu Android 12（`800×600`）验证 `LOGO.AGF` / `OP.AGF` 与战斗特效 `.AGF` 音视频、标题、对话与自动推进、历史记录、地图操作、完整战斗与战后结算、SAF 授权、断电/强杀存档恢复及读写（`SAVE.DAT` / `RT.DAT` / `SAVE00.DAT` / `SAVE00.STH`） | 未记录真机测试、具体发行版本与汉化形态、全路线及 TYN 扫描联动记录 |
| 战女神 VERITA / Ikusa Megami VERITA / 戦女神VERITA<br>实测版本与语言形态未在记录中登记 | `verita` | **部分** | 在 MuMu Android 12（`1024×576`）验证 `LOGO.AGF` / `OP.AGF` 播放与跳过/重播、标题、开新游戏、对话推进、历史记录、环形右键菜单、存读档确认与恢复、工具栏隐藏及退出确认 | 未记录真机测试、具体发行版本与汉化形态、战斗流程、全路线及 TYN 扫描联动记录 |

### 全部 13 部内置 Profile 总表（上游 `P3 / M3` 与 Android 状态对照）

上游 `OpenMaidEngine`（锁定版本见 [`source-lock.json`](engine/openmaid/source-lock.json)）为以下 13 部作品均标注 **Play `P3`（完整指令与存档兼容） / Modding `M3`**，并在上游仓库附带桌面端 `tools/drive/scenarios/` 自动化场景回归。上游支持等级不直接等同于 Android 端实测通过：

| # | Profile ID | 作品名称（中文 / 英文 / 日文） | `S4IC` / `SYS4`（AGE 版本） | 上游声称与回归 | Android 宿主状态 |
| --- | --- | --- | --- | --- | --- |
| 1 | `bg0` | 战女神 ZERO / Ikusa Megami ZERO / 戦女神ZERO | `S4IC415` / `SYS4415`（`4.15D`） | `P3 / M3`（4 组场景） | **部分**（见上表） |
| 2 | `himegari` | 姬狩地下城大师 / Himegari Dungeon Meister / 姫狩りダンジョンマイスター | `S4IC422` / `SYS4422`（`4.24J`） | `P3 / M3`（25 组场景） | **未验证** |
| 3 | `verita` | 战女神 VERITA / Ikusa Megami VERITA / 戦女神VERITA | `S4IC424` / `SYS4424`（`4.24N`） | `P3 / M3`（2 组场景） | **部分**（见上表） |
| 4 | `kamidori` | 神采炼金大师 / Kamidori Alchemy Meister / 神採りアルケミーマイスター | `S4IC433` / `SYS4433`（`4.33G`） | `P3 / M3`（6 组场景 + 多章 Sweep） | **部分**（见上表） |
| 5 | `arterial` | 创刻的动脉 / Soukoku no Arterial / 創刻のアテリアル | `S4IC438` / `SYS4438`（`4.38D`） | `P3 / M3`（6 组场景） | **部分**（见上表） |
| 6 | `koukaku` | 魔导巧壳 ～暗之月女神在导国咏唱～ / Madou Koukaku / 魔導巧殻 ～闇の月女神は導国で詠う～ | `S4IC443` / `SYS4443`（`4.43B`） | `P3 / M3`（5 组场景） | **部分**（见上表） |
| 7 | `ladea` | 天秤的 La DEA ～战女神 MEMORIA～ / Tenbin no La DEA / 天秤のLa DEA。 ～戦女神MEMORIA～ | `S4IC445` / `SYS4445`（`4.45D`） | `P3 / M3`（6 组场景） | **未验证** |
| 8 | `rhapsody` | 神之狂想曲 / Kami no Rhapsody / 神のラプソディ | `S4IC446` / `SYS4446`（`4.46E`） | `P3 / M3`（4 组场景） | **未验证** |
| 9 | `sankai` | 珊海王的圆环 / Sankaiou no Yubiwa / 珊海王の円環 | `S4IC448` / `SYS4448`（`4.48I`） | `P3 / M3`（5 组场景） | **未验证** |
| 10 | `amayui` | 天结城堡大师 / Amayui Castle Meister / 天結いキャッスルマイスター | `S4IC450` / `SYS4450`（`4.60B`） | `P3 / M3`（5 组场景） | **未验证** |
| 11 | `fuukan` | 封缄之都古拉塞斯塔 / Fuukan no Grasesta / 封緘のグラセスタ | `S4IC472` / `SYS4472`（`4.72`） | `P3 / M3`（4 组场景） | **未验证**（`v1.2.1` 已修复该作 Android 15 音频循环越界闪退，待补完整 Android 实测） |
| 12 | `tenmei` | 天冥的征服者 / Tenmei no Conquista / 天冥のコンキスタ | `S4IC482` / `SYS4482`（`4.82J`） | `P3 / M3`（4 组场景） | **未验证** |
| 13 | `labyrinth` | 天结迷宫大师 / Amayui Labyrinth Meister / 天結いラビリンスマイスター | `S4IC485` / `SYS4485`（`4.85Q`） | `P3 / M3`（4 组场景 + Live2D Cubism 3） | **未验证** |

## 常见问题

| 现象 | 处理方法 |
| --- | --- |
| 安装后桌面找不到图标 | 预期行为。宿主没有桌面启动入口，必须从 Tyranor Next 扫描并启动游戏。 |
| TYN 扫描未识别游戏 | 确认目录根部包含 `SYS4INI.BIN`（忽略大小写）及对应的 `.alf` 封包，且目录未放在其他应用的 `Android/data` 或 `Android/obb` 中。 |
| 汉化文本显示乱码或仍为日文 | 先核对汉化形态：内嵌 GBK 检查 `chineseText`（可设为 `"on"`）；外部文本包检查 `ome-text/<tag>/*.toml` 与 `language`；Win32 DLL 外挂汉化（如 `ZodGame.DLL`）在 Android 端无法生效，会回退日文脚本。 |
| 界面按钮或菜单图片未汉化 | 若该汉化版将 BMP 图片改名为 `.AGF`，在设置中开启 `allowBmpAsAgf`。 |
| 画面渲染异常或黑屏 | 将 `renderBackend` 从默认 `"gl"` 切换为 `"software"`，排查 GPU 驱动兼容性问题。 |
| 音频循环闪退或杂音 | 升级至 `v1.2.1` 及以上版本（已修复 WAV/xWMA 循环终点越界与解码选项 GC 问题）。 |
| 虚拟按键挡住画面 | 点击快捷栏「按键」随时关闭虚拟按键，或点「隐藏」收起全部悬浮控件；也可在「设置 → 自定义按键布局」中调整位置、大小和不透明度。 |

反馈问题时，请提供宿主与 TYN 版本、设备型号与 Android 版本、游戏发行版与汉化形态、复现步骤以及 `ome-data/diagnostics/` 或相关 logcat 日志（不要上传游戏本体、存档或个人路径）。

## 与 Tyranor Next 的约定

宿主打包时将 [`engine/openmaid/profiles.json`](engine/openmaid/profiles.json) 写入 APK 资产 `assets/tyn/profiles.json`，供 Tyranor Next 扫描识别与宿主校验共用。入口 `AgeLaunchActivity` 对外导出，所有参数按不可信输入校验，通过后在独立 `:game` 进程启动不导出的 `TyranorAgeActivity`（详见 [`engine/openmaid/host-apk/README.md`](engine/openmaid/host-apk/README.md)）。

### 基础组件

| 项 | 约定值 / 说明 |
| --- | --- |
| 包名 / `applicationId` | `com.tyranor.next.age` |
| 启动 Activity（`exported=true`） | `com.tyranor.next.age.AgeLaunchActivity`（`singleTask`，`excludeFromRecents=true`，无 `MAIN`/`LAUNCHER`） |
| 运行 Activity（`exported=false`） | `com.tyranor.next.age.TyranorAgeActivity`（`process=":game"`，`singleInstancePerTask`，横屏，继承 `GodotApp`） |
| Intent Action | `com.tyranor.next.action.LAUNCH_AGE` |
| 识别清单 | APK 资产 `assets/tyn/profiles.json`，与 [`engine/openmaid/profiles.json`](engine/openmaid/profiles.json) 逐字节一致 |

### 启动 Extra 字段

以下键均以 `com.tyranor.next.extra.` 为前缀：

| Extra | 类型 | 说明 |
| --- | --- | --- |
| `PROTOCOL_VERSION` | int | 必填，固定为 `1` |
| `ENGINE` | string | 必填，固定为 `"age"` |
| `GAME_DIR` | string | 必填，游戏根目录绝对路径（禁止 `.`/`..`、控制字符及其他应用 `Android/data`、`Android/obb`） |
| `LAUNCH_TARGET` | string | 可选，匹配 `profiles.json` 中的 Profile ID（如 `bg0`、`verita`、`arterial`） |
| `GAME_KEY` | string | 可选，16–64 位小写十六进制，用于查找旧档；省略时按 `SHA-256("<profileOrTarget>\n<canonicalDir>")` 计算 |
| `SETTINGS_JSON` | string | 可选，UTF-8 扁平 JSON 配置（上限 32 KiB，见下表） |
| `LOCALE` | string | 可选，主程序语言（如 `zh-CN` / `ja` / `en`） |
| `GAME_ID` / `GAME_NAME` | string | 可选，游戏标识与显示名（过滤控制字符并截断至 200 字符；省略时分别回退 `GAME_KEY` 与目录名） |

### 下发设置项（`SETTINGS_JSON`）

宿主在启动前将配置写入 `<GAME_DIR>/ome-data/tyn-launch.json` 并传递对应命令行参数：

| JSON 键 | 类型与可选值 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `renderBackend` | `"gl"` / `"software"` | `"gl"` | 渲染后端（OpenGL ES GPU 加速或软件渲染） |
| `chineseText` | `"auto"` / `"on"` / `"off"` | `"auto"` | 内置 GBK 汉化文本识别（自动探测、强制开启或关闭） |
| `language` | `""` / `"zh-hans"` / `"zh-hant"` / `"ja"` / `"en"` | `""` | `ome-text/` 语言包与界面语言标签（留空回退 `LOCALE`） |
| `noMods` | `boolean` | `true` | 禁用外部 Mod 注入以保持原版兼容启动 |
| `allowBmpAsAgf` | `boolean` | `false` | 允许将伪装 `.AGF` 的 BMP 贴图作为图片加载 |
| `touchControls` | `boolean` | `true` | 是否显示悬浮快捷栏与虚拟按键（`false` 时两者都不显示） |

## 仓库边界与开发入口

本仓库采用**上游固定提交 + 补丁系列**架构：不拷入、也不直接修改上游 `OpenMaidEngine` 源码，所有引擎与 Android 运行时改动均以线性补丁分支导出并记录 SHA-256，不手改；通用 Android 运行时（对齐上游 [OpenMaidEngine PR #5](https://github.com/OpenMaid/OpenMaidEngine/pull/5)）与 TYN 专属桥接严格分离；宿主入口、Manifest 契约、工具脚本与文档在本仓库直接维护。上游桌面端 `P3 / M3` 与 Android 宿主实测严格分开。

完整开发规范、适配流程与专题入口如下：

- [仓库规范（`AGENTS.md`）](AGENTS.md)：补丁分层与导出规则、宿主安全契约、验收原则与按改动范围检查表。
- [游戏适配与排查指南（`docs/porting-guide.md`）](docs/porting-guide.md)：汉化形态核对、层次边界、封缄之都音频循环修复案例、补丁导出与构建验证命令、故障定位顺序与验收证据清单。
- [补丁维护说明](engine/openmaid/patches/README.md) · [宿主叠加层说明](engine/openmaid/host-apk/README.md)

## 构建与发布

- **本地构建与校验**：静态校验与单测命令见 [`AGENTS.md`](AGENTS.md#6-按改动范围检查与交付)，外部补丁导出与 APK 构建流程见 [`docs/porting-guide.md`](docs/porting-guide.md#4-构建宿主-apk-并在-tyn-中验收) 与 [`engine/openmaid/host-apk/README.md`](engine/openmaid/host-apk/README.md)。所有构建中间目录必须位于仓库与上游克隆之外；Windows 环境需通过 `--native-libs-dir` 传入预编译的双 ABI `libome_movie_ffmpeg.so`。
- **完整性校验**：每个补丁的 SHA-256 记录在 [`source-lock.json`](engine/openmaid/source-lock.json)，验证脚本、构建脚本与 CI 均校验上游工作区恰好等于「锁定提交 + 补丁系列」。
- **补丁与上游同步**：见 [`engine/openmaid/patches/README.md`](engine/openmaid/patches/README.md)，可通过 `tools/openmaid/sync-upstream.py` 或 `.github/workflows/openmaid-sync-upstream.yml` 拉取上游更新并重放补丁。
- **正式发布**：推送 `v*` 标签或手动触发 [`Build OpenMaid Host APK`](.github/workflows/openmaid-host-release.yml) 传入 `release_tag`，工作流会自动同步上游、重放补丁、更新 `profiles.json` 与 `source-lock.json`、校验并签名发布 `Tyranor-Next-AGE.apk`、`SHA256SUMS.txt` 与 `Tyranor-Next-AGE.licenses.tar.xz`。

## 许可

本仓库与上游 `OpenMaidEngine` 均采用 **MIT** 协议（见 [LICENSE](LICENSE)）；APK 内含的 FFmpeg 遵循 LGPL-2.1-or-later，第三方声明与源码复现方式见 [NOTICE.md](NOTICE.md)。
