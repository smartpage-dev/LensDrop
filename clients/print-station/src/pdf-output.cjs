'use strict';
// Deterministic, dependency-free PDF for a verified JPEG. No Windows spooler.
const fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto'),P=require('./print-protocol.cjs');
function exifOrientation(b){
 try{if(b.subarray(0,6).toString('binary')!=='Exif\0\0')return 1;const t=b.subarray(6),le=t.subarray(0,2).toString()==='II';if(!le&&t.subarray(0,2).toString()!=='MM')return 1;
 const u16=n=>le?t.readUInt16LE(n):t.readUInt16BE(n),u32=n=>le?t.readUInt32LE(n):t.readUInt32BE(n);if(u16(2)!==42)return 1;const o=u32(4),n=u16(o);for(let i=0;i<n;i++){const p=o+2+i*12;if(u16(p)===274&&u16(p+2)===3&&u32(p+4)===1){const v=u16(p+8);return v>=1&&v<=8?v:1;}}}catch{}return 1;
}
function jpegInfo(b){
 P.check(Buffer.isBuffer(b)&&b.length>=16&&b.length<=P.MAX_FILE&&b[0]===255&&b[1]===216,'pdf_jpeg_required');let i=2,info=null,orientation=1,scan=false,ended=false;
 while(i<b.length){if(scan){while(i<b.length&&b[i]!==255)i++;if(i>=b.length)break;}else P.check(b[i]===255,'pdf_jpeg_structure_invalid');
 while(i<b.length&&b[i]===255)i++;if(i>=b.length)break;const m=b[i++];if(scan&&(m===0||(m>=208&&m<=215)))continue;if(m===217){ended=true;break;}scan=false;
 P.check(i+2<=b.length&&m!==216&&m!==0&&!(m>=208&&m<=215),'pdf_jpeg_structure_invalid');const n=b.readUInt16BE(i);P.check(n>=2&&i+n<=b.length,'pdf_jpeg_structure_invalid');const s=b.subarray(i+2,i+n);i+=n;
 if(m===225&&s.subarray(0,6).toString('binary')==='Exif\0\0')orientation=exifOrientation(s);
 if([192,193,194].includes(m)){P.check(s.length>=6&&!info&&s[0]===8,'pdf_unsupported_jpeg');const h=s.readUInt16BE(1),w=s.readUInt16BE(3),c=s[5];P.check(w>0&&h>0&&w*h<=60*1024*1024&&[1,3].includes(c)&&s.length===6+3*c,'pdf_unsupported_jpeg');info={w,h,c};}
 if(m===218){P.check(info&&s.length>=6,'pdf_jpeg_structure_invalid');scan=true;info.scans=(info.scans||0)+1;}
 }
 P.check(ended&&info?.scans,'pdf_jpeg_structure_invalid');return {...info,orientation};
}
// Transform normalized image coordinates in PDF's bottom-left coordinate system.
const transforms={1:[1,0,0,1,0,0],2:[-1,0,0,1,1,0],3:[-1,0,0,-1,1,1],4:[1,0,0,-1,0,1],5:[0,-1,-1,0,1,1],6:[0,-1,1,0,0,1],7:[0,1,1,0,0,0],8:[0,1,-1,0,1,0]};
const num=n=>Number(n.toFixed(5)).toString();
function buildPDF(jpeg,profile,copies=1){
 const p=P.profiles([profile])[0];P.check(Number.isInteger(copies)&&copies>=1&&copies<=5,'invalid_copies');const {w,h,c,orientation}=jpegInfo(jpeg);
 const pw=p.width_hundredths*.72,ph=p.height_hundredths*.72,swap=orientation>=5,ow=swap?h:w,oh=swap?w:h;
 // Fit without crop/stretch. As with native PhotoLayout, rotate to use more of the sheet.
 const rotate=Math.min(pw/oh,ph/ow)>Math.min(pw/ow,ph/oh)+1e-8;
 const dw0=rotate?oh:ow,dh0=rotate?ow:oh,scale=Math.min(pw/dw0,ph/dh0),dw=dw0*scale,dh=dh0*scale;
 const [a,b,cc,d,e,f]=transforms[orientation];const t=rotate?[b,-a,d,-cc,f,1-e]:[a,b,cc,d,e,f];
 const matrix=[t[0]*dw,t[1]*dh,t[2]*dw,t[3]*dh,(pw-dw)/2+t[4]*dw,(ph-dh)/2+t[5]*dh].map(num).join(' ');
 const ops=Buffer.from('q\n'+matrix+' cm\n/Im0 Do\nQ\n');const objs=[null,Buffer.from('<< /Type /Catalog /Pages 2 0 R >>'),Buffer.from('<< /Type /Pages /Count '+copies+' /Kids ['+Array.from({length:copies},(_,i)=>(5+i)+' 0 R').join(' ')+'] >>'),Buffer.concat([Buffer.from('<< /Type /XObject /Subtype /Image /Width '+w+' /Height '+h+' /ColorSpace '+(c===1?'/DeviceGray':'/DeviceRGB')+' /BitsPerComponent 8 /Filter /DCTDecode /Length '+jpeg.length+' >>\nstream\n'),jpeg,Buffer.from('\nendstream')]),Buffer.concat([Buffer.from('<< /Length '+ops.length+' >>\nstream\n'),ops,Buffer.from('endstream')])];
 for(let i=0;i<copies;i++)objs.push(Buffer.from('<< /Type /Page /Parent 2 0 R /MediaBox [0 0 '+num(pw)+' '+num(ph)+'] /Resources << /XObject << /Im0 3 0 R >> >> /Contents 4 0 R >>'));
 const parts=[Buffer.from('%PDF-1.4\n%\xE2\xE3\xCF\xD3\n','binary')],offsets=[0];let size=parts[0].length;
 for(let i=1;i<objs.length;i++){offsets.push(size);const block=Buffer.concat([Buffer.from(i+' 0 obj\n'),objs[i],Buffer.from('\nendobj\n')]);parts.push(block);size+=block.length;}
 parts.push(Buffer.from('xref\n0 '+objs.length+'\n0000000000 65535 f \n'+offsets.slice(1).map(n=>String(n).padStart(10,'0')+' 00000 n \n').join('')+'trailer\n<< /Size '+objs.length+' /Root 1 0 R >>\nstartxref\n'+size+'\n%%EOF\n'));return Buffer.concat(parts);
}
function outputPath(root,id){P.check(P.UUID.test(id),'invalid_pdf_id');return path.join(root,'pdf-output',id+'.pdf');}
function writePDF(root,id,jpeg,profile,copies){const file=outputPath(root,id),pdf=buildPDF(jpeg,profile,copies);fs.mkdirSync(path.dirname(file),{recursive:true,mode:0o700});
 const same=()=>{const st=fs.lstatSync(file);P.check(st.isFile()&&!st.isSymbolicLink()&&st.size===pdf.length&&P.hash(fs.readFileSync(file))===P.hash(pdf),'pdf_output_conflict',409);return file;};
 if(fs.existsSync(file))return same();let used=0,count=0;for(const e of fs.readdirSync(path.dirname(file),{withFileTypes:true})){if(e.isFile()){used+=fs.statSync(path.join(path.dirname(file),e.name)).size;count++;}}P.check(count<1000&&used+pdf.length<=2*1024**3,'pdf_output_storage_limit',507);const tmp=file+'.'+crypto.randomUUID()+'.part';let fd;
 try{fd=fs.openSync(tmp,'wx',0o600);fs.writeFileSync(fd,pdf);fs.fsyncSync(fd);fs.closeSync(fd);fd=undefined;
  // No-overwrite publication. NTFS and ordinary Linux filesystems support hard links.
  try{fs.linkSync(tmp,file);}catch(e){if(e.code==='EEXIST')return same();throw e;}
  if(process.platform!=='win32'){const dir=fs.openSync(path.dirname(file),'r');try{fs.fsyncSync(dir);}finally{fs.closeSync(dir);}}
  return file;
 }finally{if(fd!==undefined)fs.closeSync(fd);fs.rmSync(tmp,{force:true});}
}
module.exports={jpegInfo,buildPDF,outputPath,writePDF};
