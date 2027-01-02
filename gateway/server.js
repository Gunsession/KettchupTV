// Odyssey gateway — a credential-injecting reverse proxy.
//
// The Android app points its two API bases at this server instead of at Nova:
//   API_BASE     -> https://<gateway>/mobile/v2/   (ConnectMobile: sports, radio, series menu)
//   CONTENT_BASE -> https://<gateway>/stb/v2/       (channels, EPG, VOD)
//
// For every request we overwrite the account credentials with the ONE shared
// account held in this server's environment, then forward to Nova. Nova therefore
// only ever sees a single account + a single device id (this server), so the
// per-account device cap is never hit and staff never bump each other.
//
// The device cap is enforced only on action:"login". The gateway logs in once
// (forceLogout) to register its own device id, then content/sports/radio calls
// authenticate per request with the credentials we inject.
//
// Access control: each app install sends its own random X-Device-Key. Only keys an
// admin approved (data/devices.json, see admin.js) are served. Set DEVICE_CHECK=off
// to disable this (local testing only).
//
// Video does NOT pass through here: Nova returns CDN stream URLs and the phone plays
// them directly. This server only carries small JSON requests.
//
// Zero npm dependencies: Node 18+ (built-in fetch + crypto + http).

const http = require('http');
const crypto = require('crypto');

// Load .env if present (Node 20.12+ built-in; no dependency).
try { if (process.loadEnvFile) process.loadEnvFile(); } catch (_) { /* no .env file */ }

const UPSTREAM = (process.env.UPSTREAM_BASE || (() => { throw new Error('UPSTREAM_BASE is not set'); })()).replace(/\/?$/, '/');
const EMAIL = process.env.NOVA_EMAIL || '';
const PASSWORD = process.env.NOVA_PASSWORD || '';
const API_TOKEN = process.env.NOVA_API_TOKEN || '';
const DEVICE_ID = process.env.NOVA_DEVICE_ID || 'odyssey-gateway-01';
const PORT = parseInt(process.env.PORT || '8080', 10);
const HOST = process.env.HOST || '0.0.0.0';
const DEVICE_CHECK = (process.env.DEVICE_CHECK || 'on').toLowerCase() !== 'off';
// Where the public app download lives (Odyssey.apk + latest.json). Served at /app/.
const APP_DIR = process.env.APP_DIR || require('path').join(__dirname, 'data', 'app');
const UPSTREAM_TIMEOUT = parseInt(process.env.UPSTREAM_TIMEOUT_MS || '20000', 10);

const PW_HASH = PASSWORD ? crypto.createHash('md5').update(PASSWORD).digest('hex') : '';

if (!EMAIL || !PASSWORD || !API_TOKEN) {
  console.error('[gateway] FATAL: set NOVA_EMAIL, NOVA_PASSWORD and NOVA_API_TOKEN in the environment.');
  process.exit(1);
}

const devices = require('./devices');
const stats = require('./stats');
const social = require('./social');
const presence = require('./presence');
const party = require('./party');
const extras = require('./extras');

// Behind nginx the real client is in X-Forwarded-For.
const clientIp = (req) => (req.headers['x-forwarded-for'] || '').split(',')[0].trim() || req.socket.remoteAddress;

function readBody(req) {
  return new Promise((resolve, reject) => {
    let data = '';
    req.on('data', (c) => { data += c; if (data.length > 1e6) req.destroy(); });
    req.on('end', () => resolve(data));
    req.on('error', reject);
  });
}

async function forward(target, init) {
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), UPSTREAM_TIMEOUT);
  try {
    return await fetch(target, { ...init, signal: ctrl.signal });
  } finally {
    clearTimeout(t);
  }
}

// Content endpoints reject us with account.status != 200 ("Device not found")
// until our device id is registered. Registration happens via a login, which is
// the only call the device cap applies to; forceLogout claims the single slot.
let loginInFlight = null;
function registerDevice(reason) {
  if (loginInFlight) return loginInFlight;
  loginInFlight = (async () => {
    const body = {
      mode: 'boxes',
      action: 'login',
      postData: {
        apiToken: API_TOKEN, uuid: DEVICE_ID, email: EMAIL, password: PW_HASH,
        token: '', forceLogout: true, device: 'Android_TV',
      },
    };
    try {
      const up = await forward(UPSTREAM + 'mobile/v2/ConnectMobile', {
        method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body),
      });
      const text = await up.text();
      let ok = false;
      try { ok = JSON.parse(text).status === 'ok'; } catch (_) {}
      console.log(`[gateway] device registration (${reason}): ${ok ? 'ok' : 'FAILED ' + text.slice(0, 120)}`);
      return ok;
    } catch (e) {
      console.error(`[gateway] device registration (${reason}) error: ${e && e.message || e}`);
      return false;
    }
  })();
  loginInFlight.finally(() => { loginInFlight = null; });
  return loginInFlight;
}

