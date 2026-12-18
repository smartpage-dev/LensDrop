'use strict';
// Local settings only. The nine-field H5 job contract and public profile schema stay unchanged.
const P = require('./print-protocol.cjs');
const PRESETS = Object.freeze([
 {id:'cp9550-photo-4x6',label:'CP9550DW 4x6 photo',layout:'single',cut:'none',pieces:1},
 {id:'cp9550-strip-pair-auto',label:'CP9550DW 2x6 AUTO pair (1 copy = 2 strips)',layout:'strip_pair',cut:'driver_multicut',pieces:2},
 {id:'cp9550-strip-pair-manual',label:'CP9550DW 2x6 MANUAL pair (1 copy = 2 strips)',layout:'strip_pair',cut:'manual',pieces:2},
 {id:'cp9550-strip-pair-type1',label:'CP9550DW Type 1 - duplicate single strip',layout:'strip_pair',cut:'driver_multicut',pieces:2,form:'type1'},
 {id:'cp9550-strip-pair-type2',label:'CP9550DW Type 2 - duplicate single strip',layout:'strip_pair',cut:'driver_multicut',pieces:2,form:'type2'},
 {id:'cp9550-sheet-pair-type1',label:'CP9550DW Type 1 - precomposed 4x6 sheet',layout:'precomposed_pair',cut:'driver_multicut',pieces:2,form:'type1'},
 {id:'cp9550-sheet-pair-type2',label:'CP9550DW Type 2 - precomposed 4x6 sheet',layout:'precomposed_pair',cut:'driver_multicut',pieces:2,form:'type2'},
 {id:'cp9550-photo-6x8',label:'CP9550DW 6x8 photo',layout:'single',cut:'none',pieces:1,form:'6x8'},
 {id:'cp9550-photo-6x85',label:'CP9550DW 6x8.5 photo',layout:'single',cut:'none',pieces:1,form:'6x85'},
 {id:'cp9550-photo-6x9',label:'CP9550DW 6x9 photo',layout:'single',cut:'none',pieces:1,form:'6x9'}
]);
function snapshot(s, printer, preset) {
 P.check(s && s.schema === 1 && s.printer === printer, 'recapture_selected_printer_settings');
 P.check(typeof s.devmode_base64 === 'string' && s.devmode_base64.length <= 180000 && /^[A-Za-z0-9+/]+={0,2}$/.test(s.devmode_base64),'invalid_driver_snapshot');
 const b=Buffer.from(s.devmode_base64,'base64');
 P.check(b.length>=72 && b.length<=131072 && b.toString('base64')===s.devmode_base64,'invalid_driver_snapshot');
 const size=b.readUInt16LE(68),extra=b.readUInt16LE(70);
 P.check(size>=72 && size+extra===b.length && P.hash(b)===s.sha256,'driver_snapshot_checksum_mismatch');
 P.check(P.SHA.test(s.driver_fingerprint) && typeof s.driver_name==='string' && /cp[\s_-]*9550/i.test(s.driver_name),'cp9550_driver_required');
 P.check(typeof s.paper_name==='string' && s.paper_name.length<=256 && Number.isInteger(s.raw_kind) && typeof s.landscape==='boolean','invalid_driver_paper');
 const w=s.width_hundredths,h=s.height_hundredths,short=Math.min(w,h),long=Math.max(w,h);
 const form=preset?.form, name=s.paper_name.toLowerCase().replace(/\s+/g,'');
 const sheet=short>=390&&short<=430&&long>=590&&long<=640;
 P.check(Number.isInteger(w)&&Number.isInteger(h),'invalid_driver_paper');
 if(form==='type1'||form==='type2'){
   P.check(/5x15x2/.test(name)&&name.includes(form)&&!name.includes(form==='type1'?'type2':'type1'),'select_exact_dual_strip_driver_form');
   P.check(sheet,'capture_4x6_sheet_not_single_2x6');
 }else if(form){
   const nominal={'6x8':800,'6x85':850,'6x9':900}[form];
   P.check(short>=580&&short<=630&&Math.abs(long-nominal)<=25&&!/type[12]|5x15x2/.test(name),'select_matching_large_photo_form');
 }else{
   P.check(sheet,'capture_4x6_sheet_not_single_2x6');
   if(preset?.cut!=='driver_multicut')P.check(!/type[12]|5x15x2/.test(name),'normal_photo_requires_uncut_form');
 }
 return Object.fromEntries(['schema','printer','driver_name','driver_fingerprint','paper_name','raw_kind','width_hundredths','height_hundredths','landscape','devmode_base64','sha256'].map(k=>[k,s[k]]));
}
// Reserve freshly generated manager IDs; existing legacy IDs keep their contract.
function mode(p){return /^pdf-[a-f0-9]{24}$/.test(p.id)?'pdf':/^sim-[a-f0-9]{24}$/.test(p.id)?'simulation':/^win-[a-f0-9]{24}$/.test(p.id)?'windows':'legacy';}
function managerLabel(kind,label){const prefix=kind==='pdf'?'PDF test - ':kind==='simulation'?'Simulation - ':'Windows - ';return prefix+label.trim().replace(/^(PDF test|Simulation|Windows) - /,'');}
function normalize(list, previous=[]) {
 const safe=P.profiles(list);
 for(let i=0;i<safe.length;i++){
  const b=list[i],p=safe[i],preset=PRESETS.find(x=>x.id===p.id);
  P.check(typeof b.printer==='string'&&b.printer.length>0&&b.printer.length<=256,'invalid_printer');p.printer=b.printer;
  if(preset){
   P.check(b.model==='Mitsubishi CP9550DW' && b.layout===preset.layout && b.cut===preset.cut,'invalid_cp9550_preset');
   p.model=b.model;p.layout=preset.layout;p.cut=preset.cut;
   p.driver_snapshot=snapshot(b.driver_snapshot,p.printer,preset);
   P.check(p.width_hundredths===(p.driver_snapshot.landscape?p.driver_snapshot.height_hundredths:p.driver_snapshot.width_hundredths)&&p.height_hundredths===(p.driver_snapshot.landscape?p.driver_snapshot.width_hundredths:p.driver_snapshot.height_hundredths),'profile_paper_snapshot_mismatch');
   P.check(b.driver_mode_confirmed===true,'confirm_driver_cut_mode');p.driver_mode_confirmed=true;
  }else{
   // Existing generic/ASK-300 profiles are preserved; they cannot smuggle a new layout.
   P.check(!b.layout&&!b.cut&&!b.driver_snapshot&&!b.model,'use_builtin_cp9550_profile');
   const kind=mode(p);
   if(kind==='pdf'||kind==='simulation'){P.check(b.printer===(kind==='pdf'?'LENSDROP_PDF':'LENSDROP_SIMULATION'),'invalid_test_profile');P.check(p.label===managerLabel(kind,p.label),'test_profile_label_required');}
   if(kind==='windows'){P.check(!/pdf|xps|onenote|fax|file writer/i.test(b.printer),'virtual_queue_use_builtin_pdf');P.check(p.label===managerLabel(kind,p.label),'windows_profile_label_required');}
  }
  const old=previous.find(x=>x.id===p.id);
  if(old&&P.stable(old)!==P.stable(p))P.check(p.revision>old.revision,'increment_profile_revision',409);
 }
 return safe;
}
module.exports={PRESETS,snapshot,normalize,mode,managerLabel};
