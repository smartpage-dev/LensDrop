from pathlib import Path
import hashlib,json,sys
root=Path(__file__).resolve().parents[2]
manifest=json.loads((root/'clients/camera-probe/PROBE_SOURCE_SHA256.json').read_text())
issues=[]
for p,h in manifest.items():
 f=root/p
 if not f.is_file() or hashlib.sha256(f.read_bytes()).hexdigest()!=h:issues.append(p)
if issues:sys.exit('Camera Probe source mismatch: '+repr(issues))
print(f'Camera Probe source gate: {len(manifest)} files')
