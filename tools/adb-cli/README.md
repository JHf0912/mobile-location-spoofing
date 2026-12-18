# adb-cli — 多设备命令行（零依赖）

`tools/adb-cli` 是一个 **Node 24、零第三方依赖** 的小型命令行工具，用 ADB 把位置/路线一次性下发到
`mobile-location-spoofing`。它只调用应用公开的 deep link，不做任何注入、root、Xposed 或自动化点击。

> 权限边界：它能做的事，用户手动在应用里也能做。它不会绕过「模拟位置应用」或定位权限。

## 前置条件

- Node.js **24+**（用到 `node:util` 的 `parseArgs` 与内置 `node:test`）。
- `adb` 在 `PATH` 中，或者用 `--adb <路径>` / 环境变量 `ADB` 指定。
- 手机已开启 USB 调试并与电脑配对；应用已安装且至少打开过一次。
- 建议先在开发者选项里把本应用设为「模拟位置应用」，否则 `--start` 会只设置点位、不启动会话。

## 命令

```bash
# 列出设备（JSON）
node tools/adb-cli/cli.mjs devices

# 设置单点（可选 --start 立即开始模拟）
node tools/adb-cli/cli.mjs set-point --lat 32.4698 --lng 119.9402 --start

# 指定设备 / 自定义 adb
node tools/adb-cli/cli.mjs set-point --lat 32.4698 --lng 119.9402 \
  --device R58M12ABC --adb 'C:\platform-tools\adb.exe'

# 从 GPX 导入路线（读取 <trkpt>/<rtept>）
node tools/adb-cli/cli.mjs route --file route.gpx

# 设备 + 运行摘要写入 JSON
node tools/adb-cli/cli.mjs report --json report.json
```

每条命令输出一段 JSON；`ok: false` 或非零退出码表示失败。`--device SERIAL` 会以 `adb -s SERIAL`
限定目标设备；不传时使用 adb 的默认设备。

### `report`

`report` 会运行 `adb devices -l`，并写出：

```json
{
  "generatedAt": "2026-12-18T04:00:00.000Z",
  "adb": "adb",
  "devices": [{ "serial": "...", "state": "device", "model": "..." }],
  "summary": { "deviceCount": 1, "onlineCount": 1, "resultCount": 0 },
  "results": []
}
```

可选的 `--results results.json`（一个对象或数组）会原样合并进 `results`，方便把多次 `set-point` /
`route` 的输出版本串成一份报告。`--json report.json` 指定输出文件；不传则只打印到 stdout。

## 它是怎么和应用通信的

| 命令 | 应用侧入口 |
| --- | --- |
| `devices` | 无，仅读取 adb |
| `set-point` | `mobilespoofing://set?lat=..&lng=..&start=0\|1`（`ACTION_VIEW`） |
| `route` | `mobilespoofing://route` + `--es routeJson '[[lat,lng],...]'`（`ACTION_VIEW`） |

应用内由 `DeepLinkParser` 校验：坐标必须有限且在 `lat[-90,90] / lng[-180,180]`，路线需 2–500 个点；
任何非法输入都会被丢弃并提示，不会执行其它动作。也可以从高德等应用「分享」一段文本（`text/plain`），
应用会提取其中第一组坐标。

## 本地测试

```bash
node --test tools/adb-cli/test/lib.test.mjs
```

测试覆盖 `parseAdbDevices`、`parseGpxPoints`、`buildSetUrl`、`buildRouteArgs` 与 shell 引号处理。

## 文件

- `cli.mjs` — 命令解析与 `spawnSync('adb', ...)` 调用。
- `lib.mjs` — 纯函数（设备解析、GPX 解析、URL/参数构造），可直接 import 复用。
- `test/lib.test.mjs` — `node:test` 单元测试。
