# OpenMaidEngine 上游补丁系列

本目录维护叠在锁定上游提交（见 [`../source-lock.json`](../source-lock.json)）之上的经审计补丁系列。
构建产物中的 Android Godot 运行时、原生宿主层（`android/hosting`）、SAF 插件（`android/plugins/ome-saf`）、FFmpeg 构建脚本与 Android 专项单测，均来自「锁定上游提交 + 本补丁系列」，不直接拷贝或修改上游源码。

| 文件 | 作用 |
| --- | --- |
| `NNNN-tyn-*.patch` | `git format-patch` 格式的补丁，四位序号递增，一个补丁一类改动 |
| `series` | 按顺序列出补丁文件名，每行一个；空行与 `#` 开头的行是注释 |
| `../source-lock.json` 的 `patches` | 完整性记录：`dir`、`seriesFile` 与有序的 `series: [{file, sha256}]` |

补丁文件、`series` 与 `source-lock.json` 三者必须完全一致：文件缺失、多出未登记的 `*.patch`、顺序不同或 SHA-256 不符时，`verify-upstream.py`、`apply-patches.py` 与 `build-apk.py` 都会直接失败。**不要手改 `.patch`、`series` 或 `sha256`**，务必通过下方导出流程生成。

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
