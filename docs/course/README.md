# 《移动应用课程期末考核》课程文档包

**题目：基于 Android 的 AI 定位与聊天助手「小位」的设计与实现**

本目录是「移动应用课程期末考核」的完整提交材料。项目现名「小位」（`com.snake.mobilespoofing`），已从模拟定位工具演进为 **AI 定位与聊天助手**：四个底部 Tab 为「小位」「定位」「消息」「我的」，包含 AI 多轮对话、32 个受控应用动作、本地记忆、好友/私聊/群聊、反馈、版本更新、管理后台与线上 Python + SQLite 服务。

**当前版本：v0.2.4 / versionCode 14（2026-12-26 已发布）**。本版加入 PDF、Word（DOCX）、Excel（XLSX）、Markdown、TXT 附件正文读取；PDF 逐页渲染为高清图片交给多模态模型。全模块 756 个 JVM 单元测试 0 失败，verify/lint 通过。最新 Word 成品见 `08-期末设计报告-小位-v0.2.4.md` 同目录的 `.docx` / `.pdf`；`02-设计报告.md` 保留为前期 Markdown 基线。

> 阅读约定：**已实现（仓库现状）** 指仓库中已有代码或文档可查；**设计（本轮）** 指本课程方案新增、
> 随 `feat/course-ai` 同轮实现的能力，验收前一律写作「待验收」；**待验收** 指尚未在真机/测试环境执行。
> 本文档不把未执行的测试写成通过。三期真机按用户要求未做（**待用户安排**）。

## 一、文件清单

| 文件 | 内容 | 对应评分 |
| --- | --- | --- |
| [08-期末设计报告-小位-v0.2.4.md](08-期末设计报告-小位-v0.2.4.md) | **当前版 Word 报告源文**：基于学校模板排版，覆盖摘要、六章正文、测试与附录；同目录 `.docx` 为最终交付，`.pdf` 为预览 | 设计报告 |
| [09-期末报告排版审计.md](09-期末报告排版审计.md) | 对照学校模板的字体、字号、行距、图表与页码审计记录 | 设计报告 |
| 《移动应用程序开发》期末设计报告_小位_v0.2.4 -样例.docx | **业务精简版报告（34 页，≤38 页）**：前两页原样保留，自第 3 页起为业务化正文；含目录、业务能力图、业务流程图、用户旅程、业务实体关系图、四屏界面效果图；提交前请以这份 Word 为准 | 设计报告 |
| [01-选题与需求对照.md](01-选题与需求对照.md) | 题目与选题理由、与传统 10 题对比、四条基本要求逐条对照、三项评分标准策略、创新点、术语与边界声明；§8 二期、三期与四期增量（FR-22–FR-35） | 设计方案 |
| [02-设计报告.md](02-设计报告.md) | 前期 Markdown 设计报告基线（历史版本），保留作演进对照；当前提交以 08 与 Word 成品为准 | 设计报告 |
| [03-AI模块设计.md](03-AI模块设计.md) | AI-1 场景生成与 AI-2 诊断助手的提示词全文、JSON Schema、解析/校验规则、失败回退、隐私与密钥 | 设计方案 / 成果 |
| [04-答辩演示脚本.md](04-答辩演示脚本.md) | 5 分钟现场演示时间线 + 四期加演（GPX 导入→倍速→收藏分组→聊天长按/群信息→版本发布→更新弹窗→adb-cli）、逐屏脚本、12 个高频问答 | 成果验收 |
| [05-测试用例与验收清单.md](05-测试用例与验收清单.md) | 手工测试用例表（结果列留「待填」）、验收 checklist、验收标准映射；二期 32 条 `TC-2-*` + 三期 30 条 `TC-3-*` + 四期 30 条 `TC-4-*`，合计 148 条 | 成果验收 |
| [06-账户与服务器设计.md](06-账户与服务器设计.md) | **线上版**：`https://mobile.uhbijn.icu` → caddy 443 → 127.0.0.1:3440 → Python `server.py` → SQLite WAL 14 张业务表（users/sessions/login_logs/friendships/friend_requests/conversations/conversation_members/messages/feedback/app_releases/contact_remarks/registration_events/registration_blocks/app_settings）；四 Tab 导航、消息 Tab、管理入口、认证（Bearer/PBKDF2/session hash/30 天/限流）、blocked + block/unblock、版本更新与注册风控 | 设计方案 / 成果 |
| [07-开源借鉴与边界.md](07-开源借鉴与边界.md) | 三项目许可（gps-locator MIT / TUIKit MIT / FakeLocation 无源码）、逐项借鉴清单、未采用项（Xposed/LSPosed、抹 mock、虚拟基站）、ODbL 数据归属、NOTICE 路径 `docs/third-party/NOTICE.md` | 设计方案 |

