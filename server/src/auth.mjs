/**
 * Password hashing and stateless bearer tokens, built on node:crypto only.
 *
 * Password hash: scryptSync(password, 16-byte random salt as hex, 64 bytes) -> hex.
 * Token: base64url(JSON payload {sub,username,exp}) + "." + base64url(HMAC-SHA256(secret, part1)).
 */
import { createHmac, randomBytes, scryptSync, timingSafeEqual } from 'node:crypto';

export const TOKEN_TTL_MS = 7 * 24 * 60 * 60 * 1000;
export const SCRYPT_KEY_LENGTH = 64;
export const SCRYPT_SALT_BYTES = 16;

/** Hash a password with a fresh random salt. Returns hex-encoded {hash, salt}. */
export function hashPassword(password) {
  const salt = randomBytes(SCRYPT_SALT_BYTES).toString('hex');
  const hash = scryptSync(password, salt, SCRYPT_KEY_LENGTH).toString('hex');
  return { hash, salt };
}

/** Constant-time verification of a password against a stored hex hash + salt. */
export function verifyPassword(password, expectedHashHex, saltHex) {
  try {
    if (typeof expectedHashHex !== 'string' || typeof saltHex !== 'string') return false;
    const expected = Buffer.from(expectedHashHex, 'hex');
    if (expected.length !== SCRYPT_KEY_LENGTH) return false;
    const actual = scryptSync(password, saltHex, SCRYPT_KEY_LENGTH);
    return timingSafeEqual(actual, expected);
  } catch {
    return false;
  }
}

/** Sign a JSON payload as a compact JWT-like token: <base64url payload>.<base64url HMAC>. */
export function signToken(payload, secret) {
  const part1 = Buffer.from(JSON.stringify(payload), 'utf8').toString('base64url');
  const signature = createHmac('sha256', secret).update(part1).digest('base64url');
  return `${part1}.${signature}`;
}

/**
 * Verify a token's shape, HMAC-SHA256 signature and exp. Returns the payload
 * object, or null for anything invalid/expired.
 */
export function verifyToken(token, secret) {
  if (typeof token !== 'string' || token.length === 0 || token.length > 4096) return null;
  const dot = token.indexOf('.');
  if (dot <= 0 || dot !== token.lastIndexOf('.')) return null;
  const part1 = token.slice(0, dot);
  const signature = token.slice(dot + 1);
  if (!part1 || !signature) return null;

  const expected = createHmac('sha256', secret).update(part1).digest();
  let actual;
  try {
    actual = Buffer.from(signature, 'base64url');
  } catch {
    return null;
  }
  if (actual.length !== expected.length || !timingSafeEqual(actual, expected)) return null;

  let payload;
  try {
    payload = JSON.parse(Buffer.from(part1, 'base64url').toString('utf8'));
  } catch {
    return null;
  }
  if (payload === null || typeof payload !== 'object' || Array.isArray(payload)) return null;
  if (typeof payload.sub !== 'number' || !Number.isInteger(payload.sub)) return null;
  if (typeof payload.username !== 'string') return null;
  if (typeof payload.exp !== 'number' || !Number.isFinite(payload.exp)) return null;
  if (payload.exp <= Date.now()) return null;
  return payload;
}

/** Issue the 7-day bearer token for a user row. */
export function issueToken(user, secret, now = Date.now()) {
  const expiresAt = now + TOKEN_TTL_MS;
  const token = signToken({ sub: user.id, username: user.username, exp: expiresAt }, secret);
  return { token, expiresAt };
}

/** Extract the token from an Authorization header (scheme is case-insensitive). */
export function extractBearerToken(header) {
  if (typeof header !== 'string') return null;
  const match = /^Bearer[ \t]+(\S+)$/i.exec(header.trim());
  if (!match) return null;
  return match[1];
}
