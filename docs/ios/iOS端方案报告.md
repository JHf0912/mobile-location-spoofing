# iOS 端移植可行性 / 方案报告

> 文档定位：课程答辩与工程决策用的 **iOS 端移植可行性/方案报告**。面向「能不能搬、怎么搬、要多久、有什么坑」。
> 写作日期：2026-12-22。范围：仅基于本仓库当前 Android 代码、`docs/course/02-设计报告.md`、`docs/course/06-账户与服务器设计.md`、`docs/course/07-开源借鉴与边界.md`、`docs/release/RELEASE.md` 与 `docs/third-party/NOTICE.md` 的可见事实；不修改任何代码、站点或服务器。
> 口径：凡带「**经验估算**」的数字都是工程估算（以人日计），不是实测；其余代码规模、测试数、API 参数来自仓库与现有文档。**当前没有 iOS 代码、没有 iOS 构建产物，也没有 iOS 真机验收结果。**

## 目录

- [1 执行摘要与结论](#1-执行摘要与结论)
- [2 现状盘点](#2-现状盘点)
  - [2.1 Android 侧模块与规模](#21-android-侧模块与规模)
  - [2.2 功能清单](#22-功能清单)
  - [2.3 技术栈与构建](#23-技术栈与构建)
  - [2.4 测试规模与质量口径](#24-测试规模与质量口径)
  - [2.5 后端 API 清单](#25-后端-api-清单)
- [3 核心可行性判断：iOS 能不能“模拟定位”](#3-核心可行性判断ios-能不能模拟定位)
- [4 可复用度分析](#4-可复用度分析)
- [5 技术方案建议与对比](#5-技术方案建议与对比)
- [6 落地路线图](#6-落地路线图)
- [7 上架与合规风险](#7-上架与合规风险)
- [8 代码改造建议（跨端）](#8-代码改造建议跨端)
- [9 成本与人力估算](#9-成本与人力估算)
- [10 风险登记表](#10-风险登记表)
- [11 附录](#11-附录)
- [12 答辩口径与延伸论证](#12-答辩口径与延伸论证)

---

## 1 执行摘要与结论

### 1.1 一句话结论

**Android 版的「系统级模拟定位」不能原样移植到 iOS；但账号、AI 对话、聊天社交、场景/收藏/历史、管理入口、版本更新协议、站点等非定位能力可以移植，iOS 端应重新定位为「真实定位记录 + 路线工作台 + 开发者 Xcode GPX 工作流」，而不是“iOS 模拟定位工具”。**

更具体地说：

1. **可以移植（技术可行、API 完全复用）**：昵称 + 密码注册登录、`user_code` 与好友搜索、AI 助手对话与 AI 全功能动作的 JSON 协议、AI 场景草稿、`chat_conversations`/`chat_messages` 本地 AI 聊天存储、场景/收藏/历史的数据模型、聊天/群（线上 `https://mobile.uhbijn.icu` 的社交 API）、管理入口（Basic 鉴权）、`/api/app/version` 的版本公告协议、官网页、GPX/KML 的格式约定与一部分纯算法（GeoMath、Route、`RouteMovementSource` 的纯逻辑等）。这些主要是“协议 + 数据 + 纯函数”，语言可以从 Kotlin 换到 Swift，但业务规则不用重新发明。
2. **不能移植（不要承诺）**：**iOS 没有 Android 的 `Settings.Secure.ALLOW_MOCK_LOCATION`、AppOps `android:mock_location` 授权与 `LocationManager` test provider / Google Fused `setMockMode`/`setMockLocation` 这一整套系统级 mock 机制。** `CoreLocation` 的 `CLLocationManager` 只做“读系统定位”，App 不能把自己算出来的坐标变成系统/其他 App 看到的定位。`Xcode` 的 `Simulate Location`、`.gpx` 位置模拟、`xcrun simctl location` 只属于 Xcode 调试/模拟器测试；TestFlight 与 App Store 发行的 App 不能在真机上伪造系统定位；越狱后的 Substrate/Frida 注入是违规且明确不做的边界。详见 §3。
3. **最大风险**：**核心卖点（“模拟定位”）在 iOS 的分发形态上不成立。** 若按 Android 的口径在 App Store 营销或实现，会被 2.5.1 公开 API / 2.3.1 隐藏功能等要求打回，也可能滑向“规避检测”的高风险叙事。第二大风险是 **工作量与范围**：Android `:app` 有 126 个 Kotlin 文件、约 20,704 行，UI 与 ViewModel 依赖 Android/Compose，iOS 基本要重写界面与状态层；第三个风险是**合规**（定位敏感权限、隐私清单、UGC 举报/屏蔽、地图审图、App 备案）。
4. **建议**：**若业务必须保留“系统级模拟定位” → iOS 做不了，给 No-Go，不做虚假承诺；若接受“真实定位记录/回放展示 + GPX 工作流 + 其余业务照搬” → 选方案 A（SwiftUI 原生，iOS 17+ / Swift 6 / SwiftData / MapKit），最快并最稳；方案 B（KML 共享逻辑）只适合长期双端维护、且只抽 `core:model`/`core:geo` 的纯函数子集，不把 79 个 Android UI 文件直接当 Compose Multiplatform 资产；方案 C Web/PWA 只做展示与轻量客服，不能作为原生定位能力。**

### 1.2 决策建议（Go / No-Go）

| 立场 | 条件 | 建议 |
| --- | --- | --- |
| 要“与 Android 同等的系统级模拟定位” | 要求 App Store / TestFlight 用户装完就能伪造系统定位 | **No-Go**：iOS 不提供这种公开 API，不能做 |
| 接受“定位试验记录器 + 路线规划 + GPX 导出给 Xcode/模拟器” | 面向开发者/测试者、可接受非系统级 | **Go，方案 A**：阶段 1 账号+AI 聊天先行，阶段 2 做真实定位与 GPX |
| 只想要一个能扫码打开、讲清楚项目的展示页 | 无原生需求 | 方案 C 的 PWA/官网足够；不要把它当定位工具 |

---

## 2 现状盘点

### 2.1 Android 侧模块与规模

以下行数为当前工作区源码统计（`*.kt`，包含注释/空行；以 `Get-ChildItem` + `Measure-Object -Line` 粗计）。这是“现状”而非目标。

| 模块 | 文件/行数 | 职责 | iOS 移植判断 |
| --- | --- | --- | --- |
| `:app` | 126 个 .kt，约 20,704 行 | Compose UI、`MainViewModel`、导航、AI/账号/聊天/管理入口/更新、Hilt 装配 | **基本重写**（UI/Android 生命周期） |
| `:core:model` | 3 个文件，186 行 | `GeoPoint`、`CoordType`、`Fix`、`SessionState` 等纯模型 | **可复用/可 KMP**（纯 Kotlin） |
| `:core:geo` | 9 个文件，1,179 行 | `GeoMath`、`Route`、`RouteMovementSource`、`RouteFileCodec`、`CoordinateTransformer`、`TravelSpeeds` | **部分可复用**（算法；XML 解析需重写） |
| `:core:location` | 16 个文件，2,151 行 | `MockSessionRunner`、`CompositeMockLocationEngine`、`LocationManagerMockEngine`、`FusedMockLocationEngine`、`ProviderLeaseStore`、前台服务相关 | **整体不可复用**（Android 专属 mock 机制） |
| `:core:data` | 17 个文件，515 行 | Room v5：5 张表 + DAO/Repository、`ScenarioCodec`、`ScenarioStopsCodec` | **模型/编码规则可照着重建**，Room→SwiftData/CoreData 重写 |

### 2.2 功能清单（以当前代码为准）

1. **四 Tab 根导航**：`AppTab { AI, LOCATION, CHAT, ME }`（AI 助手 / 模拟定位 / 聊天 / 我的），`AppTabShell` + `AppBottomNavBar`；`AppScreen` 9 个二级页：`HOME、SCENARIOS、HISTORY、AI、LOGIN、REGISTER、CHAT_ROOM、FRIENDS、ADMIN`。
2. **AI 助手与豆包式输入区**：`ChatScreen` 的 AI 对话；`ChatIntentRouter` 区分普通问答 / 场景生成；AI 全功能控制 `AppAiAction` 29 个（`AiActionParser`、`AiActionValidator`、`AiActionCatalog`、`AiActionConfirmation` 确认流、`LocalAiCommandParser`、`AiActionExecutor`）。输入区 `ChatComposer` 是“豆包式”：文字/按住说话（`SpeechRecognizer` 的 `VoiceInputController`）/拍照/相册/文件附件；`ChatAttachment` 枚举 IMAGE/FILE，`ChatAttachmentCodec` 存 `chat_messages.attachments_json`（Room v5 `MIGRATION_4_5`），图片走 OpenAI 兼容 `image_url` data URL 多模态。无 LLM Key 时 `LocalAiCommandParser` + `OfflineScenarioParser` 兜底。
3. **模拟定位（Android 核心）**：`LocationManager` test provider 的 `LocationManagerMockEngine`（`gps`/`network`）与 Google Fused `FusedLocationProviderClient` 的 `FusedMockLocationEngine`（`setMockMode`/`setMockLocation`）双通道；`MockSessionRunner` 状态机 `Idle/Starting/Running/Degraded/Stopping/Error`；前台服务 `MockLocationService`、`MockStatusStore`、`ProviderLeaseStore`。支持**单点（STATIC）**、**路线（ROUTE）**、四档 `TravelSpeeds`、三种 `EndBehavior`、倍速 `speedMultiplier`(1.0–5.0)、每点停留 `dwellSeconds`、路线摘要 `RouteSummary`、示例路线。
4. **路线文件与导出**：`RouteFileCodec` 解析 GPX 1.1（`trk/trkpt`→`rte/rtept`→`wpt`）与 KML 2.2（`LineString`/`Point`），`exportGpx`/`exportKml`，`MAX_POINTS=500`，`RouteFileException`，XML 反 XXE。
5. **地点搜索**：高德 Android SDK 的 POI 搜索（`PlaceSearch` 结果含 name/address/district/city/GCJ02 坐标）优先，`RegionDirectory` 离线城市/区县数据（`app/src/main/assets/regions/**`，ODbL 1.0）做无网回退；`MainScreen` 的 `RegionSearchDialog`（250ms 防抖）。
6. **收藏 / 场景 / 历史**：`FavoriteLocationEntity` 有 `group_name`；收藏分组 chip、搜索；`scenarios` 有 `speed_multiplier`、`stops_json`；`run_records`；Room 版本 **v5**，五张表（`favorite_locations`、`scenarios`、`run_records`、`chat_conversations`、`chat_messages`），`MIGRATION_1_2/2_3/3_4/4_5`、schema `1.json`…`5.json`。
7. **账号与 `user_code`**：`AuthApi`（`/api/register`、`/api/login`、`/api/me`、`/api/logout`、`/api/health`）；`AuthSessionStore` 用 SharedPreferences `auth_session` 存 token/user，**不存密码**；`AuthUser(id,nickname,userCode)`。`user_code` 是用户可自选（3–20 位 `[A-Za-z0-9_]`、不能是 `u%06d` 保留格式）或系统生成 `u000001` 的公开友好 ID；搜索可按昵称 / `user_code` / 数字 id（`/api/users/search?q=`）。
8. **聊天 / 群（线上）**：`social/SocialApi`（`listConversations`、`listMessages`、`sendMessage`、`createDm`、`createGroup`、`addMember`、`listMembers`、`leaveConversation`、`searchUsers`、`listFriendRequests`、`sendFriendRequest`、`acceptFriendRequest`、`listFriends`）；`ChatListScreen` 15s 轮询、`ChatRoomScreen` 5s 增量轮询；未读 `unread`、`last_read_id`；TUIKit 只借交互：发送失败重试、长按复制/引用/翻译、日期分隔、未读分割线、回到底部、连续消息合并、会话搜索/置顶/免打扰（`SocialPrefs` 本地）、群信息成员/角色/退群。**聊天 Tab 的会话/消息不写本地 Room，只在线上服务器**。
9. **管理入口**：`MeScreen`→`AdminGateScreen`（管理员密钥，Basic `base64("admin:"+key)`，只在内存）→`AdminDashboardScreen`：总用户/在线/今日登录、用户列表、登录日志、block/unblock（`POST /admin/api/users/{id}/block|unblock`）；**版本管理**（读/发 `app_releases`）；`/admin/*` 由 Caddy Basic 保护。
10. **版本更新提醒（Android 已升级成 App 内下载安装版）**：`AppVersionInfo`（versionCode/versionName/downloadUrl/notes/mandatory/publishedAt）、`AppUpdateEvaluator`→`UpdateDecision.NONE/OPTIONAL/MANDATORY`、`AppUpdateStore`（`app_update` 记 `dismissed_version_code`）、`UpdateDialog`、`UpdateDownloader`（**仅 Android**：HTTPS-only、重定向同域、APK 包名/版本/签名校验、系统安装器与未知来源权限）。当前 app `versionCode=5`、`versionName=0.1.5`；`docs/release/RELEASE.md` 记录 0.1.3→0.1.5 已发布。**iOS 不能安装 APK，这段必须换 App Store/TestFlight。**
11. **adb-cli / 深链 / 分享**：`tools/adb-cli`（Node 24 零依赖，`devices`、`set-point`、`route --file`、`report`）；`DeepLinkParser` 的 `mobilespoofing://set`（`lat`, `lng`, `start=1`）与 `mobilespoofing://route`（`routeJson`/`points`）及 `ACTION_SEND text/plain`（`geo:lat,lng`、中文纬度经度、裸 `lat,lng`）；`MainActivity` singleTop + `PendingLocationAction` 三白名单动作。**这些是 Android 的 Intent 体系，iOS 要换 URL Scheme/Universal Links/Share Extension。**
12. **反向边界**：不 Root/Hook/改机、不隐藏 mock 标记、不做检测对抗、不做虚拟基站；这些也是 iOS 移植的不可逾越边界（`docs/course/07-开源借鉴与边界.md`、`docs/third-party/NOTICE.md`）。

### 2.3 技术栈与构建

- 语言/构建：Kotlin `2.3.10`，AGP `9.1.0`，Gradle Wrapper；`compileSdk 37` / `targetSdk 37` / `minSdk 26`。
- UI：Jetpack Compose（Compose BOM `2026.09.00`、Material3、Material icons core），无 Navigation Compose（`AppTab`/`AppScreen` 自管状态）；`MainViewModel` 2,860 行，`MainUiState` 用 `StateFlow`。
- 依赖注入：Hilt `2.60.1`（KSP `2.3.12`）；协程 `1.11.0`、Turbine、JUnit 4.13.2。
- 数据：Room `2.8.5`（KSP），`SpoofingDatabase` v5、导出 schema 5 份；本地聊天 + 收藏/场景/历史；`SharedPreferences` 存 `auth_session`、`app_update`、`social_prefs`。
- 定位：`play-services-location 21.4.0` + Android `LocationManager`；高德 `3dmap 10.0.600` + `search 9.5.0`（应用内地图/POI，先弹高德隐私同意）。
- 网络：自写 `HttpUrlConnection` + `org.json` 的 `HttpJson`（非 Retrofit/OkHttp），10s 超时；`BuildConfig.API_BASE_URL` 默认 `https://mobile.uhbijn.icu`。
- Android 当前权限（Manifest）：`ACCESS_COARSE_LOCATION`、`ACCESS_FINE_LOCATION`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_LOCATION`、`POST_NOTIFICATIONS`、`RECORD_AUDIO`、`INTERNET`、`WAKE_LOCK`、`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`、`REQUEST_INSTALL_PACKAGES` 等。`usesCleartextTraffic=false`、`usesCleartextTraffic` 被禁用（只 HTTPS）。
- 发布：`docs/release/RELEASE.md` 版本记录 0.1.3/0.1.4/0.1.5；流程是构建→门禁→用户同意→上传 APK 和写 `/admin/api/app-version`。iOS 需另起 Apple 证书/描述文件/TestFlight/App Store Connect 流程，不复用这套 APK 发布步骤。

### 2.4 测试规模与质量口径

- 当前本机实测：**`gradlew verify lint` PASS，全模块 680 个 JUnit 测试、0 失败**。`build/test-results` XML 汇总：`:app` 476、`:core:location` 82、`:core:geo` 107、`:core:data` 15（476+82+107+15=680）。
- 自动化层级：JVM 单测占绝大多数（纯 JVM 边界：`core:geo` / `core:model` 可无 Android 单测）；另有 `core/data/src/androidTest` 的 Room 仪器化测试 10 个（本地 Pixel_8 10/10，CI 不跑）与手工 `docs/course/05-测试用例与验收清单.md`（148 条，结果列待填）。**iOS 尚无任何测试；所有 iOS 的测试数都是经验估算。**
- 相关的质量约束：compose-aware 单测不可直接复用；`verify` 的 Android lint / detekt?（以项目当前 Gradle 任务为准）在 iOS 无对等物；改 iOS 要自建 SwiftLint/Swift Testing 或 XCTest、CI。对报告结论要沿用“已实测 vs 估算”的分开记账。

### 2.5 后端 API 清单

基址 `https://mobile.uhbijn.icu`。除说明外，Bearer token 走 `Authorization: Bearer <token>`；JSON 为 `{...}`；`OPTIONS` → 204，CORS `*`；错误体统一 `{"error":"…"}`。**所有字段以 `server.py` 当前实现为准；完整路由全集见附录 A。** 以下为要点表（不只“6 个接口”，现状是约 30 条路由/静态资源）。

| 方法 | 路径 | 鉴权 | 说明 | 请求体 / 查询 | 响应要点 |
| --- | --- | --- | --- | --- | --- |
| GET | `/health` | 公开 | 健康检查 | — | `{"ok":true,"ts":<秒>}` |
| POST | `/api/register` | 公开 | 注册（可自选 user_code） | `{"nickname","pass","userCode"可选}`；昵称 1-30，密码≥6；`userCode` 3-20 `[A-Za-z0-9_]`，不能为 `u\d{6}` 保留格式 | 200 `{"token","user":{"id","nickname","user_code"}}`；409 昵称/ID 占用；400 校验 |
| POST | `/api/login` | 公开 | 登录；同 IP 每分钟 10 次 | `{"nickname","pass"}` | 200 同上；401 昵称或密码错误；403 账号已被禁用；429 |
| POST | `/api/logout` | Bearer | 删除当前 session | — | `{"ok":true}` |
| GET | `/api/me` | Bearer | 当前用户 | — | `{"user":{"session_id","user_id","nickname","user_code"}}` |
| GET | `/api/users/search?q=` | Bearer | 搜用户：昵称/user_code/数字 id，排除自己，≤20 | q 必填 | `{"users":[{"id","nickname","user_code"}]}` |
| GET | `/api/friends` | Bearer | 好友列表 | — | `{"friends":[{"id","nickname","user_code"}]}` |
| GET | `/api/friends/requests` | Bearer | 待我处理的好友申请 | — | `{"requests":[{"id","from_id","from_nickname","from_user_code","user_code","created_at"}]}` |
| POST | `/api/friends/request` | Bearer | 发好友申请 | `{"nickname"}` | `{"ok":true}`；404 用户不存在；409 已是好友/已申请 |
| POST | `/api/friends/accept` | Bearer | 接受申请（事务） | `{"request_id"}` | `{"ok":true}`；404 申请不存在或已处理 |
| GET | `/api/conversations` | Bearer | 会话列表（按最后活动倒序） | — | `{"conversations":[{id,type,name,owner_id,last_read_id,last_content,last_at,unread}]}`；dm 的 name=对方昵称 |
| POST | `/api/conversations` | Bearer | 建单聊（需好友）/群聊 | dm:`{"type":"dm","nickname"}`；group:`{"type":"group","name","members":["昵称"]}` | `{"conversation_id","type"}`；dm 按 `dm_key` 去重；400/403 |
| GET | `/api/conversations/{id}/messages?after=&limit=` | Bearer | 拉消息（须成员；会推进 `last_read_id`） | after 默认 0；limit 默认50 上限200 | `{"messages":[{id,sender_id,sender_nickname,kind,content,created_at}]}` |
| POST | `/api/conversations/{id}/messages` | Bearer | 发消息（须成员） | `{"content","kind"?}`，content 1–5000，kind text/image/system | `{"id"}`；400 内容不能为空/过长；403 |
| GET | `/api/conversations/{id}/members` | Bearer | 群成员与角色，按 owner→admin→member | — | `{"conversation_id":id,"members":[{id,nickname,user_code,role}]}`；404/403 |
| POST | `/api/conversations/{id}/members` | Bearer | 拉成员（仅 owner/admin） | `{"nickname"}` | `{"ok":true}`；403 只有群主/管理员能拉人；404 |
| POST | `/api/conversations/{id}/leave` | Bearer | 退群；owner 退群自动把最早加入的剩余成员升为 owner | — | `{"ok":true}`；404/403 |
| GET | `/api/app/version` | 公开 | Android 的最新版本公告（端无关字段） | — | `{"latest":{"versionCode","versionName","downloadUrl","notes","mandatory","publishedAt"}}或 null`；`publishedAt=created_at*1000` |
| GET | `/download/app.apk` | 公开 | 下载 Android APK（`releases/app.apk`） | — | `application/vnd.android.package-archive`；404 `安装包不存在` |
| GET | `/`、`/download` | 公开 | 官网首页 / Android 下载页（静态 HTML） | — | `text/html`（当前站点面向 Android） |
| GET | `/assets/*`、`/favicon.ico` | 公开 | 站点静态资源（路径限 `/assets/`） | — | 静态文件 |
| GET | `/admin` | Caddy Basic | 管理后台 HTML（每 5s 刷新） | — | HTML |
| GET | `/admin/api/stats` | Caddy Basic | 总用户/在线/今日登录/用户列表(含 blocked)/登录日志(近100) | — | `{"server_time","total_users","online_users","logins_today","users":[…],"logins":[…]}` |
| POST | `/admin/api/users/{id}/block` | Caddy Basic | 封禁：blocked=1 并删除该用户 sessions | — | `{"ok":true}`；404；之后该用户登录 403 `账号已被禁用` |
| POST | `/admin/api/users/{id}/unblock` | Caddy Basic | 解封 blocked=0 | — | `{"ok":true}` |
| GET | `/admin/api/app-version` | Caddy Basic | 版本历史 50 条 + latest | — | `{"latest":… 或 null,"history":[…]}` |
| POST | `/admin/api/app-version` | Caddy Basic | 发布/更新版本（同 version_code 覆盖） | `{"versionCode"正整数,"versionName"≤64,"downloadUrl"http(s)或 `/` 开头,"notes"≤2000,"mandatory"bool}` | `{"ok":true}`；400 校验错误 |

请求/响应缩写说明：`conversation` 的 `last_content` 可空、`last_at` 可空、`unread` 是 `id>last_read_id 且 sender<>我` 的计数；会话 `type` 只有 `dm`/`group`；消息 `kind` 只有 `text`/`image`/`system`（服务器不存文件；图片只存文本 content）；`/api/users/search` 的 q 会同时按昵称/`user_code`/id 匹配；`/api/friends/request`、`/api/conversations`（dm/group 的 nickname/members）仍只收 `nickname`，不接受 user_code（要先用搜索把 user_code 换成昵称）——移植时别假设它们收 user_code。**上述所有 API 对 iOS 是平台无关的 HTTP/JSON，可直接复用。**

---

## 3 核心可行性判断：iOS 能不能“模拟定位”

### 3.1 Android 版靠的是什么

Android 的“模拟定位”不是普通 App 写一个变量就能做到，而是利用 Android 为开发者留的**系统级调试机制**：

- **① `LocationManager` test providers**：`LocationManagerMockEngine` 走 `LocationManager` 的 test provider 通道（`gps` / `network`），把坐标以“mock provider”身份注入；这类 provider 只有被用户在开发者选项里选为「模拟位置信息应用」、且持有 `AppOpsManager.OPSTR_MOCK_LOCATION` 的应用才能使用；`MockPermissionChecker` 用 `unsafeCheckOpNoThrow(OPSTR_MOCK_LOCATION, …)` 判权限。
- **② Google Fused Location Provider 的 mock**：`FusedMockLocationEngine` 调 `FusedLocationProviderClient.setMockMode(true)` 与 `setMockLocation(Location)`，补齐只走 GMS Fused 客户端的 App（例如某些地图）也能收到 mock 坐标。
- **③ 前台服务 + 状态机**：`MockLocationService`（`foregroundServiceType="location"`）保持进程与 1Hz 注入，`MockSessionRunner` 出 `Idle→Starting→Running→Degraded→Stopping→Error`，`ProviderLeaseStore` 管理 provider 租约。
- **④ 系统标记**：Android 的定位结果会带 `Location.isMock()` / `gps provider [mock]`。项目**不隐藏**这个标记（`docs/course/07` 的边界），也不做检测对抗。

**这四个条件都是 Android 平台机制；iOS 的 CoreLocation 没有“设置测试 provider / 切 mock mode / 让系统相信坐标来自 GPS”的公开接口。**

### 3.2 iOS 的 CoreLocation 事实

iOS `CLLocationManager` 的 `location`、`startUpdatingLocation()`、`startMonitoringSignificantLocationChanges()` 以及 `CLLocationUpdate.liveUpdates()`（iOS 17+）读到的都是系统定位源（GPS、Wi‑Fi、蜂窝、蓝牙）的结果；**App 只能选择开始/停止/精度/活动类型，不能把自造的坐标“塞进”系统定位**。iOS 没有 `LocationManager.addTestProvider` 的等价物，没有 `setMockLocation`，也没有开发者选项里的「模拟位置信息应用」或 `ALLOW_MOCK_LOCATION` 全局开关。`MapKit` 显示的“用户位置”同样来自 CoreLocation；把 `MKMapView` 的 `userLocation` 改成自定义坐标不是系统定位，也骗不过别的 App 的 `CLLocationManager`。

因此，**给 App Store 用户的 iOS 版无法“在系统层面模拟定位”**——这不是“懒得做”或“未发现 API”，是平台能力不存在。对外文档、App 描述与答辩必须如实写，不能把 Android 的承诺照抄到 iOS。

### 3.3 唯一能用的位置模拟：Xcode 开发工具链（仅开发/测试）

| 场景 | 做法 | 适用范围 / 结论 |
| --- | --- | --- |
| Xcode 运行（模拟器或连接调试的真机） | Xcode 的 Run Scheme / Options 里选 Location，或 Debug → Simulate Location；加载 `.gpx` 文件（GPX 1.1 的 `<wpt>`/`<trkpt>`）作为位置/移动轨迹 | **仅开发调试**；属于 Xcode 调试器注入，不是 App 自己获取的能力 |
| iOS Simulator 命令行 | `xcrun simctl location <UDID> set <lat>,<lon>` / `clear` / `start --speed ... --interval ... <lat,lon>`；外部可用 npm 的 `simctl` 包装调用同样命令 | **仅模拟器**；对真机无效 |
| 自动化测试 | `XCUITest`/Xcode Test Plan 可设置 simulate location（测试运行时的模拟位置）；`simctl` 也可在 CI 模拟器用 | 测试专用，不是产品功能 |
| 测试版本（TestFlight） | TestFlight 是分发型签名，不能附加 Xcode 调试注入；不能设系统定位 | **不能模拟系统定位** |
| App Store 发行版 | 无私有 API 无注入；不可能 | **不能模拟系统定位** |
| 越狱设备 + Substrate/Frida 等注入 | 可改 SpringBoard/locationd 等进程 | **明确不做**，见 §3.4 |

> 说明：Xcode 的 Simulate Location 会作用于**被调试 App 所在的运行环境**（模拟器或通过 Xcode 启动的连接设备），不是系统级永久改写；拔出调试、重置后即失效，不能交付最终用户。Xcode 调试会话还可使用 **LLDB 的 `process` 子命令**（如 `process status`、`process interrupt`）查看/控制被调试进程；定位模拟本身的入口仍是 Xcode 的 Location Simulation / `.gpx` 文件。社区 npm 的 **`npx simctl`** 可以脚本化调用 `xcrun simctl location ...`，但同样只对模拟器生效。苹果官方参考见附录 C 的 “Simulating location in tests”、Xcode Help 的 Location Simulation 与 `xcrun simctl location` 手册。

### 3.4 越狱 / Jailbreak 注入与边界

越狱设备上用 Substrate/Frida/私有的定位守护进程注入，理论上可以改 SpringBoard/locationd 或 CoreLocation 返回值；但：

- 违反 **App Store Review Guidelines 2.5.1**（只能使用公共 API、不得使用私有 API；2.3.1 禁止隐藏功能）；用这类手段实现的 App 不能上架，也会被开发者协议视为违约；
- 需要越狱/企业证书/动态库注入，**Android 版已经明令不做的边界（Root、Hook、改机、隐藏 mock 标记）在 iOS 同样不做**；
- 安全与法律风险（篡改系统、绕过风控、作弊）远大于课程/工具价值。

**结论：越狱注入不纳入 iOS 方案的讨论范围，永不实现。**

### 3.5 三句话给答辩评委

1. 「Android 能模拟定位，是因为 Android 的开发者选项与 `LocationManager` test provider/Google Fused mock 机制允许；iOS 的 CoreLocation 没有对等的公开 API。」
2. 「Xcode 的 GPX / Simulate Location / `simctl location` 只服务于开发/测试，TestFlight 或 App Store 的应用无法在真机上改系统定位。」
3. 「所以 iOS 版只能做**真实定位记录 + 轨迹/路线工作台 + 给 Xcode 的 GPX 工作流**，或由开发者用 Xcode 自己设点；iOS 端的产品名、描述、宣传绝不能写“系统模拟定位”。」

### 3.6 iOS 端的替代产品形态（建议）

- **A. 真实定位记录器（iOS 合规主线）**：用户授权 CoreLocation（When In Use，需要后台才请求 Always）。用 `CLLocationManager`（或 iOS17 `CLLocationUpdate.liveUpdates(for:)`）读**真实**坐标，记录时间戳、纬度、经度、水平/垂直精度、速度、方向；在地图（MapKit）显示轨迹；把轨迹保存成“本地运行记录”；导出 GPX 1.1 供 Xcode/其他工具使用。它记录真实定位，不伪造，**不能说成模拟定位**。
- **B. 开发者 Xcode GPX 工作流（不面向普通用户）**：在 iOS 里设计「路线编辑器 → 导出 GPX（含 `<wpt>` 或 `<trkpt>`）」，README/帮助里教开发者在 Xcode 的 Scheme/Simulator 用 GPX 设置调试位置；另提供 `xcrun simctl location ...` 的 code snippet。它的作用是**帮开发者把测试位置送进 Xcode 调试环境**，不是 App 自己的“系统模拟”。
- **C. 「路线回放」只在 App 内演示**：App 内自己的地图可以用计时器放一个虚拟标记看路线、看预计到达时间，但必须标注「仅应用内示意，不改系统定位」；不得把 `MKMapView.userLocation` 或 `CLLocationManager.location` 冒充为已改。
- **D. 不做**：越狱注入、私有 API、冒充系统 provider、反检测。

---

## 4 可复用度分析

### 4.1 可直接复用（协议、数据与纯算法）

| 资产 | 当前所在 | 可复用内容 | 复用度 / 注意 |
| --- | --- | --- | --- |
| 后端 HTTP API | `server.py`；`docs/course/06` §6 | 所有 `/api/*`、`/admin/*`、`/api/app/version` 路径与 JSON 语义；Bearer token/PBKDF2/30 天；SSE 无，轮询即可 | **高**：iOS `URLSession` 直接用；不改服务端即可联调 |
| 账号模型/校验 | `account/AuthRepository`、`AuthSessionStore`、`AccountValidation` | 昵称 1-30、密码≥6、user_code 3-20 `[A-Za-z0-9_]`、`u%06d` 保留；错误文案/HTTP 语义 | **高**（逻辑照文档重写 Swift） |
| AI prompt / JSON 协议 | `ai/` 17 文件（1,973 行）、`ui/chat` 12 文件，`ChatPrompt`、`AiActionCatalog`、`AiActionParser`、`AiActionValidator`、`ChatIntentRouter`、`ChatDraftCodec` | 29 个 `AppAiAction` 的 name/args/schema；`{"reply","actions"}`；`json_object`；`response_format`；`image_url` 多模态（data URL）；LLM 默认 `deepseek-chat`、`/v1/chat/completions` | **高**：协议与文案可逐字移植；`org.json` 的解析要换 Swift Codable |
| 场景 JSON | `ScenarioCodec`、`ScenarioStopsCodec` | `[[lat,lng],…]` WGS84；`stops_json` JSON 数组；`ScenarioEntity` 字段 | **高**：数据格式直接兼容；Swift 重写 100 行左右 |
| GPX/KML 规则 | `RouteFileCodec` | GPX：`trk/trkpt`→`rte/rtept`→`wpt` 优先；KML：首个 Placemark、LineString/Point；`MAX_POINTS=500`，WGS84，XXE 防护，`exportGpx` | **中高**：规则可移植；Kotlin 用 `javax.xml.parsers`/org.w3c.dom，Swift 需 `XMLParser`/Foundation 重写（底层解析非纯 Kotlin） |
| 纯几何/路线模型 | `core:geo`: `GeoMath`、`Route`、`RouteMovementSource`、`MovementSpec`、`TravelSpeeds`、`CoordinateTransformer` | 大圆距离/方位、路线分段、速度倍率、dwell 时间表、WGS84↔GCJ02、`EndBehavior` | **中高**：纯算法；KMP 的 `commonMain` 可承载（若有） |
| 版本更新协议 | `AppVersionInfo`、`AppVersionJson`、`AppUpdateEvaluator` | `latest` 的 6 字段、`versionCode` 比较、`mandatory` 语义、`publishedAt` | **中**：协议可复用；**App 内下载/安装不可复用**（iOS 走 App Store/TestFlight） |
| 官网与下载页 | 线上 `/`、`/download`；`docs` assets | HTML/CSS 可作为 iOS 宣传页/隐私政策入口；站点可改 UA 分平台 | **高**：纯静态；需补 iOS 分派/无 APK 提示 |
| 文档与合规资产 | `docs/course`、`docs/third-party/NOTICE.md` | 设计解释、许可、ODbL 数据归属、边界声明可改写为 iOS 版 | **高**：文案直接可用 |

### 4.2 必须重写 / 不能复用

- **全部 UI**：79 个 `ui/*.kt` 文件、15,653 行 Compose；Android `MainViewModel` 2,860 行、`MainUiState`/`AppTab`/`AppScreen` 的状态和事件都依赖 Compose/SavedState/Android Context。iOS 应照功能语义用 SwiftUI `@Observable`/`NavigationStack`/`TabView` 重新设计，不做代码级翻译。
- **Room → SwiftData/CoreData**：5 张表（`favorite_locations`、`scenarios`、`run_records`、`chat_conversations`、`chat_messages`）的字段要映射为 SwiftData `@Model`；`MIGRATION_1_2 → …→4_5` 的 SQLite DDL 不能照搬，SwiftData/ Core Data 有自己的 `SchemaMigrationPlan`/模型版本。可沿用字段名/语义和 1→5 的版本经验。
- **`core:location` 2,151 行及 Mock 引擎全部不可用**：`LocationManagerMockEngine`、`FusedMockLocationEngine`、`MockSessionRunner`、`ProviderLeaseStore`、`MockLocationService` 都是 Android 专属；iOS 读真实定位用 CoreLocation。**没有 iOS mock engine 可写**（除 Xcode 调试）。
- **前台服务 → iOS 后台定位限制**：Android `ForegroundService` 可常驻 1Hz 注入；iOS 的 `UIBackgroundModes=location` + `allowsBackgroundLocationUpdates` 也受系统调度、电量、用户授权（Always）约束，无法保证任意 1Hz 持续，也不能在后台“伪造”。改成“记录真实轨迹”时也要告知后台限制与审核问询。
- **高德 Android SDK → AMap iOS SDK / MapKit**：`3dmap 10.0.600` + `search 9.5.0` 是 Android 包；iOS 用高德 iOS SDK 或 Apple MapKit（需单独授权/隐私提示）；坐标需考虑 GCJ-02/WGS84 边界（`CoordinateTransformer` 的规则可移植）。
- **更新流程**：`UpdateDownloader` 14,427 bytes 的 APK 下载/签名校验/`REQUEST_INSTALL_PACKAGES` 完全是 Android；iOS 只能跳出到 App Store 产品页（`SKStoreProductViewController`/`https://apps.apple.com/...`）或 TestFlight，不能用 `/download/app.apk` 的 `downloadUrl` 直接下载安装。
- **`ChatComposer` 的语音**：Android 用 `SpeechRecognizer`；iOS 换 `Speech`（`SFSpeechRecognizer`）或第三方（要隐私说明）；麦克风权限 `NSMicrophoneUsageDescription` + Speech 权限。相机/相册用小 `PHPickerViewController`/`PhotosPicker`；文件用 `UIDocumentPickerViewController`。
- **`Network`**：当前是 `HttpUrlConnection` + `org.json`，iOS 用 `URLSession.data(for:)` + `Codable`。要处理 HTTP 401 清缓存、超时 10s、non-200 的 `{"error":...}` 统一解析。

**复用度量化（经验估算）**：若按“功能等价且不可移植部分重写”估计，iOS 项目代码量约为 Android 的 65%–85%（主要是 Android 20.7k app 行 + core:location 2.1k 不直接复用），其中可复用的纯算法/协议占开发工时约 20%–30%。后端 100% 复用（0 新服务代码，可能有 API v2/字段适配工作）。

---

## 5 技术方案建议与对比

### 5.0 共同前提

- 建议基线 **iOS 17+ / Swift 6 / Xcode 16+**：iOS 17 才能稳定用 SwiftData、`@Observable`/Observation、`CLLocationUpdate.liveUpdates()` 等；iOS 16 也可做但需 Core Data 与更多兼容代码。若课程要求覆盖更老系统，可把 SwiftData 降级 Core Data。
- 推荐**纯 SwiftUI 原生**；共享层只通过后端 HTTP/JSON、文档化的协议和少量 KMP 纯函数，不共享 Android UI。
- iOS 端定位能力**必须重新命名**：如「定位试验记录器 / 路线工作台」，不叫「模拟定位」。所有商店文案、App 内提示都要一致。

### 5.1 方案 A：SwiftUI 原生（推荐）

**技术组成**：SwiftUI（NavigationStack + TabView 四 Tab：AI 助手 / 定位（记录） / 聊天 / 我的）；`@Observable` `AppModel` + `Swift Concurrency`（`Task`/`async-await`/`actors`）；`URLSession` 的 `APIClient`；`Keychain` 存 token；`SwiftData`（5 个 `@Model`）或 Core Data；`MapKit`（优先）或高德 iOS SDK（如要国内 POI/地址，需合规授权）；CoreLocation 只读真实定位；`SFSpeechRecognizer`/`AVAudioEngine`（语音）；`PhotosPicker`/`DocumentPicker`；`ShareLink`/Share Extension（分享地点）；`Universal Links`（`mobilespoofing://` 类似能力换 https 域名）或 Custom URL Scheme；`UserNotifications`；`Swift Testing`/XCTest。
**分层**：Features（Auth、AIChat、RouteStudio、ScenarioLibrary、Social、Admin、Update）→ Services（APIClient/Keychain/AI/LocationRecorder/GPX）→ Models（Codable DTO/`@Model`）→ Shared（纯函数：GeoMath、路线、停时）。
**关键映射**：
- `AppTab` 四 Tab → SwiftUI `TabView` 四项（AI 助手、定位记录、聊天、我的）；`AppScreen` 二级页用 `NavigationStack`；
- `MainViewModel` 的事件/状态 → `@MainActor @Observable final class AppModel`（或按 feature 拆 4–5 个）；`StateFlow` → `@Observable` 属性 / `AsyncStream`；
- `SharedPreferences auth_session` → Keychain（token）+ UserDefaults（user JSON；或全 Keychain）；`AppUpdateStore`/`SocialPrefs` → `UserDefaults`（带 suite）；
- `Room v5` → SwiftData `@Model` 名字与字段：`FavoriteLocation`、`Scenario`、`RunRecord`、`ChatConversation`、`ChatMessage`（`attachmentsJson` 用 `Data`/`Codable` 数组；swiftdata 关系可 `@Relationship(deleteRule:.cascade)`）。
- AI 请求：URLSession `POST https://api.deepseek.com/v1/chat/completions`（兼容 base），`Authorization: Bearer …`、`Content-Type: application/json`、`response_format: {"type":"json_object"}`；文本+图片时 content 数组的 `{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,..."}}`（Android 已验证）；本地解析 `AiActionParser` 规则（29 actions，整份计划原子；6 个需确认动作）。
- 版本提醒：`Bundle.main.infoDictionary["CFBundleShortVersionString"]` / `CFBundleVersion`；不要读 `downloadUrl` 直接装 APK；`/api/app/version` 的 Android 语义应加 `platform` 字段（§8）。
**WBS 与里程碑**（详见 §9 人日表）：M0 工程脚手架 1–2 周 → M1 账号 + AI 对话（文本）3–4 周 → M2 真实定位记录 + GPX 2–3 周 → M3 场景/收藏/历史 2–3 周 → M4 社交聊天 3–4 周 → M5 站点/更新/提审 2–3 周（单人估算，前后端可并行）。
**评价**：最直接、代码可读性最好、用 Apple 标准框架（MapKit/SwiftData/CoreLocation）审核风险最小；缺点是 Android 的 Kotlin 代码不能直接搬，需 1 个熟练 Swift 开发者全职 4–6 个月左右。**推荐。**

### 5.2 方案 B：Kotlin Multiplatform 复用 core:model/core:geo（+ 原生 SwiftUI 壳）

**可以抽进 KMP `commonMain` 的候选**（只列真正纯 Kotlin/无 Android 依赖的语义；须做移植性审计）：

- `core:model`：`GeoPoint`、`CoordType`、`Fix`、`SessionState` 等 186 行对象模型——纯 Kotlin，可 KMP 化（需加 `kotlinx.serialization` 或手写 `Codable` 桥）。
- `core:geo` 的 `GeoMath`、`Route`、`RouteMovementSource`、`MovementSpec`、`TravelSpeeds`、`StaticMovementSource`、`CoordinateTransformer`：大多为纯算法（1,179 行里大部分）；`RouteMovementSource` 的 `speedMultiplier`/dwell 时间表可原样。
- `RouteFileCodec` 的**规则**（GPX/KML 取舍、`MAX_POINTS=500`、WGS84）可共用；但实现用了 `javax.xml.parsers.DocumentBuilderFactory`/`org.w3c.dom`（JVM/Android 专属），**不能直接进 commonMain**，要写 expect/actual 用 Swift `XMLParser`（或选带许可的跨平台 XML 库，需重新做安全审核）。
- `ScenarioCodec`/`ScenarioStopsCodec` 用了 `org.json`（非 Kotlin 公共标准），要移植到 `kotlinx.serialization` 或重写；`AppUpdateEvaluator`（纯逻辑）可 KMP；`AppVersionJson` 同样依赖 org.json，解析层要换。
- `ChatIntentRouter`、`AiActionValidator`、`AiActionCatalog` 的枚举/规则类可以逐步搬；`AiActionParser` 依赖 `org.json`，要换。
- **不能** KMP：`core:location` 全部（Android `LocationManager`/GMS/AppOps/ForegroundService）、`:app` 的 79 个 Compose UI 与依赖 Android `Context` 的 `MainViewModel`。`core:data` Room DAO 也依赖 Room/Android，不能原样搬（只能搬编码函数）。

**落地形态**：
- B1（推荐若走 B）：KMP 仅做 `shared-core`（models+geo 纯算法）→ SwiftUI 原生壳。Kotlin/Native 导出 ObjC/Swift 头；注意 Kotlin `Long`→`Int64`、`List`→`NSArray`、`suspend`→Swift async 的互操作；构建链（Gradle + Xcode build phase）变复杂，二进制体积、调试成本上升。
- B2：Compose Multiplatform 写全部 UI + 原生 `expect/actual` 壳。可减少 UI 重写，但 Android 现有 Compose UI 把 Android 的 `Context`、`ActivityResultLauncher`、`SpeechRecognizer`、`MapView` 等与平台紧耦合；改为 CMP 等于重做 UI 适配，收益不大。**不推荐在本项目当前状态下押宝 B2。**
- **成本/收益（经验估算）**：KMP 初始工程/桥接/测试多 8–15 人日；能省的纯逻辑约 1.5–2.5k 行 / 10–20% 工时（最多约 15–25 人日）；总体 **B 不会比 A 快**，且在 iOS 17/Swift 6 的 diagnostics、Swift concurrency 与 Kotlin 协程桥接都可能踩坑。**若公司长期要双端同源（或 2–3 名 Kotlin 开发者）可选 B1；课程交付选 A。**
- **KMP 主要收益**：Geo 核心算法/坐标/路线/GPX 规则长期双端一致，减少“Android 算得对、iOS 算错”的漂移；坏处是要付出跨语言桥接、构建复杂、人才要求高的长期成本。

### 5.3 方案 C：Web 版 / PWA（简述）

- 使用响应式 Web：官网、`/download`、文档、账号/文字 AI 聊天可用（后端 API 已在 HTTPS）。成本低：**经验估算 10–20 人日**可做一个展示与轻量对话页。
- **根本不具备**系统定位模拟（浏览器无权限改系统定位）；`navigator.geolocation` 只能读真实定位且需 HTTPS/权限；无法后台持续，退后台会被节流/暂停；地图 SDK、推送、文件系统、分享、语音能力受限；国内 Web 还需 ICP 备案与隐私同意。
- 只能做“官网 + 账号/文字 AI 展示 + 引流”，不能作为 iOS 原生定位产品；若要做 PWA 的 AI 对话/账号，后端要做 CORS（服务器已有 `*`）和 token 存储（浏览器不安全，需要 httpOnly cookie/短期 token 等重设计）。**不推荐当主方案**；可与 A/B 并存，做官网与产品说明页。

### 5.4 方案对比表与推荐

| 维度 | A SwiftUI 原生 | B KMP 共享 core + SwiftUI 壳 | C Web/PWA |
| --- | --- | --- | --- |
| 首版周期（经验） | 4–6 个月（1 人） | 5–7 个月起（加 KMP 学习/桥接） | 2–4 周（只展示） |
| 系统级模拟定位 | 无（不存在 API） | 无 | 无 |
| 账号/AI/聊天 | 直接重写 UI，接同 API | 同 A，纯算法共享 | 可做部分（受浏览器） |
| 代码复用 | 协议/算法靠移植 | core 1.5–2.5k 行可共用 | 官网 HTML 可复用 |
| 体验/性能 | 最好、符合平台规范 | 好，但桥接/构建复杂 | 弱（无后台/原生能力） |
| 审核风险 | 最低（用公开框架） | 中（KMP 无碍，但复杂构建/第三方库需审计） | 需 ICP；功能弱容易被 4.2 |
| 长期维护 | 双代码库 | 一套 KMP + 双 UI | 一套 Web |

**推荐 A**；若团队已经有 Kotlin 经验、计划长期双端同源，可先用 A 交付 MVP，再把纯 `core:geo` 算法抽成 KMP 做 B1（不要先做 CMP）。

### 5.5 能不能复用「同一版 UI 前端」？

**不能直接复用当前的 Jetpack Compose UI。** 这不是“换个编译目标”的问题，而是 UI 代码本身就依赖 Android 运行时：

- 当前 `ui/` 有 **79 个 Kotlin 文件、约 15,653 行**，其中 `MainViewModel` 单文件约 2,860 行；界面用 Jetpack Compose（Android 专属编译器插件/运行时），不能在 iOS 上运行。
- Compose 界面与 Android 能力耦合：`Context`、Hilt、Room、`SharedPreferences`、`Intent`/FileProvider、`LocationManager` 前台服务、高德 Android SDK、`SpeechRecognizer` 等。这些要么在 iOS 没有等价物，要么必须改成 Swift/平台桥接。
- 若改成 **Compose Multiplatform（CMP）** 共享 UI，需要把 UI 移到 `commonMain`，再为上述能力写大量 `expect/actual`/Swift 桥接；现有工程不是按 KMP 分层的，**改造成本大概率高于直接用 SwiftUI 重写一版 UI**，且 iOS 上仍是 Skia 自绘，系统控件手感、键盘/无障碍/分享等要逐项补。
- 能复用的是**设计资产与协议**，不是 UI 源码：页面结构/间距/字阶/颜色（design tokens）、交互流程、文案、接口 JSON、AI prompt/动作协议、GPX/场景格式、业务规则。这些可以 1:1 对齐，做出“看起来同一套产品”的 iOS 版。

| 选择 | 能否复用现有 UI | 需要改代码吗 | 适用判断 |
| --- | --- | --- | --- |
| **A. SwiftUI 原生（推荐）** | 不能；只复用设计规范/流程 | 是，UI 与状态层重写 | 首发最快、体验最好；现有项目首选 |
| **B. KMP 共享逻辑 + SwiftUI UI** | 不能；UI 仍重写 | 是，抽 `core:model/core:geo` 约 1.5–2.5k 行为共享层 | 长期双端维护；首版多 3–5 周 |
| **C. Compose Multiplatform 共享 UI** | 理论上是唯一“同一份 UI 代码”路线，但当前 Ui 需重构 | 是，且要改架构 + 平台桥接 | 仅适合全新工程；本项目管理成本/风险不划算 |
| **D. Flutter / React Native** | 不能；要连 Android 一起重写 | 是，整套 App 换栈 | 不推荐，现成 Android 原生代码全部作废 |

**结论**：把“同一版 UI”理解为**视觉与交互一致**，而不是同一份 Compose 源码。iOS 用 SwiftUI 重写 UI，共用后端/AI 协议/场景格式；后续若确实要双端长期同源，再用 KMP 抽纯逻辑，而不是现在为了复用 UI 把整个 Android 工程改成 CMP。

---

## 6 落地路线图

> 以下按「合规版 iOS（无系统级模拟定位）」排；每阶段的人日为经验估算，验收标准写“可验收的状态”，不预写通过。

### Phase 0 后端服务端适配检查（约 3–5 人日）
- 核对 `https://mobile.uhbijn.icu` 的 TLS/证书、ATS（iOS 默认只允许 HTTPS；服务器已是 HTTPS）；`URLSession` 重新验证 `/health`、注册/登录、`/api/app/version`。
- 验证 CORS 仅对 Web 有影响（原生 `URLSession` 不要 CORS）；若做 WKWebView/PWA 需 CORS 头（现为 `*`，需限域）。
- API 版本约定：为 `/api/v2` 做准备（§8）；把 `user_code` 在 `/api/me`、search、friends/requests/members 的返回字段与 Android 版本统一（当前 iOS 要按 `user_code` 解析）；读 `docs/course/06` API 表并跑一遍契约测试。
- 确认管理员接口 `/admin/*` 的 Basic 由 Caddy 保护，iOS 只走 HTTPS；不把管理员密钥写进 app。
- **验收**：iOS 的 `APIClient`（`URLSession`）能完成 `health`→register→login→me`；`swift test` 契约用 mock server 跑 20 条；真机/模拟器能连线上。
- **风险**：线上服务不适合演练；→ 用测试账号、读-only查询，发布新版本须用户同意。

### Phase 1 账号 + AI 对话（最容易搬，约 3–4 周）
- 账号：SwiftUI 登录/注册（昵称、密码、可选 `user_code`），Keychain 存 token；`GET /api/me` 恢复；错误码 401/409/429 的文案；`user_code` 展示。
- AI：先把 `ChatScreen`（文字）与 `ChatPrompt`/`ChatIntentRouter` 的 `SCENARIO_REQUEST`/`CHAT` 搬到 Swift；本地 `SwiftData` `ChatConversation`/`ChatMessage`；同 `ChatPrompts`/JSON `/v1/chat/completions` `deepseek-chat`；无 Key 的 `chat_no_llm_reply` 与 `OfflineScenarioParser`/`LocalAiCommandParser`。
- 多模态：`PhotosPicker`/`DocumentPicker` 附件（`ChatAttachment` 10/20MB 限）、`SFSpeechRecognizer` 按住说话；`image_url` data URL（Android 已验证）；**先用文字 MVP**，后加多模态（风险最小）。
- **验收**：注册→login→me 恢复；普通问答、场景草稿、29 动作的 JSON 解析单测（先文字）；离线 key 路径；Swift Testing 覆盖 parser 的 29 个动作与非法输入整份拒；App 杀进程重开聊天还在。
- **风险**：API Key 不能放客户端二进制（用自有代理或在用户输入 key/Keychain）；语音/图片的权限文案与隐私合规。

### Phase 2 真实定位记录/回放 + GPX 导入导出（iOS 只做合法部分，约 4–6 周）
- 用 CoreLocation 请求 When In Use（需要后台才申请 Always）；用 `CLLocationManager`/`CLLocationUpdate.liveUpdates` 读真实坐标并记录（时间、lat/lng、altitude、accuracy、speed、course）；MapKit 画轨迹（可换高德 iOS SDK，需授权）
- 路线工作台：输入/地图选点、`RouteSummary` 距离/时间估算、`RouteMovementSource` 的倍速/停留模型（仅应用内展示）；GPX/KML 导入(preview only)、导出 GPX；示例路线。
- **明确 UI 名牌**：「本 iOS 版只记录真实定位与导出 GPX；系统级模拟定位需要 Android 或 Xcode 调试，不能在 iOS 发售版实现」；不调用任何私有 API；不写“模拟定位成功”。
- 「开发者 Xcode 工作流」文档页：如何把导出的 GPX 加入 Xcode scheme，`xcrun simctl location` 的样例；说明只在模拟器/调试。
- **验收**：真机（若用户允许）或模拟器读真实位置并落 `RunRecord`；导出 GPX 符合 GPX 1.1（`trkpt` 至少 2 点，<=500），再导入能还原；静态/路线、speed/dwell 等纯函数测试；不申请无关权限。
- **风险**：App Store 审核可能追问 location 用途；后台定位要说明并可能被拒；如果没有真机测试则写「待用户安排」，不假称通过。

### Phase 3 场景/收藏/历史（约 2–3 周）
- 5 张表的 SwiftData 模型与迁移（只从空库新装；若要旧 iOS 数据升级需 SchemaMigrationPlan）；场景编辑：名称、模式、倍速、到点停留、备注、保存；`ScenarioCodec`/`ScenarioStopsCodec` 字段兼容；收藏分组、搜索、地点搜索（MapKit Search/高德 iOS SDK/离线 `RegionDirectory` ODbL 数据）。
- **验收**：场景 CRUD + 摘要 + 导入导出；收藏 group_name 筛选；历史 run record 出现；Swift Testing 覆盖编码/decoding 和边界（WGS84、points 2–50）。
- **风险**：MapKit 中国区 POI/地址与系统语言差异；高德 iOS SDK 的隐私政策与授权。

### Phase 4 聊天社交（约 3–4 周）
- `SocialApi` 13 个方法 + 轮询（15s/5s）、未读、搜索置顶免打扰（UserDefaults）、长按菜单（复制/引用/翻译）、日期/未读分隔、群信息/退群、好友申请/群聊；`Attachments` 仅 AI 聊天本地，不用于社交消息（网络层无上传）。
- 合规：UGC 举报/屏蔽/联系方式/用户协议（当前 Android 文档未见举报入口，iOS 上线前要补）。可沿用服务端 `block` 不替代用户侧举报。
- **验收**：对线上 API 的手动冒烟（注册→搜用户→好友→DM→群→成员→退群）；离线错误/401 退登；轮询解绑；`Sendable`/主线程 UI 状态。
- **风险**：App Store 1.2 UGC 审核；高并发/轮询耗电；Mock 服务未配 CORS 无影响。

### Phase 5 站点/下载页 iOS 适配 + 分配/上架流程（约 2–3 周）
- 现有 `/` 与 `/download` 的 Android APK 页面加 `platform` 分派：iOS UA/入口到 App Store 产品页或 TestFlight 邀请；**不要给 iOS 用户 `/download/app.apk`**。
- `/api/app/version` 增 `platform` 或 `/api/v2` 的 `ios` 字段（当前只有 Android APK 的 versionCode/downloadUrl）；`app_releases` 需要加 `platform` 列/表（§8）或 separate feed——不改动现有 Android 字段。
- App Store Connect：bundle ID、签名证书/描述文件、隐私政策 URL、App Privacy 填表、Age Rating、出口合规（Encryption 声明）。
- **验收**：iOS 扫码到 App Store/TestFlight；版本公告显示正确；回滚/下架演练。
- **风险**：无 iOS 开发者账号/无 680 分门槛以外因素；牌照/备案周期。

---

## 7 上架与合规风险

### 7.1 Apple App Store Review Guidelines（重点条款）

| 风险 | 依据/说明 | 建议做法 |
| --- | --- | --- |
| 私有 API/越狱注入 | **2.5.1** 只能用公开 API、不得使用私有 API；**2.3.1** 不得含隐藏/未记录的功能；**2.5.2** App 应自包含，不得下载可执行代码/改变自身功能 | iOS 不接 mock 实现、不嵌动态代码；不写 Frida/越狱；不“热更新” UI |
| 虚假/误导性描述 | **2.3** Accurate Metadata：名称、描述、截图必须准确反映；不得宣称 iOS 能做系统模拟定位 | 产品名不要含“模拟定位”；写“定位记录/路线工作台”；明确只读真实定位 |
| 用户生成内容（聊天） | **1.2** UGC 应用要有过滤、举报、屏蔽、公开联系方式；聊天是 UGC + 私信 | 上线前必须加举报入口、屏蔽用户、EULA/隐私政策；完善内容治理；服务端已有 block 不等于用户举报 |
| 隐私/定位 | **5.1.1** 数据收集与权限：要最小化、目的明确；**5.1.2** 数据使用；位置是精确敏感信息 | 写 `NSLocationWhenInUseUsageDescription` / `NSLocationAlwaysAndWhenInUseUsageDescription`；先请求 When In Use；只在前台需要时请求；App Store Connect「App 隐私」逐项填；不得预授权；设置可撤回 |
| 隐私清单 | Apple `PrivacyInfo.xcprivacy`：声明数据收集/跟踪与 required-reason API（如 UserDefaults、文件时间戳等）；第三方 SDK（高德）也要隐私清单 | 为 App 和各 SDK 准备 `PrivacyInfo.xcprivacy`，与 App Privacy 答案一致；提供隐私政策 URL |
| 最低功能 | **4.2** 不能只是网页壳或堆内容 | 原生 SwiftUI + CoreLocation 实现有实际功能 |
| 动态更新 | 2.5.2/2.3 机制：不能 App 内下载安装 iOS 包；不能用企业证书外部分发 | 通过 App Store 更新；最多提示「有新版本，请前往 App Store」；TestFlight 仅内测 |
| 测试分发 | TestFlight 外测也要 Beta App Review；企业证只限内部员工，滥用会封号 | 走 TestFlight 正规邀请；不在公开链接散发企业包 |
| 账户删除 | 5.1.1(v)：支持账号创建则必须在 App 内可删除账号（如果 iOS 能注册） | 服务端需加删除接口/流程，或 iOS 不开注册？推荐补删除账号 API |
| 出口/加密 | 使用 HTTPS/系统加密要走年度 Cryptographic Export Compliance 填报 | App Store Connect 如实填写 |

### 7.2 中国区域

- **App 备案 / ICP**：在中国大陆 App Store 上架需按工信部要求完成 **App 备案**（在 App Store Connect 填备案号）；网站（`mobile.uhbijn.icu` 的 `/`、`/download`）需域名 **ICP 备案** 与公安备案（按实际运营主体）。无备案可能影响中国大陆上架/访问。
- **地图合规（重点）**：中国《测绘法》《地图管理条例》规定互联网地图服务需由有测绘资质的单位提供，使用审图号的合规地图；地图坐标采用 GCJ-02（火星坐标系）。iOS 若用 Apple MapKit（中国境内数据由高德提供）需遵循 Apple 的地图条款；若接高德 iOS SDK 需签高德开发者协议、使用其合规的 key、隐私合规（高德隐私政策弹窗，Android 已有 `AMapPrivacy`/`AMapConsent` 可参照）。离线 `app/src/main/assets/regions/**` 为 **ODbL 1.0** 数据（详见 §7.4 / 07 文档），**不是地图底图**，不能当底图；若展示行政区划/界线要按规定送审。`NOTICE` 中高德 SDK 不是开源、受其服务条款约束。
- **生成式 AI**：若在中国公开提供 AI 文本/图片生成，需评估《生成式人工智能服务管理暂行办法》等要求（内容安全、标识、备案/评估等），以法务/合规评估为准；不向未成年人；AI 输出要禁止违法内容与“检测对抗”建议（与 Android 同）。**不要照抄 Android 的“AI 全功能控制”描述成能绕过系统。**
- **个人信息保护法**：位置、精确位置、账号昵称、`user_code`、聊天内容都是个人信息；隐私政策要明确“不采集定位上传”（iOS 记录仅本地）与 AI 请求发往模型的隐私边界；如向境外发、需单独同意。中国境内部署服务器已经在中国境内；不要随便用境外分析 SDK。
- **网络数据**：`https://mobile.uhbijn.icu` 已 HTTPS（Android `usesCleartextTraffic=false`）；iOS 必须 ATS。若图片/附件 base64 很大要限流（Android `MAX_BYTES=20MB` 的规则可抄）。
- **数据归属**：`docs/third-party/NOTICE.md` 的三个项目 + ODbL 数据必须保留署名（iOS bundle 与设置页要有开源许可/隐私页）；gps-locator/TUIKit MIT 文本必须随包；ODbL 的 `LICENSE-ODbL.txt` 与数据 README 保留。`app/src/main/assets/regions` 的数据是 ODbL 1.0，不能移除 LICENSE；高德/MapKit 的条款另行遵守。

### 7.3 合规结论

iOS 的“定位”权限描述必须如实：**不宣称和 Android 同一的 mock 能力，只做真实定位记录与 GPX 调试辅助**。规避 App Store 审核的「面向上架才改一套说法、私下有一堆私有 API」的路线不可取；本项目已有 `docs/course/07` 的边界声明，iOS 延续同一红线。

---

## 8 代码改造建议（跨端）

1. **把协议/编解码抽成共享层（“共享核心”而不是共享 UI）**：
   - 新建独立 Gradle 模块（如 `shared-iOS-contract`）或 `shared-core`（KMP `commonMain`）放纯 Kotlin 的 `GeoPoint`/`CoordType`、`GeoMath`、`Route`、`RouteMovementSource`、`MovementSpec`、`TravelSpeeds`、`CoordinateTransformer`、`ScenarioCodec` 的纯算法等；避免把 Android `LocationManager`、Compose 依赖塞进去。
   - `RouteFileCodec` 的 GPX/KML **规则文档化**（不是仅代码）：GPX 优先级、KML 取首个 Placemark、`MAX_POINTS=500`、拒绝 DOCTYPE/外部实体、导出根命名空间；iOS 用 `XMLParser` 按同一规则实现，并写同样的边界测试（空文件、坏 XML、>500 点、1 点、WGS84 越界）。
   - `ScenarioCodec`/`ScenarioStopsCodec`/`ChatDraftCodec` 的 JSON 形状写成 JSON Schema（`waypoints_json` 的 `[[lat,lng]]`、`stops_json` 的 `[0.0,5.0,0.0]`；`status` enum）。
2. **后端加 `/api/v2` 版本化**：现在 `/api` 无版本号，字段演化易打架（user_code 就是新增字段）。建议 v2：
   - 同一路径返回稳定 DTO：`user {id,nickname,userCode,createdAt,blocked?}`、`conversation {id,type,name,lastMessage?,unread,lastReadId,ownerId}`；snake_case 保留旧的 `/api/v1` 兼容，iOS 用 `JSONDecoder.keyDecodingStrategy=.convertFromSnakeCase`。
   - 在 `app_releases` 增 `platform TEXT NOT NULL DEFAULT 'android'`（或新表 `app_releases_ios`）+ `/api/app/version?platform=ios` + `GET /api/app/version` 的 `ios` 节；现有 Android 字段不动。`downloadUrl` 换 App Store URL/TestFlight 邀请。iOS 不应解析 Android APK 的 `downloadUrl`。
   - API 文档：从 `server.py` 的路由自动生成 OpenAPI 3.1 YAML 放 `docs/api/openapi.yaml`；给 iOS/Android 共用。每个响应/错误 `{error}` 与 HTTP 码表（400/401/403/404/409/429/500）在文档。
3. **AI 动作 JSON 协议文档化**：把 `AiActionNames.ALL` 29 个名字、每个 args 的 schema/别名、`MAX_ACTIONS=32`、`MAX_TEXT_LENGTH=500`/`NAME 40`、`TABS/SCREENS/MODES/SPEEDS/END_BEHAVIORS`、6 个 `CONFIRMATION_REQUIRED` 写成 `docs/protocol/ai-actions.md` + JSON Schema，单独版本号；iOS 按同一 schema/Unit test，别在 Swift 里 unofficially 重写名字。
4. **版本更新协议字段对齐**：增加 `platform`、`storeUrl`、`minSupportedVersion`（可选）等；Android 的 `versionCode` int 和 iOS `CFBundleVersion` 不是同一序列（iOS build number 必须单调、但 App Store 的 version 是营销号）。`AppUpdateEvaluator` 的 `versionCode` 比较逻辑不能直接用于 iOS App Store 的 `CFBundleShortVersionString`；iOS 建议用 `CFBundleVersion` 整数或直接在 App Store 查最新版本（`lookup` API 也可，但需额外网络请求）。**不要复用 UpdateDownloader**。
5. **模型/字段命名对齐**：Kotlin DTO 为 camelCase（org.json 映射自 snake_case）；Swift `Codable` 建议 `keyDecodingStrategy=.convertFromSnakeCase` 同时处理 `user_code` → userCode；输出时如果后端仍 snakelike，明确 `CodingKeys`。把枚举值（`STATIC/ROUTE`、`WALKING/RUNNING/CYCLING/DRIVING`、`STOP/LOOP/PING_PONG`、`owner/admin/member`）集中到共享 schema生成工具/常量文件，避免双端拼错。
6. **把 UI 无关值/常量/资源抽文档**：`strings.xml` 的 200+ 名中有中文/英文；iOS 用 `Localizable.xcstrings`，文案与 Android 等价。`docs/course/02` §4 可作为界面 spec；不搬 Compose。
7. **安全**：`token` 从 SharedPreferences 到 Keychain；Android 的 `AuthSessionStore` 没存密码，iOS 同样不存；`AdminUiState.key` 仅内存；Deep Link 白名单动作只 3 个 (`SetPoint/SetRoute/SharedPoint`) 在 iOS `onOpenURL`/`Share Extension` 重实现，不接收任意操作命令。
8. **移动端不改服务端可复用**：所有 API 都 HTTPS（无明文）；iOS ATS 默认；管理员 API 继续 Caddy Basic；CORS不影响 URLSession。
9. **测试**：把 Android 的纯逻辑测试名（`GeoMathTest`/`RouteTest`/`RouteFileCodecTest`/`ScenarioCodec` test 等）迁移成 Swift `Testing` 参数化测试；跨端 shared-core 用 Kotlin 的同一测试在 JVM 与 Native 跑。iOS 端必须单列“从 Xcode 模拟位置可见、App Store 不能”的测试。

---

## 9 成本与人力估算

### 9.1 模块级 WBS（方案 A，经验估算）

> 说明：“Android 现状行数”为当前源码粗计，包含注释；只作规模比较。`iOS 估算人日`是本报告的经验估算，不是实测。包含开发+自测，不含需求返工/上线审核等待。

| 模块 | Android 现状行数 | iOS 估算人日 | 复用度 |
| --- | ---: | ---: | --- |
| 工程脚手架（Xcode 项目、Swift 6/SwiftUI、CI、签名、测试目标） | app 126 文件 / 20,704 行中约 3.4k 的顶层状态壳（`MainViewModel` 2,860 / `MainUiState` 110 / `MainScreen` 310 等） | 5–8 | 低 |
| 网络 + 账号 + `user_code` | account 383 + net 140 + ui/account 1,327 = 1,850 | 8–12 | **高**（API 100%） |
| AI 对话 + 豆包式输入 + AI 全功能 | ai 1,973 + ui/chat 4,305 = 6,278 | 20–28 | 高（prompt/JSON 可读；UI 重写） |
| 定位记录/地图/GPX 工作台（仅合规部分） | core:geo 1,179 + core:location 2,151 + ui/geo 952 | 20–28 | 中（算法可借；location 0） |
| 场景 / 收藏 / 历史 | core:data 515 + ui/scenario+geo+history 2,590 | 14–20 | 中（模型/编码可借） |
| 聊天 / 群 | social 326 + ui/social 1,468 = 1,794 | 20–28 | 中（API 100%，UI 重写） |
| 管理入口 + 版本管理 | admin 183 + ui/admin 710 = 893 | 5–8 | 中 |
| 版本更新提醒 + App Store 跳转 | update 515 + ui/update 662 = 1,177 | 4–6 | 中（协议可借，下载不可） |
| 深链 / Universal Link / Share Extension | `DeepLinkParser.kt` 206 行（仅 Android 侧） | 4–6 | 中 |
| 官网 / 下载页 iOS 适配 | 静态站点（不统计 Kotlin） | 2–4 | 高 |
| QA、隐私清单、App 审核与提审 | — | 15–20 | — |
| **合计** | **app 20,704 + core 4,031 = 24,735 行** | **120–170 人日** | — |

**粗算**：120–170 人日 = 6–8.5 人月（20 工作日/月）。还有 30%–50% 的管理/评审/偶然成本（不写入上表，经验估算）；做「只做 Phase 1 账号+文字 AI 对话」的校验型 MVP 约 25–40 人日。

### 9.2 两种节奏

| 节奏 | 排布 | 预计日历周期（经验估算） | 说明 |
| --- | --- | --- | --- |
| **1 人全职** | Phase 0→1→2→3→4→5 串行 | **约 6–8 个月**（120–170 人日 ÷ 20 工作日/月，另加评审/上架等待 1–2 月） | 最省沟通；单点依赖；排期要留 buffer |
| **2–3 人** | 1 名 iOS 主程（UI/状态/定位/AI）+ 1 名 iOS 工程师（社交/账号/管理）+ 0.5–1 名后端/测试；Phase 1 与 Phase 2 并行，Phase 3/4 并行，Phase 5 统一 | **约 3–4.5 个月**（关键路径约 60–90 人日 + 沟通） | 需要把模块边界写清（§8），iOS 代码库 2 人并行合并易冲突；请用同一套 SwiftData schema/APIClient |
| **2–3 人 + KMP 共享** | B1：1 人先组 KMP 共享 core；另 2 人 SwiftUI | **再加 3–5 周**，但后续双端长期省 15%–25% | 除非真的长期维护，否则不划算 |

**时间关键路径**：Phase 1 账号+AI → Phase 2 定位记录+GPX → Phase 4 社交 → Phase5 提审。Phase 3（场景/收藏/历史）可在 Phase2 后并行；UI设计/素材可先行。**上架前至少留 2–4 周审核/被拒返工**（经验，不是承诺）。

---

## 10 风险登记表

| 风险 | 概率 | 影响 | 缓解 |
| --- | ---: | ---: | --- |
| iOS 无法做系统级模拟定位 → 核心卖点消失 | **确定（事实）** | 高 | 重新定位为「真实定位记录 + 路线工作台 + Xcode GPX 工作流」；不要宣传为模拟器；答辩先说边界（§3） |
| App Store 因“定位伪造/私有 API”被拒 | 中（若误做则高） | 高 | 只用公开 API；不接越狱/私有 API；描述不夸大（2.5.1/2.3.1） |
| UGC 聊天缺举报/屏蔽被 1.2 拒 | 高（当前 Android 未见举报入口） | 中高 | iOS 上线前加举报、屏蔽、用户协议、联系方式；先过内部审核 |
| 隐私清单/权限文案不齐 → 拒审 | 中 | 中高 | `PrivacyInfo.xcprivacy`、`NSLocationWhenInUseUsageDescription`、App Privacy 一致；请求前解释；不默认 Always |
| 无 iOS 开发者/真机测试；没有复核数据 | 中高 | 中 | 先用 Simulator/Xcode；用户安排真机；结论写「待用户安排」，不编造通过 |
| 国内 App 备案/ICP/地图合规延误 | 中 | 高 | 提前做备案、使用有资质高德 iOS SDK/Apple 地图合规；保留审图号；隐私政策 |
| 工作量被低估（Android UI 20.7k 不能搬） | 高 | 中 | 按 §9 WBS 估；先做文字 AI MVP；不要一次性全包；每阶段验收 |
| KMP 桥接/构建复杂度 | 中（若选 B） | 中 | 只抽纯 core 1.5–2.5k 行；先 A 再考虑 B；不要 CMP 全量 UI |
| 更新下载流程错移植 | 中 | 中 | iOS 只跳 App Store；`/api/app/version` 加 platform/ios；不要使用 `/download/app.apk` |
| 旧 Android 数据/格式不兼容 | 中 | 中 | 只做新 iOS 安装；cloud 数据在服务端；本地 SwiftData 从空库；`user_code` 兼容旧空值（显示 numeric id） |
| App Store 5.1.1(v) 账号删除要求 | 中 | 中 | iOS 若开放注册→服务端提供账号删除 API/流程，或首版不开放新注册仅登录 |
| 语音/图片多模态隐私 | 中 | 中 | `NSMicrophoneUsageDescription`/Speech 授权；图片裁剪后上传；不存外部目录；隐私政策写明第三方模型 |
| 服务器/API 带宽、10s timeout、JSON 大图片 | 中 | 中 | 附件限 20MB（Android 现成规则）；iOS 压缩；超时重试；分页 |
| TestFlight 外部测试仍需审核 | 中 | 中 | 列明数据；准备 Beta App Review；不要企业证书外发 |

---

## 11 附录

### 附录 A　API 全量清单

**与 §2.5 表 2-5 是同一份，表 2-5 为无省略版。** 全部路由集合（来自 `server.py` 的 `do_GET`/`do_POST`）：

- 公开：`GET /health`；`POST /api/register`；`POST /api/login`；`GET /api/app/version`；`GET /download/app.apk`；`GET /`、`GET /download`；`GET /assets/*`；`GET /favicon.ico`。
- 需 Bearer：`POST /api/logout`；`GET /api/me`；`GET /api/users/search?q=`；`GET /api/friends`；`GET /api/friends/requests`；`POST /api/friends/request`；`POST /api/friends/accept`；`GET /api/conversations`；`POST /api/conversations`；`GET|POST /api/conversations/{id}/messages`；`GET|POST /api/conversations/{id}/members`；`POST /api/conversations/{id}/leave`。
- Caddy Basic：`GET /admin`；`GET /admin/api/stats`；`POST /admin/api/users/{id}/block`；`POST /admin/api/users/{id}/unblock`；`GET|POST /admin/api/app-version`。
- 其它：`OPTIONS` 任意 → 204；未知 → 404 `{"error":"not found"}`。**完整字段/请求/响应见 §2.5 表 2-5（方法/路径/鉴权/说明/请求体/响应）。**

### 附录 B　关键文件路径

| 资产 | 路径 |
| --- | --- |
| Android app 源码 | `app/src/main/java/com/snake/mobilespoofing/`（`ui/`、`ai/`、`update/`、`account/`、`social/`、`admin/`） |
| 领域/纯函数 | `core/model/src/main/kotlin/`（186 行）；`core/geo/src/main/kotlin/`（1,179 行） |
| Android 定位 | `core/location/src/main/kotlin/`（2,151 行）：`MockSessionRunner.kt`、`LocationManagerMockEngine.kt`、`FusedMockLocationEngine.kt`、`ProviderLeaseStore.kt`、`MockPermissionChecker.kt` |
| 数据层 | `core/data/src/main/kotlin/`（515 行）、`core/data/schemas/...SpoofingDatabase/{1..5}.json`；`SpoofingDatabase.kt`（v5，`MIGRATION_1_2/2_3/3_4/4_5`） |
| AI / 聊天 | `app/.../ai/`（17 个文件）、`app/.../ui/chat/`（12 个文件，`ChatComposer.kt`/`VoiceInput.kt`/`AttachmentStore.kt`） |
| 更新 | `app/.../update/UpdateDownloader.kt`、`AppUpdateEvaluator.kt`、`ui/update/UpdateDialog.kt`、`docs/release/RELEASE.md` |
| 站点 | 服务器静态 `index.html`/`download.html`（`/`、`/download`、`/assets/*`）、`docs/release/RELEASE.md` |
| 现有报告 | `docs/course/02-设计报告.md`（架构/ER/API）、`docs/course/06-账户与服务器设计.md`、`docs/course/07-开源借鉴与边界.md`、`docs/third-party/NOTICE.md` |
| 数据许可 | `app/src/main/assets/regions/README.md`、`LICENSE-ODbL.txt`（ODbL 1.0）；`docs/third-party/gps-locator-MIT.txt`、`TUIKit-MIT.txt` |

### 附录 C　参考（Apple 文档、App Store 指南、高德 iOS）

- Apple Developer Documentation — *Simulating location in tests*: <https://developer.apple.com/documentation/xcode/simulating-location-in-tests>
- Apple Developer Documentation — `CLLocationManager` / `CLLocationUpdate`（Core Location）：<https://developer.apple.com/documentation/corelocation>
- Xcode Help — *Simulate a location*（Scheme / Debug → Simulate Location、`.gpx`）；Xcode 的 `xcrun simctl location`（`set <lat>,<lon>`、`clear`、`start` 等）见 `xcrun simctl help location`（随 Xcode 安装的 man/help）
- Apple — *App Store Review Guidelines*: <https://developer.apple.com/app-store/review/guidelines/>（重点 2.5.1、2.3.1、2.3、4.2、1.2、5.1.1、5.1.2）
- Apple — *Privacy manifest files*: <https://developer.apple.com/documentation/bundleresources/privacy_manifest_files>
- Apple — *App Store Connect Help / App Privacy*: <https://developer.apple.com/app-store-connect/>；TestFlight：<https://developer.apple.com/testflight/>
- 高德开放平台 — iOS 地图 SDK / 搜索 SDK 文档：<https://lbs.amap.com/api/ios-sdk/summary>（使用前按其隐私合规与授权要求）
- 工信部 App 备案 / ICP 备案：<https://beian.miit.gov.cn/>（以主管部门最新要求为准）
- Android `LocationManager` test provider / AppOps `OPSTR_MOCK_LOCATION`、Google `FusedLocationProviderClient` 的 `setMockMode`/`setMockLocation`：Android 官方开发者文档（只用于说明 Android 与 iOS 差异）

> 以上链接为撰写时查阅入口；实际开发请以 Apple 当前文档与法律/合规顾问意见为准。**本报告不是法律意见。**

## 12 答辩口径与延伸论证

**为什么不能把“应用内改一个坐标显示”说成 iOS 模拟定位。** CoreLocation 的 `CLLocationManager` 只接受系统提供的定位事件，App 自己拿到的是 `CLLocation` 对象；应用内部完全可以把屏幕上的数字画成 32.4698, 119.9402，也可以让自家地图的定位图标走到任何点，但这只是该 App 自己的界面状态，不会改变 `CLLocationManager` 的读数，也不会让别的地图或别的 App 读到这个假坐标，更不会让系统把位置来源标成模拟。Android 版之所以对第三方 App 有效，是因为 `LocationManager` 的 test provider 与 GMS `FusedLocationProviderClient` 的 mock mode 是 Android 框架为“模拟位置信息应用”保留的公开机制；两者不在同一个抽象层。答辩时如果评委追问“能不能像 Android 一样改手机定位”，正确回答是“不能；iOS 不提供公开 API，App Store 版没有这种能力”，接着展示真实定位记录与 Xcode 调试工作流的替代价值，而不是演示一个只在自家界面变动的“假模拟”。

**为什么 Xcode 的 GPX 不能包装成普通用户的功能。** Xcode 的 Simulate Location、`.gpx` 位置脚本、`simctl location` 都需要 macOS/Xcode 或模拟器；它们绑定调试器会话，通常在结束调试或断开连接后失效。TestFlight/App Store 签名的用户设备上没有 Xcode 调试器，App 自己也不能启动这些工具。因此把“生成 GPX 给 Xcode 用”称为「开发者调试工作流」是准确的，把它说成“用户可以改定位”就不是事实。我们的建议是：iOS 版的主界面用清晰的字样说明「本应用记录真实定位，不修改系统定位」；高级功能页可教开发者把导出的 GPX 拖入 Xcode 的 Run Scheme。这样即便在答辩现场，也可用同一句话回应“和 Android 版有什么不同”。

**为什么 iOS 版本仍值得做。** 从工程角度，iOS 仍有三块价值：一是账号、AI 对话、聊天、场景收藏这些跨端服务的用户留存；二是真实定位记录与 GPX 路线工作台对测试、户外轨迹等合法场景有用；三是把后端的能力延伸到另一平台，可验证 API 设计与数据模型的跨端性。需要坦诚地讲：这三块价值与 Android 的“系统级模拟定位”不同，不能拿相同的卖点去卖。若课程或评委只看系统级 mock 能力，iOS 方案的评价应写「只能部分实现，核心能力不可移植」。

**工作量判断的校正。** 上文 WBS 是自下而上的经验估算：以 Android 的现状规模（`app` 126 个 Kotlin 文件约 20,704 行）作参照，iOS 首次重写 UI 约为 65%–85% 的代码量，再加 Swift 6 的严格并发、SwiftData 迁移、CoreLocation 权限和 App Store 合规等隐性工作。最容易被低估的是 AI 输入区的多模态、语音、附件与聊天交互，它们各自都不是“一个页面”，而是状态、权限、错误、重试、持久化的组合；因此给 20–28 人日的预算，而不是一两天。若要把所有 Android 已有功能做成等价 iOS，请把 120–170 人日当基线；如果只做“账号 + 文字 AI 对话”的演示型 MVP，可用 25–40 人日先验证；任何“一个月搬完”的说法都不可信（经验）。

**答辩建议的三句收束。** 第一句：能搬的是服务与数据，不是 Android 的 mock 定位机制；第二句：iOS 的合法替代是真实定位记录与 Xcode GPX 调试工作流，普通 iOS 用户无法系统级模拟；第三句：我们把这件事写成文档与边界，而不是用越狱或私有 API 冒险。
**常见误解的澄清。** 第一，说“iOS 的模拟器能做，真机也能做”：模拟器的位置模拟不进入真机；真机只有连接 Xcode 调试才可设，且不属于发布版。第二，说“用 MapKit 的自定义标注就算模拟定位”：那只是自绘的图钉，CoreLocation 的真实位置仍在；第三方 App 读到的不是它的坐标。第三，说“苹果审核只是没审到”：审核指南 2.5.1 对公开 API 的要求是硬性规则，隐藏私有 API 还涉及 2.3.1 的隐藏功能；被发现会下架并影响开发者账号。第四，说“Web 版调用定位也能当模拟”：浏览器 Geolocation 与系统同源，只读真实位置。第五，说“先上线再改文案”：2.3 的元数据要求名字、截图、描述一致，不能用虚假宣传换取上架。

**迁移顺序的原则。** 先做不依赖定位授权的功能（账号、AI 文字对话），可以用模拟的 API 响应做单元测试；再做需要用户授权、审核解释成本最高的 CoreLocation 记录；最后再接 UGC 聊天与管理功能。每完成一个阶段就写“实测证据 / 待验收项”，不把经验估算写成已测数据。这样即使最终只完成到阶段 1，也有可交付的成果与可复用的测试资产。
**补充：平台差异不是能力差距，而是设计边界。** 把 Android 的开发者调试能力误当成产品能力，是这次可行性评估最要避免的误读。Android 上「开发者选项 → 选择模拟位置信息应用」这个开关，本身就是为调试准备的系统高级入口，普通用户不一定开启，系统也会在定位结果里带上 mock 标记；iOS 把这层入口收得更紧，只留给 Xcode 这类开发工具。对课程项目来说，最值得展示的不是“哪一端更能骗过系统”，而是“在两端各自允许的公开接口内，如何把定位测试与路线数据做成可复现、可审计、可导出的工具”。这个判断也决定了后续投入的优先级：先做能跨端的账号与 AI 对话，再做 iOS 合法的定位记录与 GPX 工作流，最后才评估是否要引入 KMP 共享算法。若把顺序反过来，团队会花大量时间在无法上架的私有方案上，最终没有可演示的交付物。请在评审时把这条边界写在第一页，而不是等评委追问才解释。
