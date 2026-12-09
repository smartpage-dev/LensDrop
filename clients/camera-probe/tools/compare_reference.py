#!/usr/bin/env python3
"""Compare exact USB-received bytes with SD-card file. Opens inputs read-only."""
import argparse, hashlib, json, pathlib, sys

def digest(path):
    h=hashlib.sha256(); n=0
    with path.open('rb') as f:
        for b in iter(lambda:f.read(1024*1024),b''):
            h.update(b); n+=len(b)
    return n,h.hexdigest()

def compare(raw, original):
    raw=pathlib.Path(raw); original=pathlib.Path(original)
    if not raw.is_file() or not original.is_file(): raise ValueError('Select two existing files')
    if raw.resolve()==original.resolve(): raise ValueError('Select two distinct files: received payload and SD-card original')
    a,ha=digest(raw); b,hb=digest(original); common=0
    with raw.open('rb') as r, original.open('rb') as s:
        while common<min(a,b):
            n=min(1024*1024,min(a,b)-common); x=r.read(n); y=s.read(n)
            if len(x)!=n or len(y)!=n: raise IOError('File changed during compare')
            if x!=y:
                common+=next(i for i,(u,v) in enumerate(zip(x,y)) if u!=v); break
            common+=n
    if (a,ha)!=digest(raw) or (b,hb)!=digest(original): raise IOError('Input changed; repeat using stable copies')
    if a==b and ha==hb and common==a: verdict='BYTE_IDENTICAL'
    elif common==a and a<b: verdict='RECEIVED_IS_SHORTER_PREFIX'
    elif common==b and b<a: verdict='RECEIVED_HAS_TRAILING_BYTES'
    else: verdict='DIFFERENT_BYTES'
    return dict(verdict=verdict,received_bytes=a,received_sha256=ha,sd_bytes=b,sd_sha256=hb,common_prefix_bytes=common,original_equivalence=(verdict=='BYTE_IDENTICAL'),note='Only BYTE_IDENTICAL supports exact equality for these two files. Prefix/trailing results do not prove cause. Files are unchanged.')

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('received',nargs='?');p.add_argument('sd_original',nargs='?');args=p.parse_args()
    a=args.received or input('Received .bin or candidate .jpg path: ').strip().strip('"'); b=args.sd_original or input('Matching SD-card original JPEG path: ').strip().strip('"')
    try: print(json.dumps(compare(a,b),indent=2));return 0
    except (OSError,ValueError) as e: print('COMPARE REFUSED: '+str(e),file=sys.stderr);return 1
if __name__=='__main__':sys.exit(main())