// A content response whose account block is non-200 means our device was dropped.
let lastBumpFix = 0;
function deviceDropped(text) {
  try {
    const a = JSON.parse(text)?.response?.account;
    if (a && a.status != null && Number(a.status) !== 200) return true;
    // Bumped by a "watch here" on another device: Nova still says Welcome (200) but
    // switches VOD off and sends empty lists. Claim the slot back, at most once a minute.
    if (a && Number(a.vod_status) === 0 && Date.now() - lastBumpFix > 60_000) { lastBumpFix = Date.now(); return true; }
    return false;
  } catch (_) { return false; }
}

function send(res, status, contentType, body) {
  res.writeHead(status, {
    'content-type': contentType || 'application/json',
  });
  res.end(body);
}

function withWatching(l) {
  const keys = devices.read(devices.DEVICES);
  const byCode = Object.fromEntries(Object.keys(keys).map((k) => [devices.codeOf(k), k]));
  l.approved = l.approved.map((d) => ({ ...d, watching: stats.nowWatching(byCode[d.code]) }));
  return l;
}

// --- admin API: only devices marked "admin": true in devices.json ------------
async function admin(req, res, path, selfKey, device) {
  const json = (status, obj) => send(res, status, 'application/json', JSON.stringify(obj));
  if (path === '/admin/me') return json(200, { admin: !!device.admin, kids: !!device.kids });
  if (!device.admin) return json(403, { error: 'not_admin' });
  if (path === '/admin/devices' && req.method === 'GET') return json(200, { self: devices.codeOf(selfKey), ...withWatching(devices.listAll()) });
  if (path === '/admin/dashboard' && req.method === 'GET') {
    const all = devices.read(devices.DEVICES), seen = devices.seen(), u = extras.usage();
    const month = Date.now() - 30 * 86_400_000;
    const list = Object.entries(all).map(([k, d]) => {
      const x = u.devices[k] || {}; const last = x.last || seen[k]?.lastSeen || d.approvedAt || '';
      return { code: devices.codeOf(k), name: d.label || d.name || 'Device', plays: x.plays || 0, minutes: Math.round(x.minutes || 0), lastSeen: last, idle: !last || Date.parse(last) < month };
    }).sort((a, b) => b.minutes - a.minutes);
    const top = Object.entries(stats.titles()).map(([t, s]) => ({ titleKey: t, views: s.views, watching: s.watching, title: stats.labelOf(t) }))
      .sort((a, b) => b.views - a.views).slice(0, 15);
    return json(200, { devices: list, hoursUtc: u.hours, top, announcement: extras.announcement(), crashes: extras.crashes().slice(0, 20) });
  }
  if (req.method !== 'POST') return json(405, { error: 'method' });
  let body = {};
  try { body = JSON.parse(await readBody(req) || '{}') || {}; } catch (_) {}
  const code = String(body.code || '');
  if (path === '/admin/announce') return json(200, { ok: true, announcement: extras.setAnnouncement(body.text, devices.read(devices.DEVICES)[selfKey]?.label || 'Admin') });
  try {
    if (path === '/admin/approve') devices.approve(code, String(body.label || '').slice(0, 60));
    else if (path === '/admin/deny') devices.deny(code);
    else if (path === '/admin/revoke') devices.revoke(code, selfKey);
    else if (path === '/admin/rename') devices.rename(code, body.label);
    else if (path === '/admin/kids') devices.setKids(code, body.kids === true || body.kids === 'true');
    else if (path === '/admin/admin') devices.setAdmin(code, body.admin === true || body.admin === 'true', selfKey);
    else return json(404, { error: 'not_found' });
  } catch (e) { return json(400, { error: e.message }); }
  console.log(`[gateway] admin ${path} ${code} by ${devices.codeOf(selfKey)}`);
  return json(200, { ok: true, ...withWatching(devices.listAll()) });
}

