# OpenMaidEngine 上游补丁系列

本目录维护叠在锁定上游提交（见 [`../source-lock.json`](../source-lock.json)）之上的经审计补丁系列。构建产物中的 Android Godot 运行时、原生宿主层（`android/hosting`）、SAF 插件（`android/plugins/ome-saf`）、FFmpeg 构建脚本与 Android 专项单测，均来自「锁定上游提交 + 本补丁系列」，不直接拷贝或修改上游源码。

| 文件 | 作用 |
| --- | --- |
| `NNNN-tyn-*.patch` | `git format-patch` 格式的补丁，四位序号递增，一个补丁一类改动 |
| `series` | 按顺序列出补丁文件名，每行一个；空行与 `#` 开头的行是注释 |
| `../source-lock.json` 的 `patches` | 完整性记录：`dir`、`seriesFile` 与有序的 `series: [{file, sha256}]` |

补丁文件、`series` 与 `source-lock.json` 三者必须完全一致：文件缺失、多出未登记的 `*.patch`、顺序不同或 SHA-256 不符时，`verify-upstream.py`、`apply-patches.py` 与 `build-apk.py` 都会直接失败。**不要手改 `.patch`、`series` 或 `sha256`**，务必通过下方导出流程生成。

## 补丁分层

当前 11 个补丁按职责分层维护，新增或调整改动时请保持通用运行时与 TYN 专属改动分离：

- **`0001`–`0005`**：Android 宿主库（`android/hosting`：GBK 汉化解码、断电存档恢复等）、Godot 运行时、SAF 插件与双 ABI FFmpeg 构建脚本、Android 专项单测、初始中文化。
- **`0006`–`0009`**：对齐上游 [OpenMaidEngine PR #5](https://github.com/OpenMaid/OpenMaidEngine/pull/5) 的通用 Android 运行时（统一主题与中英双语、模态挂起修复、`AndroidHostOptions` 宿主扩展点、可自定义虚拟按键与 `android-overlay.json`），不含任何 TYN 专属内容。
- **`0010`**：唯一的 TYN 专属补丁，仅新增 `AndroidMain.TynHost.cs`、`TynLaunchOptions.cs` 及其单测（通过 `ConfigureHost` 读取 `tyn-launch.json`），并在 release 构建保留 `saf-release.aar`。
- **`0011`**：适配上游 `31bd9420` 的音频缓存（`LoadAndKeep` / `LoadKept` / `Forget`）、WAV 循环终点钳制与静态 `NoWaveOptions`、GPU 渲染及共享字体接口。

## 维护流程

```bash
# 1. 在仓库外部克隆上游并基于 source-lock.json 锁定提交建补丁分支
git -c core.autocrlf=false clone https://github.com/OpenMaid/OpenMaidEngine.git ../openmaid-src
cd ../openmaid-src
git checkout -b tyn <source-lock.json 中的 upstream.commit>

# 2. 每个逻辑改动提交为一个 commit（标题以 tyn: 开头并使用 ASCII 描述）
git add -A && git commit -m "tyn: describe change"

# 3. 导出补丁系列，自动重排编号、更新 series 并写入 source-lock.json 的 SHA-256
python tools/openmaid/export-patches.py --source ../openmaid-src --branch tyn
```

## 常用校验与同步命令

```bash
# 校验锁定上游与补丁系列完整性（无需上游克隆即可校验 series 与 sha256）
python tools/openmaid/verify-upstream.py --series-only

# 将补丁系列应用到干净的上游克隆并校验
python tools/openmaid/apply-patches.py --source ../openmaid-src
python tools/openmaid/verify-upstream.py --source ../openmaid-src --patched

# 同步上游新提交（自动重放补丁队列、刷新 profiles.json 与 source-lock.json）
python tools/openmaid/sync-upstream.py --source ../openmaid-src
```

若 `sync-upstream.py` 重放补丁出现冲突，请在外部补丁分支上 `git rebase --onto <新提交> <旧提交> tyn` 解决冲突，再重新运行 `export-patches.py` 导出并执行完整回归。详见 [`docs/porting-guide.md`](../../../docs/porting-guide.md)。
