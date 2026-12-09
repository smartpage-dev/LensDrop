#!/usr/bin/env python3
"""Read an Alpha 2/2.1 exported candidate ZIP without extracting or changing it.
Reports file integrity, observed-event outcomes, gap flags and timing. Not an SD-original comparison."""
import argparse, csv, hashlib, io, json, pathlib, re, statistics, sys, zipfile

MIB=1024*1024
HASH=re.compile(r'[a-f0-9]{64}')
TERMINAL={'SAVED','DUPLICATE','REJECTED','SKIPPED','MANUAL_SAVED','MANUAL_DUPLICATE','MANUAL_REJECTED'}
FILE_STATES={'SAVED','DUPLICATE','MANUAL_SAVED','MANUAL_DUPLICATE'}

def fail(message):
    raise ValueError(message)

def inspect_run(data, filename, manifest):
    states={}; counts={key:0 for key in sorted(TERMINAL)}; times={}; metrics={}; problems=[]; refs=set(); resource=[]; config=[]; pre=dup=other=0; began=ended=False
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
        elif st=='CONFIG': config.append(detail)
        elif st=='RESOURCE': resource.append(detail)
        elif st=='ARMED': pass
        elif st=='PRE_ARM': pre+=1
        elif st=='DUP_EVENT': dup+=1
        elif st=='OTHER_EVENT': other+=1
        elif st=='PENDING':
            if h=='-' or h in states: problems.append('Duplicate/invalid pending handle: '+h)
            else: states[h]='PENDING'; times[h]=t
        elif st=='TRY':
            if states.get(h)!='PENDING': problems.append('TRY without pending: '+h)
        elif st in TERMINAL:
            if states.get(h)!='PENDING': problems.append('Terminal without pending: '+h); continue
            states[h]=st; counts[st]+=1
            if st in FILE_STATES:
                m=re.fullmatch(r'([a-f0-9]{64}) bytes=([0-9]+)',detail)
                if not m or manifest.get(m[1])!=int(m[2]): problems.append('Saved/duplicate reference absent or length mismatch: '+h)
                else: refs.add(m[1])
            if st=='SAVED' and t>=times[h]: metrics[h]=t-times[h]
        elif st=='METRIC':
            m=re.search(r'(?:^| )observedToTerminalMs=([0-9]+)(?: |$)',detail)
            if states.get(h)=='SAVED' and m: metrics[h]=int(m[1])
        else: problems.append('Unknown record: '+st)
    if not began: problems.append('Missing BEGIN')
    if not ended: problems.append('Missing END')
    pending=[h for h,st in states.items() if st=='PENDING']
    if pending: problems.append('Unresolved handles')
    values=list(metrics.values())
    return {'journal':filename,'observed_unique_handles':len(states),'outcomes':counts,'pre_arm_excluded':pre,'duplicate_notifications':dup,'other_event_notifications':other,'pending_handles':pending,'gap_or_uncertain':bool(problems),'problems':problems,'referenced_hashes':sorted(refs),'config':config,'resource_samples':resource,'saved_latency_ms':{'count':len(values),'mean':round(statistics.mean(values),2) if values else None,'min':min(values) if values else None,'max':max(values) if values else None}}

def audit(path):
    with zipfile.ZipFile(path) as z:
        infos=z.infolist(); names=[i.filename for i in infos]; sizes={i.filename:i.file_size for i in infos}
        if len(infos)>1129 or len(set(names))!=len(names) or sum(sizes.values())>2176*MIB+300000: fail('Archive limits or duplicate entries')
        if 'manifest.tsv' not in sizes or sizes['manifest.tsv']>300000: fail('Missing/oversize manifest')
        candidates={}; journals=[]
        for name,n in sizes.items():
            if name=='manifest.tsv': continue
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
        for sha,n in manifest.items():
            h=hashlib.sha256(); count=0
            with z.open('candidates/'+sha+'.jpg') as f:
                while True:
                    b=f.read(65536)
                    if not b: break
                    count+=len(b); h.update(b)
            if count!=n or h.hexdigest()!=sha: fail('Candidate hash or size mismatch: '+sha)
        runs=[inspect_run(z.read(name),name,manifest) for name in sorted(journals)]
        hashes=set().union(*(set(r['referenced_hashes']) for r in runs))
        return {'candidate_hash_integrity':'VERIFIED','candidate_count':len(candidates),'candidate_bytes':sum(candidates.values()),'runs':runs,'journal_evidence':('PRESENT' if runs else 'NO_JOURNALS'),'unreferenced_candidates':sorted(set(manifest)-hashes),'note':'Local archive and observed journals only; SD-original equality and actual shutter count are NOT verified. A clean journal cannot prove all camera events were received. Manual and automatic records are separate.'}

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
