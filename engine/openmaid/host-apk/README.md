# Tyranor-Next AGE 宿主叠加层（host-apk）

本目录包含 `Tyranor-Next` 与 `OpenMaidEngine`（Godot 4.7 Android 宿主）之间的契约与 Android 启动层，在构建时由 [`tools/openmaid/build-apk.py`](../../../tools/openmaid/build-apk.py) 覆盖写入外部 Godot Gradle 工程。

## 组件说明

- `AndroidManifest.xml`：移除 Godot 默认桌面图标（`.GodotAppLauncher` / `LAUNCHER` / `LEANBACK_LAUNCHER` / `MAIN` / `activity-alias`），声明唯一外部入口 `AgeLaunchActivity`（`exported="true"`，`launchMode="singleTask"`，`com.tyranor.next.action.LAUNCH_AGE`）与隔离在 `:game` 子进程中的 `TyranorAgeActivity`（`exported="false"`）。
- `src/main/java/com/tyranor/next/age/`：
  - `AgeContract.java` / `AgeCatalog.java` / `AgeSettings.java` / `AgeRequest.java`：零 Android 依赖的纯 Java 契约解析、不可信输入路径校验（拒绝 `.`/`..`/控制字符与其他应用 `Android/data`、`Android/obb`）、32 KiB 设置上限与 `GAME_KEY` 派生逻辑。
  - `AgeDataRoot.java`：在 `<GAME_DIR>/ome-data/` 原子写入 `tyn-launch.json`，并在首次启动且目标目录为空时按 `gameKey` 从旧路径 `<ExternalFilesDir>/games/<gameKey>/ome-data/` 安全复制迁移旧数据（保留原件，无法核对原游戏目录时触发确认弹窗）。
  - `AgeLaunchActivity.java`：读取打包资产 `assets/tyn/profiles.json`，校验 `GAME_DIR` 与存储权限，在后台准备数据目录并拉起 `:game` 进程。
  - `TyranorAgeActivity.java`：继承 `com.godot.game.GodotApp`，向 Godot 注入 `--game-root`、`--data-root`、`--game`、`--no-mods`、`--allow-bmp-as-agf`、`--render-backend` 等命令行参数并在退出时清理 `:game` 进程。
  - `TyranorAgeApplication.java`：宿主应用入口类。
- `res/`：中/英/日多语言弹窗与权限提示文案及宿主图标。
- `src/test/java/com/tyranor/next/age/AgeHostTests.java`：纯 JVM 契约单元测试（涵盖路径校验、设置规范化、`gameKey` 派生与旧档迁移）。

## 校验与构建

静态清单校验、纯 JVM 契约单测与全链路 APK 构建命令见 [`AGENTS.md`](../../../AGENTS.md#标准校验与构建命令) 与 [`docs/porting-guide.md`](../../../docs/porting-guide.md#5-构建宿主-apk-并在-tyn-中验收)。
