import sys, tempfile, unittest, hashlib
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'tools'))
from compare_batch import batch
class BatchTests(unittest.TestCase):
    def test_match_and_manifest(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp); a=root/'received';b=root/'sd';a.mkdir();b.mkdir(); (a/'candidates').mkdir()
            manifest='name\tbytes\tsha256\n'
            for i in range(3):
                content=b'photo'+bytes([i]);sha=hashlib.sha256(content).hexdigest();name=sha+'.jpg'; (a/'candidates'/name).write_bytes(content);(b/f'P{i}.JPG').write_bytes(content);manifest+=f'{name}\t{len(content)}\t{sha}\n'
            (a/'manifest.tsv').write_text(manifest)
            result=batch(a,b,3);self.assertEqual(result['manifest'],'VERIFIED');self.assertEqual(result['unique_byte_identical_pairs'],3);self.assertEqual(result['verdict'],'ALL_SELECTED_UNIQUE_PAIRS_BYTE_IDENTICAL')
            self.assertEqual(batch(a,b,4)['verdict'],'REVIEW_REQUIRED')
            (b/'duplicate.JPG').write_bytes(b'photo\x00');result=batch(a,b);self.assertEqual(result['unique_byte_identical_pairs'],3);self.assertEqual(result['duplicate_sd_files'],1);self.assertEqual(result['verdict'],'REVIEW_REQUIRED')
            (b/'duplicate.JPG').unlink();(b/'P0.JPG').write_bytes(b'other');result=batch(a,b);self.assertEqual(result['unique_byte_identical_pairs'],2);self.assertEqual(len(result['unmatched_received']),1);self.assertEqual(len(result['unmatched_sd_originals']),1)
            (a/'manifest.tsv').write_text(manifest.replace('bytes\tsha256','bad\tsha256'));self.assertRaises(ValueError,batch,a,b)
            (a/'manifest.tsv').unlink();self.assertRaises(ValueError,batch,a,b)
            self.assertRaises(ValueError,batch,a,a)
    def test_manual_and_overlap(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp);a=root/'a';b=root/'b';a.mkdir();b.mkdir();(a/'copy.jpg').write_bytes(b'original');(b/'actual.jpg').write_bytes(b'original');self.assertEqual(batch(a,b)['unique_byte_identical_pairs'],1)
            (a/'duplicate.jpg').write_bytes(b'original');r=batch(a,b);self.assertEqual(r['unique_byte_identical_pairs'],1);self.assertEqual(r['duplicate_received_files'],1);self.assertEqual(r['verdict'],'REVIEW_REQUIRED')
            self.assertRaises(ValueError,batch,root,a)
if __name__=='__main__': unittest.main()
