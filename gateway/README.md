# Odyssey Gateway

A small Node service (no npm dependencies) that lets **one** Odyssey account serve
many app users without the account's device cap signing them out of each other.

The app calls this gateway instead of Nova. The gateway replaces whatever credentials
the app sent with the one shared account (from the env file) and forwards the call,
so Nova sees a single device: this server.

## Does video pass through the gateway?

**No.** The gateway only carries the app's small JSON calls (menus, channel lists,
title details, about 1–50 KB each). Those responses contain HLS stream URLs on Nova's
CDN (`cdn001.carivod.com`, signed with `wmsAuthSign`), and the phone plays them
**directly from the CDN**. Artwork also loads straight from Nova. Bandwidth on the
gateway host stays tiny no matter how many people are watching.

## Access control: a key per device

Each app install makes a random 128-bit key on first launch and sends it as the
`X-Device-Key` header (plus `X-Device-Name`, the phone model). The gateway only answers
keys that an admin approved. A new device sees an "Activate this device" screen with a
6-character code; approve it on the server:

    sudo -u odyssey node /opt/odyssey-gateway/admin.js pending
    sudo -u odyssey node /opt/odyssey-gateway/admin.js approve 3F9A1C "Front desk TV"
    sudo -u odyssey node /opt/odyssey-gateway/admin.js list
    sudo -u odyssey node /opt/odyssey-gateway/admin.js revoke 3F9A1C

Approvals apply immediately, no restart. The app re-checks every few seconds and opens
by itself once approved. Data lives in `DATA_DIR` (`devices.json`, `pending.json`).

## Install (Debian 13, Node 22, systemd, nginx)

    # 1. Code and a service user
    sudo useradd --system --home /var/lib/odyssey-gateway --shell /usr/sbin/nologin odyssey
    sudo mkdir -p /opt/odyssey-gateway
    sudo cp server.js devices.js admin.js package.json /opt/odyssey-gateway/

    # 2. Secrets (fill in from .env.example; owner root, mode 600)
    sudo install -m 600 -o root -g root .env.example /etc/odyssey-gateway.env
    sudo nano /etc/odyssey-gateway.env

    # 3. Service (listens on 127.0.0.1:8080 only)
    sudo cp deploy/odyssey-gateway.service /etc/systemd/system/
    sudo systemctl daemon-reload
    sudo systemctl enable --now odyssey-gateway
    journalctl -u odyssey-gateway -n 20     # expect "device registration (startup): ok"

    # 4. nginx with HTTPS on 443 in front of it
    sudo cp deploy/nginx-odyssey-gateway.conf /etc/nginx/sites-available/odyssey-gateway
    #    edit server_name and certificate paths, then:
    sudo ln -s /etc/nginx/sites-available/odyssey-gateway /etc/nginx/sites-enabled/
    sudo nginx -t && sudo systemctl reload nginx

**Start command:** `node server.js` (systemd runs `/usr/bin/node /opt/odyssey-gateway/server.js`).

## Check it

    curl -s http://127.0.0.1:8080/health          # {"ok":true,...}
    curl -s https://<hostname>/health
    curl -s https://<hostname>/stb/v2/Channels    # {"error":"device_key_missing"} = check is on

## Environment

See `.env.example`. Secrets are read only from the env file, never from code.

| Variable | Meaning |
|---|---|
| `NOVA_EMAIL`, `NOVA_PASSWORD`, `NOVA_API_TOKEN` | the shared Odyssey account (required) |
| `NOVA_DEVICE_ID` | fixed device id Nova sees for this server |
| `DEVICE_CHECK` | `on` (default) or `off` for local tests only |
| `HOST`, `PORT` | listen address; `127.0.0.1` / `8080` behind nginx |
| `DATA_DIR` | where approved/pending devices are stored |

## Endpoints

| App base | Gateway path | Forwards to |
|---|---|---|
| `API_BASE` | `/mobile/v2/*` | `$UPSTREAM_BASE/mobile/v2/*` |
| `CONTENT_BASE` | `/stb/v2/*` | `$UPSTREAM_BASE/stb/v2/*` |
| — | `/health` | gateway status (no device key needed) |

The gateway logs in to Nova once at startup (`forceLogout`) to register its device id,
re-registers if Nova ever reports the device missing, and refreshes every 6 hours.
