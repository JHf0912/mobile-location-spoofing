# 版本发布记录与流程

> 当前发布规则：`0.1.x`，每次只把最后一位 +1（0.1.3 → 0.1.4 → 0.1.5 …）。
> `versionCode` 每次发布严格 +1，用于 App 的更新判断；`versionName` 用于展示。
> **所有发布必须经用户明确同意后，才能上传 APK 和写线上版本接口；未经同意只构建、不发布。**

## 版本记录

| versionName | versionCode | 日期 | commit | APK sha256 | 更新说明 |
|---|---|---|---|---|---|
| 0.1.3 | 3 | 2026-12-18 | `8f76938` | `1D3599D16EAC244B47709BB2341A0046AB49CC41CB41D400A1D4E335D7648AD5`（59,582,162 B） | 豆包式 AI 输入区：拍照/相册/文件、按住说话、键盘切换、附件与多模态发送。**已发布**（用户同意后，2026-12-18 14:04 +08；服务器文件 `releases/app-0.1.3.apk` 与 `app.apk`；`GET /api/app/version` latest=vc3；`/download/app.apk` 200 且 sha256 一致） |
| 0.1.4 | 4 | 2026-12-18 | `e01f8c3` | `175FE07748FFE66F5D51D44AB3AC0649DDF43475D7FE8C24E3A1F4C97882CAEB`（59,903,550 B） | UX 修复：键盘贴合（IME 时隐藏底部 Tab）、高德 POI 地点搜索+详细地址、user_code 可自选 ID/按 ID 搜、我的头像连接状态绿红点（删除状态卡）。**已发布**（用户同意后，2026-12-18 20:22 +08；服务器文件 `releases/app-0.1.4.apk` 与 `app.apk`；`GET /api/app/version` latest=vc4；`/download/app.apk` 200 且 size 59,903,550 / sha256 一致） |
| 0.1.5 | 5 | 2026-12-22 | `c0079f8` | `2668C4279494B4A36174C42B34068BF6EA89BEDBAD26AD6F55A557104101D7F4`（62,009,261 B） | 更新改为 App 内下载 APK + 系统安装器（进度、取消下载、未知来源权限引导、HTTPS-only + 重定向同域、APK 包名/版本/签名校验）。**已发布**（用户同意后，2026-12-22 18:22 +08；服务器文件 `releases/app-0.1.5.apk` 与 `app.apk`；`GET /api/app/version` latest=vc5；`/download/app.apk` 200 且 size 62,009,261 / sha256 一致） |
| 0.1.6 | 6 | 2026-12-22 | `cc15d62` | `6CF1A617BC37C2C924975822D02C8CC2E13958A3B8100E9F4E2E6B14013C3BA9`（43,847,896 B） | 社交体验改版：通讯录/新的朋友/添加朋友重做，发起聊天与群聊多选，联系人与消息头像、精简聊天列表与时间格式，昵称 30 天限改一次，头像上传/更换。**已发布**（用户要求上线后，2026-12-22 21:41 +08；服务器 `releases/app-0.1.6.apk` + `app.apk`；`GET /api/app/version` latest=vc6；`/download/app.apk` 200 且 size 43,847,896 / sha256 一致；沿用 v0.1.5 的 Android Debug 证书，可覆盖更新） |
| 0.1.7 | 7 | 2026-12-22 | `0fe7025` | `A48DD94B09D27A0625FD51A9D66764B31940A1E70B093EF88077790BC7BE8AE4`（43,864,276 B） | 聊天可发图片：选图/压缩/上传/图片气泡显示，会话列表 `[图片]` 预览；修复聊天页键盘弹起时底部输入栏不跟随、无法发送的问题。**已发布**（2026-12-22 22:16 +08；服务器 `releases/app-0.1.7.apk` + `app.apk`；`GET /api/app/version` latest=vc7；`/download/app.apk` 200 且 size 43,864,276 / sha256 一致） |
| 0.1.8 | 8 | 2026-12-23 | `95ab2b9` | `F49B9978AF6CB1C99429E509A395ADBEC90E481FCB6450DA543537A447BE193F`（44,481,914 B） | 聊天支持语音、照片、视频（手机本地压缩，视频转码≤720p，全部媒体≤5MB）；联系人备注全局显示；底部聊天 Tab 未读角标；后台系统通知；群成员搜索；聊天输入栏键盘闪动修复。**已发布**（2026-12-23 09:41 +08；服务器 `releases/app-0.1.8.apk` + `app.apk`；`GET /api/app/version` latest=vc8；`/download/app.apk` 200 且 size 44,481,914 / sha256 一致） |
| 0.1.9 | 9 | 2026-12-23 | `e920dc0` | `124435B23649A6848465B772574BC04DC947CE1E3EB532070FDD42880C0E62EE`（44,482,462 B） | 管理入口改为服务端校验：必须携带已登录用户的 Bearer token + 管理员密码（X-Admin-Key 调 `/api/admin/*`）；同一用户输错 5 次锁定 10 分钟；管理界面文案改为“管理员密码”。**已发布**（2026-12-23 12:39 +08；服务器 `releases/app-0.1.9.apk` + `app.apk`；`GET /api/app/version` latest=vc9；公网 `/download/app.apk` 200 且 size 44,482,462 / sha256 一致） |
| 0.2.0 | 10 | 2026-12-23 | `3fc5a11` | `459AFEEC7C4C9C46F77625E94D2DD96E571030FA613F1B1F399AC301202D4886`（44,489,766 B） | 我的→检查更新下方新增用户体验反馈（提交后管理入口「用户反馈」可看）；AI 助手支持正常问答；聊天记录按需分页加载（每页 30 条，滚顶加载更早）；修复进入聊天页闪一下；取消消息通知常驻前台通知（只在新消息到来时提醒）。**已发布**（2026-12-23 13:06 +08；服务器 `releases/app-0.2.0.apk` + `app.apk`；`GET /api/app/version` latest=vc10） |
| 0.2.1 | 11 | 2026-12-23 | `6a59807` | `00FB30F497959F1B82FF5881873E16DA906F3488DECD1559092CEDE238DF200C`（44,489,854 B） | 消息通知可靠性修复：60 秒循环 AlarmManager + 开机恢复，首次登录引导允许精确闹钟；新消息通知显示发送者和内容预览；继续不显示常驻“消息通知 正在接收新消息”。**已发布**（2026-12-23 15:37 +08；服务器 `releases/app-0.2.1.apk` + `app.apk`；`GET /api/app/version` latest=vc11；公网下载 200 且 size 44,489,854 / sha256 一致） |
| 0.2.2 | 12 | 2026-12-25 | `90a5e64` | `6F13CCB980F7DAB025452BB7963539FB5408C2CFCDE93DD02F6A7F95ABA3F322`（44,494,022 B） | AI 助手新增 add_friend / open_group_chat / send_group_message 社交动作，私聊发送失败可解释；模拟定位页搜索入口移到地图上方，状态区显示地点名/地址并移除 WGS84 坐标与坐标输入，搜索结果用爱心收藏；AI 长期记忆/个人画像（本地 memory、顶部「记忆」查看/清空、上下文含当前地点）。**已发布**（2026-12-25 16:41 +08；服务器 `releases/app-0.2.2.apk` + `app.apk`；`GET /api/app/version` latest=vc12；公网下载 200 且 size 44,494,022 / sha256 一致） |
| 0.2.3 | 13 | 2026-12-25 | `10fe65a` | `4571C49F4DBF1A6EBCC7F735D59F4252A84B6C41413B6D9E1A88DBCA7994971B`（44,500,782 B） | 小位 Xiaowei 品牌与官网大改版：新图标/名称/Slogan，官网改为苹果式浅白 AI 产品叙事（四能力、指令示例、工作流、下载并入首页）；用户反馈：我的页删「我的数据」、收藏区删 4 控件、AI 历史一键清空、AI 记忆独立页（仅本机可增改）、在线心跳 + 可靠轮询 + 可选高可靠模式。**已发布**（用户同意后，2026-12-25 19:44 +08；服务器 `releases/app-0.2.3.apk` + `app.apk`；`GET /api/app/version` latest=vc13；公网 `/download/app.apk` 200 且 size 44,500,782 / sha256 一致） |
| 0.2.4 | 14 | 2026-12-26 | `9a2229d` | `62EF59E36B8F12D7065A4E3BF9C563D30A3E641E9A704E4964ED9152A1FFA334`（44,517,166 B） | AI 聊天附件支持文档读取：PDF 逐页渲染为 1600px 图片并全部传给多模态模型（最多 60 页/24M 编码字符，超限提示拆分）；DOCX/XLSX 本地解析正文，MD/TXT 保持文本读取；XLSX 按 rels 定位 sheet，Zip XML 有 16MB 解压上限。**已发布**（用户同意后，2026-12-26 13:50 +08；服务器 `releases/app-0.2.4.apk` + `app.apk`；`GET /api/app/version` latest=vc14；公网 `/download/app.apk` 200 且 size 44,517,166 / sha256 一致） |
| 0.2.5 | 15 | 2026-12-30 | `4747d02` | `7885A37CC0FBCF391E1E8275A58E3BB3F9FBA8BD3D20A8E4C30A456FFBA4BF12`（44,606,939 B） | 安全与签名：release 构建不再内嵌 LLM Key，改走服务端 `/api/llm` 代理（App Bearer 鉴权、每用户 30 次/分、模型与 JSON 模式服务端固定）；更换正式发布密钥并补 v1+v2 双签名（证书 MD5 `44:85:24:23:14:56:D0:77:21:3B:28:5B:42:B6:80:2B`）；通过荣耀 ADV 应用验证（包名 `com.snake.mobilespoofing`，已验证签名清单 `b65a40ee…288f`）。**已发布**（2026-12-30 18:55 +08；服务器 `releases/app-0.2.5.apk` + `app.apk`；`GET /api/app/version` latest=vc15，`downloadUrl` 指向官网 `https://mobile.uhbijn.icu`，notes 提示“签名变更需先卸载旧版”；`GET /download/app.apk` 200 且 sha256 一致）。**注意：签名与 v0.2.4 不同，旧版无法覆盖升级，必须卸载后重装。** |
| 0.2.6 | 16 | 2026-12-30 | `a3f92fb` | `F33FE4537DAD99CADD411DE3A718D7519E120391844D566212F265DCE586B538`（44,623,323 B） | 更新弹窗的 notes 支持自动识别网址并用 `LinkAnnotation.Url` 渲染成可点击链接（中英文标点不会被吞进 URL）；`MessageDeliverySettings` 默认改为开启高可靠消息（前台服务 + 静默常驻通知），已显式关闭过的用户仍保持关闭；常驻通知改用新渠道 `message_sync_v2`（IMPORTANCE_MIN、静默、不显示时间），标题改为应用名，不再出现「消息同步中」，旧渠道自动删除。签名与 v0.2.5 一致（v1+v2，证书 MD5 `44:85:24:…:80:2B`）。**已发布**（2026-12-30 19:22 +08；服务器 `releases/app-0.2.6.apk` + `app.apk`；`GET /api/app/version` latest=vc16，`downloadUrl` 为 APK 直链，可从 v0.2.5 正常应用内更新；`GET /download/app.apk` 200 且 sha256 一致）。 |

