// Per-device keys. Each app install makes a random key on first launch and sends it
// as X-Device-Key. Only keys in devices.json are served; unknown keys are recorded in
// pending.json so an admin can approve them with `node admin.js approve <code>`.
const fs = require('fs');
const path = require('path');

const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, 'data'));
const DEVICES = path.join(DATA_DIR, 'devices.json');
const PENDING = path.join(DATA_DIR, 'pending.json');
const SEEN = path.join(DATA_DIR, 'seen.json');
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

// A key counts as approved only if it has our format AND is an own property of the
// approved map — never a built-in like "constructor" or "__proto__".
function isApproved(key) { return KEY_RE.test(key) && Object.hasOwn(approved(), key); }

// Pending writes are throttled per key so a blocked app polling doesn't hammer the disk.
const lastNoted = new Map();
function notePending(key, name, ip, version) {
  const now = Date.now();
  if (now - (lastNoted.get(key) || 0) < 60_000) return;
  lastNoted.set(key, now);
  const p = read(PENDING);
  const iso = new Date(now).toISOString();
  p[key] = { code: codeOf(key), name: name || p[key]?.name || '', ip, version: version || p[key]?.version || '', firstSeen: p[key]?.firstSeen || iso, lastSeen: iso };
  write(PENDING, p);
}

// Last activity of approved devices, kept apart from devices.json so approvals stay readable.
let seen = read(SEEN);
let seenDirty = false;
function noteSeen(key, name, ip, version) {
  const s = seen[key] || {};
  const now = new Date().toISOString();
  if (s.ip !== ip || s.version !== version || !s.lastSeen || Date.now() - Date.parse(s.lastSeen) > 60_000) {
    seen[key] = { name: name || s.name || '', ip, version: version || s.version || '', firstSeen: s.firstSeen || now, lastSeen: now };
    seenDirty = true;
  }
}
setInterval(() => { if (seenDirty) { seenDirty = false; write(SEEN, seen); } }, 15_000).unref();

/** Returns { ok: true, device } or { ok: false, status, body }. */
function check(key, name, ip, version) {
  if (!key) return { ok: false, status: 401, body: { error: 'device_key_missing' } };
  if (!KEY_RE.test(key)) return { ok: false, status: 401, body: { error: 'device_key_invalid' } };
  const d = isApproved(key) ? approved()[key] : undefined;
  if (d) { noteSeen(key, name, ip, version); return { ok: true, device: d }; }
  notePending(key, name, ip, version);
  return { ok: false, status: 403, body: { error: 'device_not_approved', code: codeOf(key) } };
}

// --- admin operations (used by admin.js and the in-app admin screen) ---------
const byCode = (obj, code) => Object.keys(obj).filter((k) => codeOf(k) === String(code || '').toUpperCase());
function one(obj, code) {
  const keys = byCode(obj, code);
  if (keys.length !== 1) throw new Error(keys.length ? 'code_ambiguous' : 'code_not_found');
  return keys[0];
}
function listAll() {
  const a = read(DEVICES), p = read(PENDING);
  return {
    pending: Object.entries(p).map(([k, v]) => ({ code: codeOf(k), name: v.name || '', ip: v.ip || '', version: v.version || '', firstSeen: v.firstSeen || '', lastSeen: v.lastSeen || '' }))
      .sort((x, y) => y.lastSeen.localeCompare(x.lastSeen)),
    approved: Object.entries(a).map(([k, v]) => ({ code: codeOf(k), label: v.label || '', name: v.name || seen[k]?.name || '', admin: !!v.admin, kids: !!v.kids, approvedAt: v.approvedAt || '',
      ip: seen[k]?.ip || '', version: seen[k]?.version || '', lastSeen: seen[k]?.lastSeen || '' }))
      .sort((x, y) => (y.lastSeen || y.approvedAt).localeCompare(x.lastSeen || x.approvedAt)),
  };
}
function approve(code, label) {
  const p = read(PENDING); const key = one(p, code); const a = read(DEVICES);
  a[key] = { label: label || p[key].name || '', name: p[key].name || '', approvedAt: new Date().toISOString() };
  write(DEVICES, a); delete p[key]; write(PENDING, p);
  return a[key];
}
function deny(code) { const p = read(PENDING); const key = one(p, code); delete p[key]; write(PENDING, p); lastNoted.delete(key); }
function revoke(code, selfKey) {
  const a = read(DEVICES); const key = one(a, code);
  if (key === selfKey) throw new Error('cannot_revoke_self');
  const gone = a[key]; delete a[key]; write(DEVICES, a); return gone;
}
function setAdmin(code, on, selfKey) {
  const a = read(DEVICES); const key = one(a, code);
  if (key === selfKey && !on) throw new Error('cannot_unadmin_self');
  a[key].admin = !!on; write(DEVICES, a);
}
function setKids(code, on) { const a = read(DEVICES); const key = one(a, code); a[key].kids = !!on; write(DEVICES, a); }
function rename(code, label) { const a = read(DEVICES); const key = one(a, code); a[key].label = String(label || '').slice(0, 60); write(DEVICES, a); }

module.exports = { DATA_DIR, DEVICES, PENDING, read, write, check, approved, isApproved, codeOf, listAll, approve, deny, revoke, rename, setAdmin, setKids, seen: () => seen };
