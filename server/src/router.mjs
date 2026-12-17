/**
 * HTTP routing and request handlers for the Agentero auth API.
 * Plain node:http (req, res) handler; no framework and no dependencies.
 */
import {
  extractBearerToken,
  hashPassword,
  issueToken,
  verifyPassword,
  verifyToken,
} from './auth.mjs';
import {
  findUserById,
  findUserByUsername,
  insertUser,
  markLoginSuccess,
  recordLoginLog,
  toPublicUser,
  updateUserPassword,
  updateUserProfile,
} from './db.mjs';

export const API_VERSION = '1.0.0';
export const MAX_BODY_BYTES = 100 * 1024;

const USERNAME_RE = /^[A-Za-z0-9_]{3,20}$/;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MAX_NICKNAME = 30;
const MAX_BIO = 500;
const MAX_EMAIL = 254;

class HttpError extends Error {
  constructor(status, code, message) {
    super(message);
    this.name = 'HttpError';
    this.status = status;
    this.code = code;
  }
}

const validationError = (message) => new HttpError(400, 'VALIDATION_ERROR', message);
const unauthorized = () => new HttpError(401, 'UNAUTHORIZED', '未登录或登录已失效');
const invalidCredentials = () => new HttpError(401, 'INVALID_CREDENTIALS', '用户名或密码错误');

function baseHeaders() {
  return {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization',
    'Access-Control-Allow-Methods': 'GET, POST, PATCH, OPTIONS',
  };
}

function sendJson(res, status, body) {
  if (res.writableEnded) return;
  const text = JSON.stringify(body);
  res.writeHead(status, { ...baseHeaders(), 'Content-Length': Buffer.byteLength(text) });
  res.end(text);
}

function sendError(res, status, code, message) {
  sendJson(res, status, { error: { code, message } });
}

/** Read the raw request body, rejecting anything over `limit` bytes with 413. */
function readBody(req, limit = MAX_BODY_BYTES) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    let settled = false;
    const settle = (fn, value) => {
      if (settled) return;
      settled = true;
      fn(value);
    };
    req.on('data', (chunk) => {
      if (settled) return;
      total += chunk.length;
      if (total > limit) {
        settle(reject, new HttpError(413, 'PAYLOAD_TOO_LARGE', '请求体过大'));
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => settle(resolve, Buffer.concat(chunks).toString('utf8')));
    req.on('error', (err) => settle(reject, err));
  });
}

/** Parse a JSON object body. Empty body -> {}. Malformed JSON -> 400. */
async function readJson(req) {
  const text = await readBody(req);
  if (text.trim() === '') return {};
  let parsed;
  try {
    parsed = JSON.parse(text);
  } catch {
    throw new HttpError(400, 'INVALID_JSON', '请求体不是合法的 JSON');
  }
  if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw validationError('请求体必须是 JSON 对象');
  }
  return parsed;
}

function isUniqueUsernameError(err) {
  return (
    Boolean(err) &&
    (err.errcode === 2067 || /UNIQUE constraint failed: users\.username/i.test(String(err.message)))
  );
}

/** Resolve the authenticated user from the Authorization header or throw 401. */
function requireUser(req, ctx) {
  const token = extractBearerToken(req.headers.authorization);
  if (!token) throw unauthorized();
  const payload = verifyToken(token, ctx.authSecret);
  if (!payload) throw unauthorized();
  const row = findUserById(ctx.db, payload.sub);
  if (!row) throw unauthorized();
  return row;
}

function handleHealth(req, res, ctx) {
  sendJson(res, 200, { status: 'ok', time: ctx.now(), version: API_VERSION });
}

async function handleRegister(req, res, ctx) {
  const body = await readJson(req);

  const username = typeof body.username === 'string' ? body.username.trim() : '';
  if (!USERNAME_RE.test(username)) {
    throw validationError('用户名需为 3-20 位字母、数字或下划线');
  }

  const password = body.password;
  if (typeof password !== 'string' || password.length < 6 || password.length > 64) {
    throw validationError('密码长度需为 6-64 位');
  }

  let nickname = username;
  if (body.nickname !== undefined && body.nickname !== null) {
    if (typeof body.nickname !== 'string') throw validationError('昵称必须是字符串');
    const trimmed = body.nickname.trim();
    if (trimmed.length > MAX_NICKNAME) throw validationError('昵称最多 30 个字符');
    if (trimmed.length > 0) nickname = trimmed;
  }

  const { hash, salt } = hashPassword(password);
  let row;
  try {
    row = insertUser(ctx.db, {
      username,
      passwordHash: hash,
      passwordSalt: salt,
      nickname,
      createdAt: ctx.now(),
    });
  } catch (err) {
    if (isUniqueUsernameError(err)) throw new HttpError(409, 'USERNAME_TAKEN', '用户名已存在');
    throw err;
  }
  sendJson(res, 201, toPublicUser(row));
}

