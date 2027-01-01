// Watch parties: one host, any number of guests, kept in step by polling.
// The host reports where it is; guests read it and follow. Reactions and chat ride along.
const crypto = require('crypto');
const devices = require('./devices');
const presence = require('./presence');
const turn = require('./turn');

const IDLE_MS = 15 * 60_000;   // a party nobody has touched for 15 min ends
const MEMBER_MS = 20_000;      // a guest who stops polling for 20 s has left
const HOST_GONE_MS = 90_000;
const parties = new Map();

const str = (v, n) => String(v || '').slice(0, n);
const num = (v) => Math.max(0, Math.min(1e10, Number(v) || 0));
const http = (u) => /^https?:\/\//.test(u || '') ? str(u, 1000) : '';
const nameOf = (k) => { const d = devices.read(devices.DEVICES)[k]; return (d && (d.label || d.name)) || 'Someone'; };

function sweep() {
  const now = Date.now();
  for (const [id, p] of parties) {
    // Ends when idle, or when the host has stopped polling (app closed or crashed without leaving).
    if (now - p.touched > IDLE_MS || now - (p.members.get(p.host) || 0) > HOST_GONE_MS) { parties.delete(id); continue; }
    for (const [k, t] of p.members) if (k !== p.host && now - t > MEMBER_MS) { p.members.delete(k); p.voice.delete(k); p.signals.delete(k); }
  }
}

function start(hostKey, b) {
  if (presence.get(hostKey) !== 'online') throw new Error('not_online');
  const url = http(b.url);
  if (!url) throw new Error('no_stream');
  sweep();
  for (const [id, p] of parties) if (p.host === hostKey) parties.delete(id); // one party per host
  const id = crypto.randomBytes(8).toString('hex');
  const now = Date.now();
  parties.set(id, {
    id, host: hostKey, hostName: nameOf(hostKey), touched: now, seq: 0, events: [], members: new Map([[hostKey, now]]),
    voice: new Set(), signals: new Map(), // voice: device keys in the voice chat; signals: toKey -> [{from, data}]
    media: { url, key: str(b.key, 60), titleKey: str(b.titleKey, 60), title: str(b.title, 120), sub: str(b.sub, 120), image: http(b.image) },
    state: { pos: num(b.pos), playing: true, ts: now },
  });
  return id;
}

function party(id) { sweep(); const p = parties.get(String(id || '')); if (!p) throw new Error('party_ended'); return p; }

function state(key, b) {
  const p = party(b.id);
  if (p.host !== key) throw new Error('not_host');
  p.state = { pos: num(b.pos), playing: !!b.playing, ts: Date.now() };
  p.touched = Date.now();
}

function say(key, b) {
  const p = party(b.id);
  if (!p.members.has(key)) throw new Error('not_in_party');
  const type = b.type === 'react' ? 'react' : 'chat';
  const text = str(b.text, type === 'react' ? 8 : 200).trim();
  if (!text) throw new Error('empty');
  p.events.push({ seq: ++p.seq, who: nameOf(key), type, text, ts: Date.now() });
  if (p.events.length > 100) p.events.shift();
  p.touched = Date.now();
}

/** Joining, and every poll after: marks the caller present and returns what's new since [since]. */
function get(key, id, since) {
  const p = party(id);
  p.members.set(key, Date.now());
  p.touched = Date.now();
  const s = Number(since) || 0;
  return {
    id: p.id, host: nameOf(p.host), isHost: p.host === key, media: p.media,
    state: { ...p.state, ageMs: Date.now() - p.state.ts },
    members: [...p.members.keys()].map(nameOf),
    me: devices.codeOf(key),
    voice: [...p.voice].map((k) => ({ code: devices.codeOf(k), name: nameOf(k) })),
    voiceAvailable: turn.available(),
    signals: (() => { const l = p.signals.get(key) || []; p.signals.delete(key); return l; })(),
    events: p.events.filter((e) => e.seq > s), seq: p.seq,
  };
}

// --- voice chat: WebRTC signalling between party members, relayed through TURN --------------
const VOICE_MAX = 10;
function voice(key, b) {
  const p = party(b.id);
  if (!p.members.has(key)) throw new Error('not_in_party');
  if (b.on) {
    if (!turn.available()) throw new Error('voice_unavailable');
    if (!p.voice.has(key) && p.voice.size >= VOICE_MAX) throw new Error('voice_full');
    p.voice.add(key);
  } else p.voice.delete(key);
}
/** Passes one offer / answer / ICE candidate to another voice member, by device code. */
function signal(key, b) {
  const p = party(b.id);
  if (!p.voice.has(key)) throw new Error('not_in_voice');
  const to = [...p.voice].find((k) => devices.codeOf(k) === String(b.to || '').toUpperCase());
  if (!to) throw new Error('not_in_voice');
  const data = String(b.data || '');
  if (data.length > 16_000) throw new Error('signal_too_big');
  const l = p.signals.get(to) || [];
  l.push({ from: devices.codeOf(key), data });
  p.signals.set(to, l.slice(-200));
}
/** Short-lived relay credentials, only for members of this party. */
function credentials(key, id) {
  const p = party(id);
  if (!p.members.has(key)) throw new Error('not_in_party');
  const c = turn.credentials(devices.codeOf(key));
  if (!c) throw new Error('voice_unavailable');
  return c;
}

function leave(key, id) {
  const p = parties.get(String(id || ''));
  if (!p) return;
  if (p.host === key) parties.delete(p.id); else { p.members.delete(key); p.voice.delete(key); p.signals.delete(key); }
}

module.exports = { start, state, say, get, leave, voice, signal, credentials };
