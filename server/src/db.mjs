/**
 * SQLite access layer for the Agentero auth server.
 *
 * Uses Node 24's built-in `node:sqlite` (DatabaseSync), so the server has no
 * npm dependencies. Every statement is prepared with bound parameters; user
 * input is never interpolated into SQL text (only constant column names from
 * the fixed whitelist in updateUserProfile are joined into the SET clause).
 */
import { mkdirSync } from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';

export const SCHEMA_VERSION = 1;

const SCHEMA_V1 = `
CREATE TABLE users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  username TEXT NOT NULL UNIQUE COLLATE NOCASE,
  password_hash TEXT NOT NULL,
  password_salt TEXT NOT NULL,
  nickname TEXT NOT NULL,
  email TEXT,
  bio TEXT NOT NULL DEFAULT '',
  created_at INTEGER NOT NULL,
  last_login_at INTEGER
);

CREATE TABLE login_logs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id),
  ok INTEGER NOT NULL,
  at INTEGER NOT NULL,
  ip TEXT
);

CREATE INDEX idx_login_logs_user_id ON login_logs(user_id);
`;

/**
 * Open a SQLite database file (or ':memory:') and bring it to the current schema.
 * Creates the parent directory for a file path if it does not exist yet.
 */
export function openDatabase(dbPath) {
  if (dbPath !== ':memory:') {
    mkdirSync(path.dirname(path.resolve(dbPath)), { recursive: true });
  }
  const db = new DatabaseSync(dbPath);
  db.exec('PRAGMA journal_mode = WAL;');
  db.exec('PRAGMA busy_timeout = 5000;');
  db.exec('PRAGMA foreign_keys = ON;');
  migrate(db);
  return db;
}

/** Apply pending schema migrations, tracked with PRAGMA user_version. */
export function migrate(db) {
  const version = Number(db.prepare('PRAGMA user_version').get()?.user_version ?? 0);
  if (version > SCHEMA_VERSION) {
    throw new Error(
      `database schema version ${version} is newer than this server supports (${SCHEMA_VERSION})`,
    );
  }
  if (version === SCHEMA_VERSION) return;

  db.exec('BEGIN IMMEDIATE');
  try {
    if (version < 1) db.exec(SCHEMA_V1);
    db.exec(`PRAGMA user_version = ${SCHEMA_VERSION}`);
    db.exec('COMMIT');
  } catch (err) {
    try {
      db.exec('ROLLBACK');
    } catch {
      // Ignore a failed rollback and surface the original error.
    }
    throw err;
  }
}

/** Map a raw users row to the public API user object (never exposes hashes). */
export function toPublicUser(row) {
  return {
    id: row.id,
    username: row.username,
    nickname: row.nickname,
    email: row.email ?? null,
    bio: row.bio,
    createdAt: row.created_at,
    lastLoginAt: row.last_login_at ?? null,
  };
}

export function findUserByUsername(db, username) {
  return db.prepare('SELECT * FROM users WHERE username = ?').get(username) ?? null;
}

export function findUserById(db, id) {
  return db.prepare('SELECT * FROM users WHERE id = ?').get(id) ?? null;
}

export function insertUser(db, { username, passwordHash, passwordSalt, nickname, createdAt }) {
  const info = db
    .prepare(
      'INSERT INTO users (username, password_hash, password_salt, nickname, created_at) VALUES (?, ?, ?, ?, ?)',
    )
    .run(username, passwordHash, passwordSalt, nickname, createdAt);
  return findUserById(db, Number(info.lastInsertRowid));
}

export function recordLoginLog(db, { userId, ok, at, ip = null }) {
  db.prepare('INSERT INTO login_logs (user_id, ok, at, ip) VALUES (?, ?, ?, ?)').run(
    userId,
    ok ? 1 : 0,
    at,
    ip,
  );
}

export function markLoginSuccess(db, { userId, at }) {
  db.prepare('UPDATE users SET last_login_at = ? WHERE id = ?').run(at, userId);
}

export function updateUserProfile(db, userId, fields) {
  const sets = [];
  const params = [];
  if (Object.hasOwn(fields, 'nickname')) {
    sets.push('nickname = ?');
    params.push(fields.nickname);
  }
  if (Object.hasOwn(fields, 'email')) {
    sets.push('email = ?');
    params.push(fields.email);
  }
  if (Object.hasOwn(fields, 'bio')) {
    sets.push('bio = ?');
    params.push(fields.bio);
  }
  if (sets.length === 0) return findUserById(db, userId);
  params.push(userId);
  db.prepare(`UPDATE users SET ${sets.join(', ')} WHERE id = ?`).run(...params);
  return findUserById(db, userId);
}

export function updateUserPassword(db, userId, { passwordHash, passwordSalt }) {
  db.prepare(
    'UPDATE users SET password_hash = ?, password_salt = ? WHERE id = ?',
  ).run(passwordHash, passwordSalt, userId);
}