## 二、四条基本要求对照（速查）

| # | 基本要求 | 本项目的回答 | 主要位置 |
| --- | --- | --- | --- |
| 1 | 界面设计（能实现 3 个以上界面交互） | 一期 5 个主要界面（`MainScreen`、`ScenarioListScreen`、`ScenarioEditorScreen`、`HistoryScreen`、`AiAssistantScreen`）；二期 ChatScreen / MeScreen / LoginScreen / RegisterScreen；**三期四 Tab** `AppTabShell`（AI 助手 / 模拟定位 / 聊天 / 我的）+ `ChatListScreen`、`ChatRoomScreen`、`FriendsScreen`、`AdminGateScreen`、`AdminDashboardScreen`；含导航、列表、表单、对话框、状态反馈 | 02 §4.2、§4.10–4.14；01 §8 |
| 2 | 能进行事件处理 | Compose 事件回调 + `StateFlow` 单向数据流：点击、文本输入、权限回调、生命周期 `onResume`、`BackHandler`、状态驱动的按钮门控；三期加 `onTabSelected`/`navigateTo`、社交轮询、adminLogin/adminSetBlocked、AI 全功能动作 | 02 §4.3、§4.11–4.14；01 §8 |
| 3 | 能进行数据库操作 | 本地 Room v5 五张表（`favorite_locations`、`scenarios`、`run_records`、`chat_conversations`、`chat_messages`，含 `MIGRATION_1_2`…`MIGRATION_4_5`）；**线上服务器 SQLite 14 张业务表**；消息 Tab 不写本地 Room | 08 §3.4；06 §5 |
| 4 | 论文页面达到 20 页以上 | 最终 Word 成品 **92 页**（含学校模板前置页、正文、参考文献与附录；正文汉字约 20,000），满足 20 页以上要求 | 08 与 Word 成品 |

## 三、三项评分标准对应策略

| 评分项 | 分值 | 我们的准备 | 查看 |
| --- | ---: | --- | --- |
| 成果验收 | 6 | 已发布 v0.2.4 APK（versionCode 14）；四 Tab + 聊天 / 管理入口 / AI 全功能控制现场演示；本机实跑全模块 **756 个 JUnit 测试**（0 失败）；verify、lint PASS；验收 checklist；设备证据 | 04、05 |
| 设计方案 | 6 | 系统架构图、模块依赖图、数据库 ER 图（本地 Room + 线上 SQLite）、会话状态机图、页面导航图、AI 数据流/时序图 | 02 第 3 章、03、06 |
| 设计报告 | 8 | 结构完整：摘要 + 关键词 + 目录 + 6 章 + 10+ 条参考文献 + 附录 + 致谢，≥ 20 页 | 02 |

## 四、字数与页面

- 当前最终报告源文 `08-期末设计报告-小位-v0.2.4.md`：约 **19,949 个汉字**，含 8 幅图与 32 张表。
- Word 成品 `《移动应用程序开发》期末设计报告_小位_v0.2.4.docx` 与同名 `.pdf`：**92 页**（A4，含学校模板前置页、正文、参考文献与附录）。

## 五、阅读顺序建议

1. 先看本页与 `01-选题与需求对照.md`，了解题目如何对上课程的四条基本要求；
2. 再看 `08-期末设计报告-小位-v0.2.4.md` 与 Word 成品第 1–3 章，掌握背景与总体设计；
3. 需要复现时看 02 第 4 章与 `03-AI模块设计.md`；
4. 答辩前看 `04-答辩演示脚本.md`；验收时用 `05-测试用例与验收清单.md` 逐项打勾；
5. 当前版本（线上服务器 / 消息 Tab / 管理入口 / AI 全功能控制 / 文档附件）看 `06-账户与服务器设计.md` 与 `08-期末设计报告-小位-v0.2.4.md` §4.10–4.23。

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
