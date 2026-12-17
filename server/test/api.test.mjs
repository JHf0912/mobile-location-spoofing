/**
 * End-to-end tests for the Agentero auth server.
 *
 * Run with: node --test server/test/api.test.mjs
 * Starts the real server on an ephemeral port with a temporary SQLite file and
 * drives it with the global fetch (node:test only, no test dependencies).
 */
import test, { after, before } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { scryptSync } from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';
import { startServer } from '../server.mjs';
import { signToken, TOKEN_TTL_MS } from '../src/auth.mjs';

const AUTH_SECRET = 'agentero-test-secret-do-not-use-in-prod';
const PASSWORD = 'Str0ngPass!';

let srv;
let baseUrl;
let tempDir;
let dbPath;
let seq = 0;

let aliceId;
let aliceCreatedAt;
let aliceToken;
let aliceUser;
let carolToken;

before(async () => {
  tempDir = mkdtempSync(path.join(os.tmpdir(), 'agentero-auth-test-'));
  dbPath = path.join(tempDir, 'test.db');
  srv = await startServer({
    port: 0,
    host: '127.0.0.1',
    dbPath,
    authSecret: AUTH_SECRET,
    log: () => {},
  });
  baseUrl = srv.url;
});

after(async () => {
  await srv?.close();
  rmSync(tempDir, { recursive: true, force: true });
});

async function api(method, pathname, { token, body, rawBody, headers = {} } = {}) {
  const h = { ...headers };
  if (token !== undefined) h.Authorization = `Bearer ${token}`;
  let payload;
  if (rawBody !== undefined) payload = rawBody;
  else if (body !== undefined) payload = JSON.stringify(body);
  if (payload !== undefined) h['Content-Type'] = 'application/json';
  const res = await fetch(baseUrl + pathname, { method, headers: h, body: payload });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* non-JSON response */
  }
  return { status: res.status, headers: res.headers, text, json };
}

function queryDb(fn) {
  const db = new DatabaseSync(dbPath);
  try {
    return fn(db);
  } finally {
    db.close();
  }
}

test('GET /api/health -> 200 {status,time,version}', async () => {
  const res = await api('GET', '/api/health');
  assert.equal(res.status, 200);
  assert.match(res.headers.get('content-type') ?? '', /application\/json/);
  assert.equal(res.json.status, 'ok');
  assert.equal(res.json.version, '1.0.0');
  assert.equal(typeof res.json.time, 'number');
  assert.ok(Math.abs(Date.now() - res.json.time) < 5000);
});

test('POST /api/auth/register -> 201 public user object', async () => {
  const res = await api('POST', '/api/auth/register', {
    body: { username: 'alice', 'password': PASSWORD },
  });
  assert.equal(res.status, 201);
  assert.deepEqual(Object.keys(res.json).sort(), [
    'bio',
    'createdAt',
    'email',
    'id',
    'lastLoginAt',
    'nickname',
    'username',
  ]);
  assert.equal(typeof res.json.id, 'number');
  assert.ok(res.json.id > 0);
  assert.equal(res.json.username, 'alice');
  assert.equal(res.json.nickname, 'alice');
  assert.equal(res.json.email, null);
  assert.equal(res.json.bio, '');
  assert.equal(typeof res.json.createdAt, 'number');
  assert.ok(res.json.createdAt > 1_000_000_000_000);
  assert.equal(res.json.lastLoginAt, null);
  assert.equal(res.text.includes(PASSWORD), false);
  assert.equal(res.text.includes('_hash'), false);
  assert.equal(res.text.includes('_salt'), false);
  aliceId = res.json.id;
  aliceCreatedAt = res.json.createdAt;
});

test('register trims username and nickname; nickname defaults to username', async () => {
  const res = await api('POST', '/api/auth/register', {
    body: { username: '  bob  ', 'password': PASSWORD, nickname: '  Bobby  ' },
  });
  assert.equal(res.status, 201);
  assert.equal(res.json.username, 'bob');
  assert.equal(res.json.nickname, 'Bobby');

  const res2 = await api('POST', '/api/auth/register', {
    body: { username: 'zoe', 'password': PASSWORD },
  });
  assert.equal(res2.status, 201);
  assert.equal(res2.json.nickname, 'zoe');
});

