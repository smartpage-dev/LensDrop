#!/usr/bin/env python3
"""Guarded H5.12.3 first-folder / source-switch routing repair.

This tool does not claim that every H5.12.3 source tree shares the same syntax.
Preview is read-only. Apply fails closed for unrecognized source and dirty Git.
No cloud files, SQLite data, original photographs, or app signing are touched.
"""
import argparse
import difflib
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

MAIN = Path('clients/android/app/src/main/java/app/lensdrop/transfer/MainActivity.java')
GRADLE = Path('clients/android/app/build.gradle')
SNAPSHOT = Path('ANDROID_SOURCE_SNAPSHOT_H5_12_3.json')
WARNING = 'Pair an event and save the first folder before switching'
GUARD = '!config.get("folder").isEmpty()'


def sha(raw):
    return hashlib.sha256(raw).hexdigest()


def mask_noncode(src):
    """Replace comments and Java literals with spaces, preserving indices/newlines."""
    out = list(src)
    state = 'code'
    i = 0
    while i < len(src):
        c = src[i]
        d = src[i+1] if i+1 < len(src) else ''
        if state == 'code':
            if c == '/' and d == '/':
                out[i] = out[i+1] = ' '; i += 2; state = 'line'; continue
            if c == '/' and d == '*':
                out[i] = out[i+1] = ' '; i += 2; state = 'block'; continue
            if c == '"':
                out[i] = ' '; i += 1; state = 'string'; continue
            if c == "'":
                out[i] = ' '; i += 1; state = 'char'; continue
        elif state == 'line':
            if c == '\n':
                state = 'code'
            else:
                out[i] = ' '
            i += 1; continue
        elif state == 'block':
            if c == '*' and d == '/':
                out[i] = out[i+1] = ' '; i += 2; state = 'code'; continue
            if c != '\n': out[i] = ' '
            i += 1; continue
        elif state in ('string','char'):
            if c == '\\':
                out[i] = ' '
                if i+1 < len(src):
                    if src[i+1] != '\n': out[i+1] = ' '
                    i += 2
                else: i += 1
                continue
            if (c == '"' and state == 'string') or (c == "'" and state == 'char'):
                out[i] = ' '; i += 1; state = 'code'; continue
            if c != '\n': out[i] = ' '
            i += 1; continue
        i += 1
    return ''.join(out)


def matching(mask, at, op, cl):
    if at < 0 or at >= len(mask) or mask[at] != op:
        raise ValueError('Invalid syntax boundary')
    depth = 0
    for i in range(at, len(mask)):
        if mask[i] == op: depth += 1
        elif mask[i] == cl:
            depth -= 1
            if depth == 0: return i
    raise ValueError('Unbalanced Java block')


def methods(src, mask):
    result = []
    # The Method declarations in the production Activity are class-level. The
    # subsequent brace search stays bounded within each declaration.
    rx = re.compile(r'\b(?:public|private|protected)\s+(?:(?:static|final|synchronized|native)\s+)*(?:void|boolean|String|int|long|JSONObject|[A-Z]\w*(?:<[^>{}]+>)?)\s+(\w+)\s*\(')
    for m in rx.finditer(mask):
        par = mask.find('(',m.start())
        endpar = matching(mask,par,'(',')')
        brace = mask.find('{',endpar+1)
        if brace < 0 or mask[endpar+1:brace].strip(): continue
        end = matching(mask,brace,'{','}')
        result.append((m.group(1),m.start(),brace,end))
    return result


def method_for_index(methods_list, i):
    m = [one for one in methods_list if one[2] <= i <= one[3]]
    return min(m,key=lambda x:x[3]-x[2]) if m else None


def conditions(mask, src, begin, end):
    for m in re.finditer(r'\bif\s*\(',mask[begin:end]):
        at = begin+m.start()
        par = mask.find('(',at)
        tail = matching(mask,par,'(',')')
        brace = tail+1
        while brace < len(mask) and mask[brace].isspace(): brace += 1
        if brace >= len(mask) or mask[brace] != '{': continue
        endbrace = matching(mask,brace,'{','}')
        if endbrace > end: continue
        yield {'par_open':par,'par_end':tail,'body_open':brace,'body_end':endbrace,
               'expr':src[par+1:tail],'body':src[brace+1:endbrace]}


