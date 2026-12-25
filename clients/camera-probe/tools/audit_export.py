#!/usr/bin/env python3
"""Read an Alpha 2/2.1/2.2 exported candidate ZIP without extracting or changing it.
Reports file integrity, observed-event outcomes, gap flags and timing. Not an SD-original comparison."""
import argparse, csv, hashlib, io, json, pathlib, re, statistics, sys, zipfile, datetime, struct

MIB=1024*1024
HASH=re.compile(r'[a-f0-9]{64}')
TERMINAL={'SAVED','DUPLICATE','REJECTED','SKIPPED','MANUAL_SAVED','MANUAL_DUPLICATE','MANUAL_REJECTED'}
FILE_STATES={'SAVED','DUPLICATE','MANUAL_SAVED','MANUAL_DUPLICATE'}

def fail(message):
    raise ValueError(message)

def capture_ms(header):
    """Bounded read-only EXIF DateTimeOriginal/SubSecTimeOriginal. No clock sync assumption."""
    try:
        if header[:2]!=b'\xff\xd8': return None
        pos=2; payload=None
        while pos+4<=len(header):
            if header[pos]!=255: return None
            while pos<len(header) and header[pos]==255: pos+=1
            if pos>=len(header): return None
            marker=header[pos];pos+=1
            if marker in (0xda,0xd9): break
            if marker==1 or 0xd0<=marker<=0xd7: continue
            if pos+2>len(header): return None
            size=int.from_bytes(header[pos:pos+2],'big')
            if size<2 or pos+size>len(header): return None
            chunk=header[pos+2:pos+size];pos+=size
            if marker==0xe1 and chunk.startswith(b'Exif\0\0'):
                payload=chunk[6:];break
        if payload is None or len(payload)<8: return None
        order={'II':'<','MM':'>'}.get(payload[:2].decode('ascii'))
        if order is None: return None
        def u16(p): return struct.unpack_from(order+'H',payload,p)[0]
        def u32(p): return struct.unpack_from(order+'I',payload,p)[0]
        def ifd(off):
            if off<8 or off+2>len(payload): raise ValueError('IFD offset')
            n=u16(off)
            if n>512 or off+2+12*n+4>len(payload): raise ValueError('IFD size')
            out={}
            for i in range(n):
                p=off+2+12*i;tag=u16(p)
                if tag in out: raise ValueError('duplicate EXIF tag')
                out[tag]=(u16(p+2),u32(p+4),p+8)
            return out
        if u16(2)!=42: return None
        fields=ifd(u32(4));typ,n,p=fields[0x8769]
        if typ!=4 or n!=1: return None
        exif=ifd(u32(p))
        def string(tag):
            typ,n,p=exif[tag]
            if typ!=2 or not 1<=n<=64: raise ValueError('EXIF string size')
            if n>4: p=u32(p)
            if p<0 or p+n>len(payload): raise ValueError('EXIF string bounds')
            return payload[p:p+n].rstrip(b'\0').decode('ascii')
        stamp=datetime.datetime.strptime(string(0x9003),'%Y:%m:%d %H:%M:%S')
        ms=int((stamp-datetime.datetime(1970,1,1)).total_seconds())*1000
        if 0x9291 in exif:
            frac=string(0x9291)
            if not re.fullmatch(r'[0-9]{1,9}',frac): return None
            ms+=int((frac+'000')[:3])
            return (ms, min(3,len(frac)))
        return (ms,0)
    except (KeyError,ValueError,struct.error,UnicodeError,OverflowError): return None

def stats(values):
    return {'count':len(values),'mean':round(statistics.mean(values),2) if values else None,'min':min(values) if values else None,'max':max(values) if values else None}

def relative_capture(saved, capture):
    if not saved or capture is None or any(h not in capture or capture[h] is None for h,t in saved):
        return {'status':'UNAVAILABLE','note':'Missing EXIF DateTimeOriginal; absolute clock offset is not established.'}
    if len({h for h,t in saved})!=len(saved): return {'status':'UNAVAILABLE','note':'Repeated content cannot establish unique capture chronology.'}
    c=[capture[h][0] for h,t in saved];t=[t for h,t in saved]
    if any(b<a for a,b in zip(c,c[1:])) or any(b<a for a,b in zip(t,t[1:])):
        return {'status':'UNAVAILABLE','note':'Non-monotonic camera or phone clock/save order.'}
    growth=[(v-t[0])-(u-c[0]) for u,v in zip(c,t)]
    return {'status':'RELATIVE_ONLY','count':len(c),'camera_capture_span_ms':c[-1]-c[0],'phone_saved_span_ms':t[-1]-t[0],'relative_delay_growth_ms':growth[-1],'peak_relative_delay_ms':max(growth),'minimum_exif_subsecond_digits':min(capture[h][1] for h,_ in saved),'note':'Independent clocks aligned to first saved/captured pair. Not absolute capture-to-save latency; clock changes, reordered events and EXIF precision may affect this estimate.'}

