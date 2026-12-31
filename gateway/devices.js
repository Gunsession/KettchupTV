// Per-device keys. Each app install makes a random key on first launch and sends it
// as X-Device-Key. Only keys in devices.json are served; unknown keys are recorded in
// pending.json so an admin can approve them with `node admin.js approve <code>`.
const fs = require('fs');
const path = require('path');

const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, 'data'));
const DEVICES = path.join(DATA_DIR, 'devices.json');
const PENDING = path.join(DATA_DIR, 'pending.json');
const KEY_RE = /^[a-f0-9]{32,64}$/;

fs.mkdirSync(DATA_DIR, { recursive: true });

function read(file) {
  try { return JSON.parse(fs.readFileSync(file, 'utf8')); } catch (_) { return {}; }
}
function write(file, obj) {
  const tmp = file + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(obj, null, 2));
  fs.renameSync(tmp, file);
}

// Cached by mtime so approvals take effect without a restart.
let cache = { mtime: -1, devices: {} };
function approved() {
  let mtime = 0;
  try { mtime = fs.statSync(DEVICES).mtimeMs; } catch (_) {}
  if (mtime !== cache.mtime) cache = { mtime, devices: read(DEVICES) };
  return cache.devices;
}

const codeOf = (key) => key.slice(0, 6).toUpperCase();

// Pending writes are throttled per key so a blocked app polling doesn't hammer the disk.
const lastNoted = new Map();
function notePending(key, name, ip) {
  const now = Date.now();
  if (now - (lastNoted.get(key) || 0) < 60_000) return;
  lastNoted.set(key, now);
  const p = read(PENDING);
  const iso = new Date(now).toISOString();
  p[key] = { code: codeOf(key), name: name || p[key]?.name || '', ip, firstSeen: p[key]?.firstSeen || iso, lastSeen: iso };
  write(PENDING, p);
}

/** Returns { ok: true, device } or { ok: false, status, body }. */
function check(key, name, ip) {
  if (!key) return { ok: false, status: 401, body: { error: 'device_key_missing' } };
  if (!KEY_RE.test(key)) return { ok: false, status: 401, body: { error: 'device_key_invalid' } };
  const d = approved()[key];
  if (d) return { ok: true, device: d };
  notePending(key, name, ip);
  return { ok: false, status: 403, body: { error: 'device_not_approved', code: codeOf(key) } };
}

module.exports = { DATA_DIR, DEVICES, PENDING, read, write, check, codeOf };
