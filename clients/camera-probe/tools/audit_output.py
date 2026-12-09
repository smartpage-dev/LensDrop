#!/usr/bin/env python3
"""Verify Alpha 2.4 output ZIP identity and optional original-candidate ZIP association.
Read-only, no extraction, no claim of native encoder fidelity or SD-original equivalence."""
import argparse, csv, hashlib, io, json, pathlib, re, sys, zipfile
MIB=1024*1024
HEADER=['source_sha256','source_bytes','profile','width','height','quality_used','output_bytes','output_sha256','target_met','mode']
HASH=re.compile(r'[a-f0-9]{64}')
PROFILE=re.compile(r'v1-(delivery|print)-e([0-9]+)-q([0-9]+)-k([0-9]+)')
def digest(z,name,expected):
    count=0;h=hashlib.sha256()
    with z.open(name) as f:
        while True:
            b=f.read(65536)
            if not b: break
            count+=len(b)
            if count>expected: raise ValueError('Entry exceeds declared size')
            h.update(b)
    if count!=expected: raise ValueError('Entry size mismatch')
    return h.hexdigest()
def audit(path,originals=None,decode=False):
    # Verify the original archive itself, not just its manifest. No extraction.
    candidates=None
    if originals:
        from audit_export import audit as audit_candidates
        audit_candidates(originals)
        with zipfile.ZipFile(originals) as z:
            candidates={r['sha256']:int(r['bytes']) for r in csv.DictReader(io.StringIO(z.read('manifest.tsv').decode('utf-8')),delimiter='\t')}
    if decode:
        from PIL import Image
        Image.MAX_IMAGE_PIXELS=100_000_000
    with zipfile.ZipFile(path) as z:
        infos=z.infolist();names={i.filename:i.file_size for i in infos}
        if len(names)!=len(infos) or len(names)>1001 or not 1<=names.get('output-manifest.tsv',0)<=1024*1024: raise ValueError('Invalid output archive entries or manifest cap')
        if sum(n for k,n in names.items() if k!='output-manifest.tsv')>2048*MIB: raise ValueError('Output archive byte cap')
        reader=csv.DictReader(io.StringIO(z.read('output-manifest.tsv').decode('utf-8')),delimiter='\t')
        if reader.fieldnames!=HEADER: raise ValueError('Invalid output manifest header')
        expected={'output-manifest.tsv'};rows=[];unmatched=[]
        for r in reader:
            if None in r or any(v is None for v in r.values()): raise ValueError('Invalid record')
            src,h,p=r['source_sha256'],r['output_sha256'],r['profile'];m=PROFILE.fullmatch(p)
            if not HASH.fullmatch(src) or not HASH.fullmatch(h) or m is None: raise ValueError('Invalid output identity')
            purpose,e,q,k=m.groups();edge,quality,target=int(e),int(q),int(k);w,ht,used,orig,n=(int(r[x]) for x in ('width','height','quality_used','source_bytes','output_bytes'))
            if not (1<=w<=65535 and 1<=ht<=65535 and w*ht<=100_000_000 and 4<=orig<=64*MIB and 4<=n<=64*MIB and 60<=quality<=100 and 0<=target<=32768): raise ValueError('Geometry or quality outside policy')
            if edge==0:
                if quality!=100 or target!=0 or used!=100 or r['mode']!='original' or src!=h or orig!=n: raise ValueError('Original pass-through mismatch')
            else:
                if not (800<=edge<=6000 and max(w,ht)<=edge and w*ht<=24_000_000 and r['mode']=='derived'): raise ValueError('Derived geometry outside policy')
                allowed={quality} if not target else {quality,max(60,quality-10),max(60,quality-20),60}
                if used not in allowed: raise ValueError('Encoder quality outside policy')
            if r['target_met']!=str(not target or n<=target*1024).lower(): raise ValueError('Target status mismatch')
            name='outputs/'+src+'-'+p+'.jpg'
            if name in expected or names.get(name)!=n or digest(z,name,n)!=h: raise ValueError('Missing, duplicate or changed output: '+name)
            expected.add(name)
            if candidates is not None and candidates.get(src)!=orig: unmatched.append(src)
            if decode:
                with z.open(name) as f, Image.open(f) as im:
                    im.load()
                    if edge:
                        if im.size!=(w,ht) or im.getexif() or getattr(im,'n_frames',1)!=1: raise ValueError('Derived decoder geometry/metadata mismatch')
                    else:
                        ow,oh=im.size
                        if im.getexif().get(274,1) in (5,6,7,8): ow,oh=oh,ow
                        if (ow,oh)!=(w,ht): raise ValueError('Original display geometry mismatch')
            rows.append(r)
        if not rows or len(rows)>1000 or expected!=set(names): raise ValueError('Unexpected or missing ZIP entries')
        return {'output_hashes':'VERIFIED','outputs':len(rows),'original_mode':sum(r['mode']=='original' for r in rows),'derived_mode':sum(r['mode']=='derived' for r in rows),'source_bytes_sum':sum(int(r['source_bytes']) for r in rows),'output_bytes_sum':sum(int(r['output_bytes']) for r in rows),'target_unmet':sum(r['target_met']=='false' for r in rows),'source_association':'NOT_CHECKED' if candidates is None else ('UNMATCHED' if unmatched else 'VERIFIED_AGAINST_CANDIDATE_ZIP'),'unmatched_source_hashes':sorted(set(unmatched)),'desktop_decode':'VERIFIED' if decode else 'NOT_RUN','note':'Hashes and declared provenance, optional source ZIP membership and desktop decode. Not proof of Android visual fidelity, color accuracy, actual print quality or SD-original equivalence.'}
def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('zip',nargs='?');p.add_argument('--originals');p.add_argument('--decode',action='store_true',help='Optional Pillow desktop decode');a=p.parse_args()
    try:
        path=pathlib.Path(a.zip or input('LensDrop output ZIP: ').strip().strip('"')).resolve(strict=True);r=audit(path,a.originals,a.decode);print(json.dumps(r,indent=2));return 2 if r['unmatched_source_hashes'] else 0
    except (ValueError,OSError,UnicodeError,zipfile.BadZipFile,ImportError) as e: print('OUTPUT AUDIT REFUSED:',e,file=sys.stderr);return 1
if __name__=='__main__':sys.exit(main())
