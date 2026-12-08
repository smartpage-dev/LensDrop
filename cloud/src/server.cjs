'use strict';
// Engineering alpha: one Node process and a persistent local filesystem only.
// No cloud durability/replication claim is made by an upload receipt.
const http = require('node:http');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { pipeline } = require('node:stream/promises');
const { Transform } = require('node:stream');
const crypto = require('node:crypto');
const sharp = require('sharp');
const { Store, HttpError, requireValue, digest, id, syncDir } = require('./store.cjs');
const operations = require('./operations.cjs');
const presentation = require('./presentation.cjs');
const deliveries = require('./deliveries.cjs');
const earlyDelivery = require('./early-delivery.cjs');
const photoControls = require('./photo-controls.cjs');
const onboarding = require('./onboarding-print.cjs');
const workflow = require('./event-workflow.cjs');
const eventManagement = require('./event-management.cjs');
const cameraInbox = require('./camera-inbox.cjs');
const guestUpload = require('./guest-upload.cjs');
const audiences = require('./event-audiences.cjs');
const adminLiteScoped = require('./admin-lite-scoped.cjs');
const capacity = require('./capacity.cjs');
const monitor = require('./ops-monitor.cjs');
sharp.cache({ memory: 16, files: 0, items: 16 });
sharp.concurrency(1);
const CHUNK = 1024 * 1024;
const MAX_FILE = 64 * 1024 * 1024;
const MAX_JSON = 64 * 1024;
const VALID_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const shaOK = x => typeof x === 'string' && /^[0-9a-f]{64}$/.test(x);
const now = () => Date.now();
function safeEqual(a, b) {
  return crypto.timingSafeEqual(Buffer.from(digest(a)), Buffer.from(digest(b)));
}
function fail(status, code, detail) { throw new HttpError(status, code, detail); }
function text(v, max = 160) {
  requireValue(typeof v === 'string' && v.trim().length > 0 && v.length <= max && !/[\u0000-\u001f]/.test(v), 400, 'invalid_text');
  return v.trim();
}
function headers(res) {
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Content-Security-Policy', "default-src 'self'; img-src 'self' blob:; style-src 'self'; script-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'");
}
function json(res, status, data) {
  if (res.destroyed) return;
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(data));
}
async function readJSON(req) {
  requireValue((req.headers['content-type'] || '').split(';')[0] === 'application/json', 415, 'json_required');
  let size = 0; const parts = [];
  for await (const part of req) {
    size += part.length;
    requireValue(size <= MAX_JSON, 413, 'request_too_large');
    parts.push(part);
  }
  try { const data=JSON.parse(Buffer.concat(parts).toString('utf8')); requireValue(data && typeof data==='object' && !Array.isArray(data),400,'json_object_required'); return data; }
  catch (e) { if(e instanceof HttpError) throw e; fail(400, 'invalid_json'); }
}
async function fsyncFile(filename) {
  const fh = await fsp.open(filename, 'r+');
  try { await fh.sync(); } finally { await fh.close(); }
}
async function atomicRename(from, to) {
  await fsyncFile(from);
  await fsp.rename(from, to);
  syncDir(path.dirname(to));
}
async function serveFile(res, filename, type, attachment) {
  const stat = await fsp.stat(filename).catch(() => fail(503, 'storage_unavailable'));
  if (attachment) res.setHeader('Content-Disposition', `attachment; filename*=UTF-8''${encodeURIComponent(attachment)}`);
  res.writeHead(200, { 'Content-Type': type, 'Content-Length': stat.size });
  await pipeline(fs.createReadStream(filename), res);
}
function createApp(options = {}) {
  const adminKey = options.adminKey || process.env.LENSDROP_ADMIN_KEY;
  requireValue(typeof adminKey === 'string' && adminKey.length >= 32, 500, 'admin_key_minimum_32_characters');
  const store = new Store(options.dataDir || process.env.LENSDROP_DATA_DIR || path.join(process.cwd(), 'var'));
  // Single-instance lock is already held. These are uncommitted scratch files only.
  for (const entry of fs.readdirSync(path.join(store.root, 'temp'))) fs.rmSync(path.join(store.root,'temp',entry),{force:true});
  const locks = new Set();
  let activeTransfers = 0;
  const renderer=capacity.gate(1,16,60000,'renderer_busy'),guestIntake=capacity.gate(3,16,60000,'guest_intake_busy');
  const maxEventBytes = options.maxEventBytes ?? Number(process.env.LENSDROP_EVENT_QUOTA_BYTES || 10 * 1024 ** 3);
  const reservationTTL=options.reservationTTL??capacity.TTL,deviceReservationCap=options.deviceReservationCap??1024**3;
  const freeReserve = options.freeReserve ?? Number(process.env.LENSDROP_FREE_RESERVE_BYTES || 512 * 1024 ** 2);
  const publicDir = path.join(__dirname, '..', 'public');
  function token(req) { return /^Bearer (.+)$/.exec(req.headers.authorization || '')?.[1] || ''; }
  function admin(req) { requireValue(safeEqual(token(req), adminKey), 401, 'admin_auth_required'); }
  function device(req) {
    const tokenHash=digest(token(req));
    let dev = store.one('SELECT * FROM devices WHERE token_hash=? AND revoked=0 AND is_service=0',tokenHash);
    if(!dev){
      const grant=cameraInbox.gatewayAuth(store,tokenHash);
      requireValue(grant,401,'device_token_invalid_or_revoked');
      // A delegated gateway token cannot make QR/delivery/printing changes.
      const cameraUploadRoute=/^\/v1\/uploads(?:\/[0-9a-f-]+(?:\/(?:chunks|complete))?)?$/;
      requireValue(cameraUploadRoute.test(new URL(req.url,'http://localhost').pathname),403,'camera_token_upload_only');
      dev=store.one('SELECT * FROM devices WHERE id=? AND event_id=? AND revoked=0 AND is_service=0',grant.device_id,grant.event_id);
      requireValue(dev,401,'photographer_revoked');
      store.run('UPDATE camera_gateway_tokens SET last_seen=? WHERE id=?',now(),grant.id);
      req.isCameraGateway=true;
    }
    store.run('UPDATE devices SET last_seen=? WHERE id=?', now(), dev.id);
    return dev;
  }
  function ownedUpload(dev, uploadId) {
    const upload = store.one('SELECT * FROM uploads WHERE id=? AND device_id=?', uploadId, dev.id);
    requireValue(upload, 404, 'upload_not_found'); return upload;
  }
  function response(upload) {
    const receipt = upload.photo_id ? store.one('SELECT id,sha256,size,status,created,is_test FROM photos WHERE id=?', upload.photo_id) : null;
    return { upload_id: upload.id, offset: upload.offset, chunk_size: CHUNK, size: upload.size, sha256: upload.sha256,
      state: upload.state, archive_private: !!upload.archive_private, delivery_id: upload.delivery_id || null, is_test: !!upload.is_test, receipt: receipt ? { photo_id: receipt.id, sha256: receipt.sha256, bytes: receipt.size,
        status: receipt.status, is_test: !!receipt.is_test, stored_at: receipt.created, storage: 'single-instance-local-disk' } : null };
  }
  function checkSpace(bytes = 0) {
    const stat = fs.statfsSync(store.root);
    requireValue(stat.bavail * stat.bsize >= freeReserve + bytes, 507, 'cloud_storage_low');
  }
  async function locked(key, fn) {
    requireValue(!locks.has(key), 409, 'upload_busy');
    requireValue(activeTransfers < 4, 429, 'server_busy');
    locks.add(key); activeTransfers++;
    try { return await fn(); } finally { locks.delete(key); activeTransfers--; }
  }
  async function cleanupChunks(uploadId) {
    for (const part of store.all('SELECT offset FROM chunks WHERE upload_id=?', uploadId)) {
      await fsp.rm(store.file('chunks', `${uploadId}.${part.offset}`), { force: true });
    }
    store.run('DELETE FROM chunks WHERE upload_id=?', uploadId);
  }
  async function route(req, res) {
    headers(res);
    const url = new URL(req.url, 'http://localhost');
    const p = url.pathname;
    const method = req.method;
    if (method === 'GET' && p === '/health') return json(res, 200, { ok: true, version: require('../package.json').version, storage: 'single-instance', chunk_size: CHUNK });
    if (method === 'GET' && p === '/v1/admin/deployment') {
      admin(req);
      return json(res, 200, { version: require('../package.json').version,
        deployment: options.deployment || { profile: 'local-evaluation', persistence_verified_by_host: false },
        storage: 'single-instance-local-disk', data_dir: store.root,
        counts: { events: store.one('SELECT COUNT(*) AS n FROM events').n,
          photos: store.one('SELECT COUNT(*) AS n FROM photos').n,
          incomplete_uploads: store.one("SELECT COUNT(*) AS n FROM uploads WHERE state='receiving'").n },
        note: 'A successful health check or write probe does not establish persistence across host redeployments or backup durability.' });
    }
    // Admin R1 uses fresh filenames as well as no-store headers; never expose other files.
    const adminR1Assets = ["/ld-h51323r1-admin-lite-admin.js", "/ld-h51323r1-app.js", "/ld-h51323r1-camera-admin.js", "/ld-h51323r1-guest-admin.js", "/ld-h51323r1-hotfix.css", "/ld-h51323r1-onboarding-admin.js", "/ld-h51323r1-operations-shell.js", "/ld-h51323r1-personal-admin.js", "/ld-h51323r1-photo-controls-admin.js", "/ld-h51323r1-photo-thumbs.js", "/ld-h51323r1-photo-ticket-admin.js", "/ld-h51323r1-presentation-admin.js", "/ld-h51323r1-qr.js", "/ld-h51323r1-staff-desk.css", "/ld-h51323r1-staff-desk.js", "/ld-h51323r1-style.css", "/ld-h5133-admin-lite-admin.js", "/ld-h5133-app.js", "/ld-h5133-camera-admin.js", "/ld-h5133-guest-admin.js", "/ld-h5133-hotfix.css", "/ld-h5133-onboarding-admin.js", "/ld-h5133-operations-shell.js", "/ld-h5133-personal-admin.js", "/ld-h5133-photo-controls-admin.js", "/ld-h5133-photo-thumbs.js", "/ld-h5133-photo-ticket-admin.js", "/ld-h5133-presentation-admin.js", "/ld-h5133-qr.js", "/ld-h5133-staff-desk.css", "/ld-h5133-staff-desk.js", "/ld-h5133-style.css", "/ld-h5134-admin-lite-admin.js", "/ld-h5134-app.js", "/ld-h5134-camera-admin.js", "/ld-h5134-guest-admin.js", "/ld-h5134-hotfix.css", "/ld-h5134-onboarding-admin.js", "/ld-h5134-operations-shell.js", "/ld-h5134-personal-admin.js", "/ld-h5134-photo-controls-admin.js", "/ld-h5134-photo-thumbs.js", "/ld-h5134-photo-ticket-admin.js", "/ld-h5134-presentation-admin.js", "/ld-h5134-qr.js", "/ld-h5134-staff-desk.css", "/ld-h5134-staff-desk.js", "/ld-h5134-style.css", "/ld-h5135-admin-lite-admin.js", "/ld-h5135-app.js", "/ld-h5135-camera-admin.js", "/ld-h5135-guest-admin.js", "/ld-h5135-hotfix.css", "/ld-h5135-onboarding-admin.js", "/ld-h5135-operations-shell.js", "/ld-h5135-personal-admin.js", "/ld-h5135-photo-controls-admin.js", "/ld-h5135-photo-thumbs.js", "/ld-h5135-photo-ticket-admin.js", "/ld-h5135-presentation-admin.js", "/ld-h5135-qr.js", "/ld-h5135-staff-desk.css", "/ld-h5135-staff-desk.js", "/ld-h5135-style.css", "/ld-h514-admin-lite-admin.js", "/ld-h514-app.js", "/ld-h514-camera-admin.js", "/ld-h514-guest-admin.js", "/ld-h514-hotfix.css", "/ld-h514-onboarding-admin.js", "/ld-h514-operations-shell.js", "/ld-h514-ops-monitor.css", "/ld-h514-ops-monitor.js", "/ld-h514-personal-admin.js", "/ld-h514-photo-controls-admin.js", "/ld-h514-photo-thumbs.js", "/ld-h514-photo-ticket-admin.js", "/ld-h514-presentation-admin.js", "/ld-h514-qr.js", "/ld-h514-staff-desk.css", "/ld-h514-staff-desk.js", "/ld-h514-style.css", "/ld-h515-admin-lite-admin.js", "/ld-h515-app.js", "/ld-h515-camera-admin.js", "/ld-h515-guest-admin.js", "/ld-h515-hotfix.css", "/ld-h515-onboarding-admin.js", "/ld-h515-operations-shell.js", "/ld-h515-ops-monitor.css", "/ld-h515-ops-monitor.js", "/ld-h515-personal-admin.js", "/ld-h515-photo-controls-admin.js", "/ld-h515-photo-thumbs.js", "/ld-h515-photo-ticket-admin.js", "/ld-h515-presentation-admin.js", "/ld-h515-qr.js", "/ld-h515-staff-desk.css", "/ld-h515-staff-desk.js", "/ld-h515-style.css", "/ld-h6rc1-admin-lite-admin.js", "/ld-h6rc1-app.js", "/ld-h6rc1-camera-admin.js", "/ld-h6rc1-guest-admin.js", "/ld-h6rc1-hotfix.css", "/ld-h6rc1-onboarding-admin.js", "/ld-h6rc1-operations-shell.js", "/ld-h6rc1-ops-monitor.css", "/ld-h6rc1-ops-monitor.js", "/ld-h6rc1-personal-admin.js", "/ld-h6rc1-photo-controls-admin.js", "/ld-h6rc1-photo-thumbs.js", "/ld-h6rc1-photo-ticket-admin.js", "/ld-h6rc1-presentation-admin.js", "/ld-h6rc1-qr.js", "/ld-h6rc1-staff-desk.css", "/ld-h6rc1-staff-desk.js", "/ld-h6rc1-style.css", "/ld-h6rc2-admin-lite-admin.js", "/ld-h6rc2-app.js", "/ld-h6rc2-camera-admin.js", "/ld-h6rc2-guest-admin.js", "/ld-h6rc2-hotfix.css", "/ld-h6rc2-onboarding-admin.js", "/ld-h6rc2-operations-shell.js", "/ld-h6rc2-ops-monitor.css", "/ld-h6rc2-ops-monitor.js", "/ld-h6rc2-personal-admin.js", "/ld-h6rc2-photo-controls-admin.js", "/ld-h6rc2-photo-thumbs.js", "/ld-h6rc2-photo-ticket-admin.js", "/ld-h6rc2-presentation-admin.js", "/ld-h6rc2-qr.js", "/ld-h6rc2-staff-desk.css", "/ld-h6rc2-staff-desk.js", "/ld-h6rc2-style.css"];
    if (method === 'GET' && ["/admin-h51323-r1", "/admin-h51323-r1.html", "/admin-h5133", "/admin-h5133.html", "/admin-h5134", "/admin-h5134.html", "/admin-h5135", "/admin-h5135.html", "/admin-h514", "/admin-h514.html", "/admin-h515", "/admin-h515.html", "/admin-h6rc1", "/admin-h6rc1.html", "/admin-h6rc2", "/admin-h6rc2.html"].includes(p)) return serveFile(res,path.join(publicDir,'index.html'),'text/html');
    if (method === 'GET' && (adminR1Assets.includes(p))) return serveFile(res,path.join(publicDir,p.slice(1)),p.endsWith('.js')?'text/javascript':'text/css');
    if (method === 'GET' && ['/', '/admin', '/app.js', '/style.css', '/presentation-admin.js', '/qr.js', '/slideshow.js', '/slideshow.css', '/slideshow-model.js', '/personal.js', '/personal-admin.js', '/onboarding-admin.js', '/pair.js', '/staff-desk.js', '/staff-desk.css', '/operations-shell.js', '/photo-controls-admin.js', '/camera-admin.js', '/guest-upload.js', '/guest-upload.css', '/guest-admin.js', '/photo-ticket-admin.js', '/hotfix.css', '/admin-lite-admin.js', '/admin-lite', '/admin-lite.html', '/admin-lite.css', '/admin-lite.js'].includes(p)) {
      const name = p === '/' || p === '/admin' ? 'index.html' : p === '/admin-lite' ? 'admin-lite.html' : p.slice(1);
      return serveFile(res, path.join(publicDir, name), name.endsWith('.js') ? 'text/javascript' : name.endsWith('.css') ? 'text/css' : 'text/html');
    }
    if (method === 'GET' && p === '/pair') return serveFile(res,path.join(publicDir,'pair.html'),'text/html');
    if (await adminLiteScoped.route({method,p,url,req,res,store,device,admin,readJSON,json,serveFile,locked})) return;
    if (await workflow.route({method,p,url,req,res,store,device,admin,readJSON,json,serveFile,locked})) return;
    if (await require('./queue-control.cjs').route({method,p,url,req,res,store,device,admin,readJSON,json,serveFile,locked})) return;
    if (await onboarding.route({method,p,url,req,res,store,device,admin,readJSON,json,serveFile,locked})) return;
    if (method === 'GET' && /^\/p\/[a-f0-9]{32}$/.test(p)) return serveFile(res, path.join(publicDir, 'personal.html'), 'text/html');
    if (method === 'GET' && /^\/s\/[a-f0-9]{32}$/.test(p)) return serveFile(res, path.join(publicDir, 'slideshow.html'), 'text/html');
    if (method === 'GET' && /^\/g\/[a-f0-9]{32}$/.test(p)) {
      const e=store.one('SELECT id FROM events WHERE slug=?',p.split('/')[2]);requireValue(e,404,'gallery_not_found');audiences.requireAlbum(store,e.id);
      return serveFile(res, path.join(publicDir, 'gallery.html'), 'text/html');
    }
    let guest=/^\/u\/([a-f0-9]{32})$/.exec(p);
    if(guest&&method==='GET'){guestUpload.link(store,guest[1]);return serveFile(res,path.join(publicDir,'guest-upload.html'),'text/html');}
    guest=/^\/v1\/u\/([a-f0-9]{32})$/.exec(p);
    if(guest&&method==='GET')return json(res,200,guestUpload.publicConfig(store,guest[1]));
    guest=/^\/v1\/u\/([a-f0-9]{32})\/photos$/.exec(p);
    if(guest&&method==='POST')return json(res,201,await guestIntake.run(()=>guestUpload.submit({s:store,token:guest[1],req,checkSpace,renderer,maxEventBytes,reservationTTL})));
    const monitorRoute=/^\/v1\/events\/([0-9a-f-]+)\/(ops-live|ops-diagnostics|ops-checkpoints)$/.exec(p);
    if(monitorRoute&&method==='GET'){admin(req);const [_,event,kind]=monitorRoute;return json(res,200,kind==='ops-checkpoints'?monitor.history(store,event):kind==='ops-diagnostics'?monitor.redact(monitor.monitor(store,event)):monitor.monitor(store,event));}
    if(monitorRoute&&method==='POST'&&monitorRoute[2]==='ops-checkpoints'){admin(req);return json(res,201,monitor.checkpoint(store,monitorRoute[1],await readJSON(req)));}
    const integrity=/^\/v1\/events\/([0-9a-f-]+)\/print-integrity$/.exec(p);
    if(integrity&&method==='GET'){admin(req);return json(res,200,require('./print-reliability.cjs').describe(store,integrity[1]));}
    let guests=/^\/v1\/events\/([0-9a-f-]+)\/guest-upload$/.exec(p);
    if(guests&&method==='GET'){admin(req);return json(res,200,guestUpload.describe(store,guests[1]));}
    if(guests&&method==='POST'){admin(req);return json(res,200,guestUpload.configure(store,guests[1],await readJSON(req)));}
    guests=/^\/v1\/events\/([0-9a-f-]+)\/guest-submissions$/.exec(p);
    if(guests&&method==='GET'){admin(req);return json(res,200,guestUpload.submissions(store,guests[1]));}
    guests=/^\/v1\/events\/([0-9a-f-]+)\/guest-submissions\/([0-9a-f-]+)\/moderate$/.exec(p);
    if(guests&&method==='POST'){admin(req);return json(res,200,guestUpload.moderate(store,guests[1],guests[2],await readJSON(req)));}
    guests=/^\/v1\/events\/([0-9a-f-]+)\/audiences$/.exec(p);
    if(guests&&method==='GET'){admin(req);return json(res,200,audiences.describe(store,guests[1]));}
    if(guests&&method==='POST'){admin(req);return json(res,200,audiences.set(store,guests[1],await readJSON(req)));}
    if (method === 'GET' && p === '/gallery.js') return serveFile(res, path.join(publicDir, 'gallery.js'), 'text/javascript');
    if (method === 'GET' && p === '/v1/device') {
      const dev = device(req), event = store.one('SELECT id,name,policy FROM events WHERE id=?', dev.event_id);
      return json(res, 200, { device_id: dev.id, label: dev.label, event, capabilities: {isolated_preflight:true,operations_summary:true,personal_delivery_v1:true,qr_pairing_v1:true,dual_print_v1:true,archive_delivery_v1:true,staff_print_desk_v1:true,dual_collections_v1:true,early_guest_qr_v1:true,camera_inbox_v1:true}, chunk_size: CHUNK, max_file_size: MAX_FILE });
    }
    if (await deliveries.route({method,p,url,req,res,store,device,admin,readJSON,json,serveFile,presentation})) return;
    if (await earlyDelivery.route({method,p,url,req,res,store,device,admin,readJSON,json})) return;
    let gt=/^\/v1\/devices\/([0-9a-f-]+)\/camera-gateway-tokens$/.exec(p);
    if(gt&&method==='GET'){admin(req);return json(res,200,{tokens:cameraInbox.tokens(store,gt[1])});}
    if(gt&&method==='POST'){admin(req);return json(res,201,cameraInbox.createToken(store,gt[1],await readJSON(req)));}
    gt=/^\/v1\/camera-gateway-tokens\/([0-9a-f-]+)\/revoke$/.exec(p);
    if(gt&&method==='POST'){admin(req);await readJSON(req);return json(res,200,cameraInbox.revoke(store,gt[1]));}
    if(method==='GET'&&p==='/v1/device/camera-inbox'){
      const dev=device(req);return json(res,200,cameraInbox.list(store,dev.event_id,dev.id));
    }
    let ci=/^\/v1\/events\/([0-9a-f-]+)\/camera-inbox$/.exec(p);
    if(ci&&method==='GET'){admin(req);eventManagement.event(store,ci[1]);return json(res,200,cameraInbox.list(store,ci[1],null));}
    ci=/^\/v1\/device\/camera-inbox\/([0-9a-f-]+)\/ack$/.exec(p);
    if(ci&&method==='POST'){const dev=device(req);await readJSON(req);return json(res,200,cameraInbox.acknowledge(store,ci[1],dev));}
    ci=/^\/v1\/events\/([0-9a-f-]+)\/camera-inbox\/([0-9a-f-]+)\/ack$/.exec(p);
    if(ci&&method==='POST'){admin(req);await readJSON(req);return json(res,200,cameraInbox.acknowledge(store,ci[2],{admin:true,event_id:ci[1]}));}
    if (method === 'GET' && p === '/v1/device/gallery') {
      const dev=device(req),event=eventManagement.event(store,dev.event_id);
      return json(res,200,{event_id:event.id,event_name:event.name,gallery_path:'/g/'+event.slug,public_gallery:eventManagement.counts(store,event.id).public_gallery});
    }
    if (method === 'POST' && p === '/v1/device/heartbeat') {
      const dev = device(req), body = await readJSON(req), stats = {};
      Object.assign(stats, operations.sanitizeHeartbeat(body));
      store.run('UPDATE devices SET heartbeat=?,heartbeat_at=? WHERE id=?', JSON.stringify(stats), now(), dev.id);
      return json(res, 200, { ok: true });
    }
    if (method === 'GET' && p === '/v1/device/summary') {
      const dev = device(req);
      return json(res, 200, operations.deviceSummary(store, dev.id));
    }
    if (method === 'GET' && p === '/v1/device/preflight') {
      const dev = device(req), clientId = url.searchParams.get('client_id');
      requireValue(VALID_ID.test(clientId || ''), 400, 'client_id_must_be_uuid');
      const u = store.one('SELECT * FROM uploads WHERE device_id=? AND client_id=? AND is_test=1', dev.id, clientId);
      requireValue(u, 404, 'preflight_not_found');
      return json(res, 200, { client_id: clientId, cloud_verified: u.state === 'complete',
        publication: 'isolated-test-never-public', receipt: response(u).receipt,
        scope: 'Accessible source file to verified cloud storage. Camera-card completeness and guest-browser operation are not tested.' });
    }
    const operationRoute = /^\/v1\/events\/([0-9a-f-]+)\/(reconciliation|diagnostics)$/.exec(p);
    if (method === 'GET' && operationRoute) {
      admin(req);
      requireValue(store.one('SELECT id FROM events WHERE id=?', operationRoute[1]), 404, 'event_not_found');
      return json(res, 200, operationRoute[2] === 'diagnostics'
        ? operations.diagnostics(store, operationRoute[1]) : operations.reconcile(store, operationRoute[1]));
    }
    if (p === '/v1/events' && method === 'POST') {
      admin(req); const body = await readJSON(req);
      const eventId = id(), slug = crypto.randomBytes(16).toString('hex'), policy = body.policy || 'review';
      requireValue(['review','live'].includes(policy), 400, 'invalid_publish_policy');
      store.run('INSERT INTO events(id,name,slug,policy,created) VALUES(?,?,?,?,?)', eventId, text(body.name), slug, policy, now());
      presentation.ensure(store, eventId);
      return json(res, 201, { id: eventId, slug, gallery_path: `/g/${slug}`, policy });
    }
    let control=/^\/v1\/events\/([0-9a-f-]+)\/(photo-policy|diagnostic-export)$/.exec(p);
    if(control && method==='GET'){admin(req);return json(res,200,control[2]==='photo-policy'?photoControls.policy(store,control[1]):photoControls.diagnostics(store,control[1]));}
    if(control && control[2]==='photo-policy' && method==='POST'){admin(req);return json(res,200,photoControls.savePolicy(store,control[1],await readJSON(req)));}
    control=/^\/v1\/photos\/([0-9a-f-]+)\/controls$/.exec(p);
    if(control && method==='POST'){admin(req);return json(res,200,photoControls.setPhoto(store,control[1],await readJSON(req),'admin'));}
    if(control && method==='GET'){admin(req);return json(res,200,photoControls.describe(store,control[1]));}
    if(p==='/v1/device/photo-controls'&&method==='GET'){const dev=device(req);const rows=store.all('SELECT id,starred,status,projector_visible FROM photos WHERE event_id=? AND device_id=? AND is_test=0 ORDER BY seq DESC LIMIT 200',dev.event_id,dev.id);return json(res,200,{photos:rows.map(x=>({photo_id:x.id,starred:!!x.starred,gallery_visible:x.status==='live',projector_visible:!!x.projector_visible&&x.status!=='hidden'}))});}
    control=/^\/v1\/device\/photos\/([0-9a-f-]+)\/controls$/.exec(p);
    if(control && method==='GET'){const dev=device(req),r=store.one('SELECT id FROM photos WHERE id=? AND device_id=? AND event_id=?',control[1],dev.id,dev.event_id);requireValue(r,404,'photo_not_found');return json(res,200,photoControls.describe(store,control[1]));}
    if(control && method==='POST'){const dev=device(req),r=store.one('SELECT id FROM photos WHERE id=? AND device_id=? AND event_id=?',control[1],dev.id,dev.event_id);requireValue(r,404,'photo_not_found');return json(res,200,photoControls.setPhoto(store,control[1],await readJSON(req),'photographer',dev.event_id));}
    control=/^\/v1\/devices\/([0-9a-f-]+)\/admin-visibility$/.exec(p);
    if(control && method==='POST'){admin(req);const b=await readJSON(req);requireValue(Object.keys(b).length===1&&typeof b.hidden==='boolean',400,'invalid_device_visibility');const d=store.one('SELECT * FROM devices WHERE id=? AND is_service=0',control[1]);requireValue(d,404,'device_not_found');store.run('UPDATE devices SET admin_hidden=? WHERE id=?',Number(b.hidden),d.id);return json(res,200,{device_id:d.id,admin_hidden:b.hidden,revoked:!!d.revoked});}
    control=/^\/v1\/devices\/([0-9a-f-]+)\/archive$/.exec(p);
    if(control && method==='POST'){admin(req);const b=await readJSON(req);requireValue(Object.keys(b).length===1&&b.confirm==='ARCHIVE_AND_REVOKE',400,'archive_confirmation_required');const d=store.one('SELECT id,admin_archived FROM devices WHERE id=? AND is_service=0',control[1]);requireValue(d,404,'device_not_found');store.run('UPDATE devices SET revoked=1,admin_hidden=1,admin_archived=1 WHERE id=?',d.id);return json(res,200,{device_id:d.id,revoked:true,archived:true,photos_retained:true});}
    control=/^\/v1\/devices\/([0-9a-f-]+)\/(rename|delete-empty)$/.exec(p);
    if(control&&method==='POST'){
      admin(req);const b=await readJSON(req),dev=store.one('SELECT * FROM devices WHERE id=? AND is_service=0',control[1]);
      requireValue(dev,404,'device_not_found');
      if(control[2]==='rename'){
        requireValue(Object.keys(b).length===1,400,'invalid_rename_fields');
        const label=text(b.label,80);
        store.run('UPDATE devices SET label=? WHERE id=?',label,dev.id);
        return json(res,200,{device_id:dev.id,label});
      }
      requireValue(Object.keys(b).sort().join(',')==='confirm_id,confirm_label'&&b.confirm_id===dev.id&&b.confirm_label===dev.label,400,'device_delete_confirmation_required');
      requireValue(dev.revoked&&dev.admin_archived,409,'archive_and_revoke_before_delete');
      for(const [table,col] of [['photos','device_id'],['uploads','device_id'],['deliveries','device_id'],['print_jobs','device_id'],['station_staff','actor_id'],['preissued_singles','device_id']]){
        requireValue(store.one(`SELECT count(*) n FROM ${table} WHERE ${col}=?`,dev.id).n===0,409,'device_has_history_archive_instead');
      }
      store.tx(()=>{
        store.run('DELETE FROM device_permissions WHERE device_id=?',dev.id);
        store.run('DELETE FROM pairing_invites WHERE entity_id=? OR replacement_device_id=?',dev.id,dev.id);
        requireValue(store.run('DELETE FROM devices WHERE id=? AND revoked=1 AND admin_archived=1',dev.id).changes===1,409,'device_changed');
      });
      return json(res,200,{ok:true,deleted_device:dev.id,media_deleted:false});
    }
    if (p === '/v1/events' && method === 'GET') { admin(req); return json(res, 200, store.all('SELECT * FROM events ORDER BY created DESC')); }
    let em = /^\/v1\/events\/([0-9a-f-]+)\/(lifecycle|visibility-summary)$/.exec(p);
    if(em && method==='GET'){admin(req);return json(res,200,em[2]==='lifecycle'?eventManagement.event(store,em[1]):eventManagement.counts(store,em[1]));}
    if(em && em[2]==='lifecycle' && method==='POST'){
      admin(req);const b=await readJSON(req);
      requireValue(Object.keys(b).length===2&&typeof b.confirm_name==='string'&&typeof b.lifecycle==='string',400,'lifecycle_confirmation_required');
      const e=eventManagement.event(store,em[1]);requireValue(b.confirm_name===e.name,409,'event_name_confirmation_mismatch');
      return json(res,200,eventManagement.transition(store,e.id,b.lifecycle));
    }
    em=/^\/v1\/events\/([0-9a-f-]+)\/delete-empty$/.exec(p);
    if(em&&method==='POST'){admin(req);const b=await readJSON(req);requireValue(Object.keys(b).length===2&&b.confirm_id===em[1]&&typeof b.confirm_name==='string',400,'delete_confirmation_required');return json(res,200,eventManagement.deleteEmpty(store,em[1],b.confirm_name));}
    em=/^\/v1\/photos\/([0-9a-f-]+)\/projector$/.exec(p);
    if(em && method==='POST'){admin(req);const b=await readJSON(req);requireValue(Object.keys(b).length===1,400,'invalid_projector_request');const photo=store.one('SELECT event_id FROM photos WHERE id=?',em[1]);requireValue(photo,404,'photo_not_found');if(b.visible===true)eventManagement.active(store,photo.event_id);return json(res,200,eventManagement.visibility(store,em[1],b.visible));}
    if(p==='/v1/device/slideshow' && method==='GET'){
      const d=device(req),e=eventManagement.event(store,d.event_id),pr=presentation.describe(store,d.event_id);
      return json(res,200,{event_id:e.id,event_name:e.name,lifecycle:e.lifecycle,enabled:pr.enabled,slideshow_path:pr.enabled?pr.slideshow_path:null,revision:pr.revision,projector_photos:eventManagement.counts(store,e.id).projector});
    }
    // H3 projection and shared branding. Admin credentials never appear in share URLs.
    let pm = /^\/v1\/events\/([0-9a-f-]+)\/presentation$/.exec(p);
    if (pm && method === 'GET') { admin(req); return json(res,200,presentation.describe(store,pm[1])); }
    if (pm && method === 'POST') {
      admin(req); const eventId=pm[1], b=await readJSON(req), before=presentation.ensure(store,eventId);
      if(eventManagement.event(store,eventId).lifecycle!=='active')requireValue(b.enabled===false&&Object.keys(b).every(k=>['enabled','revision'].includes(k)),409,'event_not_active_except_disable_slideshow');
      requireValue(Object.keys(b).every(k=>['enabled','settings','name','policy','revision'].includes(k)),400,'unknown_presentation_field');
      requireValue(b.revision === undefined || b.revision === before.revision,409,'presentation_changed_reload');
      requireValue(b.enabled === undefined || typeof b.enabled === 'boolean',400,'invalid_enabled');
      requireValue(b.policy === undefined || ['live','review'].includes(b.policy),400,'invalid_publish_policy');
      const config={...presentation.settings(before),...presentation.validate(b.settings || {})};
      const name=b.name === undefined ? null : text(b.name);
      store.tx(()=>{
        if(name!==null)store.run('UPDATE events SET name=? WHERE id=?',name,eventId);
        if(b.policy!==undefined)store.run('UPDATE events SET policy=? WHERE id=?',b.policy,eventId);
        store.run('UPDATE event_presentation SET enabled=?,settings=?,revision=revision+1,updated=? WHERE event_id=?',
          b.enabled===undefined?before.enabled:Number(b.enabled),JSON.stringify(config),now(),eventId);
        if(b.settings&&Object.prototype.hasOwnProperty.call(b.settings,'auto_projector_new')){
          const ep=photoControls.policy(store,eventId);
          if(ep.configured)store.run('UPDATE event_photo_policies SET projector_auto=?,revision=revision+1 WHERE event_id=?',Number(config.auto_projector_new),eventId);
        }
      });
      return json(res,200,presentation.describe(store,eventId));
    }
    pm = /^\/v1\/events\/([0-9a-f-]+)\/presentation\/rotate$/.exec(p);
    if (pm && method === 'POST') {
      admin(req); presentation.ensure(store,pm[1]);
      store.run('UPDATE event_presentation SET share_token=?,revision=revision+1,updated=? WHERE event_id=?',crypto.randomBytes(16).toString('hex'),now(),pm[1]);
      return json(res,200,presentation.describe(store,pm[1]));
    }
    pm = /^\/v1\/events\/([0-9a-f-]+)\/logo$/.exec(p);
    if (pm && method === 'GET') {
      admin(req); const config=presentation.ensure(store,pm[1]);requireValue(config.logo_key,404,'logo_not_found');
      return serveFile(res,store.file('branding',config.logo_key),'image/png');
    }
    if (pm && method === 'POST') {
      admin(req); const eventId=pm[1]; presentation.ensure(store,eventId);
      requireValue(['image/png','image/jpeg','image/webp'].includes((req.headers['content-type']||'').split(';')[0]),415,'logo_png_jpeg_webp_only');
      requireValue(Number(req.headers['content-length'])>0&&Number(req.headers['content-length'])<=2*1024*1024,413,'logo_maximum_2_mib');
      const savedLogo = await renderer.run(()=>locked('logo:'+eventId,async()=>{
        let temp;
        try{
          let length=0;const parts=[];
          for await(const b of req){length+=b.length;requireValue(length<=2*1024*1024,413,'logo_maximum_2_mib');parts.push(b);}
          const bytes=Buffer.concat(parts);let output;
          try{
            const image=sharp(bytes,{limitInputPixels:16*1024*1024}),meta=await image.metadata();
            requireValue(['png','jpeg','webp'].includes(meta.format)&&(!meta.pages||meta.pages===1),415,'logo_png_jpeg_webp_only');
            output=await image.rotate().resize({width:1200,height:600,fit:'inside',withoutEnlargement:true}).png().toBuffer();
          }catch(e){if(e instanceof HttpError)throw e;fail(422,'invalid_logo_image');}
          checkSpace(output.length);const key=id()+'.png';temp=store.file('temp',key);
          await fsp.writeFile(temp,output,{flag:'wx',mode:0o600});await atomicRename(temp,store.file('branding',key));
          const old=presentation.ensure(store,eventId).logo_key;
          store.run('UPDATE event_presentation SET logo_key=?,revision=revision+1,updated=? WHERE event_id=?',key,now(),eventId);
          if(old)await fsp.rm(store.file('branding',old),{force:true}).catch(()=>{});
          return presentation.describe(store,eventId);
        }finally{if(temp)await fsp.rm(temp,{force:true}).catch(()=>{});}
      }));
      return json(res,200,savedLogo);
    }
    pm = /^\/v1\/events\/([0-9a-f-]+)\/logo\/remove$/.exec(p);
    if(pm&&method==='POST'){
      admin(req);const before=presentation.ensure(store,pm[1]);
      store.run('UPDATE event_presentation SET logo_key=NULL,revision=revision+1,updated=? WHERE event_id=?',now(),pm[1]);
      if(before.logo_key)await fsp.rm(store.file('branding',before.logo_key),{force:true}).catch(()=>{});
      return json(res,200,presentation.describe(store,pm[1]));
    }
    pm = /^\/v1\/s\/([a-f0-9]{32})$/.exec(p);
    if(pm&&method==='GET')return json(res,200,presentation.feed(store,pm[1]));
    pm = /^\/v1\/(s|g)\/([a-f0-9]{32})\/logo$/.exec(p);
    if(pm&&method==='GET'){
      let config;
      if(pm[1]==='s')config=presentation.byToken(store,pm[2]);
      else{const event=store.one('SELECT id FROM events WHERE slug=?',pm[2]);requireValue(event,404,'gallery_not_found');audiences.requireAlbum(store,event.id);config=presentation.ensure(store,event.id);}
      requireValue(config.logo_key,404,'logo_not_found');return serveFile(res,store.file('branding',config.logo_key),'image/png');
    }
    pm = /^\/v1\/s\/([a-f0-9]{32})\/photos\/([0-9a-f-]+)\/delivery$/.exec(p);
    if(pm&&method==='GET'){
      const config=presentation.byToken(store,pm[1]);
      const photo=store.one("SELECT id FROM photos WHERE event_id=? AND id=? AND status<>'hidden' AND projector_visible=1 AND is_test=0",config.event_id,pm[2]);
      requireValue(photo,404,'photo_not_found');return serveFile(res,store.file('delivery',photo.id+'.jpg'),'image/jpeg');
    }
    let m = /^\/v1\/events\/([0-9a-f-]+)\/devices$/.exec(p);
    if (m && method === 'POST') {
      admin(req); eventManagement.active(store,m[1]);
      const body = await readJSON(req), deviceId = id(), secret = crypto.randomBytes(32).toString('base64url');
      store.run('INSERT INTO devices(id,event_id,label,token_hash) VALUES(?,?,?,?)', deviceId, m[1], text(body.label), digest(secret));
      return json(res, 201, { device_id: deviceId, event_id: m[1], token: secret, note: 'Save this device token now; it is not stored in plaintext.' });
    }
    m = /^\/v1\/devices\/([0-9a-f-]+)\/revoke$/.exec(p);
    if (m && method === 'POST') { admin(req); store.run('UPDATE devices SET revoked=1 WHERE id=? AND is_service=0', m[1]); return json(res, 200, { ok: true }); }
    m = /^\/v1\/devices\/([0-9a-f-]+)\/rotate$/.exec(p);
    if (m && method === 'POST') {
      admin(req); const dev=store.one('SELECT * FROM devices WHERE id=?',m[1]);
      requireValue(dev&&!dev.is_service,404,'device_not_found');requireValue(!dev.admin_archived,409,'archived_device_enroll_new_identity');
      const secret=crypto.randomBytes(32).toString('base64url');
      store.run('UPDATE devices SET token_hash=?,revoked=0 WHERE id=?',digest(secret),dev.id);
      return json(res,200,{device_id:dev.id,event_id:dev.event_id,token:secret});
    }
    m = /^\/v1\/events\/([0-9a-f-]+)\/status$/.exec(p);
    if (m && method === 'GET') {
      admin(req);
      requireValue(store.one('SELECT id FROM events WHERE id=?', m[1]), 404, 'event_not_found');
      const before = Number(url.searchParams.get('before') || Number.MAX_SAFE_INTEGER);
      requireValue(Number.isSafeInteger(before) && before > 0, 400, 'invalid_cursor');
      const photos = store.all('SELECT seq,id,filename,device_id,status,projector_visible,starred,size,created,is_test FROM photos WHERE event_id=? AND seq<? ORDER BY seq DESC LIMIT 200', m[1], before);
      return json(res, 200, {
        devices: store.all('SELECT id FROM devices WHERE event_id=? AND is_service=0', m[1]).map(d => operations.deviceSummary(store,d.id)),
        photos, next_before: photos.length === 200 ? photos.at(-1).seq : null,
        counts: store.all('SELECT status,count(*) AS count FROM photos WHERE event_id=? AND is_test=0 GROUP BY status', m[1]),
        test_count: store.one('SELECT count(*) n FROM photos WHERE event_id=? AND is_test=1', m[1]).n,
        visibility: eventManagement.counts(store,m[1]) });
    }
    if (p === '/v1/uploads' && method === 'POST') {
      const dev = device(req), b = await readJSON(req);
      eventManagement.active(store,dev.event_id);
      requireValue(VALID_ID.test(b.client_id || ''), 400, 'client_id_must_be_uuid');
      requireValue(shaOK(b.sha256), 400, 'sha256_required');
      requireValue(Number.isSafeInteger(b.size) && b.size > 0 && b.size <= MAX_FILE, 413, 'file_size_out_of_range');
      requireValue(b.is_test === undefined || typeof b.is_test === 'boolean', 400, 'invalid_test_flag');
      const isTest = b.is_test === true ? 1 : 0;
      requireValue(b.archive_private===undefined||typeof b.archive_private==='boolean',400,'invalid_archive_flag');
      const archivePrivate=b.archive_private===true?1:0;
      requireValue(!archivePrivate||!isTest&&!b.delivery_id,400,'private_archive_must_bind_after_upload');
      const ingestSource=cameraInbox.source(b);
      if(req.isCameraGateway)requireValue(ingestSource==='camera_gateway',403,'camera_token_requires_camera_source');
      const filename = text(b.filename, 240);
      requireValue(/\.jpe?g$/i.test(filename) && !/[\\/]/.test(filename), 415, 'jpeg_only_in_alpha');
      const old = store.one('SELECT * FROM uploads WHERE event_id=? AND device_id=? AND client_id=?', dev.event_id, dev.id, b.client_id);
      if (old) {
        requireValue(old.size === b.size && old.sha256 === b.sha256 && old.filename === filename && old.is_test === isTest && old.archive_private === archivePrivate && old.ingest_source === ingestSource && (old.delivery_id || null) === (b.delivery_id || null), 409, 'client_id_reused_for_different_content');
        return json(res, 200, response(capacity.renew(store,old,maxEventBytes,deviceReservationCap,now(),reservationTTL)));
      }
      deliveries.validateUpload(store,dev,b,isTest);
      const conflict = store.one('SELECT id FROM uploads WHERE event_id=? AND device_id=? AND sha256=? AND is_test<>? LIMIT 1',dev.event_id,dev.id,b.sha256,isTest);
      requireValue(!conflict,409,'test_production_content_conflict','Use a different photograph for the preflight test; test content cannot be promoted.');
      capacity.reserve(store,dev.event_id,dev.id,b.size,maxEventBytes,deviceReservationCap,now(),reservationTTL);
      checkSpace(b.size * 2);
      const uploadId = id(), t = now();
      store.run('INSERT INTO uploads(id,event_id,device_id,client_id,filename,size,sha256,created,updated,is_test,delivery_id,archive_private,ingest_source) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)',
        uploadId, dev.event_id, dev.id, b.client_id, filename, b.size, b.sha256, t, t, isTest, b.delivery_id || null,archivePrivate,ingestSource);
      return json(res, 201, response(ownedUpload(dev, uploadId)));
    }
    m = /^\/v1\/uploads\/([0-9a-f-]+)$/.exec(p);
    if (m && method === 'GET') return json(res, 200, response(ownedUpload(device(req), m[1])));
    m = /^\/v1\/uploads\/([0-9a-f-]+)\/chunks$/.exec(p);
    if (m && method === 'POST') {
      const dev = device(req), uploadId = m[1];
      return locked(uploadId, async () => {
        const u = ownedUpload(dev, uploadId);
        requireValue(u.state === 'receiving', 409, 'upload_already_complete');
        const offset = Number(url.searchParams.get('offset'));
        requireValue(url.searchParams.has('offset') && Number.isSafeInteger(offset) && offset >= 0 && offset % CHUNK === 0 && offset < u.size, 400, 'invalid_offset');
        const chunkHash = req.headers['x-chunk-sha256'];
        requireValue(shaOK(chunkHash), 400, 'chunk_sha256_required');
        const old = store.one('SELECT * FROM chunks WHERE upload_id=? AND offset=?', uploadId, offset);
        const length = Number(req.headers['content-length']);
        const expected = Math.min(CHUNK, u.size - offset);
        requireValue(length === expected, 400, 'invalid_chunk_length');
        // A retried committed chunk may be acknowledged without re-reading the body.
        if (old) {
          requireValue(old.sha256 === chunkHash && old.size === length, 409, 'chunk_conflict');
          req.resume(); return response(u);
        }
        requireValue(offset === u.offset, 409, 'offset_mismatch');
        capacity.renew(store,u,maxEventBytes,deviceReservationCap,now(),reservationTTL);
        checkSpace(length);
        const temp = store.file('temp', `${uploadId}.${id()}.part`);
        let received = 0; const hasher = crypto.createHash('sha256');
        try {
          const meter = new Transform({ transform(chunk, enc, cb) {
            received += chunk.length;
            if (received > expected) return cb(new HttpError(413, 'chunk_too_large'));
            hasher.update(chunk); cb(null, chunk);
          }});
          await pipeline(req, meter, fs.createWriteStream(temp, { flags: 'wx', mode: 0o600 }));
          requireValue(received === expected, 400, 'truncated_chunk');
          requireValue(hasher.digest('hex') === chunkHash, 422, 'chunk_checksum_mismatch');
          // Disk data is durable before its offset is committed. An uncommitted orphan
          // chunk is overwritten by the next retry at the same offset.
          await atomicRename(temp, store.file('chunks', `${uploadId}.${offset}`));
          options.faultHook?.('chunk_renamed');
          store.tx(() => {
            requireValue(device(req).id===dev.id,401,'device_revoked');
            store.run('INSERT INTO chunks VALUES(?,?,?,?)', uploadId, offset, received, chunkHash);
            store.run('UPDATE uploads SET offset=?,updated=? WHERE id=?', offset + received, now(), uploadId);
          });
          return response(ownedUpload(dev, uploadId));
        } finally { await fsp.rm(temp, { force: true }); }
      }).then(data => json(res, 200, data));
    }
    m = /^\/v1\/uploads\/([0-9a-f-]+)\/complete$/.exec(p);
    if (m && method === 'POST') {
      const dev = device(req), uploadId = m[1]; req.resume();
      return renderer.run(()=>locked(uploadId, async () => {
        requireValue(device(req).id===dev.id,401,'device_revoked');
        const u = ownedUpload(dev, uploadId);
        if (u.state === 'complete') { await cleanupChunks(uploadId).catch(() => {}); return response(u); }
        requireValue(u.offset === u.size, 409, 'upload_incomplete');
        const photoId = uploadId; // stable across a crash during finalization
        const temp = store.file('temp', `${uploadId}.assembled`);
        try {
          checkSpace(u.size * 2);
          const handle = await fsp.open(temp, 'w', 0o600);
          const hasher = crypto.createHash('sha256'); let pos = 0;
          try {
            for (const c of store.all('SELECT * FROM chunks WHERE upload_id=? ORDER BY offset', uploadId)) {
              requireValue(c.offset === pos, 500, 'stored_chunk_gap');
              let actual = 0;
              for await (const part of fs.createReadStream(store.file('chunks', `${uploadId}.${c.offset}`), { highWaterMark: 64 * 1024 })) {
                hasher.update(part); let written = 0;
                while (written < part.length) {
                  const result = await handle.write(part, written, part.length - written, pos + written);
                  requireValue(result.bytesWritten > 0, 503, 'storage_write_stalled'); written += result.bytesWritten;
                }
                pos += part.length; actual += part.length;
              }
              requireValue(actual === c.size, 500, 'stored_chunk_size_changed');
            }
            requireValue(pos === u.size && hasher.digest('hex') === u.sha256, 422, 'file_checksum_mismatch');
            await handle.sync();
          } finally { await handle.close(); }
          const duplicate = store.one('SELECT * FROM photos WHERE event_id=? AND device_id=? AND sha256=?', dev.event_id, dev.id, u.sha256);
          if (duplicate) {
            store.tx(()=>{requireValue(device(req).id===dev.id,401,'device_revoked');if(!earlyDelivery.identityConflict(store,u))deliveries.bindPhoto(store,u,duplicate.id);earlyDelivery.claim(store,u,duplicate.id);workflow.linkPrintsForPhoto(store,duplicate.id);cameraInbox.record(store,u,duplicate.id);store.run("UPDATE uploads SET state='complete',photo_id=?,updated=? WHERE id=?",duplicate.id,now(),uploadId);});
            await cleanupChunks(uploadId).catch(()=>{});
            return response(ownedUpload(dev, uploadId));
          }
          let meta;
          try {
            meta = await sharp(temp, { limitInputPixels: 80_000_000, failOn: 'warning' }).metadata();
            requireValue(meta.format === 'jpeg', 415, 'jpeg_required');
            await sharp(temp, { limitInputPixels: 80_000_000, failOn: 'warning' }).rotate().resize({ width: 2560, height: 2560, fit: 'inside', withoutEnlargement: true }).jpeg({ quality: 88 }).toFile(store.file('temp', `${photoId}.delivery`));
            await sharp(temp, { limitInputPixels: 80_000_000, failOn: 'warning' }).rotate().resize({ width: 480, height: 480, fit: 'inside', withoutEnlargement: true }).jpeg({ quality: 78 }).toFile(store.file('temp', `${photoId}.thumb`));
          } catch (e) { if (e instanceof HttpError) throw e; fail(422, 'invalid_or_unsupported_jpeg'); }
          await atomicRename(temp, store.file('originals', `${photoId}.jpg`));
          await atomicRename(store.file('temp', `${photoId}.delivery`), store.file('delivery', `${photoId}.jpg`));
          await atomicRename(store.file('temp', `${photoId}.thumb`), store.file('thumbs', `${photoId}.jpg`));
          options.faultHook?.('originals_renamed');
          const legacy = u.is_test ? 'hidden' : u.delivery_id || u.archive_private ? 'review' : store.one('SELECT policy FROM events WHERE id=?', dev.event_id).policy;
          const legacyProjector = !u.is_test && presentation.settings(presentation.ensure(store,dev.event_id)).auto_projector_new ? 1 : 0;
          store.tx(() => {
            requireValue(device(req).id===dev.id,401,'device_revoked');
            const mismatch=earlyDelivery.identityConflict(store,u);const {status:policy,projector:projectorAuto}=(mismatch||u.ingest_source==='camera_gateway')?{status:u.is_test?'hidden':'review',projector:0}:photoControls.uploadVisibility(store,u,legacy,legacyProjector);
            store.run('INSERT INTO photos(id,event_id,device_id,filename,size,sha256,status,width,height,created,is_test,projector_visible) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)',
              photoId, dev.event_id, dev.id, u.filename, u.size, u.sha256, policy, meta.width, meta.height, now(), u.is_test, projectorAuto);
            if(!mismatch)deliveries.bindPhoto(store,u,photoId);
            earlyDelivery.claim(store,u,photoId);
            workflow.linkPrintsForPhoto(store,photoId);
            cameraInbox.record(store,u,photoId);
            photoControls.audit(store,dev.event_id,photoId,'system','cloud_verified');
            store.run("UPDATE uploads SET state='complete',photo_id=?,updated=? WHERE id=?", photoId, now(), uploadId);
          });
          options.faultHook?.('photo_committed');
          // Housekeeping failure must not invalidate the durable receipt.
          await cleanupChunks(uploadId).catch(() => {});
          return response(ownedUpload(dev, uploadId));
        } finally {
          for (const name of [`${uploadId}.assembled`, `${photoId}.delivery`, `${photoId}.thumb`]) await fsp.rm(store.file('temp', name), { force: true }).catch(() => {});
        }
      })).then(data => json(res, 200, data));
    }
    m = /^\/v1\/photos\/([0-9a-f-]+)\/status$/.exec(p);
    if (m && method === 'POST') {
      admin(req); const b = await readJSON(req);
      const photoOwner=store.one('SELECT event_id FROM photos WHERE id=?',m[1]);requireValue(photoOwner,404,'photo_not_found');eventManagement.active(store,photoOwner.event_id);
      requireValue(['review','live','hidden'].includes(b.status), 400, 'invalid_status');
      const target = store.one('SELECT is_test FROM photos WHERE id=?', m[1]);
      requireValue(target,404,'photo_not_found');
      requireValue(!target.is_test || b.status === 'hidden',409,'test_photo_cannot_publish');
      store.tx(()=>{
        requireValue(store.run('UPDATE photos SET status=? WHERE id=?', b.status, m[1]).changes > 0, 404, 'photo_not_found');
        if(b.status==='hidden'){store.run('UPDATE delivery_items SET released=0 WHERE photo_id=?',m[1]);store.run('UPDATE collection_memberships SET released=0 WHERE photo_id=?',m[1]);store.run('UPDATE photos SET projector_visible=0 WHERE id=?',m[1]);}
      });
      return json(res, 200, { ok: true });
    }
    m = /^\/v1\/photos\/([0-9a-f-]+)\/(original|delivery|thumb)$/.exec(p);
    if (m && method === 'GET') {
      admin(req); const photo = store.one('SELECT * FROM photos WHERE id=?', m[1]);
      requireValue(photo, 404, 'photo_not_found');
      return serveFile(res, store.file(m[2] === 'original' ? 'originals' : m[2] === 'thumb' ? 'thumbs' : 'delivery', `${photo.id}.jpg`), 'image/jpeg', m[2] === 'original' ? photo.filename : undefined);
    }
    m = /^\/v1\/g\/([a-f0-9]{32})$/.exec(p);
    if (m && method === 'GET') {
      const event = store.one('SELECT id,name FROM events WHERE slug=?', m[1]);
      requireValue(event, 404, 'gallery_not_found');audiences.requireAlbum(store,event.id);
      const before = Number(url.searchParams.get('before') || Number.MAX_SAFE_INTEGER);
      requireValue(Number.isSafeInteger(before) && before > 0, 400, 'invalid_cursor');
      const photos = store.all("SELECT seq,id,width,height,created FROM photos WHERE event_id=? AND status='live' AND is_test=0 AND seq<? ORDER BY seq DESC LIMIT 100", event.id, before);
      return json(res, 200, { name: event.name, branding:presentation.publicBrand(presentation.ensure(store,event.id),`/v1/g/${m[1]}`), refresh_seconds: 10, total: store.one("SELECT count(*) n FROM photos WHERE event_id=? AND status='live' AND is_test=0", event.id).n, photos, next_before: photos.length === 100 ? photos.at(-1).seq : null });
    }
    m = /^\/v1\/g\/([a-f0-9]{32})\/visible$/.exec(p);
    if (m && method === 'POST') {
      const e = store.one('SELECT id FROM events WHERE slug=?',m[1]);
      requireValue(e,404,'gallery_not_found');audiences.requireAlbum(store,e.id);
      const b = await readJSON(req);
      requireValue(Array.isArray(b.ids) && b.ids.length <= 500 && b.ids.every(x => typeof x === 'string' && VALID_ID.test(x)),400,'invalid_photo_ids');
      const visible = b.ids.length ? store.all(`SELECT id FROM photos WHERE event_id=? AND status='live' AND is_test=0 AND id IN (${b.ids.map(() => '?').join(',')})`,e.id,...b.ids).map(x => x.id) : [];
      return json(res,200,{visible});
    }
    m = /^\/v1\/g\/([a-f0-9]{32})\/photos\/([0-9a-f-]+)\/(thumb|delivery)$/.exec(p);
    if (m && method === 'GET') {
      const photo = store.one("SELECT p.* FROM photos p JOIN events e ON e.id=p.event_id WHERE e.slug=? AND p.id=? AND p.status='live' AND p.is_test=0", m[1], m[2]);
      requireValue(photo, 404, 'photo_not_found');audiences.requireAlbum(store,photo.event_id);
      return serveFile(res, store.file(m[3] === 'thumb' ? 'thumbs' : 'delivery', `${photo.id}.jpg`), 'image/jpeg', url.searchParams.has('download') ? 'LensDrop-'+photo.id+'.jpg' : undefined);
    }
    fail(404, 'not_found');
  }
  const server = http.createServer((req, res) => {
    route(req, res).catch(err => {
      if (res.headersSent || res.destroyed) { if (!res.destroyed) res.destroy(); return; }
      const status = err.status || (['ENOSPC','EDQUOT'].includes(err.code) ? 507 : 500);
      if ([429,503,507].includes(status)) res.setHeader('Retry-After', status === 507 ? '60' : '5');
      photoControls.logError(store,req.method,req.url.split('?')[0],status,String(err.code||'internal_error'));
      if (status >= 500) console.error(JSON.stringify({ type: 'request_error', code: err.code || 'internal_error' }));
      json(res, status, { error: err instanceof HttpError ? err.code : status === 507 ? 'cloud_storage_low' : 'internal_error' });
    });
  });
  server.requestTimeout = 90_000; server.headersTimeout = 15_000; server.keepAliveTimeout = 5_000;
  return { server, store, close: async () => { await new Promise(r => server.close(r)); store.close(); } };
}
if (require.main === module) {
  const app = createApp();
  const host = process.env.HOST || '127.0.0.1', port = Number(process.env.PORT || 3000);
  app.server.listen(port, host, () => console.log(`LensDrop ${require('../package.json').version} listening on ${host}:${port}`));
  for (const signal of ['SIGINT','SIGTERM']) process.on(signal, () => app.close().then(() => process.exit(0)));
}
module.exports = { createApp, CHUNK, MAX_FILE };