const server = http.createServer(async (req, res) => {
  const started = Date.now();
  let path = '/';
  try {
    const url = new URL(req.url, 'http://localhost');
    path = url.pathname;

    if (path === '/' || path === '/health') {
      return send(res, 200, 'application/json',
        JSON.stringify({ ok: true, service: 'odyssey-gateway', account: EMAIL ? 'configured' : 'missing' }));
    }

    // Public app download (no device key): the self-update endpoint and a direct APK link.
    // Files live in APP_DIR (default data/app): Odyssey.apk + latest.json. Only those names
    // are served, so there is no path traversal. /app and /app/ redirect to the APK.
    // nginx gates /app with auth_request to this: 204 for an approved device key, else 401.
    // Read-only — it never records an unknown key as pending, so probing /app can't enroll.
    if (path === '/app-auth') {
      const key = String(req.headers['x-device-key'] || '').toLowerCase();
      if (key && devices.approved()[key]) { res.writeHead(204); return res.end(); }
      res.writeHead(401); return res.end();
    }
    if (path === '/app' || path === '/app/') {
      res.writeHead(302, { Location: '/app/Odyssey.apk' });
      return res.end();
    }
    if (path.startsWith('/app/')) {
      const fs = require('fs'), nodePath = require('path');
      const name = path.slice('/app/'.length);
      const allowed = { 'Odyssey.apk': 'application/vnd.android.package-archive', 'latest.json': 'application/json', 'config.json': 'application/json' };
      const ctype = allowed[name];
      if (!ctype) return send(res, 404, 'application/json', JSON.stringify({ error: 'not_found', path }));
      const file = nodePath.join(APP_DIR, name);
      let stat;
      try { stat = fs.statSync(file); } catch (_) { return send(res, 404, 'application/json', JSON.stringify({ error: 'not_found', path })); }
      res.writeHead(200, { 'Content-Type': ctype, 'Content-Length': stat.size, 'Cache-Control': 'no-cache', 'Access-Control-Allow-Origin': '*' });
      // Stream from disk so a big APK is never held in memory (many parallel downloads
      // would otherwise restart the capped gateway). HEAD sends headers only.
      if (req.method === 'HEAD') return res.end();
      const stream = fs.createReadStream(file);
      stream.on('error', () => { try { res.destroy(); } catch (_) {} });
      return stream.pipe(res);
    }

    const deviceKey = String(req.headers['x-device-key'] || '').toLowerCase();
    if ((DEVICE_CHECK && (path.startsWith('/stb/') || path.startsWith('/mobile/') || path.startsWith('/stats/'))) || path.startsWith('/admin/') || path.startsWith('/social/') || path.startsWith('/party/')) {
      const v = devices.check(deviceKey, String(req.headers['x-device-name'] || '').slice(0, 80), clientIp(req),
        String(req.headers['x-app-version'] || '').slice(0, 20));
      if (!v.ok) {
        console.log(`[gateway] ${v.status} ${req.method} ${path} ${v.body.error}${v.body.code ? ' ' + v.body.code : ''}`);
        return send(res, v.status, 'application/json', JSON.stringify(v.body));
      }
      if (path.startsWith('/admin/')) return admin(req, res, path, deviceKey, v.device);
    }

    if (path.startsWith('/party/')) {
      const json = (status, obj) => send(res, status, 'application/json', JSON.stringify(obj));
      try {
        if (path === '/party/get') return json(200, party.get(deviceKey, url.searchParams.get('id'), url.searchParams.get('since')));
        if (req.method !== 'POST') return json(405, { error: 'method' });
        let body = {};
        try { body = JSON.parse(await readBody(req) || '{}') || {}; } catch (_) {}
        if (path === '/party/start') return json(200, { id: party.start(deviceKey, body) });
        if (path === '/party/state') { party.state(deviceKey, body); return json(200, { ok: true }); }
        if (path === '/party/say') { party.say(deviceKey, body); return json(200, { ok: true }); }
        if (path === '/party/voice') { party.voice(deviceKey, body); return json(200, { ok: true }); }
        if (path === '/party/signal') { party.signal(deviceKey, body); return json(200, { ok: true }); }
        if (path === '/party/turn') return json(200, party.credentials(deviceKey, body.id));
        if (path === '/party/leave') { party.leave(deviceKey, body.id); return json(200, { ok: true }); }
      } catch (e) { return json(e.message === 'party_ended' ? 404 : 400, { error: e.message }); }
      return json(404, { error: 'not_found' });
    }
    if (path.startsWith('/social/')) {
      const json = (status, obj) => send(res, status, 'application/json', JSON.stringify(obj));
      if (path === '/social/people') return json(200, social.people(deviceKey));
      if (path === '/social/announcement') return json(200, extras.announcement() || {});
      if (path === '/social/invites') return json(200, presence.get(deviceKey) === 'offline' ? [] : social.mine(deviceKey));
      if (path === '/social/presence' && req.method === 'GET') return json(200, { status: presence.get(deviceKey) });
      if (req.method !== 'POST') return json(405, { error: 'method' });
      let body = {};
      try { body = JSON.parse(await readBody(req) || '{}') || {}; } catch (_) {}
      try {
        if (path === '/social/invite') return json(200, { ok: true, sent: social.invite(deviceKey, body) });
        if (path === '/social/crash') { const d = devices.read(devices.DEVICES)[deviceKey] || {}; extras.noteCrash(devices.codeOf(deviceKey), d.label || d.name, req.headers['x-app-version'], body.text); return json(200, { ok: true }); }
        if (path === '/social/presence') { presence.set(deviceKey, body.status); return json(200, { ok: true, status: body.status }); }
        if (path === '/social/dismiss') { social.dismiss(deviceKey, body.id); return json(200, { ok: true }); }
      } catch (e) { return json(400, { error: e.message }); }
      return json(404, { error: 'not_found' });
    }
    if (path === '/stats/titles') return send(res, 200, 'application/json', JSON.stringify(stats.titles()));
    if (path === '/stats/live') return send(res, 200, 'application/json', JSON.stringify(stats.live(deviceKey, devices.codeOf, { admin: !!devices.read(devices.DEVICES)[deviceKey]?.admin })));

    // --- stb (content) endpoints: GET with creds in the query string ---------
    if (path.startsWith('/stb/')) {
      const q = url.searchParams;
      // Play / stop reports: counted here, then passed on to Nova like the original app did.
      // "ping" (still watching) stays here.
      if (path.endsWith('/Video/Watching')) {
        const action = q.get('action') || '';
        const d = devices.read(devices.DEVICES)[deviceKey] || {};
        extras.noteWatch(deviceKey, action);
        stats.record(deviceKey, action, q.get('title_key'), q.get('title'), { key: q.get('media_key'), url: q.get('url'), image: q.get('image'), sub: q.get('sub'),
          pos: q.get('resume'), dur: q.get('movie_duration'), who: d.label || d.name || 'Someone' });
        if (action === 'ping') return send(res, 200, 'application/json', '{"ok":true}');
        for (const p of ['title_key', 'title', 'media_key', 'url', 'image', 'sub']) q.delete(p);
        if (action !== 'stop') { q.delete('resume'); q.delete('movie_duration'); }
      }
      q.set('device_id', DEVICE_ID);
      q.set('username', EMAIL);
      q.set('password', PW_HASH);
      const target = UPSTREAM + path.replace(/^\//, '') + '?' + q.toString();
      let up = await forward(target, { method: 'GET' });
      let text = await up.text();
      if (deviceDropped(text)) {
        await registerDevice('content ' + path);
        up = await forward(target, { method: 'GET' });
        text = await up.text();
      }
      console.log(`[gateway] ${up.status} GET ${path} (${Date.now() - started}ms)`);
      return send(res, up.status, up.headers.get('content-type'), text);
    }

    // --- mobile (ConnectMobile) endpoints: POST, creds inside postData -------
    if (path.startsWith('/mobile/')) {
      const raw = await readBody(req);
      let body = {};
      try { body = raw ? JSON.parse(raw) : {}; } catch (_) { body = {}; }
      if (!body.postData || typeof body.postData !== 'object') body.postData = {};
      // Never relay a client-supplied login attempt; force the shared identity.
      body.postData.apiToken = API_TOKEN;
      body.postData.uuid = DEVICE_ID;
      body.postData.email = EMAIL;
      body.postData.password = PW_HASH;
      const target = UPSTREAM + path.replace(/^\//, '');
      const up = await forward(target, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify(body),
      });
      const text = await up.text();
      console.log(`[gateway] ${up.status} POST ${path} action=${body.action || '?'} (${Date.now() - started}ms)`);
      return send(res, up.status, up.headers.get('content-type'), text);
    }

    return send(res, 404, 'application/json', JSON.stringify({ error: 'not_found', path }));
  } catch (e) {
    console.error(`[gateway] ERROR ${path}: ${e && e.message || e}`);
    return send(res, 502, 'application/json', JSON.stringify({ error: 'gateway', message: String(e && e.message || e) }));
  }
});

server.listen(PORT, HOST, () => {
  console.log(`[gateway] listening on ${HOST}:${PORT} -> ${UPSTREAM} (device=${DEVICE_ID}, device check ${DEVICE_CHECK ? 'on' : 'OFF'}, data ${devices.DATA_DIR})`);
  registerDevice('startup');
});

// Keep the device slot warm so content never cold-starts with a drop.
setInterval(() => registerDevice('keepalive'), 6 * 60 * 60 * 1000).unref();