def version_guard(gradle):
    m = re.findall(r'\bversionCode\s+(\d+)\b',gradle)
    return len(m)==1 and m[0]=='20'


def analyze(src, gradle):
    if not version_guard(gradle):
        raise ValueError('Expected H5.12.3 versionCode 20. Refusing to alter a different app release.')
    if WARNING not in src:
        raise ValueError('Exact warning not found in MainActivity. Source layout differs; no patch applied.')
    if src.count('"Save photo source"') != 1:
        raise ValueError('Expected one Save photo source action. Refusing ambiguous UI.')
    mask = mask_noncode(src)
    all_methods = methods(src,mask)
    warning_at = src.index(WARNING)
    warning_method = method_for_index(all_methods,warning_at)
    if warning_method is None:
        raise ValueError('Could not identify the source-switch warning method.')
    ui_at = src.index('"Save photo source"')
    following = src[ui_at:ui_at+250]
    direct = re.search(r'this::(\w+)',following)
    if direct is None:
        direct = re.search(r'->\s*(\w+)\s*\(',following)
    if direct is None:
        raise ValueError('Cannot identify Save photo source callback. No changes made.')
    save_name = direct.group(1)
    name_map = {m[0]:m for m in all_methods}
    if save_name not in name_map:
        raise ValueError('Save callback method missing. No changes made.')
    warning_name = warning_method[0]
    candidates=[]
    # At most two call hops from Save Photo Source. Only inspect these methods.
    queue=[(save_name,0)]
    visited=set()
    while queue:
        name,depth = queue.pop(0)
        if name in visited or name not in name_map or depth>2: continue
        visited.add(name)
        meth = name_map[name]
        body = src[meth[2]+1:meth[3]]
        for item in conditions(mask,src,meth[2]+1,meth[3]):
            expr = item['expr']
            branch = item['body']
            # Must be an explicit conditional folder-switch route, not the
            # database ownership checks, identity checks, or first-save write.
            called_switch = bool(re.search(r'\b'+re.escape(warning_name)+r'\s*\(',branch))
            called_switch |= bool(re.search(r'\b\w*[Ss]witch\w*\s*\(',branch))
            known_folder = ('config.get("folder")' in expr or re.search(r'\b(?:savedFolder|oldFolder|currentFolder)\b',expr))
            distinct = bool(re.search(r'!\s*\w+\s*\.equals\s*\(',expr)) or 'equals(' in expr or '!= ' in expr
            if called_switch and known_folder and distinct:
                candidates.append((name,item))
        if depth < 2:
            for called in re.findall(r'\b([A-Za-z]\w*)\s*\(',mask[meth[2]+1:meth[3]]):
                if called in name_map and called not in visited and called != name:
                    if called == warning_name or re.search(r'(?i)(source|switch|save|start)',called):
                        queue.append((called,depth+1))
    if not candidates:
        raise ValueError('No unambiguous first-save-to-switch guard found. Do not bypass protection; provide current MainActivity.java for a tailored fix.')
    if len(candidates)!=1:
        raise ValueError('Multiple source-switch gates found. Refusing automatic edit.')
    owner,gate=candidates[0]
    if GUARD in gate['expr'] or re.search(r'!\s*config\.get\(\s*"folder"\s*\)\.isEmpty\(\)',gate['expr']):
        raise ValueError('Folder-not-empty guard already exists; this error has a different cause. No patch applied.')
    expected_keyword=gate['body']
    if not re.search(r'\b\w*[Ss]witch\w*\s*\(',expected_keyword):
        raise ValueError('Switch branch unrecognized; no edit made.')
    original = gate['expr']
    wrapped=GUARD+' && ('+original.strip()+')'
    replacement=src[:gate['par_open']+1]+wrapped+src[gate['par_end']:]
    return replacement, {'save_handler':save_name,'warning_method':warning_name,
                         'guard_method':owner,'guard_line':src.count('\n',0,gate['par_open'])+1,
                         'old_condition':original.strip(),'new_condition':wrapped}


