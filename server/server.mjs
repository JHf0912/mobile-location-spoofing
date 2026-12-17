#!/usr/bin/env node
/**
 * Agentero zero-dependency authentication server.
 *
 * Run from the repository root:  node server/server.mjs
 * Env: PORT (default 8000), HOST (default 0.0.0.0),
 *      DB_PATH (default ./server/data/app.db), AUTH_SECRET (dev fallback + warning).
 */
import http from 'node:http';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { openDatabase } from './src/db.mjs';
import { createRequestHandler } from './src/router.mjs';

export const SERVER_VERSION = '1.0.0';
export const DEV_AUTH_SECRET = 'agentero-dev-secret-change-me';

const HERE = path.dirname(fileURLToPath(import.meta.url));
export const DEFAULT_DB_PATH = path.join(HERE, 'data', 'app.db');

export function resolveAuthSecret(explicit) {
  if (typeof explicit === 'string' && explicit.length > 0) return explicit;
  if (process.env.AUTH_SECRET) return process.env.AUTH_SECRET;
  console.warn(
    '[auth-server] 警告: 未设置 AUTH_SECRET，正在使用不安全的开发默认密钥；生产环境请设置 AUTH_SECRET。',
  );
  return DEV_AUTH_SECRET;
}

/**
 * Create the app object (DB + request handler) without listening.
 * Useful for tests: call app.handler with an http server and app.close() when done.
 */
export function createApp(options = {}) {
  const dbPath = options.dbPath ?? DEFAULT_DB_PATH;
  const authSecret = options.authSecret ?? resolveAuthSecret();
  const log = options.log ?? ((line) => console.log(line));
  const db = openDatabase(dbPath);
  const handler = createRequestHandler({ db, authSecret, log });
  return {
    db,
    handler,
    close() {
      try {
        db.close();
      } catch {
        // Already closed.
      }
    },
  };
}

/**
 * Start the HTTP server. Resolves once listening; returns { server, app, port, url, close }.
 * Pass port: 0 to get an ephemeral port (read the actual port from the result or server.address()).
 */
export async function startServer(options = {}) {
  const { port = 8000, host = '0.0.0.0' } = options;
  const app = createApp(options);
  const server = http.createServer(app.handler);

  try {
    await new Promise((resolve, reject) => {
      const onError = (err) => reject(err);
      server.once('error', onError);
      server.listen(port, host, () => {
        server.off('error', onError);
        resolve();
      });
    });
  } catch (err) {
    app.close();
    throw err;
  }

  const address = server.address();
  const actualPort = address && typeof address === 'object' ? address.port : port;
  const displayHost = host === '0.0.0.0' || host === '::' ? '127.0.0.1' : host;
  const hostForUrl = displayHost.includes(':') ? `[${displayHost}]` : displayHost;

  return {
    server,
    app,
    port: actualPort,
    url: `http://${hostForUrl}:${actualPort}`,
    async close() {
      const closed = new Promise((resolve) => server.close(() => resolve()));
      server.closeAllConnections?.();
      await closed;
      app.close();
    },
  };
}

async function main() {
  const rawPort = process.env.PORT;
  const port = rawPort === undefined || rawPort === '' ? 8000 : Number(rawPort);
  if (!Number.isInteger(port) || port < 0 || port > 65535) {
    throw new Error(`PORT 无效: ${rawPort}`);
  }
  const host = process.env.HOST || '0.0.0.0';
  const dbPath = process.env.DB_PATH ? path.resolve(process.env.DB_PATH) : DEFAULT_DB_PATH;

  const authSecret = resolveAuthSecret(process.env.AUTH_SECRET);
  const srv = await startServer({ port, host, dbPath, authSecret });
  console.log(`[auth-server] listening on ${srv.url} (host ${host}, db ${dbPath})`);

  let stopping = false;
  const shutdown = async (signal) => {
    if (stopping) return;
    stopping = true;
    console.log(`[auth-server] ${signal} received, shutting down`);
    try {
      await srv.close();
    } finally {
      process.exit(0);
    }
  };
  process.on('SIGINT', () => void shutdown('SIGINT'));
  process.on('SIGTERM', () => void shutdown('SIGTERM'));
}

const isDirectRun = (() => {
  try {
    return process.argv[1] ? pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url : false;
  } catch {
    return false;
  }
})();

if (isDirectRun) {
  main().catch((err) => {
    console.error(`[auth-server] 启动失败: ${err && err.message ? err.message : err}`);
    process.exitCode = 1;
  });
}
