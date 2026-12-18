#!/usr/bin/env node
/**
 * Zero-dependency ADB companion for the mobile-location-spoofing app.
 *
 * It only drives the app through its public deep links (`mobilespoofing://set`, `mobilespoofing://route`).
 * No root, no Xposed, no instrumentation: anything it can do, a user could do by tapping the app.
 *
 * Usage:
 *   node tools/adb-cli/cli.mjs devices
 *   node tools/adb-cli/cli.mjs set-point --lat 32.4698 --lng 119.9402 [--start] [--device SERIAL] [--adb PATH]
 *   node tools/adb-cli/cli.mjs route --file route.gpx [--device SERIAL] [--adb PATH]
 *   node tools/adb-cli/cli.mjs report --json report.json [--device SERIAL] [--adb PATH]
 */
import { spawnSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { parseArgs } from 'node:util';
import { buildRouteArgs, buildSetUrl, parseAdbDevices, parseGpxPoints, remoteQuote } from './lib.mjs';

const USAGE = `mobile-location-spoofing adb-cli

Commands:
  devices                                  List attached devices as JSON
  set-point --lat N --lng N [--start]      Set one static location (optionally start)
  route --file route.gpx                   Load every <trkpt>/<rtept> as a route
  report --json report.json                Write devices + run summary as JSON

Common options:
  --device SERIAL   Target one device (passed to adb -s)
  --adb PATH        adb executable (default: $ADB or "adb")
  -h, --help        Show this help
`;

const OPTIONS = {
  lat: { type: 'string' },
  lng: { type: 'string' },
  start: { type: 'boolean', default: false },
  file: { type: 'string' },
  json: { type: 'string' },
  results: { type: 'string' },
  device: { type: 'string' },
  adb: { type: 'string' },
  help: { type: 'boolean', short: 'h', default: false },
};

function resolveAdb(values) {
  return values.adb || process.env.ADB || 'adb';
}

function withDevice(values, args) {
  return values.device ? ['-s', values.device, ...args] : args;
}

function runAdb(adbPath, args) {
  const result = spawnSync(adbPath, args, { encoding: 'utf8' });
  if (result.error) {
    return {
      ok: false,
      status: null,
      stdout: result.stdout ?? '',
      stderr: result.stderr ?? '',
      error: result.error.message,
    };
  }
  return {
    ok: result.status === 0,
    status: result.status,
    stdout: result.stdout ?? '',
    stderr: result.stderr ?? '',
  };
}

function printJson(value) {
  process.stdout.write(`${JSON.stringify(value, null, 2)}\n`);
}

function fail(error) {
  printJson({ ok: false, error });
  process.exitCode = 1;
}

function runDevices(values) {
  const adb = resolveAdb(values);
  const result = runAdb(adb, ['devices', '-l']);
  if (!result.ok) {
    return {
      ok: false,
      adb,
      error: result.error ?? (result.stderr.trim() || 'adb devices failed'),
      raw: result,
    };
  }
  return { ok: true, adb, devices: parseAdbDevices(result.stdout) };
}

function commandDevices(values) {
  const outcome = runDevices(values);
  if (!outcome.ok) {
    fail(outcome.error);
    return;
  }
  printJson(outcome.devices);
}

function commandSetPoint(values) {
  if (values.lat == null || values.lng == null) {
    fail('--lat and --lng are required');
    return;
  }

  let url;
  try {
    url = buildSetUrl(values.lat, values.lng, Boolean(values.start));
  } catch (error) {
    fail(error.message);
    return;
  }

  const adb = resolveAdb(values);
  const args = withDevice(values, [
    'shell',
    'am',
    'start',
    '-a',
    'android.intent.action.VIEW',
    '-d',
    remoteQuote(url),
  ]);
  const result = runAdb(adb, args);
  printJson({
    ok: result.ok,
    adb,
    device: values.device ?? null,
    url,
    exitCode: result.status,
    stdout: result.stdout.trim(),
    stderr: result.stderr.trim(),
    ...(result.error ? { error: result.error } : {}),
  });
  if (!result.ok) process.exitCode = 1;
}

function commandRoute(values) {
  if (!values.file) {
    fail('--file is required');
    return;
  }

  let xml;
  try {
    xml = readFileSync(values.file, 'utf8');
  } catch (error) {
    fail(`cannot read ${values.file}: ${error.message}`);
    return;
  }

  const points = parseGpxPoints(xml);
  if (points.length < 2) {
    fail(`GPX contains ${points.length} usable <trkpt>/<rtept> point(s); at least 2 are required`);
    return;
  }

  const adb = resolveAdb(values);
  const args = withDevice(values, buildRouteArgs(points));
  const result = runAdb(adb, args);
  printJson({
    ok: result.ok,
    adb,
    device: values.device ?? null,
    points: points.length,
    exitCode: result.status,
    stdout: result.stdout.trim(),
    stderr: result.stderr.trim(),
    ...(result.error ? { error: result.error } : {}),
  });
  if (!result.ok) process.exitCode = 1;
}

function commandReport(values) {
  const outcome = runDevices(values);
  if (!outcome.ok) {
    fail(outcome.error);
    return;
  }

  let results = [];
  if (values.results) {
    try {
      const parsed = JSON.parse(readFileSync(values.results, 'utf8'));
      results = Array.isArray(parsed) ? parsed : [parsed];
    } catch (error) {
      fail(`cannot read --results ${values.results}: ${error.message}`);
      return;
    }
  }

  const report = {
    generatedAt: new Date().toISOString(),
    adb: outcome.adb,
    devices: outcome.devices,
    summary: {
      deviceCount: outcome.devices.length,
      onlineCount: outcome.devices.filter((device) => device.state === 'device').length,
      resultCount: results.length,
    },
    results,
  };

  if (values.json) {
    try {
      writeFileSync(values.json, `${JSON.stringify(report, null, 2)}\n`, 'utf8');
      report.reportPath = values.json;
    } catch (error) {
      fail(`cannot write ${values.json}: ${error.message}`);
      return;
    }
  }
  printJson(report);
}

function main() {
  let parsed;
  try {
    parsed = parseArgs({ args: process.argv.slice(2), options: OPTIONS, allowPositionals: true });
  } catch (error) {
    fail(error.message);
    process.stderr.write(USAGE);
    return;
  }

  const { values, positionals } = parsed;
  if (values.help || positionals.length === 0) {
    process.stdout.write(USAGE);
    return;
  }

  switch (positionals[0]) {
    case 'devices':
      commandDevices(values);
      break;
    case 'set-point':
      commandSetPoint(values);
      break;
    case 'route':
      commandRoute(values);
      break;
    case 'report':
      commandReport(values);
      break;
    default:
      fail(`unknown command: ${positionals[0]}`);
      process.stderr.write(USAGE);
  }
}

main();