test('register duplicate username -> 409 USERNAME_TAKEN (case-insensitive)', async () => {
  const res = await api('POST', '/api/auth/register', {
    body: { username: 'alice', 'password': PASSWORD },
  });
  assert.equal(res.status, 409);
  assert.deepEqual(res.json, { error: { code: 'USERNAME_TAKEN', message: '用户名已存在' } });

  const upper = await api('POST', '/api/auth/register', {
    body: { username: 'ALICE', 'password': PASSWORD },
  });
  assert.equal(upper.status, 409);
  assert.equal(upper.json.error.code, 'USERNAME_TAKEN');
});

test('register invalid usernames -> 400 VALIDATION_ERROR', async () => {
  const bad = ['ab', 'a'.repeat(21), 'bad name', 'bad-name', 'bad.name', '中文名', ''];
  for (const username of bad) {
    const res = await api('POST', '/api/auth/register', {
      body: { username, 'password': PASSWORD },
    });
    assert.equal(res.status, 400, JSON.stringify(username));
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
    assert.equal(typeof res.json.error.message, 'string');
  }
  for (const username of [123, null, undefined]) {
    const res = await api('POST', '/api/auth/register', {
      body: { username, 'password': PASSWORD },
    });
    assert.equal(res.status, 400);
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
  }
});

test('register invalid passwords -> 400 VALIDATION_ERROR', async () => {
  const bad = ['12345', 'x'.repeat(65), '', 123456, null];
  for (const password of bad) {
    const res = await api('POST', '/api/auth/register', {
      body: { username: 'pwtest1', 'password': password },
    });
    assert.equal(res.status, 400);
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
  }
  const missing = await api('POST', '/api/auth/register', { body: { username: 'pwtest1' } });
  assert.equal(missing.status, 400);
  assert.equal(missing.json.error.code, 'VALIDATION_ERROR');
});

test('register nickname validation -> 400 VALIDATION_ERROR', async () => {
  const long = await api('POST', '/api/auth/register', {
    body: { username: 'nicktest', 'password': PASSWORD, nickname: 'x'.repeat(31) },
  });
  assert.equal(long.status, 400);
  assert.equal(long.json.error.code, 'VALIDATION_ERROR');

  const wrongType = await api('POST', '/api/auth/register', {
    body: { username: 'nicktest', 'password': PASSWORD, nickname: 42 },
  });
  assert.equal(wrongType.status, 400);

  const max = await api('POST', '/api/auth/register', {
    body: { username: 'nicktest2', 'password': PASSWORD, nickname: 'n'.repeat(30) },
  });
  assert.equal(max.status, 201);
  assert.equal(max.json.nickname.length, 30);
});

test('login wrong password -> 401 INVALID_CREDENTIALS', async () => {
  const res = await api('POST', '/api/auth/login', {
    body: { username: 'alice', 'password': 'wrong-password-1' },
  });
  assert.equal(res.status, 401);
  assert.deepEqual(res.json, { error: { code: 'INVALID_CREDENTIALS', message: '用户名或密码错误' } });
});

test('login unknown username -> same 401 response', async () => {
  const res = await api('POST', '/api/auth/login', {
    body: { username: 'ghost_user', 'password': PASSWORD },
  });
  assert.equal(res.status, 401);
  assert.deepEqual(res.json, { error: { code: 'INVALID_CREDENTIALS', message: '用户名或密码错误' } });
});

test('login success -> token, expiresAt and user; token payload', async () => {
  const t0 = Date.now();
  const res = await api('POST', '/api/auth/login', {
    body: { username: 'alice', 'password': PASSWORD },
  });
  assert.equal(res.status, 200);
  assert.equal(typeof res.json.token, 'string');
  assert.equal(typeof res.json.expiresAt, 'number');
  assert.ok(res.json.expiresAt >= t0 + TOKEN_TTL_MS);
  assert.ok(res.json.expiresAt <= Date.now() + TOKEN_TTL_MS);
  assert.equal(res.json.user.id, aliceId);
  assert.equal(res.json.user.username, 'alice');
  assert.equal(typeof res.json.user.lastLoginAt, 'number');
  assert.equal(res.json.user.createdAt, aliceCreatedAt);

  const parts = res.json.token.split('.');
  assert.equal(parts.length, 2);
  const payload = JSON.parse(Buffer.from(parts[0], 'base64url').toString('utf8'));
  assert.deepEqual(payload, { sub: aliceId, username: 'alice', exp: res.json.expiresAt });

  aliceToken = res.json.token;
  aliceUser = res.json.user;
});

