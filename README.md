<div align="center">

<img src="docs/brand/xiaowei-icon.svg" width="96" height="96" alt="小位图标" />

# 小位 Xiaowei

**AI 定位与聊天助手** · 说一声，就到位。

把 AI 对话、模拟定位、即时消息和本地记忆，装进同一个 Android 应用。

[![CI](https://github.com/JHf0912/mobile-location-spoofing/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JHf0912/mobile-location-spoofing/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/JHf0912/mobile-location-spoofing?label=release&color=29C0D2)](https://github.com/JHf0912/mobile-location-spoofing/releases/latest)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-green)

[核心能力](#核心能力) · [下载安装](#下载安装) · [快速上手](#快速上手) · [文档导航](#文档导航) · [能力边界](#能力边界)

<p align="center">
  <a href="docs/USAGE.md"><b>📖 使用指南</b></a> &nbsp;·&nbsp;
  <a href="CONTRIBUTING.md"><b>🛠 开发指南 / Contributing</b></a> &nbsp;·&nbsp;
  <a href="DESIGN.md"><b>🧭 架构设计</b></a> &nbsp;·&nbsp;
  <a href="docs/capability-boundary.md"><b>🧱 能力边界</b></a>
</p>

</div>

---

<p align="center">
  <img src="docs/assets/xiaowei-screens.png" width="820" alt="小位 App 四个界面：AI 对话与动作确认、地图选点与模拟定位、消息、我的">
</p>

<p align="center"><sub>小位 · AI 对话 / 定位 / 消息 / 我的</sub></p>

## 这是什么

小位（Xiaowei）是一款面向开发调试与功能测试的 Android 应用，也是一个能聊天、能替你办事的 AI 助手。

用一句话描述目的地或动作，小位会生成可确认的动作草稿；确认后，它把位置设到指定地点、按路线移动，或帮你发消息、收藏地点、保存场景。四个 Tab，一条主线：

| 💬 小位 | 📍 定位 | 💌 消息 | 👤 我的 |
| :---: | :---: | :---: | :---: |
| 说句话，生成动作草稿并确认执行 | 单点 / 路线模拟，地图选点与收藏 | 好友、私聊、群聊与未读提醒 | 本地记忆、收藏、反馈与更新 |

> **仅用于合法授权的开发调试、自有应用功能测试与个人研究。** 小位只使用 Android 公开的模拟位置能力，不隐藏 mock 标记，不提供 Root / Hook / 绕过检测能力。详见 [能力边界](docs/capability-boundary.md)。

## 核心能力

- **一句话办事** — 多轮 AI 对话、自然语言生成场景、状态诊断；32 个受控应用动作，破坏性操作先确认。
- **单点与路线模拟** — 步行 / 跑步 / 骑行 / 驾车四档速度；到达终点后停止 / 环线 / 往返。
- **三种选点方式** — 高德地图点选、`lat,lon` 或 `geo:` 坐标输入、本地收藏点。
- **本地 AI 记忆** — 称呼、城市、偏好和常用地点只保存在本机，可查看、编辑、清空。
- **消息与社交** — 好友申请、联系人、私聊、群聊、图片与附件消息、未读提醒。
- **文档读得懂** — AI 聊天可读取 PDF、Word、Excel、Markdown、TXT；PDF 逐页高清渲染后交给多模态模型。
- **应用内更新** — 检查新版本、提示并直接下载。
- **界面友好** — 中英双语、深色模式、减少动画；默认跟随系统语言。

## 下载安装

<p align="center">
  <a href="https://github.com/JHf0912/mobile-location-spoofing/releases/latest"><img src="https://img.shields.io/badge/Download-v0.2.4-29C0D2?style=for-the-badge&logo=android&logoColor=white" alt="Download v0.2.4"></a>
  &nbsp;
  <a href="https://mobile.uhbijn.icu"><img src="https://img.shields.io/badge/Website-mobile.uhbijn.icu-151B1F?style=for-the-badge&logo=googlechrome&logoColor=white" alt="官网"></a>
</p>

- 当前版本：**v0.2.4**（versionCode 14）· Android 8.0+ · 约 44.5 MB
- [GitHub Releases](https://github.com/JHf0912/mobile-location-spoofing/releases/latest) · [官网下载页](https://mobile.uhbijn.icu)
- 校验文件：[SHA256SUMS.txt](https://github.com/JHf0912/mobile-location-spoofing/releases/download/v0.2.4/SHA256SUMS.txt)

## 快速上手

1. 安装并打开小位，授予定位与通知权限。
2. 在「准备」清单逐项完成：定位权限、**模拟位置应用**（开发者选项 → 选择模拟位置信息应用 → 小位）、电池白名单。
3. 在「定位」选择**单点**或**路线**，用地图点选、坐标输入或收藏点选点。
4. 点「开始模拟」，顶部状态胶囊与计时器会显示当前状态。
5. 在应用内、通知或快捷设置磁贴中停止。

> 验证是否注入成功：`adb shell "dumpsys location | grep -A3 mock"`。完整步骤见 [使用指南](docs/USAGE.md)。

## 开发者

```powershell
git clone https://github.com/JHf0912/mobile-location-spoofing.git
cd mobile-location-spoofing
Copy-Item local.properties.example local.properties   # 填写 sdk.dir 与 AMAP_API_KEY
.\tools\build.ps1 verify                              # Debug APK + 全部 JVM 单元测试（CI 同款）
```

环境要求：JDK 21（CI）、Android SDK 37.1、Gradle 9.6.0（wrapper 自带）、支持 AGP 9.5.3 的 Android Studio。Key 配置、测试命令、项目结构见 **[开发指南 / Contributing](CONTRIBUTING.md)**。

## 文档导航

| 文档 | 内容 |
| --- | --- |
| [使用指南](docs/USAGE.md) | 设备准备、使用流程、功能详解、验证注入、已知限制、隐私与合规 |
| [开发指南 / Contributing](CONTRIBUTING.md) | 环境要求、高德 Key、AI 配置、构建与测试、项目结构、架构要点 |
| [架构设计](DESIGN.md) | 模块架构、会话状态机、注入管线、UI 设计系统与验收标准 |
| [能力边界](docs/capability-boundary.md) | mock 标记、过滤类应用、非目标与证据 |
| [文档索引](docs/README.md) | 全部设计与优化归档入口 |
| [更新日志](docs/release/RELEASE.md) | 各版本发布记录与校验信息 |

## 能力边界

- 只使用 Android 公开的 Mock Location 机制（`LocationManager` test provider 与 Google Fused 客户端双通道注入），**不修改基站、Wi-Fi、IP**，也不伪造 GNSS 原始观测或系统定位服务。
- 注入点始终带 **mock 标记**（`Location.isMock()` 为 `true`），本工具不修改、也不隐藏该标记。
- 会主动过滤或校验模拟位置的应用（如高德地图 App、部分考勤 / 风控 / 金融 / 运动类应用）**不保证生效**；不提供 Root / Hook / 改机 / 绕过检测能力。
- **严禁**用于伪造考勤、刷单、欺诈或规避任何应用 / 服务端的安全与风控机制。

更多细节见 [能力边界与用途约束](docs/capability-boundary.md)。

## License

[MIT](LICENSE) © 2026 JHf0912
