'use strict';
// No cloud credentials needed and no event storage is opened by this build check.
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { DatabaseSync } = require('node:sqlite');
const sharp = require('sharp');
const root = path.join(__dirname, '..');
(async () => {
  const [major, minor] = process.versions.node.split('.').map(Number);
  if (!((major === 22 && minor >= 13) || major === 24)) throw new Error('Use Node 22.13+ within 22.x, or Node 24.x.');
<<<<<<< Updated upstream
  for (const file of ['server.js', 'tools/personal-qr-rehearsal.cjs', 'scripts/generate-secrets.cjs', 'src/server.cjs', 'src/store.cjs', 'src/hosting.cjs', 'src/operations.cjs', 'src/presentation.cjs', 'src/event-management.cjs', 'src/photo-controls.cjs', 'src/qr.cjs', 'src/deliveries.cjs', 'src/dual-collections.cjs', 'src/early-delivery.cjs', 'src/event-workflow.cjs', 'public/staff-desk.js', 'src/onboarding-print.cjs', 'shared/print-protocol.cjs', 'public/onboarding-admin.js', 'public/personal.js', 'public/personal-admin.js', 'public/app.js', 'public/photo-controls-admin.js', 'public/gallery.js', 'public/presentation-admin.js', 'public/slideshow.js', 'public/slideshow-model.js', 'public/qr.js']) {
=======
  for(const dir of ['src','shared','public','scripts','tools'])for(const name of fs.readdirSync(path.join(root,dir),{recursive:true})){const file=path.join(root,dir,name);if(/\.(?:js|cjs)$/.test(file)&&fs.statSync(file).isFile())execFileSync(process.execPath,['--check',file]);}
  for (const file of ['server.js', 'tools/personal-qr-rehearsal.cjs', 'scripts/generate-secrets.cjs', 'src/server.cjs', 'src/store.cjs', 'src/hosting.cjs', 'src/operations.cjs', 'src/presentation.cjs', 'src/event-management.cjs', 'src/photo-controls.cjs', 'src/qr.cjs', 'src/deliveries.cjs', 'src/dual-collections.cjs', 'src/early-delivery.cjs', 'src/event-workflow.cjs', 'public/staff-desk.js', 'src/onboarding-print.cjs', 'shared/print-protocol.cjs', 'public/onboarding-admin.js', 'public/admin-lite.js', 'public/photo-thumbs.js', 'public/personal.js', 'public/personal-admin.js', 'public/app.js', 'public/photo-controls-admin.js', 'public/gallery.js', 'public/presentation-admin.js', 'public/slideshow.js', 'public/slideshow-model.js', 'public/qr.js', 'public/guest-admin.js', 'public/photo-ticket-admin.js', 'public/operations-shell.js', 'public/camera-admin.js', 'public/admin-lite-admin.js', 'public/guest-upload.js', 'public/pair.js']) {
>>>>>>> Stashed changes
    execFileSync(process.execPath, ['--check', path.join(root, file)]);
  }
  for (const file of ['public/index.html', 'public/gallery.html', 'public/app.js', 'public/photo-controls-admin.js', 'public/gallery.js', 'public/style.css', 'public/slideshow.html', 'public/slideshow.css', 'public/qr.js']) {
    if (!fs.statSync(path.join(root, file)).size) throw new Error('Missing or empty asset: ' + file);
  }
  // Keep the alternate HTML and all cache-busting admin assets byte-identical.
  const adminAssets = ["style.css", "staff-desk.css", "hotfix.css", "qr.js", "staff-desk.js", "app.js", "photo-thumbs.js", "presentation-admin.js", "personal-admin.js", "onboarding-admin.js", "operations-shell.js", "photo-controls-admin.js", "camera-admin.js", "guest-admin.js", "photo-ticket-admin.js", "admin-lite-admin.js", "ops-monitor.css", "ops-monitor.js"];
  const adminHtml=fs.readFileSync(path.join(root,'public','index.html'));
  for(const name of fs.readdirSync(path.join(root,'public')).filter(x=>/^admin-h.*\.html$/.test(x)))if(!adminHtml.equals(fs.readFileSync(path.join(root,'public',name))))throw new Error('Mixed Admin HTML: '+name);
  for(const asset of adminAssets){ const alias='ld-h6rc1-'+asset; if(!adminHtml.toString().includes('/'+alias+'"')||!fs.readFileSync(path.join(root,'public',asset)).equals(fs.readFileSync(path.join(root,'public',alias)))) throw new Error('Mixed Admin R1 asset: '+asset); }
  const db = new DatabaseSync(':memory:');
  try { db.exec('CREATE TABLE check_build(x INTEGER); INSERT INTO check_build VALUES(1)');
    if (db.prepare('SELECT x FROM check_build').get().x !== 1) throw new Error('SQLite check failed');
  } finally { db.close(); }
  const svg=require('../src/qr.cjs').toSvg('https://example.invalid/s/'+'a'.repeat(32));
  if(!svg.includes('<svg')||!svg.includes('<path'))throw new Error('Local QR encoder check failed');
  const jpeg = await sharp({ create: { width: 8, height: 8, channels: 3, background: '#808080' } }).jpeg().toBuffer();
  const info = await sharp(jpeg).metadata();
  if (info.format !== 'jpeg' || info.width !== 8) throw new Error('sharp native JPEG check failed');
  console.log(JSON.stringify({ ok: true, version: require('../package.json').version,
    node: process.version, sharp: require('sharp/package.json').version,
    checked: ['CommonJS startup syntax', 'in-memory SQLite', 'native JPEG encoding and decoding', 'web assets', 'local QR encoder'],
    runtime_storage: 'not opened by build; runtime and redeploy checks still required' }, null, 2));
})().catch(e => { console.error(e.message); process.exitCode = 1; });
