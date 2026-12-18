# 《移动应用课程期末考核》课程文档包

**题目：基于 Android 的 AI 辅助模拟定位测试平台的设计与实现**

本目录是「移动应用课程期末考核」的完整提交材料。项目基座是仓库内的 Android 应用「模拟定位工具」
（`com.snake.mobilespoofing`）；课程版本在 `feat/course-ai` 分支加入场景库、运行历史与 AI 助手；
二期（三 Tab 改版 + 账号登录 + 服务器）加入三 Tab 导航、AI 对话与账号登录（历史）；
**四期（开源借鉴 + 版本更新提醒）为当前版**：在三期四 Tab / 聊天 Tab / 管理入口 / 29 个 `AppAiAction` / `https://mobile.uhbijn.icu` 的线上 Python 服务之上，加入 GPX/KML 路线文件、倍速 1–5× 与到点停留、收藏分组、离线城市/区县搜索、聊天交互增强、app_releases 版本更新提醒、adb-cli 与 deep link。见 `07-开源借鉴与边界.md` 与 02 §4.18–4.22。二期的本地 Node 24 原型已废弃（`server/` 即将删除）。

> 阅读约定：**已实现（仓库现状）** 指仓库中已有代码或文档可查；**设计（本轮）** 指本课程方案新增、
> 随 `feat/course-ai` 同轮实现的能力，验收前一律写作「待验收」；**待验收** 指尚未在真机/测试环境执行。
> 本文档不把未执行的测试写成通过。三期真机按用户要求未做（**待用户安排**）。

## 一、文件清单

| 文件 | 内容 | 对应评分 |
| --- | --- | --- |
| [01-选题与需求对照.md](01-选题与需求对照.md) | 题目与选题理由、与传统 10 题对比、四条基本要求逐条对照、三项评分标准策略、创新点、术语与边界声明；§8 二期、三期与四期增量（FR-22–FR-35） | 设计方案 |
| [02-设计报告.md](02-设计报告.md) | **主报告**（≥20 页）：摘要、关键词、目录、6 章正文、参考文献、附录、致谢；三期 §4.10–4.17 重写；四期 §4.18–4.22 增补 | 设计报告 |
| [03-AI模块设计.md](03-AI模块设计.md) | AI-1 场景生成与 AI-2 诊断助手的提示词全文、JSON Schema、解析/校验规则、失败回退、隐私与密钥 | 设计方案 / 成果 |
| [04-答辩演示脚本.md](04-答辩演示脚本.md) | 5 分钟现场演示时间线 + 四期加演（GPX 导入→倍速→收藏分组→聊天长按/群信息→版本发布→更新弹窗→adb-cli）、逐屏脚本、12 个高频问答 | 成果验收 |
| [05-测试用例与验收清单.md](05-测试用例与验收清单.md) | 手工测试用例表（结果列留「待填」）、验收 checklist、验收标准映射；二期 32 条 `TC-2-*` + 三期 30 条 `TC-3-*` + 四期 30 条 `TC-4-*`，合计 148 条 | 成果验收 |
| [06-账户与服务器设计.md](06-账户与服务器设计.md) | **三期线上版**：`https://mobile.uhbijn.icu` → caddy 443 → 127.0.0.1:3440 → Python `server.py` → SQLite WAL 9 表（users/sessions/login_logs/friendships/friend_requests/conversations/conversation_members/messages/app_releases）；四 Tab 导航、聊天 Tab、管理入口、认证（Bearer/PBKDF2/session hash/30 天/限流）、blocked + block/unblock、全 API 表、AI 全功能控制、app_releases / app version API、members / leave；四期：RouteFileCodec、倍速/停留、收藏分组、RegionDirectory、聊天交互增强、版本更新提醒 | 设计方案 / 成果 |
| [07-开源借鉴与边界.md](07-开源借鉴与边界.md) | 三项目许可（gps-locator MIT / TUIKit MIT / FakeLocation 无源码）、逐项借鉴清单、未采用项（Xposed/LSPosed、抹 mock、虚拟基站）、ODbL 数据归属、NOTICE 路径 `docs/third-party/NOTICE.md` | 设计方案 |

## 二、四条基本要求对照（速查）