async function handleLogin(req, res, ctx) {
  const body = await readJson(req);
  if (
    typeof body.username !== 'string' ||
    typeof body.password !== 'string' ||
    body.username.trim() === '' ||
    body.password === ''
  ) {
    throw validationError('请输入用户名和密码');
  }

  const username = body.username.trim();
  const password = body.password;
  const now = ctx.now();
  const row = findUserByUsername(ctx.db, username);

  if (!row) {
    // Burn comparable scrypt work so unknown usernames don't stand out by timing.
    verifyPassword(password, '0'.repeat(128), '0'.repeat(32));
    throw invalidCredentials();
  }

  const ok = verifyPassword(password, row.password_hash, row.password_salt);
  recordLoginLog(ctx.db, { userId: row.id, ok, at: now, ip: ctx.ip });
  if (!ok) throw invalidCredentials();

  markLoginSuccess(ctx.db, { userId: row.id, at: now });
  const updated = findUserById(ctx.db, row.id);
  const { token, expiresAt } = issueToken(updated, ctx.authSecret, now);
  sendJson(res, 200, { token, expiresAt, user: toPublicUser(updated) });
}

function handleGetMe(req, res, ctx) {
  const row = requireUser(req, ctx);
  sendJson(res, 200, toPublicUser(row));
}

async function handlePatchMe(req, res, ctx) {
  const row = requireUser(req, ctx);
  const body = await readJson(req);
  const fields = {};

  if (Object.hasOwn(body, 'nickname')) {
    if (typeof body.nickname !== 'string') throw validationError('昵称必须是字符串');
    const nickname = body.nickname.trim();
    if (nickname.length === 0 || nickname.length > MAX_NICKNAME) {
      throw validationError('昵称需为 1-30 个字符');
    }
    fields.nickname = nickname;
  }

  if (Object.hasOwn(body, 'email')) {
    if (body.email === null) {
      fields.email = null;
    } else if (typeof body.email !== 'string') {
      throw validationError('邮箱格式不正确');
    } else {
      const email = body.email.trim();
      if (email === '') fields.email = null;
      else if (email.length > MAX_EMAIL || !EMAIL_RE.test(email)) {
        throw validationError('邮箱格式不正确');
      } else fields.email = email;
    }
  }

  if (Object.hasOwn(body, 'bio')) {
    if (typeof body.bio !== 'string') throw validationError('简介必须是字符串');
    const bio = body.bio.trim();
    if (bio.length > MAX_BIO) throw validationError('简介最多 500 个字符');
    fields.bio = bio;
  }

  const updated = updateUserProfile(ctx.db, row.id, fields);
  sendJson(res, 200, toPublicUser(updated));
}

async function handleChangePassword(req, res, ctx) {
  const row = requireUser(req, ctx);
  const body = await readJson(req);

  const oldPassword = body.oldPassword;
  const newPassword = body.newPassword;
  if (typeof oldPassword !== 'string' || oldPassword.length === 0) {
    throw validationError('请输入原密码');
  }
  if (typeof newPassword !== 'string' || newPassword.length < 6 || newPassword.length > 64) {
    throw validationError('新密码长度需为 6-64 位');
  }

  if (!verifyPassword(oldPassword, row.password_hash, row.password_salt)) {
    throw new HttpError(401, 'INVALID_CREDENTIALS', '原密码错误');
  }

  const { hash, salt } = hashPassword(newPassword);
  updateUserPassword(ctx.db, row.id, { passwordHash: hash, passwordSalt: salt });
  sendJson(res, 200, { ok: true });
}

const ROUTES = new Map([
  ['/api/health', { GET: handleHealth }],
  ['/api/auth/register', { POST: handleRegister }],
  ['/api/auth/login', { POST: handleLogin }],
  ['/api/me', { GET: handleGetMe, PATCH: handlePatchMe }],
  ['/api/auth/change-password', { POST: handleChangePassword }],
]);

/**
 * Build the node:http request listener.
 * @param {object} opts
 * @param {import('node:sqlite').DatabaseSync} opts.db
 * @param {string} opts.authSecret
 * @param {(line: string) => void} [opts.log] access log sink: method, path and status only
 * @param {() => number} [opts.now] clock (epoch ms) for tests
 */
export function createRequestHandler({ db, authSecret, log = console.log, now = () => Date.now() }) {
  return function handler(req, res) {
    const method = (req.method || 'GET').toUpperCase();
    let pathname = '/';
    try {
      pathname = new URL(req.url || '/', 'http://localhost').pathname;
    } catch {
      pathname = '/';
    }
    if (pathname.length > 1 && pathname.endsWith('/')) pathname = pathname.slice(0, -1);

    const ctx = { db, authSecret, now, ip: req.socket?.remoteAddress ?? null };

    res.on('finish', () => {
      try {
        log(`${method} ${pathname} ${res.statusCode}`);
      } catch {
        // Logging must never break a response.
      }
    });

    const run = async () => {
      if (method === 'OPTIONS') {
        res.writeHead(204, baseHeaders());
        res.end();
        return;
      }
      const route = ROUTES.get(pathname);
      if (!route) throw new HttpError(404, 'NOT_FOUND', '接口不存在');
      const fn = route[method];
      if (!fn) {
        res.setHeader('Allow', Object.keys(route).join(', '));
        throw new HttpError(405, 'METHOD_NOT_ALLOWED', '不支持的请求方法');
      }
      await fn(req, res, ctx);
    };

    run().catch((err) => {
      if (res.headersSent) {
        res.destroy();
        return;
      }
      if (err instanceof HttpError) {
        sendError(res, err.status, err.code, err.message);
        return;
      }
      try {
        log(`ERROR ${method} ${pathname}: ${err && err.message ? err.message : 'unknown error'}`);
      } catch {
        // ignore logging failure
      }
      sendError(res, 500, 'INTERNAL_ERROR', '服务器内部错误');
    });
  };
}