def manifest_patch(manifest_raw, src_before, src_after):
    try:
        snap=json.loads(manifest_raw.decode('utf-8'))
    except (ValueError, UnicodeDecodeError) as exc:
        raise ValueError('Android source manifest unreadable') from exc
    files=snap.get('files')
    entry=files.get(str(MAIN)) if isinstance(files,dict) else None
    if snap.get('schema') != 'luce.android.source-snapshot/1' or snap.get('version_code') != 20 or not isinstance(entry,dict):
        raise ValueError('Expected H5.12.3 code20 source snapshot with MainActivity entry')
    previous=entry.get('sha256')
    if not isinstance(previous,str) or not re.fullmatch('[0-9a-f]{64}',previous):
        raise ValueError('Invalid MainActivity source-manifest digest')
    # Keep the source format used by the existing manifest, rather than
    # inventing a different normalization rule on Windows checkouts.
    def digest(b):
        return sha(b.replace(b'\r\n',b'\n')) if entry.get('encoding')=='utf8-lf' else sha(b)
    if digest(src_before)!=previous:
        raise ValueError('MainActivity does not match H5.12.3 source manifest. STOP before any change.')
    newhash=digest(src_after)
    old=previous.encode('ascii')
    if manifest_raw.count(old)!=1:
        raise ValueError('MainActivity digest appears zero/multiple times in source manifest')
    updated=manifest_raw.replace(old,newhash.encode('ascii'),1)
    check=json.loads(updated.decode('utf-8'))
    if check['files'][str(MAIN)]['sha256']!=newhash:
        raise ValueError('Source-manifest post-check failed')
    return updated,previous,newhash


def verify_snapshot_tree(repo, manifest_raw, overrides=None):
    """Fail closed if ANY source file in the pinned Android inventory diverges."""
    snap=json.loads(manifest_raw.decode('utf-8'))
    entries=snap.get('files')
    if not isinstance(entries,dict) or len(entries)<1:
        raise ValueError('Missing Android source manifest inventory')
    overrides=overrides or {}
    repo=Path(repo).resolve()
    problems=[]
    for relative,entry in entries.items():
        p=Path(relative)
        if p.is_absolute() or '..' in p.parts or not isinstance(entry,dict):
            raise ValueError('Unsafe Android source manifest path')
        destination=repo/p
        parents=list(destination.parents)
        unsafe_parent=any(parent.is_symlink() for parent in parents if parent==repo or repo in parent.parents)
        if destination.is_symlink() or unsafe_parent or not destination.is_file():
            problems.append(relative+': missing/symlink');continue
        raw=overrides.get(relative)
        if raw is None:raw=destination.read_bytes()
        if entry.get('encoding')=='utf8-lf':
            raw=raw.replace(b'\r\n',b'\n')
        if sha(raw)!=entry.get('sha256'):
            problems.append(relative+': digest mismatch')
    if problems:
        raise ValueError('Android source snapshot mismatch ('+str(len(problems))+'/'+str(len(entries))+' files): '+', '.join(problems[:6]))
    return len(entries)


def run_git(repo, *args):
    return subprocess.run(['git','-C',str(repo),*args],capture_output=True,text=True,check=True).stdout.strip()


