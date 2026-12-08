"""Check completeness and SHA-256 evidence references only; never certify or alter production approval."""
from pathlib import Path
import hashlib,json,re,sys,datetime
required=set('HOSTINGER BACKUP_RESTORE WINDOWS_NATIVE WINDOWS_CRASH PDF PHYSICAL PRINT_INTERRUPTION ANDROID_BUILD ANDROID_INTAKE ANDROID_SOAK CAMERA_FTPS EVENT_BURST GUEST_PRIVACY STAFF_SCOPE UI_ACCEPTANCE'.split())
def check(record):
    p=Path(record).resolve();r=json.loads(p.read_text());errors=[];root=p.parent
    if r.get('schema')!='lensdrop-h6-field-acceptance/1' or r.get('candidate')!='H6 RC1':errors.append('wrong candidate record')
    if not re.fullmatch(r'[a-f0-9]{64}',str(r.get('candidate_sha256',''))):errors.append('exact candidate SHA-256 missing')
    if not r.get('reviewer') or not r.get('environment'):errors.append('reviewer/environment missing')
    gates=r.get('gates',{})
    if set(gates)!=required:errors.append('field gate inventory mismatch')
    for k in sorted(required):
        g=gates.get(k,{})
        if g.get('status')!='pass':errors.append(k+': not passed');continue
        try:datetime.date.fromisoformat(g.get('date',''))
        except ValueError:errors.append(k+': date missing/invalid')
        if not str(g.get('notes','')).strip():errors.append(k+': operator notes missing')
        f=(root/str(g.get('evidence_file',''))).resolve()
        if not f.is_relative_to(root) or not f.is_file() or f==p:errors.append(k+': evidence missing or outside record directory');continue
        if hashlib.sha256(f.read_bytes()).hexdigest()!=g.get('evidence_sha256'):errors.append(k+': evidence checksum mismatch')
    if r.get('production_approved') is not False:errors.append('record must not grant production approval; separate owner review required')
    return errors
if __name__=='__main__':
    errors=check(sys.argv[1]);print('\n'.join(errors) if errors else 'Evidence references complete. Actual test validity and production approval require independent owner review.');sys.exit(2 if errors else 0)
