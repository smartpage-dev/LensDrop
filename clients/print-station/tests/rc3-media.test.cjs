'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),P=require('../src/print-protocol.cjs'),R=require('../src/printer-profiles.cjs');
const {fixture}=require('./rc3-fixture.cjs');
for(const t of R.PRESETS){test('RC3 accepts exact preset '+t.id,()=>{const p=fixture(t.id);assert.deepEqual(R.normalize([p]),[p]);assert.equal(Object.keys(P.profiles([p])[0]).length,6);});}
test('all ten formats coexist without changing public contract',()=>{const list=R.PRESETS.map(t=>fixture(t.id));assert.equal(R.normalize(list).length,10);assert.equal(new Set(list.map(p=>p.id)).size,10);});
for(const [name,mutate,error] of [
 ['wrong Type 2 form',p=>p.driver_snapshot.paper_name='5x15x2 Type2(2x6"x2)',/exact_dual/],
 ['normal 4R form for Type 1',p=>p.driver_snapshot.paper_name='10x15 (4x6")',/exact_dual/],
 ['single strip canvas',p=>{p.driver_snapshot.width_hundredths=200;p.width_hundredths=200;},/not_single_2x6/],
 ['precomposed switched to duplicate',p=>p.layout='strip_pair',/invalid_cp9550/],
 ['unconfirmed cutter',p=>p.driver_mode_confirmed=false,/confirm_driver/],
 ['wrong driver',p=>p.driver_snapshot.driver_name='Other',/cp9550_driver/]
])test('reject '+name,()=>{const p=fixture('cp9550-sheet-pair-type1');mutate(p);assert.throws(()=>R.normalize([p]),error);});
test('normal 4R must not capture a named dual-cut form',()=>{const p=fixture('cp9550-photo-4x6');p.driver_snapshot.paper_name='5x15x2 Type1';assert.throws(()=>R.normalize([p]),/uncut_form/);});
test('large format must match its captured dimensions',()=>{const p=fixture('cp9550-photo-6x9');p.driver_snapshot.height_hundredths=800;assert.throws(()=>R.normalize([p]),/large_photo_form/);});
test('landscape precomposed uses effective dimensions',()=>{const p=fixture('cp9550-sheet-pair-type2');p.driver_snapshot.landscape=true;p.width_hundredths=600;p.height_hundredths=400;assert.deepEqual(R.normalize([p]),[p]);});
test('changing driver snapshot requires new revision and retains old object',()=>{const old=fixture('cp9550-strip-pair-type2'),p=structuredClone(old);p.driver_snapshot.raw_kind=257;assert.throws(()=>R.normalize([p],[old]),/increment_profile/);p.revision=2;assert.equal(R.normalize([p],[old])[0].driver_snapshot.raw_kind,257);assert.equal(old.driver_snapshot.raw_kind,256);});
