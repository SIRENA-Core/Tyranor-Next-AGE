# 第三方声明与开源许可（Third-Party Notices）

`Tyranor-Next-AGE` 是专为 `Tyranor-Next` 提供 Eushully（エウシュリー）AGE 引擎（SYS4 / `OpenMaidEngine`）外置宿主 APK 的包装与适配仓库，自有代码采用与上游一致的 **MIT** 协议发布（见根目录 [LICENSE](LICENSE)）。

## 1. 上游核心引擎

- 项目：`OpenMaid/OpenMaidEngine`
- 仓库：https://github.com/OpenMaid/OpenMaidEngine
- 协议：`MIT`
- 锁定方式：本仓库不直接拷贝上游源码，而是通过 [engine/openmaid/source-lock.json](engine/openmaid/source-lock.json) 锁定上游 commit，并通过 [engine/openmaid/patches/](engine/openmaid/patches/README.md) 以 `git format-patch` 补丁系列形式维护 Android 运行时与扩展实现。

## 2. 第三方组件与许可证分发

编译生成的 Android APK 包含上游 `OpenMaidEngine`、补丁引入的 Android 运行时及以下第三方组件：

1. **Godot Engine 4.7 (.NET)** — MIT License
2. **FFmpeg 8.1.3**（静态合入 `libome_movie_ffmpeg.so`）— LGPL-2.1-or-later（随 Release 附带 `COPYING.LGPLv2.1` 及 `ffmpeg-source.json`）
3. **Noto Sans JP** — SIL Open Font License 1.1
4. **LuaCSharp** — MIT License

完整的上游第三方声明见对应锁定版本上游仓库的 `THIRD_PARTY_NOTICES.md` 与 `notices/`；CI 在生成 Release 产物时会自动将本仓库 `LICENSE`、`NOTICE.md`、补丁目录及上游许可证文本一并打包发布。

## 3. 对应源码与复现构建

1. 本仓库 [engine/openmaid/source-lock.json](engine/openmaid/source-lock.json) 记录锁定的上游 commit 与每个补丁的 SHA-256 校验值；
2. [engine/openmaid/patches/](engine/openmaid/patches/) 保存全部 Android 实现补丁；
3. [engine/openmaid/host-apk/](engine/openmaid/host-apk/) 保存 `Tyranor-Next` 宿主入口与清单契约；
4. 按根目录 [README.md](README.md) 中的构建命令即可完整复现对应产物。