def main(argv=None):
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--repo',required=True,type=Path,help='Extracted H5.12.3 GitHub repository (not a ZIP)')
    ap.add_argument('--mode',choices=('preview','apply'),default='preview')
    ap.add_argument('--backup-dir',type=Path,help='Optional outside-repo backup folder for apply')
    args=ap.parse_args(argv)
    repo=args.repo.resolve()
    main_path=repo/MAIN
    gradle_path=repo/GRADLE
    snapshot_path=repo/SNAPSHOT
    if not main_path.is_file() or not gradle_path.is_file() or not snapshot_path.is_file():
        ap.error('H5.12.3 MainActivity / app/build.gradle / Android source snapshot missing: select GitHub repository root')
    for p in (main_path,gradle_path,snapshot_path):
        if p.is_symlink() or any(parent.is_symlink() for parent in p.parents if parent==repo or repo in parent.parents):
            ap.error('Symlinked source or source parent not supported')
    raw=main_path.read_bytes()
    try: src=raw.decode('utf-8')
    except UnicodeDecodeError: ap.error('Source is not UTF-8')
    gradle=gradle_path.read_text('utf-8')
    try:
        newer,meta=analyze(src,gradle)
    except ValueError as exc:
        print('STOP:',exc,file=sys.stderr)
        return 2
    if newer==src:
        print('STOP: No change identified')
        return 2
    old_manifest=snapshot_path.read_bytes()
    try:
        total_files=verify_snapshot_tree(repo,old_manifest)
        new_manifest,old_digest,new_digest=manifest_patch(old_manifest,raw,newer.encode('utf-8'))
        verify_snapshot_tree(repo,new_manifest,{str(MAIN):newer.encode('utf-8')})
    except ValueError as exc:
        print('STOP:',exc,file=sys.stderr)
        return 2
    diff=''.join(difflib.unified_diff(src.splitlines(True),newer.splitlines(True),
                                      fromfile='a/'+str(MAIN),tofile='b/'+str(MAIN)))
    info={k:v for k,v in meta.items() if k not in ('old_condition','new_condition')}
    info.update({'mode':args.mode,'source_snapshot_files_verified':total_files,'before_sha256':sha(raw),'after_sha256':sha(newer.encode('utf-8')),
                 'manifest_digest_before':old_digest,'manifest_digest_after':new_digest,
                 'changed_paths':[str(MAIN),str(SNAPSHOT)],'runtime_data_modified':False})
    print(json.dumps(info,indent=2))
    print(diff)
    print('Android source snapshot: MainActivity SHA-256 entry updated (only this manifest value).')
    if args.mode=='preview':
        print('PREVIEW ONLY: no files modified. Review this guard before using --mode apply.')
        return 0
    if not (repo/'.git').exists():
        print('STOP: apply requires an existing Git repository',file=sys.stderr);return 3
    try:
        branch=run_git(repo,'branch','--show-current')
        dirty=run_git(repo,'status','--porcelain=v1','--untracked-files=all')
        if not branch or branch in ('main','master') or dirty:
            print('STOP: apply requires a clean non-main review branch; preserve all local changes.',file=sys.stderr)
            return 3
    except (OSError,subprocess.CalledProcessError) as exc:
        print('STOP: cannot verify git state:',exc,file=sys.stderr);return 3
    backup_dir=(args.backup_dir or (repo.parent/'LensDrop_h51231_backup')).resolve()
    if backup_dir==repo or repo in backup_dir.parents:
        print('STOP: backup directory must be outside the repository',file=sys.stderr);return 3
    backup_dir.mkdir(parents=True,exist_ok=True)
    backup=backup_dir/('MainActivity_'+sha(raw)[:16]+'.java')
    manifest_backup=backup_dir/('ANDROID_SOURCE_SNAPSHOT_'+sha(old_manifest)[:16]+'.json')
    for dest,content in ((backup,raw),(manifest_backup,old_manifest)):
        if dest.exists() and dest.read_bytes()!=content:
            print('STOP: backup filename collision',file=sys.stderr);return 3
        if not dest.exists():dest.write_bytes(content)
    if main_path.read_bytes()!=raw or snapshot_path.read_bytes()!=old_manifest:
        print('STOP: source changed since the read-only review',file=sys.stderr);return 3
    def atomic_write(path,content):
        fd,tmp=tempfile.mkstemp(prefix='.'+path.name+'.h51231.',suffix='.tmp',dir=path.parent)
        try:
            with os.fdopen(fd,'wb') as f:
                f.write(content);f.flush();os.fsync(f.fileno())
            os.replace(tmp,path)
        finally:
            if os.path.exists(tmp):os.unlink(tmp)
    try:
        atomic_write(main_path,newer.encode('utf-8'))
        atomic_write(snapshot_path,new_manifest)
        assert verify_snapshot_tree(repo,new_manifest)==total_files
    except Exception as exc:
        atomic_write(main_path,raw)
        atomic_write(snapshot_path,old_manifest)
        print('STOP: apply failed and original source files were restored:',exc,file=sys.stderr)
        return 3
    print('CHANGED exactly two source-control files (MainActivity + its snapshot). Backups:',backup,manifest_backup)
    print('No versionCode bump (engineering TEST build only). Review Git diff and run Android CI.')
    return 0


if __name__=='__main__':
    sys.exit(main())