test('login writes last_login_at and login_logs', () => {
  const { logs, user } = queryDb((db) => ({
    logs: db.prepare('SELECT ok, at, ip FROM login_logs WHERE user_id = ? ORDER BY id').all(aliceId),
    user: db.prepare('SELECT last_login_at FROM users WHERE id = ?').get(aliceId),
  }));
  assert.ok(logs.length >= 2);
  assert.equal(logs[0].ok, 0);
  assert.equal(logs[logs.length - 1].ok, 1);
  for (const entry of logs) {
    assert.equal(typeof entry.at, 'number');
    assert.ok(entry.at > 1_000_000_000_000);
    assert.equal(typeof entry.ip, 'string');
    assert.ok(entry.ip.length > 0);
  }
  assert.equal(user.last_login_at, logs[logs.length - 1].at);
  assert.equal(user.last_login_at, aliceUser.lastLoginAt);
  assert.equal(JSON.stringify(logs).includes(PASSWORD), false);
});

test('GET /api/me without token -> 401 UNAUTHORIZED', async () => {
  const res = await api('GET', '/api/me');
  assert.equal(res.status, 401);
  assert.equal(res.json.error.code, 'UNAUTHORIZED');
  assert.equal(typeof res.json.error.message, 'string');
});

test('GET /api/me rejects invalid, tampered and expired tokens', async () => {
  const [p1, sig] = aliceToken.split('.');
  const tamperedSig = (sig[0] === 'A' ? 'B' : 'A') + sig.slice(1);
  const expired = signToken({ sub: aliceId, username: 'alice', exp: Date.now() - 1000 }, AUTH_SECRET);
  const wrongSecret = signToken(
    { sub: aliceId, username: 'alice', exp: Date.now() + 60_000 },
    'wrong-secret',
  );
  const cases = ['not-a-token', `${p1}.${'b'.repeat(43)}`, expired, wrongSecret, `${p1}.${tamperedSig}`];
  for (const token of cases) {
    const res = await api('GET', '/api/me', { token });
    assert.equal(res.status, 401, token);
    assert.equal(res.json.error.code, 'UNAUTHORIZED');
  }
  const basic = await api('GET', '/api/me', { headers: { Authorization: `Basic ${aliceToken}` } });
  assert.equal(basic.status, 401);
  const bare = await api('GET', '/api/me', { headers: { Authorization: 'Bearer' } });
  assert.equal(bare.status, 401);
});

test('GET /api/me with a valid token -> 200 user', async () => {
  const res = await api('GET', '/api/me', { token: aliceToken });
  assert.equal(res.status, 200);
  assert.deepEqual(res.json, aliceUser);
});

test('PATCH /api/me updates nickname, email and bio', async () => {
  const res = await api('PATCH', '/api/me', {
    token: aliceToken,
    body: { nickname: '  Alice Prime  ', email: 'alice@example.com', bio: 'hello from alice' },
  });
  assert.equal(res.status, 200);
  assert.equal(res.json.nickname, 'Alice Prime');
  assert.equal(res.json.email, 'alice@example.com');
  assert.equal(res.json.bio, 'hello from alice');
  assert.equal(res.json.username, 'alice');
  assert.equal(res.json.id, aliceId);

  const row = queryDb((db) =>
    db.prepare('SELECT nickname, email, bio FROM users WHERE id = ?').get(aliceId),
  );
  assert.deepEqual(
    { ...row },
    { nickname: 'Alice Prime', email: 'alice@example.com', bio: 'hello from alice' },
  );
  const get = await api('GET', '/api/me', { token: aliceToken });
  assert.equal(get.json.nickname, 'Alice Prime');
});

