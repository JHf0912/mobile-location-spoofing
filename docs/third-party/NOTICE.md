# 第三方开源借鉴与许可声明（Third-party notice）

本项目为课程作业，借鉴了以下开源项目的**设计思路与接口/交互模式**，并在许可证允许的范围内复用少量适配代码。
所有借用处均在提交说明或代码注释中注明来源；未复制任何 Xposed/LSPosed、隐藏 mock 标记或虚拟基站类实现。

## 1. 0xfnzero/gps-locator — MIT

- 上游：https://github.com/0xfnzero/gps-locator （MIT License, Copyright (c) 2026 0xfnzero）
- 借用内容（按 MIT 条款保留版权与许可文本）：
  - **GPX / KML 轨迹文件格式的解析与导出**（core/geo/.../RouteFileCodec.kt）——格式约定（GPX trkpt、KML lon,lat[,alt]、GPX 1.1 导出）参考其 LocationDocumentCodec。
  - **路线回放的 1×–5× 倍速与「到点停留」概念**（core/geo/.../RouteMovementSource.kt（其中 RouteSchedule 为内部类））——本项目的实现为自写纯函数。
  - **离线城市/区县数据**：app/src/main/assets/regions/** 原样来自该仓库（含 LICENSE-ODbL.txt 与 README.md）。数据来源
    countries-states-cities-database（ODbL 1.0），与本项目 MIT 代码分开授权，不得移除其 LICENSE 与署名。
  - **地点分组 / 搜索 / 示例路线 / 路线摘要**等交互概念（Compose 实现自写）。
  - **ADB CLI 多设备与 JSON 报告**的交互原型（tools/adb-cli/ 为自写 Node 脚本）。
- 未借用：OSM/Nominatim 瓦片与地理编码配置（本项目继续用高德地图）、其商用/付费相关代码、任何 Xposed/隐藏 mock 实现（其 README 也明确不做）。

## 2. Tencent-RTC/TUIKit_Android_Compose — MIT

- 上游：https://github.com/Tencent-RTC/TUIKit_Android_Compose （MIT License, Copyright (c) 2025 Tencent Cloud）
- **只借鉴 UI 交互模式**，未复制其代码（其组件依赖 AtomicXCore / Tencent IM SDK，需要 SDKAppID/SecretKey，本项目不引入）：
  - 消息发送状态（发送中/失败重试）、长按消息菜单（复制/引用/翻译）、日期分隔、未读分割线、回到底部、连续消息合并。
  - 会话列表搜索/置顶/免打扰；群成员的展示与退出群聊。
  - 消息「引用」的交互样式。
- 未复制其**表情包素材**（README 明确该素材有版权）。
- 本项目使用自己的服务器（https://mobile.uhbijn.icu）与自写 Compose 实现。

## 3. Lerist/FakeLocation — 无公开源码

- GitHub 上无公开仓库（404），**未复制任何代码**。
- 只按公开 release notes 借鉴**非对抗**功能概念：坐标/路线导入、路线采集、地点/路线搜索、外部命令调用、分享地点导入。
- 明确**未采用、也不会采用**其 Xposed/LSPosed、抹 mock 痕迹、虚拟基站、反检测等实现（见 docs/course/07-开源借鉴与边界.md）。

---

参考许可证全文可见 docs/third-party/（gps-locator-MIT.txt / TUIKit-MIT.txt）与 app/src/main/assets/regions/LICENSE-ODbL.txt。