def inspect_run(data, filename, manifest, capture=None):
    states={}; counts={key:0 for key in sorted(TERMINAL)}; times={}; metrics={}; problems=[]; refs=set(); resource=[]; config=[]; pre=dup=other=0; began=ended=False; saved=[]; phase={k:[] for k in ("queueWaitMs","processingMs","metadataMs","transferAndSyncMs","validationCommitMs","readinessWaitMs")}; pending_now=peak=0;drain=[]
    if not data.endswith(b'\n'): problems.append('Incomplete final line'); data=data[:data.rfind(b'\n')+1]
    for n,line in enumerate(data.decode('utf-8').splitlines(),1):
        f=line.split('\t',3)
        if len(f)!=4 or not f[0].isdigit() or not re.fullmatch(r'-|[0-9a-f]{8}',f[2]) or ended:
            problems.append(f'Malformed/out-of-order record {n}'); continue
        t,st,h,detail=int(f[0]),f[1],f[2],f[3]
        if st=='BEGIN':
            if began or n!=1: problems.append('Unexpected BEGIN')
            began=True
        elif st=='END': ended=True
        elif st=='GAP': problems.append('Explicit gap: '+detail)
        elif st=='CONFIG':
            config.append(detail)
            if detail.startswith('stopDrain='): drain.append(detail)
        elif st=='RESOURCE': resource.append(detail)
        elif st=='ARMED': pass
        elif st=='PRE_ARM': pre+=1
        elif st=='DUP_EVENT': dup+=1
        elif st=='OTHER_EVENT': other+=1
        elif st=='PENDING':
            if h=='-' or h in states: problems.append('Duplicate/invalid pending handle: '+h)
            else: states[h]='PENDING'; times[h]=t; pending_now+=1; peak=max(peak,pending_now)
        elif st=='TRY':
            if states.get(h)!='PENDING': problems.append('TRY without pending: '+h)
        elif st in TERMINAL:
            if states.get(h)!='PENDING': problems.append('Terminal without pending: '+h); continue
            states[h]=st; counts[st]+=1; pending_now-=1
            if st in FILE_STATES:
                m=re.fullmatch(r'([a-f0-9]{64}) bytes=([0-9]+)',detail)
                if not m or manifest.get(m[1])!=int(m[2]): problems.append('Saved/duplicate reference absent or length mismatch: '+h)
                else:
                    refs.add(m[1])
                    if st=='SAVED': saved.append((m[1],t))
            if st=='SAVED' and t>=times[h]: metrics[h]=t-times[h]
        elif st=='METRIC':
            m=re.search(r'(?:^| )observedToTerminalMs=([0-9]+)(?: |$)',detail)
            if states.get(h)=='SAVED' and m:
                metrics[h]=int(m[1])
                for key in phase:
                    v=re.search(r'(?:^| )'+key+r'=([0-9]+)(?: |$)',detail)
                    if v: phase[key].append(int(v[1]))
        else: problems.append('Unknown record: '+st)
    if not began: problems.append('Missing BEGIN')
    if not ended: problems.append('Missing END')
    pending=[h for h,st in states.items() if st=='PENDING']
    if pending: problems.append('Unresolved handles')
    values=list(metrics.values())
    return {'journal':filename,'observed_unique_handles':len(states),'outcomes':counts,'pre_arm_excluded':pre,'duplicate_notifications':dup,'other_event_notifications':other,'pending_handles':pending,'rejected_handles':[h for h,st in states.items() if st in ('REJECTED','MANUAL_REJECTED')],'gap_or_uncertain':bool(problems),'problems':problems,'referenced_hashes':sorted(refs),'config':config,'resource_samples':resource,'saved_latency_ms':stats(values),'peak_observed_pending':peak,'stop_drain_records':drain,'phase_ms':{k:stats(v) for k,v in phase.items()},'capture_relative':relative_capture(saved,capture)}

def audit_recovery(data,manifest,runs):
    # Separate evidence; historical journal gaps are never rewritten or hidden.
    if not data.endswith(b'\n'): fail('Torn recovery ledger')
    lines=data.decode('utf-8').splitlines()
    if not lines or lines[0]!='type\tphone_ms\trun\thandle\tsha256\tbytes\tname_b64\torigin' or len(lines)>2001: fail('Invalid recovery ledger header/cap')
    gaps={(r['journal'].split('/')[-1],h) for r in runs for h in r['pending_handles']+r['rejected_handles']}
    prior={h for r in runs if 'recoverySelection=currentInventory' not in r['config'] for h in r['referenced_hashes']}
    imported={}; linked={}; problems=[]
    for line in lines[1:]:
        f=line.split('\t')
        if len(f)!=8 or not f[1].isdigit() or not HASH.fullmatch(f[4]) or not f[5].isdigit() or not 4<=int(f[5])<=64*MIB: fail('Invalid recovery row')
        kind,_,run,handle,sha,n,name,origin=f;n=int(n)
        if kind=='IMPORT' and (run,handle)==('-','-') and origin in ('SD_SELECTED','CAMERA_SELECTED') and sha not in imported and re.fullmatch(r'[A-Za-z0-9_-]*',name): imported[sha]=n
        elif kind=='LINK' and (run,handle) in gaps and origin=='OPERATOR_CONFIRMED' and not name and imported.get(sha)==n and (run,handle) not in linked and sha not in linked.values(): linked[(run,handle)]=sha
        else: fail('Conflicting recovery ledger row')
    for sha,n in imported.items():
        if manifest.get(sha)!=n: problems.append('Imported original absent or size mismatch: '+sha)
    valid={k:v for k,v in linked.items() if manifest.get(v)==imported[v] and v not in prior}
    return {'imported_hashes':sorted(imported),'operator_associations':[{'run':k[0],'handle':k[1],'sha256':v,'local_verified':k in valid} for k,v in linked.items()], 'historical_outstanding':len(gaps),'operator_linked_with_local_original':len(valid),'remaining_unresolved':len(gaps)-len(valid),'problems':problems,'note':'Manual associations only; no stale handle replay and no proof of all missed captures.'}

