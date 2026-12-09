import hashlib, pathlib, sys, tempfile, unittest, zipfile
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'tools'))
from audit_export import audit
class AuditExportTest(unittest.TestCase):
    def create(self,path,gap=False,bad=False):
        data=b'\xff\xd8\xff\xd9';h=hashlib.sha256(data).hexdigest()
        with zipfile.ZipFile(path,'w') as z:
            z.writestr('candidates/'+h+'.jpg',b'FAIL' if bad else data)
            z.writestr('manifest.tsv',f'name\tbytes\tsha256\n{h}.jpg\t4\t{h}\n')
            j=f'1\tBEGIN\t-\ttest\n2\tCONFIG\t-\tfast500\n3\tPENDING\t00000001\tfresh\n4\tTRY\t00000001\tfirst\n5\tSAVED\t00000001\t{h} bytes=4\n6\tMETRIC\t00000001\tobservedToTerminalMs=1234 state=SAVED\n'
            j+= '7\tPENDING\t00000002\tfresh\n8\tGAP\t-\tdisconnect\n' if gap else '7\tEND\t-\tcompleted\n'
            z.writestr('journals/run-1.tsv',j)
    def test_good(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'a.zip';self.create(p);a=audit(p);self.assertEqual(a['candidate_count'],1);self.assertEqual(a['runs'][0]['saved_latency_ms']['mean'],1234);self.assertFalse(a['runs'][0]['gap_or_uncertain'])
    def test_gap(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'a.zip';self.create(p,gap=True);a=audit(p);self.assertTrue(a['runs'][0]['gap_or_uncertain']);self.assertEqual(a['runs'][0]['pending_handles'],['00000002'])
    def test_tampered(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'a.zip';self.create(p,bad=True)
            with self.assertRaises(ValueError): audit(p)
if __name__=='__main__': unittest.main()
