import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildRouteArgs,
  buildSetUrl,
  parseAdbDevices,
  parseGpxPoints,
  remoteQuote,
} from '../lib.mjs';

test('parseAdbDevices parses serial, state and -l properties', () => {
  const output = [
    'List of devices attached',
    'R58M12ABC\tdevice product:beyond1 model:SM_G9730 device:beyond1 transport_id:1',
    '192.168.1.2:5555\tdevice',
    'emulator-5554\toffline',
    '',
  ].join('\n');

  const devices = parseAdbDevices(output);

  assert.equal(devices.length, 3);
  assert.deepEqual(devices[0], {
    serial: 'R58M12ABC',
    state: 'device',
    model: 'SM_G9730',
    product: 'beyond1',
    device: 'beyond1',
    transport_id: '1',
  });
  assert.equal(devices[1].serial, '192.168.1.2:5555');
  assert.equal(devices[1].state, 'device');
  assert.equal(devices[2].state, 'offline');
});

test('parseAdbDevices handles unauthorized and no-permissions states', () => {
  const output = [
    'List of devices attached',
    'ABCD1234\tunauthorized usb:1-1 transport_id:9',
    'EFGH5678\tno permissions (user in plugdev group; are your udev rules wrong?)',
    '',
  ].join('\n');

  const devices = parseAdbDevices(output);
  assert.equal(devices.length, 2);
  assert.equal(devices[0].state, 'unauthorized');
  assert.equal(devices[0].transport_id, '9');
  assert.equal(devices[1].state, 'no permissions');
});

test('parseAdbDevices ignores banners and garbage', () => {
  assert.deepEqual(parseAdbDevices('* daemon started successfully\nadb server version (41)\n'), []);
  assert.deepEqual(parseAdbDevices(''), []);
  assert.deepEqual(parseAdbDevices(null), []);
});

test('parseGpxPoints reads trkpt and rtept in document order', () => {
  const xml = `<?xml version="1.0"?>
<gpx>
  <rte>
    <rtept lat="32.1" lon="119.9"></rtept>
  </rte>
  <trk><trkseg>
    <trkpt lon='120.0' lat='32.2' />
    <trkpt lat="-32.3" lon="-120.1"/>
  </trkseg></trk>
</gpx>`;

  assert.deepEqual(parseGpxPoints(xml), [
    [32.1, 119.9],
    [32.2, 120.0],
    [-32.3, -120.1],
  ]);
});

test('parseGpxPoints skips malformed and out-of-range points', () => {
  const xml = `
    <trkpt lat="32.1"/>
    <trkpt lat="abc" lon="119"/>
    <trkpt lat="91" lon="0"/>
    <trkpt lat="0" lon="181"/>
    <rtept lat="1" lon="2"/>`;
  assert.deepEqual(parseGpxPoints(xml), [[1, 2]]);
  assert.deepEqual(parseGpxPoints(''), []);
});

test('buildSetUrl encodes the set link and start flag', () => {
  assert.equal(
    buildSetUrl('32.4698', '119.9402', false),
    'mobilespoofing://set?lat=32.4698&lng=119.9402&start=0',
  );
  assert.equal(
    buildSetUrl(32.4698, 119.9402, true),
    'mobilespoofing://set?lat=32.4698&lng=119.9402&start=1',
  );
});

test('buildSetUrl rejects non-finite and out-of-range values', () => {
  assert.throws(() => buildSetUrl('NaN', '1'), TypeError);
  assert.throws(() => buildSetUrl('1', 'Infinity'), TypeError);
  assert.throws(() => buildSetUrl('91', '0'), RangeError);
  assert.throws(() => buildSetUrl('0', '181'), RangeError);
});

test('buildRouteArgs produces a quoted am start command', () => {
  const args = buildRouteArgs([
    [32.1, 119.9],
    [32.2, 120.0],
  ]);

  assert.deepEqual(args, [
    'shell',
    'am',
    'start',
    '-a',
    'android.intent.action.VIEW',
    '-d',
    "'mobilespoofing://route'",
    '--es',
    'routeJson',
    "'[[32.1,119.9],[32.2,120]]'",
  ]);
});

test('buildRouteArgs JSON round-trips and rejects too few points', () => {
  const args = buildRouteArgs([[1, 2], [3, 4]]);
  const jsonArg = args[args.length - 1];
  assert.deepEqual(JSON.parse(jsonArg.slice(1, -1)), [[1, 2], [3, 4]]);

  assert.throws(() => buildRouteArgs([[1, 2]]), RangeError);
  assert.throws(() => buildRouteArgs([]), RangeError);
  assert.throws(() => buildRouteArgs([[91, 2], [3, 4]]), RangeError);
});

test('remoteQuote escapes embedded single quotes', () => {
  assert.equal(remoteQuote("a'b"), "'a'\\''b'");
});
