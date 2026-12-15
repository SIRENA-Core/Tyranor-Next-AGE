# AGE 游戏适配与排查指南

[README 的支持范围](../README.md#支持的游戏) · [仓库规范](../AGENTS.md#4-兼容性与验收原则) · [补丁维护](../engine/openmaid/patches/README.md) · [宿主入口](../engine/openmaid/host-apk/README.md)

本指南面向在 `Tyranor-Next-AGE` 中补充新作品实测、适配中文汉化、修复 Android 运行时缺陷或同步上游更新的协作者。所有命令均假设在仓库根目录执行，外部源码目录与构建目录须位于仓库之外。

## 按改动选择步骤

动手前先核对目标游戏在 [`profiles.json`](../engine/openmaid/profiles.json) 中的 `S4IC*` / `SYS4*` 标识、[`engine/openmaid/patches/series`](../engine/openmaid/patches/series) 已有实现以及上游 `OpenMaidEngine` 对应 Profile 的状态。用最少操作复现首次出现差异的位置，再按改动类型选择步骤；涉及多类改动时合并检查项，共用同一份构建产物与验收记录。

| 改动类型 | 必做步骤 | 可省略的工作 |
| --- | --- | --- |
| 补充已内置作品的 Android 实测（不改代码） | 按第 1 节记录版本与汉化形态，按第 5 节在 TYN 中完成扫描、启动、组件与存读档核验，填写第 7 节验收清单并更新文档 | 无需导出补丁或重新编译未变动的 APK |
| 新增或同步上游游戏 Profile | 按第 1、2 节确认上游 `Profiles/*.json` 与脚本兼容状态，按第 4 节运行 `sync-upstream.py` 或 `export-catalog.py`，再按第 5 节在 TYN 中验证扫描识别、启动与核心流程 | 若上游已达 `P3` 且 Android 端无额外异常，无需新增引擎补丁 |
| 汉化适配与文本/贴图修复 | 按第 1 节区分汉化形态（内置 GBK / `ome-text/` / BMP 伪装 `.AGF` / Win32 DLL 外挂），按第 2 节定位到设置项或 `AndroidChineseText` / 字体与渲染层，按第 4、5 节导出补丁并验证中文界面与存读档 | 不涉及新游戏注册时，无需修改 `profiles.json` |
| 局部运行时修复（音频、视频、渲染、输入、UI、存读档） | 按第 1、2 节定位最小复现点（参考第 3 节案例），在对应补丁层修改并补充 `Ome.Android.Tests` 单测，按第 4、5 节导出补丁、回归并实测 | 已有日志与源码足以定位时，无需全流程重跑未受影响的作品 |
| 宿主契约、Manifest 或数据迁移调整 | 修改 `engine/openmaid/host-apk/` 并补充 `AgeHostTests`，按第 4 节跑通 Python 与 Java 校验，按第 5 节构建 APK 并在 TYN 中验证启动与迁移 | 不改引擎补丁时，无需重新导出 `patches/` 或重跑 `Ome.Android.Tests` |

各类改动均须执行 [`AGENTS.md`](../AGENTS.md#6-按改动范围检查与提交) 中对应范围的检查。局部修复仅证明本次问题已解决，不能据此提高整部作品的适配等级。

## 1. 确认游戏版本、汉化形态与原版表现

先记录游戏来源与版本信息，原版与汉化版分开记录，禁止将游戏本体、解包资源或存档提交进仓库：

- **版本与目录标识**：发行渠道（官方原盘 / 补丁版等）、游戏版本号（如《魔导巧壳》日文原版 v1.03）、语言或汉化组名称与补丁版本（查不到时明确写「未登记」）、游戏根目录中的 `SYS4INI.BIN` 头信息（`S4IC*` 与 CP932 标题）及主要 `.alf` 封包列表。
- **汉化形态判别**（以中文版为重点）：
  - **内置 GBK 脚本汉化**：直接改写脚本中的 CP932 字节为 GBK（如《神采炼金大师》内置 GBK 汉化、《创刻的动脉》`chs-arterial`）。由 `android/hosting/AndroidChineseText.cs` 在绘制阶段按规则解码，脚本原始字节与存档保持不变。
  - **外部文本包**：位于游戏根目录旁的 `ome-text/<tag>/*.toml`（如 `ome-text/zh-hans/*.toml`），通过 `SETTINGS_JSON.language` 或系统语言加载（如《创刻的动脉》多版本并存测试）。
  - **BMP 伪装 `.AGF` 贴图**：部分汉化把界面图片替换为 BMP 但沿用 `.AGF` 扩展名，需在 `SETTINGS_JSON` 中测试 `allowBmpAsAgf: true`。
  - **Win32 DLL 外挂汉化**：依赖 Windows 注入（如《魔导巧壳》的 `ZodGame.DLL` V3 外挂），Android 端无法执行该 DLL，会回退原版日文脚本；须在记录中写明为平台限制。
- **按原版适用组件核验**：
  1. **启动与音视频**：Logo / OP / 剧情视频（`.MPG` / `.AGF`）播放、跳过与重播，BGM / 语音 / 环境音循环（含 xWMA / WAV / Ogg）。
  2. **UI 与文字动画**：标题菜单、对话框、立绘/CG Cut-in、历史记录（Backlog）、环形右键菜单、系统设置与状态界面；重点核对中文换行、字距、字体回退（`Noto Sans CJK SC` / `Noto Sans JP`）以及文字逐字显示或淡入动画是否完整。
  3. **交互热区与输入**：直接触屏点击画面中心与边缘按钮、快捷栏与隐藏把手、虚拟按键（八方向与 `Z`/`X`/`C`/`Shift` 等键盘映射）的长按/多指/滑动换键，确认缩放与异形屏安全区下热区无偏移且不卡键。
  4. **专属玩法与核心循环**：按作品实际玩法验证（例如《战女神 ZERO》的地图移动、完整战斗与战后结算；《神采炼金大师》的工坊与角色菜单；《创刻的动脉》的卡牌战斗等），不以「能进标题」替代流程核验。
  5. **存读档与强杀恢复**：手动保存（核对 `<GAME_DIR>/ome-data/SAVE/` 下的 `SAVE.DAT` / `RT.DAT` / `SAVE00.DAT` / `SAVE00.STH` 等文件）→ 彻底结束 `:game` 进程或强杀冷重启 → 从 TYN 重新启动并读档确认状态一致；必要时验证 `.ome-recovery/` 恢复机制与旧版目录迁移。

## 2. 区分上游引擎与 Android 宿主责任边界

修改前先判断问题属于哪一层，尽量复用已有机制，避免把问题改错层：

| 层次 | 所在位置 | 负责内容 | 修改原则 |
| --- | --- | --- | --- |
| 上游 `OpenMaidEngine` 核心 | 锁定上游 `engine/`（不直接改于本仓） | 脚本指令、Profile 定义、`SYS4INI.BIN` 解析、原生存档读写、桌面端 `P3 / M3` 兼容 | 桌面端已复现的脚本/引擎缺陷优先反馈或同步上游，本仓库只以最小补丁临时绕过 |
| Android 通用运行时补丁 | `patches/0001`–`0009`、`0011`（`android/hosting`、`android/godot`、`android/plugins/ome-saf`） | Godot 音频/渲染/输入设备、GBK 识别、断电存档恢复、悬浮快捷栏、虚拟按键、`AndroidHostOptions` 扩展点 | `0006`–`0009` 对齐上游 PR #5，严禁写入 TYN 专属字段；通用修复保持向后兼容 |
| TYN 专属桥接补丁 | `patches/0010`（`AndroidMain.TynHost.cs`、`TynLaunchOptions.cs`、`addons/ome_saf/export_plugin.gd`） | 通过 `ConfigureHost` 读取 `tyn-launch.json`（`tynHost` / `touchControls` / `language`），以及 release 版保留 `saf-release.aar` | 仅放 TYN 接入所需的最小桥接 |
| 宿主 APK 叠加层 | `engine/openmaid/host-apk/` | Manifest 无桌面图标契约、`AgeLaunchActivity` 权限与参数校验、`AgeDataRoot` 旧档迁移、`TyranorAgeActivity` `:game` 进程启动 | 仅处理 Intent 协议、路径沙盒、数据目录准备与命令行参数注入 |

## 3. 排查案例：封缄之都音频循环与偶发解码崩溃

以下以 `v1.2.1`（提交 `7b5f765`）修复《封缄之都古拉塞斯塔》（`fuukan`，AGE `4.72`）在 Android 15 上的音频崩溃为例，说明从现象到定位、修复与回归的完整路径：

1. **现象与复现**：《封缄之都古拉塞斯塔》标题曲与雨声等循环环境音使用 xWMA（经 `libome_movie_ffmpeg.so` 解码为 16-bit PCM WAV）或无内嵌循环点的 WAV 文件。在 Android 15 上音频播放到循环回环点时发生越界闪退；此外 Release 构建在标题加载首批音效时约有 1/50 概率触发原生内存访问崩溃。
2. **定位层次**：确认上游桌面端已完成对应音频指令支持，问题出在 Android Godot 音频设备适配层 [`android/godot/AndroidAudioDevice.cs`](../engine/openmaid/patches/0011-tyn-adapt-Android-audio-GPU-rendering-and-fonts-to-u.patch)（位于补丁 `0011`）：
   - **回环越界原因**：原 `LoopWholeWave` 与 `ApplyPlayRange` 将 `AudioStreamWav.LoopEnd` 设为总帧数 `frames`（开区间假设）。但 Godot 解码 WAV 循环时会读取 `LoopEnd` 本身所在帧，导致越界；同时对不含循环点的循环音频，若 `LoopBegin` 与 `LoopEnd` 保持为 `0`，Godot 会在 `0..0` 之间立刻静音结束。
   - **偶发崩溃原因**：`AudioStreamWav.LoadFromBuffer(riff)` 省略可选参数时，Godot C# 绑定会临时创建 options 字典且调用期间无人强引用；若解码过程中发生 GC，Godot 原生侧会读取已释放内存导致崩溃。
3. **最小修复**：
   - 同步上游 OpenMaidEngine PR #6 做法，抽取统一方法 `SetWaveLoop(AudioStreamWav wav, long frames, long begin, long length)`：将结束帧上界钳制为 `last = Math.Max(0, frames - 1)`，若 `end <= begin` 则回退 `(0, last)`，并在 `frames < 2` 时将 `LoopMode` 设为 `Disabled`。
   - 同步上游 `731e1938` 做法，声明进程级静态字典 `private static readonly Godot.Collections.Dictionary NoWaveOptions = new();`，所有 `AudioStreamWav.LoadFromBuffer` 统一传入 `NoWaveOptions`。
4. **验证与记录**：在外部补丁分支提交后，用 `export-patches.py` 重新导出补丁并更新 `source-lock.json` 的 SHA-256；通过 `verify-upstream.py --patched`、`Ome.Android.Tests` 与 APK 构建校验后，在 Android 15 设备验证《封缄之都古拉塞斯塔》音频回环不再崩溃，并将变更写入 [`CHANGELOG.md`](../CHANGELOG.md)。由于当时仅验证了该音频修复而未完成该作全流程 Android 游玩验收，[`README.md`](../README.md#全部-13-部内置-profile-总表上游-p3--m3-与-android-状态对照) 中仍将该作维持为「未验证（已合入音频修复，待补完整实测）」，不越级标为「部分」或「完整」。

## 4. 补丁导出、目录对齐与无设备回归检查

### 准备外部上游目录

从 [`engine/openmaid/source-lock.json`](../engine/openmaid/source-lock.json) 读取 `upstream.commit`，准备两个位于仓库之外的目录（Windows 下建议放 D 盘，避免污染仓库与 C 盘）：

- `PATCH_TREE`：开发用上游克隆，在锁定提交上维护线性 `tyn` 分支（首次准备时可先用 `apply-patches.py` 或按 `series` 逐个 `git am` 还原补丁提交）。通用运行时改动与 TYN 专属改动须分开提交，提交标题以 `tyn: ` 开头并使用 ASCII 描述。
- `VERIFY_TREE`：干净的上游锁定提交克隆，仅用于验证补丁导出与目录对齐，不在其中直接开发。

### 导出补丁与运行静态及单元测试

前提：已安装 Python 3.10+、JDK 17、.NET 10 SDK（`10.0.404+`）。以下每一步均须返回退出码 `0`，任意一步失败立即停止并修复。

```bash
# 1. 从开发分支导出补丁系列（自动更新 series 与 source-lock.json 的 SHA-256）
python tools/openmaid/export-patches.py --source "$PATCH_TREE" --branch tyn

# 2. 校验 Python 工具、Manifest 禁令与补丁完整性
python tools/openmaid/check-host-manifest.py
python tools/openmaid/test-host-manifest.py
python tools/openmaid/test-upstream-integrity.py
python tools/openmaid/test-patch-series.py
python tools/openmaid/test-export-catalog.py
python tools/openmaid/test-sync-upstream.py
python tools/openmaid/verify-upstream.py --series-only

# 3. 在干净的 VERIFY_TREE 上应用补丁、核对目录与运行 Android 专项单测
python tools/openmaid/apply-patches.py --source "$VERIFY_TREE"
python tools/openmaid/verify-upstream.py --source "$VERIFY_TREE" --patched
python tools/openmaid/export-catalog.py --source "$VERIFY_TREE" --check
(cd "$VERIFY_TREE" && python -X utf8 tools/opcodes_build.py --build)
dotnet test "$VERIFY_TREE/android/tests/Ome.Android.Tests.csproj" -c Release
dotnet build "$VERIFY_TREE/android/godot/OME.csproj" -c Release
```

如改动了 `engine/openmaid/host-apk/` 下的 Java 契约或 `profiles.json`，同步运行纯 JVM 宿主契约测试（`$TMP_CLASSES` 置于仓库外）：

```bash
javac --release 17 -encoding UTF-8 -d "$TMP_CLASSES" \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeContract.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeCatalog.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeSettings.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeRequest.java \
  engine/openmaid/host-apk/src/main/java/com/tyranor/next/age/AgeDataRoot.java \
  engine/openmaid/host-apk/src/test/java/com/tyranor/next/age/AgeHostTests.java
java -cp "$TMP_CLASSES" com.tyranor.next.age.AgeHostTests engine/openmaid/profiles.json
```

同步上游新提交时，运行：

```bash
python tools/openmaid/sync-upstream.py --source "$VERIFY_TREE"
```

同步成功后，再重新运行上面的第 2、3 步与 Java 契约测试，确认补丁无冲突且 `profiles.json` 与上游一致。

## 5. 构建宿主 APK 并在 TYN 中验收

### 构建开发版宿主 APK

前提：已安装 `.NET 10 SDK`（含 `android` 工作负载）、Godot 4.7（.NET / Mono）及对应 Android 导出模板、Android SDK（API 36、Build Tools `36.1.0`、NDK `29.0.14206865`）。`$BUILD_ROOT` 必须位于仓库和 `$VERIFY_TREE` 之外。

```bash
# Linux / macOS（自动交叉编译双 ABI FFmpeg 并打包校验）
python tools/openmaid/build-apk.py --dev \
  --source "$VERIFY_TREE" \
  --build-root "$BUILD_ROOT" \
  --output-apk "$BUILD_ROOT/Tyranor-Next-AGE.apk"

# Windows（须通过 --native-libs-dir 传入已预编译的双 ABI libome_movie_ffmpeg.so 目录）
python tools/openmaid/build-apk.py --dev \
  --source "$VERIFY_TREE" \
  --build-root "$BUILD_ROOT" \
  --native-libs-dir "$PREBUILT_FFMPEG_DIR" \
  --output-apk "$BUILD_ROOT/Tyranor-Next-AGE.apk"
```

预期结果：命令输出 `[build-apk] OK: ...`，且自动完成以下校验：APK 签名与 16 KiB zipalign 对齐、`aapt2` 清单无桌面图标、`assets/tyn/profiles.json` 与仓库字节一致、双 ABI `libome_movie_ffmpeg.so` 的 ELF 架构/16 KiB 对齐/导出符号完整、DEX 包含 `AgeLaunchActivity` / `TyranorAgeActivity` / `OmeSafPlugin`，且上游工作区未被污染。

### 在 Tyranor Next 中实测验收

1. **扫描与识别**：在 Tyranor Next 中添加游戏目录并扫描，确认准确识别出目标 AGE 游戏与 Profile ID；同步测试不含 `SYS4INI.BIN` 的干扰目录，确认无误识别。
2. **启动与权限**：从 TYN 扫描列表启动游戏（直接 `am start` 仅用于排查 Intent 问题，不能替代 TYN 入口验收）。首次启动按提示完成存储权限授权，确认能进入游戏且桌面未出现多余宿主图标。
3. **按原版逐项核验**：在正常操作下依次核对视频、中文/日文文本渲染、文字与界面动画、触屏热区、悬浮快捷栏与虚拟按键（开/关、编辑布局、隐藏/恢复）、核心玩法（如战斗/地图/工坊/系统菜单）。如涉及 `renderBackend`、`chineseText`、`language`、`allowBmpAsAgf`、`touchControls` 设置项，逐项切换验证。
4. **持久化与恢复**：通过游戏菜单保存进度 → 退出并强杀 `:game` 进程 → 从 TYN 冷重启并读档，核对进度、CG/选项/角色状态以及 `ome-data/android-overlay.json` 布局是否完整保留。

## 6. 常见问题定位顺序与停止条件

按表从左到右逐项排查，发现第一处根因后立即修复并复测。当原始问题消失、受影响流程回归通过且必跑校验全绿时停止排查，不顺手扩大改动范围；无法在当前环境验证的项目（例如缺少特定真机或特定汉化版本）直接记录原因与未测范围。

| 现象 | 依次检查 |
| --- | --- |
| TYN 扫描未识别 | 核对游戏根目录是否存在 `SYS4INI.BIN`（忽略大小写）与 `.alf` 封包；检查目录是否误放在其他应用的 `Android/data` 或 `Android/obb`；核对已安装宿主 APK 中的 `assets/tyn/profiles.json` 是否包含对应 `S4IC*` 映射 |
| 已识别但启动即报错 | 检查 `AgeLaunchActivity` 弹窗提示与 logcat；核对存储权限是否已授予、Intent 的 `PROTOCOL_VERSION`（`1`）/`ENGINE`（`"age"`）/`GAME_DIR` 是否合法、`LAUNCH_TARGET` 是否在 `profiles.json` 中 |
| 中文乱码、仍显示日文或图片未汉化 | 先核对汉化形态：内置 GBK 检查 `chineseText`（`"auto"`/`"on"`）与 `AndroidChineseText.cs` 探测阈值；外部文本包检查 `ome-text/<tag>/*.toml` 与 `language`；伪装 `.AGF` 检查 `allowBmpAsAgf`；Win32 DLL 外挂确认是否属于平台限制 |
| 触屏热区偏移或虚拟按键异常 | 核对画面缩放黑边与异形屏安全区（`AndroidStageLayout`）；区分是游戏内原生热区偏移还是悬浮层布局遮挡；检查 `ome-data/android-overlay.json` 是否损坏；注意虚拟按键发送的是 Win32 键盘键而非手柄键 |
| 画面黑屏、花屏或视频/音频异常 | 先切 `renderBackend: "software"` 区分 GPU 与引擎逻辑问题；检查 `ome-data/diagnostics/` 日志与 logcat；音频循环/解码异常重点检查 `AndroidAudioDevice.cs` 与 `libome_movie_ffmpeg.so` 导出符号 |
| 存档丢失、读档异常或旧档未迁移 | 核对 `<GAME_DIR>/ome-data/` 与 `ome-data/SAVE/` 实际文件及权限；若从 `v1.1.0` 升级，检查 `gameKey` 是否因移动目录变化导致未命中旧 `<ExternalFilesDir>/games/<gameKey>/ome-data/`；检查 `.ome-recovery/` 快照与 `.unreadable-*` 隔离文件 |

## 7. 验收证据清单

每组游戏版本与测试环境填写一份；复用既有基线记录时注明出处，仅补充本次新增核验项。

- **游戏版本与汉化形态**：`____`（中文 / 英文 / 日文三语名、发行版与版本号、汉化形态与汉化组/补丁版本、缺失项注明「未登记」、`SYS4INI.BIN` 的 `S4IC*` / `SYS4*`）
- **测试环境**：`____`（TYN 版本、宿主版本与提交、设备型号与 Android 版本、MuMu 模拟器或真机、屏幕分辨率/布局与输入方式）
- **扫描与启动**：`____`（TYN 扫描命中 Profile、干扰目录无误识别、存储授权、从 TYN 启动进标题的证据）

| 组件与操作 | 原版基准与操作顺序 | 宿主实测与证据（截图/录像/日志） | 结论与影响 |
| --- | --- | --- | --- |
| `____` | `____`（界面/动画/热区/玩法/音频） | `____`（操作步骤、现象与诊断路径） | `____`（一致 / 平台限制 / 缺陷 / 未验证 / 不适用） |

- **存读档与恢复**：`____`（`ome-data/SAVE/` 文件列表、强杀冷启读档结果、`.ome-recovery/` 或旧档迁移验证）
- **无设备回归**：`____`（Python 校验、Java 契约单测、`Ome.Android.Tests`、APK 产物自检结果）
- **最终评定等级**：`____`（未验证 / 实验 / 部分 / 完整；列明适用版本、已知限制与未测项目）
