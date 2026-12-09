import hashlib, pathlib, sys, tempfile, unittest, zipfile
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'tools'))
from audit_output import audit, HEADER
class OutputAudit(unittest.TestCase):
    def make(self,path,mode='original',bad=False,extra=False,target=False):
        raw=b'\xff\xd8\xff\xd9';h=hashlib.sha256(raw).hexdigest();p='v1-delivery-e0-q100-k0' if mode=='original' else 'v1-delivery-e1600-q85-k1';quality=100 if mode=='original' else 85
        row=[h,'4',p,'1','1',str(quality),'4',h,'false' if target else 'true',mode]
        with zipfile.ZipFile(path,'w') as z:
            z.writestr('output-manifest.tsv','\t'.join(HEADER)+'\n'+'\t'.join(row)+'\n');z.writestr('outputs/'+h+'-'+p+'.jpg',b'fail' if bad else raw)
            if extra:z.writestr('unexpected','x')
        return h
    def test_original(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'out.zip';h=self.make(p);self.assertEqual(audit(p)['original_mode'],1)
            c=pathlib.Path(d)/'src.zip';raw=b'\xff\xd8\xff\xd9'
            with zipfile.ZipFile(c,'w') as z:z.writestr('manifest.tsv',f'name\tbytes\tsha256\n{h}.jpg\t4\t{h}\n');z.writestr('candidates/'+h+'.jpg',raw)
            self.assertEqual(audit(p,c)['source_association'],'VERIFIED_AGAINST_CANDIDATE_ZIP')
    def test_derivative(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'out.zip';self.make(p,'derived');self.assertEqual(audit(p)['derived_mode'],1)
    def test_retention_ledger(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'out.zip';h=self.make(p,'derived')
            with zipfile.ZipFile(p,'a') as z:z.writestr('retention-ledger.tsv',f'source_sha256\tstate\tpolicy\n{h}\tOPTIMIZED_ONLY\tOPTIMIZED v1-delivery-e1600-q85-k1 -\n')
            self.assertEqual(audit(p)['retention_states'],{'OPTIMIZED_ONLY':1})
            p=pathlib.Path(d)/'bad.zip';h=self.make(p,'derived')
            with zipfile.ZipFile(p,'a') as z:z.writestr('retention-ledger.tsv',f'source_sha256\tstate\tpolicy\n{h}\tPENDING\tOPTIMIZED v1-delivery-e1600-q85-k1 -\n')
            with self.assertRaises(ValueError):audit(p)
    def test_failures(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'out.zip'
            for params in ({'bad':True},{'extra':True},{'target':True}):
                self.make(p,**params)
                with self.assertRaises(ValueError):audit(p)
if __name__=='__main__':unittest.main()