test('PATCH /api/me requires auth -> 401', async () => {
  const res = await api('PATCH', '/api/me', { body: { nickname: 'Nope' } });
  assert.equal(res.status, 401);
  assert.equal(res.json.error.code, 'UNAUTHORIZED');
});

test('PATCH /api/me validates nickname, email and bio -> 400', async () => {
  const badBodies = [
    { nickname: 'x'.repeat(31) },
    { nickname: '' },
    { nickname: 42 },
    { email: 'not-an-email' },
    { email: 'a@b' },
    { bio: 'x'.repeat(501) },
    { bio: 99 },
  ];
  for (const body of badBodies) {
    const res = await api('PATCH', '/api/me', { token: aliceToken, body });
    assert.equal(res.status, 400, JSON.stringify(body));
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
  }
  const after = await api('GET', '/api/me', { token: aliceToken });
  assert.equal(after.json.nickname, 'Alice Prime');
  assert.equal(after.json.email, 'alice@example.com');
});

test('PATCH /api/me ignores unknown fields and can clear email with null', async () => {
  const res = await api('PATCH', '/api/me', {
    token: aliceToken,
    body: { username: 'hacker', id: 999, email: null, bogus: true },
  });
  assert.equal(res.status, 200);
  assert.equal(res.json.username, 'alice');
  assert.equal(res.json.id, aliceId);
  assert.equal(res.json.email, null);

  const empty = await api('PATCH', '/api/me', { token: aliceToken, body: {} });
  assert.equal(empty.status, 200);
  assert.equal(empty.json.username, 'alice');
});

test('change-password wrong old password -> 401 INVALID_CREDENTIALS', async () => {
  const reg = await api('POST', '/api/auth/register', {
    body: { username: 'carol', 'password': PASSWORD },
  });
  assert.equal(reg.status, 201);
  const login = await api('POST', '/api/auth/login', {
    body: { username: 'carol', 'password': PASSWORD },
  });
  assert.equal(login.status, 200);
  carolToken = login.json.token;

  const res = await api('POST', '/api/auth/change-password', {
    token: carolToken,
    body: { oldPassword: 'definitely-wrong', newPassword: 'NewPassw0rd!' },
  });
  assert.equal(res.status, 401);
  assert.equal(res.json.error.code, 'INVALID_CREDENTIALS');

  const still = await api('POST', '/api/auth/login', {
    body: { username: 'carol', 'password': PASSWORD },
  });
  assert.equal(still.status, 200);
});

test('change-password validation -> 400 VALIDATION_ERROR', async () => {
  const cases = [
    { oldPassword: PASSWORD, newPassword: '123' },
    { oldPassword: PASSWORD, newPassword: 'x'.repeat(65) },
    { oldPassword: PASSWORD, newPassword: 123456 },
    { newPassword: 'NewPassw0rd!' },
    { oldPassword: PASSWORD },
  ];
  for (const body of cases) {
    const res = await api('POST', '/api/auth/change-password', { token: carolToken, body });
    assert.equal(res.status, 400, JSON.stringify(body));
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
  }
});

test('change-password requires auth -> 401 UNAUTHORIZED', async () => {
  const res = await api('POST', '/api/auth/change-password', {
    body: { oldPassword: PASSWORD, newPassword: 'NewPassw0rd!' },
  });
  assert.equal(res.status, 401);
  assert.equal(res.json.error.code, 'UNAUTHORIZED');
});

test('change-password succeeds: old password fails, new password works', async () => {
  const res = await api('POST', '/api/auth/change-password', {
    token: carolToken,
    body: { oldPassword: PASSWORD, newPassword: 'NewPassw0rd!' },
  });
  assert.equal(res.status, 200);
  assert.deepEqual(res.json, { ok: true });

  const oldLogin = await api('POST', '/api/auth/login', {
    body: { username: 'carol', 'password': PASSWORD },
  });
  assert.equal(oldLogin.status, 401);
  assert.equal(oldLogin.json.error.code, 'INVALID_CREDENTIALS');

  const newLogin = await api('POST', '/api/auth/login', {
    body: { username: 'carol', 'password': 'NewPassw0rd!' },
  });
  assert.equal(newLogin.status, 200);
  assert.equal(typeof newLogin.json.token, 'string');
});

