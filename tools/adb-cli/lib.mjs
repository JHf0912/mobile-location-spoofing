/**
 * Pure helpers for the ADB companion CLI. Kept free of child_process/fs so they are cheap to unit
 * test with `node --test`.
 */

/** Device states `adb devices` can print as the second column. */
const DEVICE_STATES = new Set([
  'device',
  'offline',
  'unauthorized',
  'bootloader',
  'recovery',
  'sideload',
  'connecting',
  'authorizing',
  'host',
  'rescue',
  'no permissions',
]);

/**
 * Parses `adb devices -l` output into `[{serial, state, model, product, device}]`.
 * Any `key:value` columns (`product:`, `model:`, `device:`, `transport_id:`) are kept as-is;
 * `transport_id` is harmless extra data. Daemon banner lines are ignored.
 *
 * @param {string} text
 * @returns {Array<{serial: string, state: string, model: string|null, product: string|null, device: string|null}>}
 */
export function parseAdbDevices(text) {
  if (typeof text !== 'string') return [];
  const devices = [];

  for (const rawLine of text.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line) continue;
    if (/^List of devices attached/i.test(line)) continue;
    if (line.startsWith('*')) continue; // e.g. "* daemon started successfully"
    if (/^adb server/i.test(line)) continue;

    const parts = line.split(/\s+/);
    if (parts.length < 2) continue;

    const serial = parts[0];
    let index = 1;
    let state;

    if (parts[index] === 'no' && parts[index + 1] === 'permissions') {
      state = 'no permissions';
      index += 2;
      // adb may append "(user in plugdev group; are your udev rules wrong?)" after it.
      while (index < parts.length && parts[index].startsWith('(')) index += 1;
    } else {
      state = parts[index];
      index += 1;
    }

    if (!state) continue;
    const entry = { serial, state, model: null, product: null, device: null };
    for (; index < parts.length; index += 1) {
      const match = /^([A-Za-z0-9_-]+):(.*)$/.exec(parts[index]);
      if (match) entry[match[1]] = match[2];
    }
    devices.push(entry);
  }

  return devices;
}

/**
 * Reads `<trkpt lat=".." lon="..">` and `<rtept ...>` elements from GPX XML in document order.
 * Values that are missing, non-numeric, or out of range are skipped rather than failing the run.
 *
 * @param {string} xml
 * @returns {Array<[number, number]>}
 */
export function parseGpxPoints(xml) {
  if (typeof xml !== 'string') return [];
  const points = [];
  const tagPattern = /<(?:trkpt|rtept)\b[^>]*>/gi;
  let match;
  while ((match = tagPattern.exec(xml)) !== null) {
    const tag = match[0];
    const latitudeText = readAttribute(tag, 'lat');
    const longitudeText = readAttribute(tag, 'lon');
    if (latitudeText == null || longitudeText == null) continue;
    if (latitudeText === '' || longitudeText === '') continue;
    const latitude = Number(latitudeText);
    const longitude = Number(longitudeText);
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) continue;
    if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) continue;
    points.push([latitude, longitude]);
  }
  return points;
}

function readAttribute(tag, name) {
  const pattern = new RegExp(`${name}\\s*=\\s*(?:"([^"]*)"|'([^']*)')`, 'i');
  const match = pattern.exec(tag);
  if (!match) return null;
  return match[1] !== undefined ? match[1] : match[2];
}

/**
 * Builds the deep link consumed by the app's `mobilespoofing://set` handler.
 * @param {number|string} lat
 * @param {number|string} lng
 * @param {boolean} [start]
 * @returns {string}
 */
export function buildSetUrl(lat, lng, start = false) {
  const latitude = Number(lat);
  const longitude = Number(lng);
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) {
    throw new TypeError('lat/lng must be finite numbers');
  }
  if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
    throw new RangeError('lat must be -90..90 and lng -180..180');
  }
  return `mobilespoofing://set?lat=${latitude}&lng=${longitude}&start=${start ? 1 : 0}`;
}

/**
 * Builds the `adb shell am start ...` argument array for a route deep link.
 *
 * The URL and JSON payload are wrapped in single quotes because adb joins its argv into one
 * command string that the device-side `sh` re-parses: an unquoted `&` or `[` would be interpreted
 * there. The returned array is passed directly to `spawnSync(adb, ...)` (after any `-s SERIAL`).
 *
 * @param {Array<[number, number]>} points
 * @returns {string[]}
 */
export function buildRouteArgs(points) {
  if (!Array.isArray(points) || points.length < 2) {
    throw new RangeError('a route needs at least 2 points');
  }
  if (points.length > 500) {
    throw new RangeError('a route supports at most 500 points');
  }
  const normalized = points.map((pair) => {
    if (!Array.isArray(pair) || pair.length < 2) {
      throw new RangeError('each point must be [lat, lng]');
    }
    const latitude = Number(pair[0]);
    const longitude = Number(pair[1]);
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) {
      throw new RangeError('each point must be a finite [lat, lng] pair');
    }
    if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
      throw new RangeError('lat must be -90..90 and lng -180..180');
    }
    return [latitude, longitude];
  });

  const json = JSON.stringify(normalized);
  return [
    'shell',
    'am',
    'start',
    '-a',
    'android.intent.action.VIEW',
    '-d',
    remoteQuote('mobilespoofing://route'),
    '--es',
    'routeJson',
    remoteQuote(json),
  ];
}

/** Wraps a value in single quotes for the device-side shell. */
export function remoteQuote(value) {
  return `'${String(value).replace(/'/g, `'\\''`)}'`;
}

export { DEVICE_STATES };
