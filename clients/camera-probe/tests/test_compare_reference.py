import sys,tempfile,unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'tools'))
from compare_reference import compare
class TestCompare(unittest.TestCase):
    def test_outcomes(self):
        with tempfile.TemporaryDirectory() as d:
            a=Path(d)/'a'; b=Path(d)/'b'; b.write_bytes(b'abcdef')
            for data,verdict in [(b'abcdef','BYTE_IDENTICAL'),(b'abc','RECEIVED_IS_SHORTER_PREFIX'),(b'abcdef00','RECEIVED_HAS_TRAILING_BYTES'),(b'abXdef','DIFFERENT_BYTES')]:
                a.write_bytes(data); result=compare(a,b);self.assertEqual(result['verdict'],verdict);self.assertEqual(a.read_bytes(),data);self.assertEqual(b.read_bytes(),b'abcdef')
            with self.assertRaises(ValueError):compare(a,a)
if __name__=='__main__': unittest.main()
