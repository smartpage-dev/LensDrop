'use strict';
const {test}=require('node:test'), assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const {fixture}=require('./h5-fixture.cjs');
test('Admin R1 serves identical fresh entrypoints and exact versioned assets without cache',async()=>{const f=await fixture();try{
 const pub=path.join(__dirname,'../public');const html=fs.readFileSync(path.join(pub,'index.html'),'utf8');
 for(const route of ["/", "/admin", "/admin-h51323-r1", "/admin-h51323-r1.html", "/admin-h5133", "/admin-h5133.html", "/admin-h5134", "/admin-h5134.html", "/admin-h5135", "/admin-h5135.html", "/admin-h514", "/admin-h514.html", "/admin-h515", "/admin-h515.html", "/admin-h6rc1", "/admin-h6rc1.html"]){const r=await fetch(f.base+route);assert.equal(r.status,200);assert.equal(r.headers.get('cache-control'),'no-store');assert.equal(await r.text(),html);}
 const names=[...html.matchAll(/(?:src|href)="\/(ld-h6rc1-[^"/]+)"/g)].map(m=>m[1]);assert.equal(names.length,18);
 for(const name of names){const r=await fetch(f.base+'/'+name);assert.equal(r.status,200,name);assert.equal(r.headers.get('cache-control'),'no-store');assert.match(r.headers.get('content-type'),name.endsWith('.js')?/javascript/:/css/);const bytes=Buffer.from(await r.arrayBuffer());assert.deepEqual(bytes,fs.readFileSync(path.join(pub,name)));assert.deepEqual(bytes,fs.readFileSync(path.join(pub,name.replace('ld-h6rc1-',''))));}
 assert.equal((await fetch(f.base+'/ld-h6rc1-server.js')).status,404);assert.equal((await fetch(f.base+'/v1/admin/deployment')).status,401);
 assert.match(html,/adminWorkspaceBuild/);assert.match(fs.readFileSync(path.join(pub,'ld-h6rc1-operations-shell.js'),'utf8'),/11 sections loaded/);
 }finally{await f.close();}});