| # | 基本要求 | 本项目的回答 | 主要位置 |
| --- | --- | --- | --- |
| 1 | 界面设计（能实现 3 个以上界面交互） | 一期 5 个主要界面（`MainScreen`、`ScenarioListScreen`、`ScenarioEditorScreen`、`HistoryScreen`、`AiAssistantScreen`）；二期 ChatScreen / MeScreen / LoginScreen / RegisterScreen；**三期四 Tab** `AppTabShell`（AI 助手 / 模拟定位 / 聊天 / 我的）+ `ChatListScreen`、`ChatRoomScreen`、`FriendsScreen`、`AdminGateScreen`、`AdminDashboardScreen`；含导航、列表、表单、对话框、状态反馈 | 02 §4.2、§4.10–4.14；01 §8 |
| 2 | 能进行事件处理 | Compose 事件回调 + `StateFlow` 单向数据流：点击、文本输入、权限回调、生命周期 `onResume`、`BackHandler`、状态驱动的按钮门控；三期加 `onTabSelected`/`navigateTo`、社交轮询、adminLogin/adminSetBlocked、AI 全功能动作 | 02 §4.3、§4.11–4.14；01 §8 |
| 3 | 能进行数据库操作 | Room v2 `scenarios` / `run_records`（`MIGRATION_1_2`）→ Room v3 五张表（`chat_conversations` / `chat_messages`，`MIGRATION_2_3`）；**线上服务器 SQLite 9 表**（users / sessions / login_logs / friendships / friend_requests / conversations / conversation_members / messages）；聊天 Tab 不写本地 Room | 02 §4.4、§3.4；06 §5 |
| 4 | 论文页面达到 20 页以上 | `02-设计报告.md` 按 A4 约 30 页规划（正文汉字 ≥ 15,000，四期后 17,506）；含多张表与 8 幅 Mermaid 图（另 06 有 4 幅） | 02 全文；本页 §四 |

## 三、三项评分标准对应策略

| 评分项 | 分值 | 我们的准备 | 查看 |
| --- | ---: | --- | --- |
| 成果验收 | 6 | 可安装运行的 APK；四 Tab + 聊天 / 管理入口 / AI 全功能控制现场演示；本机实跑 623 个 JUnit 测试（app 419，0 失败）；verify、lint PASS；`app:lintDebug` 0 errors, 73 warnings, 1 hint；验收 checklist；设备证据 | 04、05 |
| 设计方案 | 6 | 系统架构图、模块依赖图、数据库 ER 图（本地 Room + 线上 SQLite）、会话状态机图、页面导航图、AI 数据流/时序图 | 02 第 3 章、03、06 |
| 设计报告 | 8 | 结构完整：摘要 + 关键词 + 目录 + 6 章 + 10+ 条参考文献 + 附录 + 致谢，≥ 20 页 | 02 |

## 四、字数与页面

- `02-设计报告.md` 汉字数（CJK，PowerShell `[regex]::Matches($t,'[\u4e00-\u9fff]')` 实测）：**全文 19,794 字**，
  其中第 1–6 章正文 17,506 字；按每页约 550–650 汉字估算，连同图表约 28–34 页。
- 页面分配见 `02-设计报告.md` 顶部的 HTML 注释。四期后 02 含 8 个 Mermaid 块（四 Tab 导航图、线上架构图、SQLite ER 等）；`06-账户与服务器设计.md` 另有 4 个（架构、四 Tab、聊天时序、AI 动作时序）。

## 五、阅读顺序建议

1. 先看本页与 `01-选题与需求对照.md`，了解题目如何对上课程的四条基本要求；
2. 再看 `02-设计报告.md` 第 1–3 章，掌握背景与总体设计；
3. 需要复现时看 02 第 4 章与 `03-AI模块设计.md`；
4. 答辩前看 `04-答辩演示脚本.md`；验收时用 `05-测试用例与验收清单.md` 逐项打勾；
5. 三期（线上服务器 / 聊天 Tab / 管理入口 / AI 全功能控制 / 四 Tab）看 `06-账户与服务器设计.md` 与 02 §4.10–4.17；四期（开源借鉴 / 路线文件 / 版本更新）看 `07-开源借鉴与边界.md` 与 02 §4.18–4.22。

## 六、证据与措辞约定

| 标记 | 含义 |
| --- | --- |
| 已实现（仓库现状） | 可在仓库源码/文档中查到 |
| 设计（本轮） | 本课程方案新增、随 `feat/course-ai` 同轮实现 |
| 待验收 | 尚未执行，需按 05 的用例表填写 |
| 待用户安排 | 三期真机验证按用户要求未做，不预写通过 |
| verified / inferred / needs-device | 沿用 `docs/optimization/2026-10-29/00-index.md` 的证据图例 |

边界声明：本项目只使用 Android 公开的 Mock Location 机制，**不做 Root、Hook、改机，不隐藏 mock 标记，
不做检测对抗**；仅用于开发调试、自有 App 功能测试与个人研究。详见 [../capability-boundary.md](../capability-boundary.md)。