## 发布流程

1. 构建与门禁：
   ```
   $env:JAVA_HOME='C:\Users\26775\.jdks\openjdk-24.0.1'
   .\gradlew.bat verify lint
   .\gradlew.bat :app:assembleDebug
   Get-FileHash app\build\outputs\apk\debug\app-debug.apk -Algorithm SHA256
   ```
2. 把版本号、versionCode、更新说明、APK 大小和 sha256 发给用户，等待「同意发布」。
3. 备份并上传 APK（不打印任何密钥）：
   - 服务器目录 `/home/ubuntu/mobile-location-spoofing/releases/`
   - 保留 `app-<versionName>.apk`，并更新 `app.apk`（`GET /download/app.apk`）。
   - 改 `app.db` 前先备份。
4. 发布版本信息（Caddy Basic Auth 保护，凭据不写入仓库）：
   ```
   POST /admin/api/app-version
   {"versionCode":3,"versionName":"0.1.3",
    "downloadUrl":"https://mobile.uhbijn.icu/download/app.apk",
    "notes":"...","mandatory":false}
   ```
5. 验证：
   - `GET /api/app/version` 返回刚发布的 versionCode/versionName；
   - `GET /download/app.apk` 返回 200，sha256 与上传一致；
   - 旧版本 App 启动弹出「发现新版本」，能打开下载链接。
6. 回滚：不删除历史；发布一个 versionCode 更高的版本、下载地址指回上一版 APK 即可向前覆盖。

## 约束

- 不改 `server.py` 的 `127.0.0.1:3440` 绑定，不绕过 Caddy HTTPS。
- 不把管理员/LLM 密钥写进仓库或文档。
- 发布后补全本表（commit、sha256、说明）。
