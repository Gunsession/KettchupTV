// Views and "watching now" per title, from the app's play / ping / stop reports.
// A title is "movie:<id>" or "series:<id>" (episodes count towards their series).
const fs = require('fs');
const path = require('path');
const { DATA_DIR } = require('./devices');

const FILE = path.join(DATA_DIR, 'stats.json');
const KEY_RE = /^(movie|series):[A-Za-z0-9_-]{1,40}$/;
const LIVE_MS = 150_000;           // a device counts as watching for 2.5 min after its last report
const REVIEW_MS = 30 * 60_000;     // the same device replaying a title within 30 min is not a new view

let views = {};
try { views = JSON.parse(fs.readFileSync(FILE, 'utf8')); } catch (_) {}
let dirty = false;
setInterval(() => {
  if (!dirty) return;
  dirty = false;
  const tmp = FILE + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(views));
  fs.renameSync(tmp, FILE);
}, 30_000).unref();

const watching = new Map();  // title -> Map(deviceKey -> { ts, title })
const lastView = new Map();  // deviceKey|title -> ts

function record(deviceKey, action, title, label, extra = {}) {
  if (!deviceKey || !KEY_RE.test(title || '')) return;
  label = String(label || '').slice(0, 120);
  const now = Date.now();
  if (action === 'stop') {
    watching.get(title)?.delete(deviceKey);
    return;
  }
  if (action !== 'play' && action !== 'ping') return;
  // A device watches one thing at a time.
  for (const [t, m] of watching) if (t !== title) m.delete(deviceKey);
  if (!watching.has(title)) watching.set(title, new Map());
  watching.get(title).set(deviceKey, { ts: now, title: label, ...clean(extra) });
  if (action === 'play') {
    const k = deviceKey + '|' + title;
    if (now - (lastView.get(k) || 0) > REVIEW_MS) {
      const v = views[title] || { views: 0 };
      v.views += 1;
      if (label) v.title = label;
      v.last = new Date(now).toISOString();
      views[title] = v;
      dirty = true;
    }
    lastView.set(k, now);
  }
}

// Enough for someone else to join: the stream, where it is and who is watching.
function clean(e) {
  const str = (v, n) => String(v || '').slice(0, n);
  const num = (v) => Math.max(0, Math.min(1e9, parseInt(v, 10) || 0));
  const url = str(e.url, 1000);
  return { key: /^(movie|episode):[A-Za-z0-9_-]{1,40}$/.test(e.key || '') ? e.key : '', url: /^https?:\/\//.test(url) ? url : '',
    image: /^https?:\/\//.test(e.image || '') ? str(e.image, 500) : '', sub: str(e.sub, 120), pos: num(e.pos), dur: num(e.dur), who: str(e.who, 60) };
}

/** Everyone watching right now, newest first. pos is seconds at ts. */
// Two-way: only Online people see and are seen. Admins see everyone (with their status).
function live(selfKey, codeOf, opts = {}) {
  const presence = require('./presence');
  const seeAll = !!opts.admin;
  if (!seeAll && selfKey && presence.get(selfKey) !== 'online') opts.onlySelf = true;
  const now = Date.now(); const out = [];
  for (const [t, m] of watching) for (const [k, v] of m) {
    if (now - v.ts > LIVE_MS) continue;
    // Only people who are Online can be seen and joined (you always see yourself).
    if (k !== selfKey && (opts.onlySelf || (!seeAll && presence.get(k) !== 'online'))) continue;
    out.push({ code: codeOf(k), self: k === selfKey, titleKey: t, title: v.title, key: v.key, url: v.url, image: v.image, sub: v.sub,
      who: v.who, status: presence.get(k), pos: v.pos, dur: v.dur, ageSec: Math.round((now - v.ts) / 1000) });
  }
  return out.sort((a, b) => a.ageSec - b.ageSec);
}

function liveCount(title) {
  const m = watching.get(title);
  if (!m) return 0;
  const now = Date.now();
  for (const [k, v] of m) if (now - v.ts > LIVE_MS) m.delete(k);
  return m.size;
}

/** { "movie:123": { views, watching } } for every title with any activity. */
function titles() {
  const out = {};
  for (const [t, v] of Object.entries(views)) out[t] = { views: v.views, watching: 0 };
  for (const t of watching.keys()) {
    const n = liveCount(t);
    if (n) out[t] = { views: out[t]?.views || 0, watching: n };
  }
  return out;
}

/** What a device is watching right now, for the admin screen. */
function nowWatching(deviceKey) {
  const now = Date.now();
  for (const m of watching.values()) {
    const v = m.get(deviceKey);
    if (v && now - v.ts <= LIVE_MS) return v.title || 'Something';
  }
  return '';
}

/** The name last reported for a title. */
const labelOf = (t) => views[t]?.title || '';

module.exports = { record, titles, nowWatching, live, labelOf };
