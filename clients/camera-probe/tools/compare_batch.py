#!/usr/bin/env python3
"""Match exported LensDrop JPEG candidates to exact SD-card copies by SHA-256 and bytes.
Run on extracted candidate ZIP or a folder of manually exported JPEGs and a dedicated SD test folder.
Reads both trees only; filenames need not match. Repeated bytes count once, not as independent shots.
"""
import argparse, csv, json, pathlib, re, sys
from collections import defaultdict
from compare_reference import digest, compare

CAP = 3000
LIMIT = 64 * 1024 * 1024

def collect(folder):
    found = []
    for p in sorted(folder.rglob('*')):
        if p.is_symlink():
            continue
        if p.is_file() and p.suffix.lower() in {'.jpg', '.jpeg'}:
            if len(found) >= CAP:
                raise ValueError('Too many JPEGs; use a dedicated test folder')
            size = p.stat().st_size
            if not 4 <= size <= LIMIT:
                raise ValueError('JPEG outside probe size limit: ' + str(p.relative_to(folder)))
            found.append(p)
    return found

def index(folder, paths):
    groups = defaultdict(list)
    for p in paths:
        n, sha = digest(p)
        groups[(n, sha)].append(p)
    return groups

def verify_manifest(folder, paths, groups):
    manifest = folder / 'manifest.tsv'
    if not manifest.exists():
        if (folder / 'candidates').exists():
            raise ValueError('Candidate ZIP manifest missing; export may be incomplete')
        return 'NOT_PRESENT (manual export folder; file-set completeness unverified)'
    if manifest.is_symlink() or manifest.stat().st_size > 300000:
        raise ValueError('Manifest outside size/type policy')
    expected = {}
    with manifest.open(encoding='utf-8', newline='') as f:
        reader = csv.DictReader(f, delimiter='\t')
        if reader.fieldnames != ['name', 'bytes', 'sha256']:
            raise ValueError('Invalid ZIP manifest header')
        for row in reader:
            name, sha, n = row['name'], row['sha256'], row['bytes']
            if not re.fullmatch('[a-f0-9]{64}\\.jpg', name or '') or sha != name[:-4] or not (n or '').isdigit():
                raise ValueError('Invalid manifest record')
            if name in expected:
                raise ValueError('Duplicate manifest record')
            expected[name] = (int(n), sha)
    actual = {p.name: key for key, files in groups.items() for p in files}
    if not expected or len(actual) != len(paths) or expected != actual:
        raise ValueError('Export manifest differs from extracted candidate files; check ZIP completeness')
    if any(p.relative_to(folder).as_posix() != 'candidates/' + p.name for p in paths):
        raise ValueError('Manifest archive has unexpected candidate paths')
    return 'VERIFIED'

def batch(received, originals, expected=None):
    a, b = pathlib.Path(received).resolve(strict=True), pathlib.Path(originals).resolve(strict=True)
    if not a.is_dir() or not b.is_dir() or a == b or a.is_relative_to(b) or b.is_relative_to(a):
        raise ValueError('Select two separate, non-overlapping directories')
    if expected is not None and not 1 <= expected <= CAP:
        raise ValueError('Expected shot count outside limit')
    ap, bp = collect(a), collect(b)
    if not ap or not bp:
        raise ValueError('Both folders must contain JPEGs')
    ag, bg = index(a, ap), index(b, bp)
    manifest = verify_manifest(a, ap, ag)
    matches, unmatched_received, unmatched_originals = [], [], []
    for (n, sha), candidates in ag.items():
        refs = bg.get((n, sha), [])
        if not refs:
            unmatched_received.extend(str(p.relative_to(a)) for p in candidates)
            continue
        # The comparison checks actual bytes and rehashes both files; a hash-index hit alone is not sufficient.
        verified_refs = []
        for ref in refs:
            if any(p.samefile(ref) for p in candidates):
                raise ValueError('Received/reference folders contain a shared physical file')
            result = compare(candidates[0], ref)
            if result['verdict'] == 'BYTE_IDENTICAL' and result['received_sha256'] == sha:
                verified_refs.append(str(ref.relative_to(b)))
            else:
                raise ValueError('Input changed during batch comparison')
        for other in candidates[1:]:
            result = compare(other, refs[0])
            if result['verdict'] != 'BYTE_IDENTICAL' or result['received_sha256'] != sha:
                raise ValueError('Input changed during duplicate comparison')
        matches.append({'sha256': sha, 'bytes': n, 'received': [str(p.relative_to(a)) for p in candidates], 'sd_originals': verified_refs, 'unique_count': 1})
    for key, refs in bg.items():
        if key not in ag:
            unmatched_originals.extend(str(p.relative_to(b)) for p in refs)
    # Recheck both trees before returning a positive result. Folder counts are not a capture ledger.
    if collect(a) != ap or collect(b) != bp or index(a, ap) != ag or index(b, bp) != bg:
        raise ValueError('Inputs changed during comparison; retry with stable copies')
    unique = len(matches)
    complete_set = (not unmatched_received and not unmatched_originals and len(ap) == len(ag) and len(bp) == len(bg) and (expected is None or unique == expected))
    return {'verdict': 'ALL_SELECTED_UNIQUE_PAIRS_BYTE_IDENTICAL' if complete_set else 'REVIEW_REQUIRED', 'manifest': manifest,
            'expected_shots': expected, 'received_files': len(ap), 'sd_files': len(bp), 'unique_byte_identical_pairs': unique,
            'duplicate_received_files': len(ap)-len(ag), 'duplicate_sd_files': len(bp)-len(bg), 'unmatched_received': unmatched_received, 'unmatched_sd_originals': unmatched_originals, 'matches': matches,
            'note': 'Only matched bytes are verified. Counts do not establish capture timing, camera settings, absence of missed shots, or other hardware gates. Do not count the same hash twice.'}

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('received', nargs='?');p.add_argument('originals', nargs='?');p.add_argument('--expected', type=int);p.add_argument('--report', type=pathlib.Path)
    args = p.parse_args()
    try:
        a = args.received or input('Extracted candidate ZIP root (or received JPEG folder): ').strip().strip('"')
        b = args.originals or input('Dedicated SD-card original JPEG folder: ').strip().strip('"')
        expected = args.expected
        if expected is None and args.received is None and args.originals is None and sys.stdin.isatty():
            answer = input('Expected number of unique test shots (Enter to skip): ').strip()
            if answer:
                expected = int(answer)
        result = batch(a, b, expected)
        text = json.dumps(result, indent=2, ensure_ascii=True)
        print(text)
        if args.report:
            report = args.report.resolve()
            if any(report.is_relative_to(pathlib.Path(p).resolve()) for p in (a,b)):
                raise ValueError('Report must be outside both input folders')
            with report.open('x', encoding='utf-8') as f:
                f.write(text+'\n')
        return 0 if result['verdict'] == 'ALL_SELECTED_UNIQUE_PAIRS_BYTE_IDENTICAL' else 2
    except (OSError, ValueError) as e:
        print('BATCH COMPARE REFUSED: '+str(e),file=sys.stderr);return 1

if __name__ == '__main__':sys.exit(main())
