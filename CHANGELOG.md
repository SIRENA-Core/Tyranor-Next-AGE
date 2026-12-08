# 更新日志（Changelog）

本文件记录 `Tyranor-Next-AGE` 的主要变更。

## Unreleased

### Changed
- 新增补丁 `0005-tyn-localize-Android-runtime-UI-overlays-and-dialogs.patch`：将 Android 运行时悬浮快捷栏（右键 / 菜单 / 历史 / 自动 / 快进 / 截图 / 游戏库 / 隐藏 / 工具）、游戏菜单与诊断/脚本错误/Mod 缺失/文本输入/只读存档弹窗、启动引导页及截图提示中文化，并为 UI 控件接入 `Noto Sans CJK SC` / `Noto Sans SC` 系统字体回退链（保留内置 `Noto Sans JP` 兜底）。
- 更新 `README.md` 中《神采炼金大师》Android 端真机（`arm64-v8a`）联动 `Tyranor-Next` 的汉化运行时 UI 与强杀冷启存读档验证记录。

## v1.0.0

### Added
- 初始化 `Tyranor-Next-AGE` 外置宿主仓库，采用 `source-lock.json` + `patches/` 机制锁定并同步 `OpenMaid/OpenMaidEngine`（`eca38ffeeca50c4ff8fa4426520504d40c4ace9a` / `v0.14.0`）。
- 将 `OpenMaidEngine` 安卓端完整实现导出为 4 个纯净增量补丁（`android/hosting` 通用宿主与断电存档恢复/GBK 汉化、`android/godot` Godot 4.7 运行时与宽屏快捷栏、`android/plugins/ome-saf` 与双 ABI FFmpeg 8.1.3 编译脚本、`android/tests` 133 项专项单测与导出工具）。
- 新增 `engine/openmaid/host-apk/` 宿主叠加层与纯 Java 契约测试：注册 `com.tyranor.next.age`、`AgeLaunchActivity`（无桌面图标、严格路径与 `gameKey` 校验、权限引导、`tyn-launch.json` 隔离注入）及 `:game` 独立进程 `TyranorAgeActivity`（继承 `GodotApp`）。
- 新增 `tools/openmaid/` 工具链与单元测试（上游完整性与 SHA-256 补丁门禁、补丁导出/应用、`profiles.json` 目录生成与字节校验、Manifest 入口禁令检查、自动上游同步及跨平台 APK 构建校验）。
- 新增 GitHub Actions 工具自检 CI、上游自动同步 PR 与 Release APK 自动同步发版工作流。
