// TURN relay credentials for party voice chat (coturn "use-auth-secret" REST scheme).
// TURN_SECRET and TURN_URLS live only in the server's env file. Without them voice is off.
const crypto = require('crypto');

const SECRET = process.env.TURN_SECRET || '';
const URLS = (process.env.TURN_URLS || '').split(',').map((s) => s.trim()).filter(Boolean);
const TTL_S = 3600;

const available = () => !!SECRET && URLS.length > 0;

/** username "<expiry>:<device code>", password = base64(HMAC-SHA1(secret, username)). */
function credentials(code) {
  if (!available()) return null;
  const username = `${Math.floor(Date.now() / 1000) + TTL_S}:${code}`;
  const credential = crypto.createHmac('sha1', SECRET).update(username).digest('base64');
  return { urls: URLS, username, credential, ttl: TTL_S };
}

module.exports = { available, credentials };
