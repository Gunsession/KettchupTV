// Admin extras: usage per device and per hour, announcements, crash reports.
const fs = require('fs');
const path = require('path');
const { DATA_DIR } = require('./devices');

const file = (n) => path.join(DATA_DIR, n);
const load = (n, d) => { try { return JSON.parse(fs.readFileSync(file(n), 'utf8')) || d; } catch (_) { return d; } };
const save = (n, v) => { const t = file(n) + '.tmp'; fs.writeFileSync(t, JSON.stringify(v)); fs.renameSync(t, file(n)); };

// --- usage: plays and minutes per device, pings per hour of day (UTC) --------
let usage = load('usage.json', { devices: {}, hours: Array(24).fill(0) });
let dirty = false;
setInterval(() => { if (dirty) { dirty = false; save('usage.json', usage); } }, 30_000).unref();
/** Called for every play/ping report. A ping means about 30 s more watching. */
function noteWatch(deviceKey, action) {
  if (!deviceKey || (action !== 'play' && action !== 'ping')) return;
  const d = usage.devices[deviceKey] || (usage.devices[deviceKey] = { plays: 0, minutes: 0, last: '' });
  if (action === 'play') d.plays += 1; else d.minutes += 0.5;
  d.last = new Date().toISOString();
  if (action === 'ping') usage.hours[new Date().getUTCHours()] += 1;
  dirty = true;
}

// --- announcements ----------------------------------------------------------
let announce = load('announce.json', null);
function setAnnouncement(text, by) {
  text = String(text || '').trim().slice(0, 500);
  announce = text ? { id: String(Date.now()), text, by, ts: new Date().toISOString() } : null;
  save('announce.json', announce);
  return announce;
}
/** The current announcement, if it's under a week old. */
const announcement = () => (announce && Date.now() - Date.parse(announce.ts) < 7 * 86_400_000 ? announce : null);

// --- crash reports ----------------------------------------------------------
let crashes = load('crashes.json', []);
function noteCrash(code, name, version, text) {
  crashes.push({ ts: new Date().toISOString(), code, name: String(name || '').slice(0, 80), version: String(version || '').slice(0, 20), text: String(text || '').slice(0, 4000) });
  if (crashes.length > 50) crashes = crashes.slice(-50);
  save('crashes.json', crashes);
}

module.exports = { usage: () => usage, noteWatch, setAnnouncement, announcement, crashes: () => crashes.slice().reverse(), noteCrash };
