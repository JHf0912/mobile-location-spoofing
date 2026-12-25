# 注册风控（server-side, 2026-12-26）

用于防批量注册的线上 `server.py` 保护规则，默认开启，可在管理后台里一键关闭。

## 规则

- 同一 IP，滚动 1 小时内最多 **成功注册 3 个账号**（按成功写入 `users` 计）。
- 同一 IP，滚动 1 小时内**注册请求超过 5 次**（第 6 次请求触发）→ 该 IP **暂停注册 1 小时**；到期自动恢复，并清零该 IP 的窗口计数。
- 开关关闭时两条规则都跳过；关闭开关会同时清掉现有暂停记录。
- 识别真实客户端 IP：Caddy 是唯一反向代理，服务端读 `X-Forwarded-For` 最右值（实测伪造头被 Caddy 覆写为真实 IP）；同时把登录日志/session 的 IP 从反代地址 127.0.0.1 改为真实 IP。

## 管理与存储

- 管理后台页面：`/admin` 的「注册风控」卡片，按钮可开启/关闭。
- JSON API：`GET/POST /api/admin/registration-guard`（要求 App Bearer token + `X-Admin-Key`）；`GET /api/admin/registration-guard` 返回 `enabled`、`limits`、`blocks`；POST 示例 `{"enabled": true}`。
- 后台页面使用的 `/admin/api/registration-guard` 由 Caddy `/admin/*` 的 Basic Auth 保护。
- SQLite 新表：`registration_events(ip, created_at, success)`、`registration_blocks(ip, blocked_until, created_at)`、`app_settings(key, value)`；旧库通过 `migrate()` 自动建表。

## 上线记录

- 2026-12-26 00:26 +08：修改 `/home/ubuntu/mobile-location-spoofing/server.py` 并 `systemctl restart mobile-location-spoofing`，健康检查 200，管理接口 `enabled=true`。
- 备份：`backups/app-before-register-guard-20261226-002628.sqlite`、`backups/server-before-register-guard-20261226-002135.py`。
- 本地隔离 DB 测试：3 个成功后第 4 个 429；第 6 次请求触发 1 小时 IP 暂停；到期恢复；开关关闭后不限制；其他 IP 不受影响。