def audit(path):
    with zipfile.ZipFile(path) as z:
        infos=z.infolist(); names=[i.filename for i in infos]; sizes={i.filename:i.file_size for i in infos}
        if len(infos)>1130 or len(set(names))!=len(names) or sum(sizes.values())>2177*MIB+300000: fail('Archive limits or duplicate entries')
        if 'manifest.tsv' not in sizes or sizes['manifest.tsv']>300000: fail('Missing/oversize manifest')
        candidates={}; journals=[]
        for name,n in sizes.items():
            if name=='manifest.tsv': continue
            if name=='recovery-v1.tsv' and 0<n<=MIB: continue
            m=re.fullmatch(r'candidates/([a-f0-9]{64})\.jpg',name)
            if m and 4<=n<=64*MIB: candidates[m[1]]=n
            elif re.fullmatch(r'journals/run-[0-9]+\.tsv',name) and 0<=n<=MIB: journals.append(name)
            else: fail('Unexpected or oversize archive entry: '+name)
        if len(candidates)>1000 or sum(candidates.values())>2048*MIB or len(journals)>128: fail('Candidate or journal cap')
        manifest={}
        with io.StringIO(z.read('manifest.tsv').decode('utf-8')) as stream:
            reader=csv.DictReader(stream,delimiter='\t')
            if reader.fieldnames!=['name','bytes','sha256']: fail('Invalid manifest header')
            for row in reader:
                sha=row['sha256']; size=row['bytes']
                if not HASH.fullmatch(sha or '') or row['name']!=sha+'.jpg' or not (size or '').isdigit() or sha in manifest: fail('Invalid/duplicate manifest record')
                manifest[sha]=int(size)
        if not candidates or candidates!=manifest: fail('ZIP entries differ from manifest')
        capture={}
        for sha,n in manifest.items():
            h=hashlib.sha256(); count=0;header=bytearray()
            with z.open('candidates/'+sha+'.jpg') as f:
                while True:
                    b=f.read(65536)
                    if not b: break
                    count+=len(b); h.update(b)
                    if len(header)<MIB: header.extend(b[:MIB-len(header)])
            if count!=n or h.hexdigest()!=sha: fail('Candidate hash or size mismatch: '+sha)
            capture[sha]=capture_ms(header)
        runs=[inspect_run(z.read(name),name,manifest,capture) for name in sorted(journals)]
        hashes=set().union(*(set(r['referenced_hashes']) for r in runs))
        recovery=audit_recovery(z.read('recovery-v1.tsv'),manifest,runs) if 'recovery-v1.tsv' in sizes else None
        if recovery: hashes.update(recovery['imported_hashes'])
        return {'recovery_evidence':recovery,'candidate_hash_integrity':'VERIFIED','candidate_count':len(candidates),'candidate_bytes':sum(candidates.values()),'runs':runs,'journal_evidence':('PRESENT' if runs else 'NO_JOURNALS'),'unreferenced_candidates':sorted(set(manifest)-hashes),'note':'Local archive and observed journals only; SD-original equality and actual shutter count are NOT verified. A clean journal cannot prove all camera events were received. Manual and automatic records are separate.'}

def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('zip',nargs='?');parser.add_argument('--report',type=pathlib.Path);args=parser.parse_args()
    try:
        p=pathlib.Path(args.zip or input('LensDrop exported candidate ZIP: ').strip().strip('"')).resolve(strict=True)
        result=audit(p);text=json.dumps(result,indent=2,ensure_ascii=True);print(text)
        if args.report:
            with args.report.open('x',encoding='utf-8') as f: f.write(text+'\n')
        return 2 if not result['runs'] or any(r['gap_or_uncertain'] for r in result['runs']) else 0
    except (OSError,ValueError,zipfile.BadZipFile,UnicodeError) as e: print('AUDIT REFUSED:',e,file=sys.stderr);return 1
if __name__=='__main__': sys.exit(main())
