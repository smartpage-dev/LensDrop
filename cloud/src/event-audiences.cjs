'use strict';
// H5.13.1. A gallery link, public projector link and guest upload QR have independent switches.
const {requireValue:need}=require('./store.cjs');
function migrate(s){s.tx(()=>{
 s.db.exec(`CREATE TABLE IF NOT EXISTS event_audience_controls(event_id TEXT PRIMARY KEY REFERENCES events(id),
  album_enabled INTEGER NOT NULL DEFAULT 1 CHECK(album_enabled IN(0,1)),revision INTEGER NOT NULL DEFAULT 1,updated INTEGER NOT NULL);
 `);
 // Historical gallery links keep working after an upgrade: album is enabled by default.
 s.run('INSERT OR IGNORE INTO event_audience_controls(event_id,updated) SELECT id,? FROM events',Date.now());
 if(s.one('PRAGMA user_version').user_version<13)s.db.exec('PRAGMA user_version=13');
 });}
function describe(s,id){require('./event-management.cjs').event(s,id);
 const r=s.one('SELECT * FROM event_audience_controls WHERE event_id=?',id);return {event_id:id,album_enabled:r?!!r.album_enabled:true,album_revision:r?.revision||1,
 slideshow_enabled:!!s.one('SELECT enabled FROM event_presentation WHERE event_id=?',id)?.enabled,
 guest_upload_enabled:!!s.one('SELECT enabled FROM event_guest_links WHERE event_id=?',id)?.enabled,
 note:'Disabling Event Album blocks its public API and media even if a photo remains album-approved. Slideshow and private guest links are independent.'};}
function albumEnabled(s,id){return s.one('SELECT album_enabled FROM event_audience_controls WHERE event_id=?',id)?.album_enabled!==0;}
function requireAlbum(s,id){need(albumEnabled(s,id),404,'event_album_disabled');}
function set(s,id,b){need(b&&Object.keys(b).sort().join(',')==='album_enabled,revision'&&typeof b.album_enabled==='boolean'&&Number.isSafeInteger(b.revision),400,'invalid_album_controls');
 require('./event-management.cjs').active(s,id);const before=describe(s,id);need(before.album_revision===b.revision,409,'album_settings_changed_reload');
 s.run('INSERT INTO event_audience_controls(event_id,album_enabled,revision,updated) VALUES(?,?,?,?) ON CONFLICT(event_id) DO UPDATE SET album_enabled=excluded.album_enabled,revision=excluded.revision,updated=excluded.updated',id,Number(b.album_enabled),b.revision+1,Date.now());
 return describe(s,id);}
module.exports={migrate,describe,albumEnabled,requireAlbum,set};
