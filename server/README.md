# Agentero auth server

Zero-dependency authentication server for the Agentero Android course app.
Built only on Node 24 built-ins: `node:http`, `node:sqlite` (DatabaseSync) and
`node:crypto`. No npm dependencies, no install step.

## Run

```powershell
# from the repository root
node server/server.mjs

# or from this directory
cd server
npm start            # == node server.mjs
```

Defaults: `http://0.0.0.0:8000`, SQLite file `server/data/app.db` (created on
first start). Check it:

```powershell
curl.exe http://127.0.0.1:8000/api/health
```

### Android emulator

The emulator reaches the host machine through `10.0.2.2`, so point the app at
`http://10.0.2.2:8000`. If you use a physical device (or adb over USB), forward
the port instead and use `http://127.0.0.1:8000` on the phone:

```powershell
adb reverse tcp:8000 tcp:8000
```

### Environment variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `PORT` | `8000` | TCP port |
| `HOST` | `0.0.0.0` | bind address |
| `DB_PATH` | `<repo>/server/data/app.db` | SQLite file path (relative values resolve against cwd) |
| `AUTH_SECRET` | unsafe dev fallback + warning | HMAC-SHA256 key for bearer tokens. Set it in any real deployment. |

## API

All responses are JSON; errors have the shape
`{"error":{"code":"...","message":"..."}}`. No cookie/session state: send
`Authorization: Bearer <token>`.

| Method | Path | Auth | Body | Success |
| --- | --- | --- | --- | --- |
| GET | `/api/health` | - | - | `200 {"status":"ok","time":<ms>,"version":"1.0.0"}` |
| POST | `/api/auth/register` | - | `{username, password, nickname?}` | `201` user |
| POST | `/api/auth/login` | - | `{username, password}` | `200 {token, expiresAt, user}` |
| GET | `/api/me` | Bearer | - | `200` user |
| PATCH | `/api/me` | Bearer | `{nickname?, email?, bio?}` | `200` user |
| POST | `/api/auth/change-password` | Bearer | `{oldPassword, newPassword}` | `200 {"ok":true}` |

User object: `{id, username, nickname, email, bio, createdAt, lastLoginAt}`;
timestamps are epoch milliseconds, nullable fields may be `null`.

### Validation and error codes

- username: trimmed, 3–20 chars, `[A-Za-z0-9_]`; password: 6–64 chars;
  nickname: optional on register (defaults to username), trimmed, ≤30 chars.
- `400 VALIDATION_ERROR` for invalid fields, `400 INVALID_JSON` for malformed JSON,
  `413 PAYLOAD_TOO_LARGE` above 100 KB, `404 NOT_FOUND` for unknown paths,
  `405 METHOD_NOT_ALLOWED` for a known path with the wrong method.
- `409 USERNAME_TAKEN` `{"code":"USERNAME_TAKEN","message":"用户名已存在"}` — usernames
  are unique case-insensitively (`COLLATE NOCASE`).
- `401 INVALID_CREDENTIALS` `{"code":"INVALID_CREDENTIALS","message":"用户名或密码错误"}`
  for a wrong username or password (identical response). Also used for a wrong
  `oldPassword` on change-password.
- `401 UNAUTHORIZED` for a missing / malformed / invalid / expired bearer token.
- PATCH validation: nickname 1–30 chars; email must look like an address
  (`null` or `""` clears it); bio ≤500 chars.
- Token: 7-day expiry. `expiresAt = Date.now() + 7*24*60*60*1000`.

### Notes / deviations

- `login_logs` has `user_id INTEGER NOT NULL REFERENCES users(id)`, so a failed
  login for a username that does not exist cannot be attributed to a user row
  and is not logged. Failed attempts for an existing username are logged with
  `ok = 0`; successful logins with `ok = 1` and update `users.last_login_at`.
- Body must be a JSON object. Empty body is treated as `{}` (so PATCH /api/me
  with no body just returns the current user).
- Minimal CORS helpers are included (`OPTIONS` → 204, `Access-Control-Allow-Origin: *`);
  the Android app does not need them.
- Passwords are stored as `scryptSync(password, salt, 64)` hex (16-byte random
  salt hex) and verified with `crypto.timingSafeEqual`; hashes/salts and
  passwords never appear in a response or a log line.

## Schema (SQLite, `PRAGMA user_version = 1`)

```sql
users(id INTEGER PRIMARY KEY AUTOINCREMENT,
      username TEXT NOT NULL UNIQUE COLLATE NOCASE,
      password_hash TEXT NOT NULL,
      password_salt TEXT NOT NULL,
      nickname TEXT NOT NULL,
      email TEXT,
      bio TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL,
      last_login_at INTEGER);

login_logs(id INTEGER PRIMARY KEY AUTOINCREMENT,
           user_id INTEGER NOT NULL REFERENCES users(id),
           ok INTEGER NOT NULL,
           at INTEGER NOT NULL,
           ip TEXT);
```

`PRAGMA journal_mode = WAL`, `busy_timeout = 5000`, `foreign_keys = ON`.
Schema migrations are applied through `PRAGMA user_version` in `src/db.mjs`.

## Tests

```powershell
node --test server/test/api.test.mjs
# or, from server/: npm test
```

The suite starts a server on an ephemeral port with a temp SQLite file and
uses the global `fetch` (node:test, no test framework dependency).

## Layout

```
server/server.mjs      entry; exports createApp / startServer
server/src/db.mjs      DatabaseSync open + migrations + queries
server/src/auth.mjs    scrypt password hash, HMAC-SHA256 token sign/verify
server/src/router.mjs  routing + handlers + validation
server/test/api.test.mjs
server/data/app.db     created at runtime (gitignored)
```
