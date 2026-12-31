#!/usr/bin/env node
// Approve, list and revoke app devices. Changes apply live (no restart).
//   node admin.js pending                 devices waiting for approval
//   node admin.js approve <CODE> [label]  approve by the 6-character code the app shows
//   node admin.js list                    approved devices
//   node admin.js revoke <CODE>           remove an approved device
//   node admin.js admin <CODE> [off]      let a device use the in-app admin screen
try { if (process.loadEnvFile) process.loadEnvFile(); } catch (_) {}
const d = require('./devices');

const [cmd, arg, ...rest] = process.argv.slice(2);
const label = rest.join(' ').trim();
const byCode = (obj, code) => Object.keys(obj).filter((k) => d.codeOf(k) === String(code || '').toUpperCase());
const row = (k, v) => `${d.codeOf(k)}  ${(v.label || v.name || '-').padEnd(28)} ${v.approvedAt || v.lastSeen || ''}${v.ip ? '  ' + v.ip : ''}`;

function one(keys, what) {
  if (keys.length === 1) return keys[0];
  console.error(keys.length ? `Code matches ${keys.length} ${what} devices; ask for a fresh code.` : `No ${what} device with code ${arg}.`);
  process.exit(1);
}

switch (cmd) {
  case 'pending': {
    const p = d.read(d.PENDING);
    const keys = Object.keys(p);
    console.log(keys.length ? keys.map((k) => row(k, p[k])).join('\n') : 'No devices waiting.');
    break;
  }
  case 'list': {
    const a = d.read(d.DEVICES);
    const keys = Object.keys(a);
    console.log(keys.length ? keys.map((k) => row(k, a[k])).join('\n') : 'No approved devices.');
    break;
  }
  case 'approve': {
    const p = d.read(d.PENDING);
    const key = one(byCode(p, arg), 'pending');
    const a = d.read(d.DEVICES);
    a[key] = { label: label || p[key].name || '', name: p[key].name || '', approvedAt: new Date().toISOString() };
    d.write(d.DEVICES, a);
    delete p[key];
    d.write(d.PENDING, p);
    console.log(`Approved ${d.codeOf(key)} ${a[key].label}`);
    break;
  }
  case 'revoke': {
    const a = d.read(d.DEVICES);
    const key = one(byCode(a, arg), 'approved');
    const gone = a[key];
    delete a[key];
    d.write(d.DEVICES, a);
    console.log(`Revoked ${d.codeOf(key)} ${gone.label || ''}`);
    break;
  }
  case 'admin': {
    const a = d.read(d.DEVICES);
    const key = one(byCode(a, arg), 'approved');
    a[key].admin = rest[0] !== 'off';
    d.write(d.DEVICES, a);
    console.log(`${d.codeOf(key)} admin ${a[key].admin ? 'on' : 'off'}`);
    break;
  }
  default:
    console.log('Usage: node admin.js pending | list | approve <CODE> [label] | revoke <CODE> | admin <CODE> [off]');
    process.exit(cmd ? 1 : 0);
}
