import hashlib, pathlib, sys, tempfile, unittest, zipfile, struct, datetime
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'tools'))
from audit_export import audit, capture_ms, relative_capture, inspect_run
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
    def test_queue_phases_and_drain(self):
        sha='a'*64
        lines=['1\tBEGIN\t-\ttest','2\tARMED\t-\tarm','3\tPENDING\t00000001\tfirst','4\tPENDING\t00000002\tsecond','5\tCONFIG\t-\tstopDrain=started','6\tTRY\t00000001\tfirst',f'8\tSAVED\t00000001\t{sha} bytes=4','9\tMETRIC\t00000001\tobservedToTerminalMs=5 queueWaitMs=3 processingMs=2 readinessWaitMs=0 state=SAVED','10\tSKIPPED\t00000002\tRAW','11\tCONFIG\t-\tstopDrain=quiet pending=0','12\tEND\t-\tfinished']
        r=inspect_run(('\n'.join(lines)+'\n').encode(),'run-1.tsv',{sha:4});self.assertEqual(r['peak_observed_pending'],2);self.assertEqual(r['phase_ms']['queueWaitMs']['mean'],3);self.assertEqual(len(r['stop_drain_records']),2);self.assertFalse(r['gap_or_uncertain'])
    def test_exif_and_relative_clock(self):
        for order,mark in [('<',b'II'),('>',b'MM')]:
            # IFD0 -> Exif IFD -> date plus inline subsecond digits.
            tiff=mark+struct.pack(order+'HI',42,8)
            tiff+=struct.pack(order+'HHHII',1,0x8769,4,1,26)+struct.pack(order+'I',0)
            tiff+=struct.pack(order+'H',2)+struct.pack(order+'HHII',0x9003,2,20,56)+struct.pack(order+'HHI',0x9291,2,4)+b'150\0'+struct.pack(order+'I',0)+b'2026:12:09 22:22:57\0'
            payload=b'Exif\0\0'+tiff;header=b'\xff\xd8\xff\xe1'+struct.pack('>H',len(payload)+2)+payload
            self.assertEqual(capture_ms(header)[1],3);self.assertEqual(capture_ms(header)[0]%1000,150);self.assertIsNone(capture_ms(header[:-3]))
        c={'a':(100000,3),'b':(100150,3),'c':(100300,3)};r=relative_capture([('a',1000),('b',2000),('c',3000)],c);self.assertEqual(r['relative_delay_growth_ms'],1700);self.assertEqual(r['status'],'RELATIVE_ONLY');self.assertEqual(relative_capture([('c',1000),('b',2000)],c)['status'],'UNAVAILABLE');self.assertEqual(relative_capture([('x',1000)],c)['status'],'UNAVAILABLE')
    def test_recovery_ledger(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'recovery.zip';a=b'first';b=b'second';x=hashlib.sha256(a).hexdigest();y=hashlib.sha256(b).hexdigest()
            with zipfile.ZipFile(p,'w') as z:
                for h,data in [(x,a),(y,b)]: z.writestr('candidates/'+h+'.jpg',data)
                z.writestr('manifest.tsv',f'name\tbytes\tsha256\n{x}.jpg\t5\t{x}\n{y}.jpg\t6\t{y}\n')
                z.writestr('journals/run-1.tsv',f'1\tBEGIN\t-\ttest\n2\tPENDING\t00000001\tfresh\n3\tSAVED\t00000001\t{x} bytes=5\n4\tPENDING\t00000002\tfresh\n5\tGAP\t-\tdisconnected\n')
                z.writestr('recovery-v1.tsv',f'type\tphone_ms\trun\thandle\tsha256\tbytes\tname_b64\torigin\nIMPORT\t6\t-\t-\t{y}\t6\tUEhPVE8\tSD_SELECTED\nLINK\t7\trun-1.tsv\t00000002\t{y}\t6\t\tOPERATOR_CONFIRMED\n')
            result=audit(p);self.assertEqual(result['recovery_evidence']['remaining_unresolved'],0);self.assertEqual(result['recovery_evidence']['operator_linked_with_local_original'],1);self.assertTrue(result['runs'][0]['gap_or_uncertain']);self.assertEqual(result['unreferenced_candidates'],[])
if __name__=='__main__': unittest.main()
