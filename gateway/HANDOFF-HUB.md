# Kettchup gateway: handoff for HUB

Folder to install from: `D:\RJ PERSONAL\Kettchup TT\KettchupTV\gateway\`
Full steps: `README.md` in the same folder ("Install" section).

## Your four points

1. **Clean folder + start command.** The service needs only `server.js`, `devices.js`,
   `admin.js` and `package.json` (no `npm install`, no dependencies; Node 22 is fine).
   Start command: `node server.js`. Ready-made files:
   `deploy/kettchup-gateway.service` (systemd, binds 127.0.0.1:8080, hardened) and
   `deploy/nginx-kettchup-gateway.conf` (443 with TLS, set `server_name` and cert paths).

2. **Secrets from an env file.** Nothing secret is in the code. The real values are in
   `gateway/.env` on this PC (git-ignored). Install them as `/etc/kettchup-gateway.env`,
   owner root, mode 600:
   `sudo install -m 600 -o root -g root .env /etc/kettchup-gateway.env`
   The template with every setting is `.env.example`.

3. **Key check per device.** On by default (`DEVICE_CHECK=on`). Every app install makes
   its own random key and sends it in `X-Device-Key`. Unapproved devices get HTTP 403 and
   the app shows a 6-character code. Approve, list, revoke with
   `sudo -u kettchup node /opt/kettchup-gateway/admin.js pending|approve <CODE> [label]|list|revoke <CODE>`.
   Tested: no key 401, unknown key 403 + logged as pending, approved key 200, revoked 403.

4. **Video does not pass through the gateway.** Only small JSON calls go through it.
   Nova's responses carry signed HLS URLs on its CDN (`cdn001.carivod.com`), and phones
   play those directly. Artwork also loads straight from Nova. Expect very little traffic.

## What I need back

The **public hostname** (with its HTTPS certificate on 443). I then point the app at
`https://<hostname>/` and publish the release, and every installed app updates itself.

Quick check after install:
`curl -s https://<hostname>/health` → `{"ok":true,...}` and
`curl -s https://<hostname>/stb/v2/Channels` → `{"error":"device_key_missing"}`.
