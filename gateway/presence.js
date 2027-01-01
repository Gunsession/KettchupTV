// Each device's watch-together status: online (seen and joinable), private (listed, but what
// they watch is hidden and no one can join), offline (hidden, gets no invites).
const fs = require('fs');
const path = require('path');
const { DATA_DIR } = require('./devices');

const FILE = path.join(DATA_DIR, 'presence.json');
const STATES = ['online', 'private', 'offline'];
let map = {};
try { map = JSON.parse(fs.readFileSync(FILE, 'utf8')) || {}; } catch (_) {}

const get = (key) => map[key] || 'online';
function set(key, status) {
  if (!STATES.includes(status)) throw new Error('bad_status');
  map[key] = status;
  const tmp = FILE + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(map));
  fs.renameSync(tmp, FILE);
}
module.exports = { get, set };
