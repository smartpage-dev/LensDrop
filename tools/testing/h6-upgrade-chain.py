"""Run on exact release ZIPs in order; only synthetic temporary storage is created."""
import os,sys,tempfile,zipfile,pathlib,subprocess,json,hashlib,shutil
from pathlib import Path
assert len(sys.argv)>=4,'Usage: python h6-upgrade-chain.py NODE_MODULES_DIR BASELINE_ZIP RELEASE_ZIP...'
modules=Path(sys.argv[1]).resolve();assert (modules/'sharp').exists(),'Install pinned cloud sharp first'
fixture=Path(__file__).with_name('h6-upgrade-fixture.cjs')
with tempfile.TemporaryDirectory(prefix='lensdrop-upgrade-chain-') as t:
 root=Path(t);state=root/'synthetic-state.json';env={**os.environ,'TMPDIR':t,'TEMP':t,'TMP':t,'NODE_PATH':str(modules)}
 for i,archive in enumerate(sys.argv[2:]):
  repo=root/('source-'+str(i));repo.mkdir()
  if Path(archive).is_dir():
   for prefix in ('cloud','clients/print-station'):
    shutil.copytree(Path(archive)/prefix,repo/prefix,ignore=shutil.ignore_patterns('node_modules','.git','*.png','*.log','*.sqlite'))
   shutil.copy2(Path(archive)/'CURRENT_RELEASE.json',repo/'CURRENT_RELEASE.json')
  else:
   with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for n in z.namelist():
     if n=='CURRENT_RELEASE.json' or n.startswith(('cloud/','clients/print-station/')):
      p=Path(n);assert not p.is_absolute() and '..' not in p.parts
      z.extract(n,repo)
  subprocess.run(['node',str(fixture),'seed' if i==0 else 'verify',str(repo),str(state)],env=env,check=True)
  shutil.rmtree(repo)
print('PASS exact-source sequential upgrade chain; no production database or credentials used')
