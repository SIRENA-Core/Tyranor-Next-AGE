# Tyranor-Next AGE 宿主叠加层（host-apk）

本目录包含 `Tyranor-Next` 与 `OpenMaidEngine`（Godot 4.7 Android 宿主）之间的契约与 Android 启动层：

- `AndroidManifest.xml`：移除 Godot 默认桌面图标（`.GodotAppLauncher` / `LAUNCHER` / `MAIN`），声明唯一外部入口 `AgeLaunchActivity`（`exported="true"`，`launchMode="singleTask"`，`com.tyranor.next.action.LAUNCH_AGE`）与隔离在 `:game` 子进程中的 `TyranorAgeActivity`（`exported="false"`）。
- `src/main/java/com/tyranor/next/age/`：
  - `AgeContract.java` / `AgeCatalog.java` / `AgeSettings.java` / `AgeRequest.java`：零 Android 依赖的纯 Java 契约解析、安全路径校验与 `GAME_KEY` 派生逻辑；
  - `AgeLaunchActivity.java`：读取 `assets/tyn/profiles.json`，校验 `GAME_DIR` 与存储权限，在后台准备数据目录并拉起 `:game` 进程；
  - `AgeDataRoot.java` 负责从旧的 `<ExternalFilesDir>/games/<gameKey>/ome-data/` 迁移数据，并在 `<GAME_DIR>/ome-data/` 写入 `tyn-launch.json`；
  - `TyranorAgeActivity.java`：继承 `com.godot.game.GodotApp`，向 Godot 注入 `--game-root`、`--data-root`、`--game` 等命令行参数并在退出时清理 `:game` 进程。
- `src/test/java/com/tyranor/next/age/AgeHostTests.java`：纯 JVM 契约单元测试。
