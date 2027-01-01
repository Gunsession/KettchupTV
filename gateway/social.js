// Watch-together invites between approved devices. Kept in memory: an invite is only
// useful for the next half hour, so a restart losing them is fine.
const devices = require('./devices');
const stats = require('./stats');
const presence = require('./presence');

const TTL_MS = 30 * 60_000;
const invites = new Map(); // toKey -> [invite]
let seq = 0;

const nameOf = (d) => (d && (d.label || d.name)) || 'Someone';
const str = (v, n) => String(v || '').slice(0, n);
const num = (v) => Math.max(0, Math.min(1e9, parseInt(v, 10) || 0));
const http = (u) => /^https?:\/\//.test(u || '') ? str(u, 1000) : '';

function sweep() {
  const now = Date.now();
  for (const [k, l] of invites) {
    const keep = l.filter((i) => now - i.ts < TTL_MS);
    if (keep.length) invites.set(k, keep); else invites.delete(k);
  }
}

/** Approved devices other than [selfKey], by name. */
function people(selfKey) {
  const all = devices.read(devices.DEVICES);
  const admin = !!all[selfKey]?.admin;
  const iAmOnline = presence.get(selfKey) === 'online';
  return Object.entries(all).filter(([k]) => k !== selfKey && (admin || presence.get(k) !== 'offline'))
    .map(([k, d]) => ({ code: devices.codeOf(k), name: nameOf(d), status: presence.get(k), watching: admin || (iAmOnline && presence.get(k) === 'online') ? stats.nowWatching(k) : '' }))
    .sort((a, b) => a.name.localeCompare(b.name));
}

function invite(fromKey, body) {
  const all = devices.read(devices.DEVICES);
  // Inviting shows where you are, so only Online people can send invites.
  if (presence.get(fromKey) !== 'online') throw new Error('not_online');
  const url = http(body.url);
  if (!url) throw new Error('no_stream');
  const targets = body.to === 'all' ? Object.keys(all).filter((k) => k !== fromKey)
    : Object.keys(all).filter((k) => k !== fromKey && (body.to || []).includes(devices.codeOf(k)));
  const reachable = targets.filter((k) => presence.get(k) !== 'offline');
  if (!reachable.length) throw new Error('no_one');
  const base = {
    from: nameOf(all[fromKey]), fromCode: devices.codeOf(fromKey), ts: Date.now(),
    titleKey: /^(movie|series):[A-Za-z0-9_-]{1,40}$/.test(body.titleKey || '') ? body.titleKey : '',
    key: /^(movie|episode):[A-Za-z0-9_-]{1,40}$/.test(body.key || '') ? body.key : '',
    title: str(body.title, 120), sub: str(body.sub, 120), party: /^[0-9a-f]{16}$/.test(body.party || '') ? body.party : '', image: http(body.image), url, pos: num(body.pos), dur: num(body.dur),
  };
  sweep();
  for (const k of reachable) {
    const l = (invites.get(k) || []).filter((i) => !(i.fromCode === base.fromCode && i.key === base.key));
    l.push({ id: String(++seq), ...base });
    invites.set(k, l.slice(-10));
  }
  return reachable.length;
}

/** Invites for [key], newest first; pos follows the sender if they're still watching it. */
function mine(key) {
  sweep();
  const now = Date.now();
  const live = stats.live('', devices.codeOf);
  return (invites.get(key) || []).slice().reverse().map((i) => {
    const l = live.find((v) => v.code === i.fromCode && v.key === i.key);
    return l ? { ...i, pos: l.pos, ageSec: l.ageSec, live: true } : { ...i, ageSec: Math.round((now - i.ts) / 1000), live: false };
  });
}

function dismiss(key, id) {
  const l = invites.get(key);
  if (l) invites.set(key, l.filter((i) => i.id !== String(id)));
}

module.exports = { people, invite, mine, dismiss };
