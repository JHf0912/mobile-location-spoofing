# 开发指南 · Contributing

[← 返回 README](README.md)

> 本文件是项目的开发与贡献指南，GitHub 会自动将其显示为 `Contributing` 标签页。

## 环境要求

| 项 | 要求 |
| --- | --- |
| Android | 8.0+（`minSdk 26`，`targetSdk 37`，`compileSdk 37.1`） |
| JDK | 21（CI 使用 Temurin 21）；字节码目标 Java 17 |
| Android Studio | 支持 AGP 9.5.3 的版本（旧版 2025.3 会拒绝同步） |
| Gradle | 9.6.0（wrapper 自带，国内走腾讯镜像） |
| Kotlin | 2.4.21 |
| 地图 | 高德 3D 地图 SDK 10.0.600，仅提供 ARM 原生库（`arm64-v8a` 与 32 位 ARM），无 x86 |

> x86 / x86_64 模拟器无法加载高德原生库，地图区域会显示兜底卡片；此时用**坐标输入**选点，其余功能均可用。
>
> 依赖缓存建议放在非系统盘（设置 `GRADLE_USER_HOME`）；构建产物、临时文件和发布归档规则见 [PROJECT_LAYOUT.md](docs/development/PROJECT_LAYOUT.md)。

## 快速开始

### 1. 配置高德 Key

```bash
cp local.properties.example local.properties
```

在 `local.properties` 中填写：

```properties
sdk.dir=/path/to/Android/Sdk
AMAP_API_KEY=你的高德Key
```

Key 在高德开放平台创建，**包名必须是 `com.snake.mobilespoofing`**，并绑定签名证书的 SHA-1（debug 与 release 的 SHA-1 不同，需要分别绑定）。没有 Key 时构建仍然成功，只是地图不渲染。

### 2. 可选配置：AI 与服务器

复制 `.env.example` 为 `.env`（已被 git 忽略，**不要提交真实密钥**）：

```properties
LLM_API_KEY=你的模型 API Key
LLM_BASE_URL=https://api.deepseek.com
LLM_MODEL=deepseek-chat
API_BASE_URL=https://mobile.uhbijn.icu
```

- `LLM_API_KEY` 留空 = 离线模式（不联网，使用确定性的关键词解析）。
- 场景助手使用 OpenAI 兼容的 Chat Completions 接口。
- **调试构建**可使用本地 `.env` 的 `LLM_API_KEY` 直连模型服务。
- **发布构建（release）不会打包 `LLM_API_KEY`**：默认改走服务端代理 `{API_BASE_URL}/api/llm`，用登录用户的 Bearer token 鉴权，真实 Provider Key 只放在服务器 `/home/ubuntu/mobile-location-spoofing/llm.env`。本地 `.env` 里的 Key 只对 debug 生效。
- 密钥不要提交到版本库，也不要打进公开的发布产物。

### 3. 构建与安装

```powershell
.\tools\build.ps1 :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

### 4. 设备准备与验证

开发者选项 → 选择模拟位置信息应用 → 小位，然后：

```bash
adb shell "dumpsys location | grep -A3 mock"
```

完整步骤见 [使用指南 · 设备准备](docs/USAGE.md#设备准备)。

## 测试与构建

```powershell
.\tools\build.ps1 verify                           # Debug APK + 全部 JVM 单元测试（CI 同款）
.\tools\build.ps1 lint                             # Android Lint
.\tools\build.ps1 :app:lintVitalRelease            # Release 专用致命检查
.\tools\build.ps1 :app:assembleRelease             # R8 + 资源压缩（无 keystore 时为未签名 APK）
.\gradlew.bat :core:data:connectedDebugAndroidTest # 需设备 / 模拟器
```

| 范围 | JVM 测试 | 结果 |
| --- | ---: | --- |
| 全模块（v0.2.4 构建时） | **756** | 0 失败 / 0 错误 |

另有 4 个 Room 仪器化测试（`core/data/src/androidTest`），需要真机或模拟器；CI 不运行。

## 项目结构

```text
mobile-location-spoofing/
├── app/                  Compose 界面、前台服务、快捷磁贴、Hilt 入口
├── core/
│   ├── model/            GeoPoint、SessionState 等纯 JVM 模型
│   ├── geo/              坐标转换、路线几何、移动源
│   ├── location/         注入引擎、会话循环、provider 租约
│   └── data/             Room 收藏存储
├── build-logic/          Gradle convention 插件
├── docs/                 设计与优化归档
├── gradle/               版本目录（libs.versions.toml）
├── site/                 官网静态站点
├── tools/                构建与清理脚本
├── artifacts/            本机发布归档（不提交）
└── tmp/                  本机临时目录（仅 README 提交）
```

模块依赖关系（`core:model` / `core:geo` 的 classpath 上没有 `android.jar`，纯 JVM 边界由编译器强制）：

```text
app ──▶ model, geo, data, location
location ──▶ geo ──▶ model
data ──▶ model
```

## 架构要点

- **单一事实来源**：`SessionState` 同时服务 runner、服务、通知、磁贴和 UI，任何一方都不自行推断阶段或计时。
- **双引擎**：`LocationManager` 先启动（可靠兜底），Fused 后启动；停止时反向。每个引擎独立超时（启动 5 s / 推送 1.5 s / 停止 2 s），超时按失败处理，而不是当作取消。
- **provider 租约**：注册 test provider 前先落盘租约，确认移除后才清除；进程被杀后，下次冷启动清理残留。
- **坐标系**：内部一律 WGS84，地图边界做 GCJ02 转换；`GeoPoint` 携带 `CoordType`，避免几百米级偏移。
- **性能**：`Running` 不携带逐秒时间戳，静态会话只发一次状态，计时器由会话 epoch 推导。

完整设计见 [DESIGN.md](DESIGN.md)。
