# 更新日志（Changelog）

本文件记录 `Tyranor-Next-AGE` 的主要变更。

## Unreleased

- 更换应用图标：新增自适应图标（含单色图层）与各密度的方形、圆形图标。

## v1.2.1

- 修复 WAV 音频循环回环越界闪退（同步上游 [OpenMaidEngine PR #6](https://github.com/OpenMaid/OpenMaidEngine/pull/6) 的 `SetWaveLoop` 修法）：将 `LoopWholeWave` 与 `ApplyPlayRange` 的 `AudioStreamWav.LoopEnd` 上界限制为 `frames - 1`，并在不足 2 帧时关闭前向循环，修复《封缄之都古拉塞斯塔》等作品在 Android 15 上音频回环崩溃的问题。
- 同步上游 `731e1938`：为 `AudioStreamWav.LoadFromBuffer` 传入进程级静态选项字典 `NoWaveOptions`，避免解码期间临时选项字典被 GC 回收导致的偶发崩溃。

## v1.2.0

- 同步 OpenMaidEngine `develop` 至 [`31bd942017dc`](https://github.com/OpenMaid/OpenMaidEngine/commit/31bd942017dc954804cf2ecc17d885ead4d2213e)，刷新内嵌游戏识别目录，适配音频缓存、GPU 渲染和共享字体接口。
- 宿主将存档和运行设置保存到游戏根目录下的 `ome-data/`。首次启动时按 `gameKey` 迁移旧数据，保留原件，不覆盖已有进度。

## v1.1.0

### Added
- 新增补丁 `0009`：游戏内可开关、可隐藏的虚拟按键（八方向键 + `Z`/`X`/`C`/`Shift`/`PgUp`/`PgDn`/`Tab`/`Q`/`Space`，走 AGE 引擎的 Win32 键盘键），支持按住、多指和滑动换键，弹窗、切后台、隐藏或编辑时静默松开所有按键；「设置」面板可调开关与不透明度，并可进入自定义布局编辑模式（拖动、缩放、增删、改键、保存/取消/恢复默认），按游戏保存到 `android-overlay.json`。
- 新增补丁 `0008`：通用宿主扩展点 `AndroidHostOptions` 与 `ConfigureHost` 分部方法；补丁 `0010`（TYN 专属）经此读取 `tyn-launch.json` 的 `tynHost` / `touchControls` / `language`，`touchControls` 的含义与默认值不变。

### Changed
- 新增补丁 `0006`：Android 运行时与 OpenMaidEngine PR #5 的独立构建对齐，带来统一的 `AndroidUiStyle` 主题与 SVG 图标、中英双语界面（`AndroidUiText`）、新的游戏菜单（继续 / 返回标题 / 语言 / 退出）、启动页与失败页、提示条及游戏库改进；TYN 启动时界面语言跟随 `language`，没有时跟随系统。
- 快捷栏新增「设置」「按键」，「隐藏」改为收起全部悬浮按钮，只留右上角「···」把手；虚拟按键开启时快捷栏改为顶部紧凑排列，并避开刘海等异形屏区域。
- 新增补丁 `0005-tyn-localize-Android-runtime-UI-overlays-and-dialogs.patch`：将 Android 运行时悬浮快捷栏（右键 / 菜单 / 历史 / 自动 / 快进 / 截图 / 游戏库 / 隐藏 / 工具）、游戏菜单与诊断/脚本错误/Mod 缺失/文本输入/只读存档弹窗、启动引导页及截图提示中文化，并为 UI 控件接入 `Noto Sans CJK SC` / `Noto Sans SC` 系统字体回退链（保留内置 `Noto Sans JP` 兜底）。
- 更新 `README.md` 中《神采炼金大师》Android 端真机（`arm64-v8a`）联动 `Tyranor-Next` 的汉化运行时 UI 与强杀冷启存读档验证记录。

### Fixed
- 新增补丁 `0007`：修复对话框或游戏库打开时切后台再恢复，前端模态挂起计数泄漏导致游戏卡住的问题。

## v1.0.0

### Added
- 初始化 `Tyranor-Next-AGE` 外置宿主仓库，采用 `source-lock.json` + `patches/` 机制锁定并同步 `OpenMaid/OpenMaidEngine`（`eca38ffeeca50c4ff8fa4426520504d40c4ace9a` / `v0.14.0`）。
- 将 `OpenMaidEngine` 安卓端完整实现导出为 4 个纯净增量补丁（`android/hosting` 通用宿主与断电存档恢复/GBK 汉化、`android/godot` Godot 4.7 运行时与宽屏快捷栏、`android/plugins/ome-saf` 与双 ABI FFmpeg 8.1.3 编译脚本、`android/tests` 133 项专项单测与导出工具）。
- 新增 `engine/openmaid/host-apk/` 宿主叠加层与纯 Java 契约测试：注册 `com.tyranor.next.age`、`AgeLaunchActivity`（无桌面图标、严格路径与 `gameKey` 校验、权限引导、`tyn-launch.json` 隔离注入）及 `:game` 独立进程 `TyranorAgeActivity`（继承 `GodotApp`）。
- 新增 `tools/openmaid/` 工具链与单元测试（上游完整性与 SHA-256 补丁门禁、补丁导出/应用、`profiles.json` 目录生成与字节校验、Manifest 入口禁令检查、自动上游同步及跨平台 APK 构建校验）。
- 新增 GitHub Actions 工具自检 CI、上游自动同步 PR 与 Release APK 自动同步发版工作流。