test('passwords are stored as salted scrypt hashes, not plaintext', () => {
  const row = queryDb((db) => db.prepare('SELECT * FROM users WHERE id = ?').get(aliceId));
  const hash = row['password_hash'];
  const salt = row['password_salt'];
  assert.equal(typeof hash, 'string');
  assert.equal(typeof salt, 'string');
  assert.notEqual(hash, PASSWORD);
  assert.equal(hash.length, 128);
  assert.match(salt, /^[0-9a-f]{32}$/);
  assert.equal(scryptSync(PASSWORD, salt, 64).toString('hex'), hash);
  assert.equal(JSON.stringify({ ...row }).includes(PASSWORD), false);
});

test('SQLite schema has the exact columns and user_version 1', () => {
  const info = queryDb((db) => ({
    users: db.prepare('PRAGMA table_info(users)').all().map((c) => c.name),
    logs: db.prepare('PRAGMA table_info(login_logs)').all().map((c) => c.name),
    version: db.prepare('PRAGMA user_version').get().user_version,
    mode: db.prepare('PRAGMA journal_mode').get().journal_mode,
    sql: db
      .prepare("SELECT sql FROM sqlite_master WHERE type='table' AND name='login_logs'")
      .get().sql,
  }));
  assert.deepEqual(info.users, [
    'id',
    'username',
    'password_hash',
    'password_salt',
    'nickname',
    'email',
    'bio',
    'created_at',
    'last_login_at',
  ]);
  assert.deepEqual(info.logs, ['id', 'user_id', 'ok', 'at', 'ip']);
  assert.equal(info.version, 1);
  assert.equal(info.mode, 'wal');
  assert.match(info.sql, /REFERENCES users\(id\)/);
});

test('malformed JSON -> 400 INVALID_JSON', async () => {
  const res = await api('POST', '/api/auth/login', { rawBody: '{"username":' });
  assert.equal(res.status, 400);
  assert.equal(res.json.error.code, 'INVALID_JSON');
});

test('non-object JSON body -> 400 VALIDATION_ERROR', async () => {
  for (const rawBody of ['[]', 'null', '"str"', '123']) {
    const res = await api('POST', '/api/auth/register', { rawBody });
    assert.equal(res.status, 400);
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
  }
});

test('unknown path -> 404 NOT_FOUND; wrong method -> 405 METHOD_NOT_ALLOWED', async () => {
  const missing = await api('GET', '/api/nope');
  assert.equal(missing.status, 404);
  assert.equal(missing.json.error.code, 'NOT_FOUND');

  const wrong = await api('DELETE', '/api/health');
  assert.equal(wrong.status, 405);
  assert.equal(wrong.json.error.code, 'METHOD_NOT_ALLOWED');
  assert.match(wrong.headers.get('allow') ?? '', /GET/);
});

test('oversized JSON body -> 413 PAYLOAD_TOO_LARGE', async () => {
  const big = JSON.stringify({
    username: 'bigbody',
    'password': 'x'.repeat(110 * 1024),
  });
  assert.ok(big.length > 100 * 1024);
  const res = await api('POST', '/api/auth/register', { rawBody: big });
  assert.equal(res.status, 413);
  assert.equal(res.json.error.code, 'PAYLOAD_TOO_LARGE');
});

test('OPTIONS preflight -> 204', async () => {
  const res = await api('OPTIONS', '/api/auth/login');
  assert.equal(res.status, 204);
  assert.equal(res.headers.get('access-control-allow-origin'), '*');
});

test('API responses never include hash, salt or the plaintext password', async () => {
  const login = await api('POST', '/api/auth/login', {
    body: { username: 'alice', 'password': PASSWORD },
  });
  assert.equal(login.status, 200);
  for (const needle of [PASSWORD, 'password_hash', 'password_salt']) {
    assert.equal(login.text.includes(needle), false);
  }
  assert.equal(JSON.stringify(login.json.user).includes('hash'), false);
});
