#!/usr/bin/env python3
"""Portable source-gate tests. These use synthetic H5.12.3 shapes, NOT a real APK."""
import importlib.util
import hashlib
import json
import subprocess
import tempfile
import sys
from pathlib import Path
import unittest

HERE=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location('repair',HERE/'fix_first_folder.py')
repair=importlib.util.module_from_spec(spec)
spec.loader.exec_module(repair)


def activity(gate='if(scope.equals(config.get("scope")) && !folderValue.equals(config.get("folder"))) { showSwitch(); return; }',
             call='this::saveSource', warning=True):
    return '''package app.lensdrop.transfer;
public class MainActivity {
  Config config;
  void onCreate() { LuceUi.action(this, pane, "Save photo source", true, %s); }
  private void saveSource() {
    String scope="some-scope";
    String folderValue="DCIM/Camera/";
    %s
    saveFirst();
  }
  private void showSwitch() {
    %s
  }
  private void saveFirst() { }
}
'''%(call,gate,'say("Pair an event and save the first folder before switching");' if warning else 'say("Other error");')


class RepairTests(unittest.TestCase):
    def setUp(self):self.gradle='android { defaultConfig { versionCode 20 } }'

    def test_first_folder_guard_added(self):
        result,meta=repair.analyze(activity(),self.gradle)
        self.assertIn('!config.get("folder").isEmpty() && (scope.equals(',result)
        self.assertEqual(meta['guard_method'],'saveSource')

    def test_first_folder_blank_skips_switch_logic(self):
        # Same logical predicate as the generated guard.
        def route(existing_scope,saved_folder,verified_scope,new_folder):
            return bool(saved_folder) and (verified_scope==existing_scope and new_folder!=saved_folder)
        self.assertFalse(route('E|device1','','E|device1','DCIM/New/'))
        self.assertFalse(route('E|device1','DCIM/A/','E|device1','DCIM/A/'))
        self.assertTrue(route('E|device1','DCIM/A/','E|device1','DCIM/B/'))
        self.assertFalse(route('E|device1','DCIM/A/','E|device2','DCIM/B/'))

    def test_warning_missing_refused(self):
        with self.assertRaisesRegex(ValueError,'Exact warning not found'):
            repair.analyze(activity(warning=False),self.gradle)

    def test_wrong_version_refused(self):
        with self.assertRaisesRegex(ValueError,'versionCode 20'):
            repair.analyze(activity(),'android { defaultConfig { versionCode 19 } }')

    def test_unguarded_save_handler_refused(self):
        with self.assertRaisesRegex(ValueError,'No unambiguous'):
            repair.analyze(activity(gate='showSwitch();'),self.gradle)

    def test_existing_guard_refused(self):
        guarded='if(!config.get("folder").isEmpty() && scope.equals(config.get("scope")) && !folderValue.equals(config.get("folder"))) { showSwitch(); return; }'
        with self.assertRaisesRegex(ValueError,'already exists'):
            repair.analyze(activity(gate=guarded),self.gradle)

    def test_ambiguous_guards_refused(self):
        dup='if(scope.equals(config.get("scope")) && !folderValue.equals(config.get("folder"))) { showSwitch(); }'
        with self.assertRaisesRegex(ValueError,'Multiple'):
            repair.analyze(activity(gate=dup+'\n'+dup),self.gradle)

    def test_unrecognized_ui_callback_refused(self):
        with self.assertRaisesRegex(ValueError,'Cannot identify'):
            repair.analyze(activity(call='(x) -> { saveSource(); }'),self.gradle)

    def test_multiline_if_and_comments_ignored(self):
        gate='''// if(config.get("folder") != null) { showSwitch(); }
      if (scope.equals(config.get("scope")) &&
           !folderValue.equals(config.get("folder"))) {
        showSwitch(); return;
      }'''
        result,meta=repair.analyze(activity(gate=gate),self.gradle)
        self.assertIn('&& (scope.equals',result)
        self.assertIn('showSwitch();',result)

    def test_unrelated_java_preserved(self):
        old=activity()
        new,_=repair.analyze(old,self.gradle)
        self.assertEqual(old.count('saveFirst();'),new.count('saveFirst();'))
        self.assertEqual(old.count('showSwitch();'),new.count('showSwitch();'))
        self.assertEqual(old.count('private void saveSource'),new.count('private void saveSource'))

    def test_other_pairing_guards_preserved(self):
        old=activity(gate='if(!folderValue.equals(config.get("folder")) && scope.equals(config.get("scope")) && !q.hasOtherPending(scope)) { showSwitch(); return; }')
        new,_=repair.analyze(old,self.gradle)
        self.assertIn('!q.hasOtherPending(scope)',new)

    def test_manifest_patch_changes_only_main_sha(self):
        old=activity().encode()
        new,_=repair.analyze(activity(),self.gradle)
        doc={"schema":"luce.android.source-snapshot/1","version_code":20,"files":{str(repair.MAIN):{"sha256":repair.sha(old),"encoding":"utf8-lf"},"other":{"sha256":"0"*64}}}
        updated,prior,after=repair.manifest_patch(json.dumps(doc).encode(),old,new.encode())
        actual=json.loads(updated)
        self.assertEqual(prior,repair.sha(old))
        self.assertEqual(after,repair.sha(new.encode()))
        self.assertEqual(actual['files']['other']['sha256'],'0'*64)

    def test_manifest_rejects_unknown_source(self):
        old=activity().encode()
        doc={"schema":"luce.android.source-snapshot/1","version_code":20,"files":{str(repair.MAIN):{"sha256":"0"*64,"encoding":"utf8-lf"}}}
        with self.assertRaisesRegex(ValueError,'does not match'):
            repair.manifest_patch(json.dumps(doc).encode(),old,old)

    def test_snapshot_tree_rejects_other_modified_sources(self):
        with tempfile.TemporaryDirectory() as t:
            path=Path(t)
            main=path/repair.MAIN
            main.parent.mkdir(parents=True)
            main.write_text(activity())
            other=path/'README.md'
            other.write_text('actual')
            manifest={"schema":"luce.android.source-snapshot/1","version_code":20,"files":{str(repair.MAIN):{"sha256":repair.sha(main.read_bytes()),"encoding":"utf8-lf"},"README.md":{"sha256":repair.sha(b'expected')}}}
            with self.assertRaisesRegex(ValueError,'snapshot mismatch'):
                repair.verify_snapshot_tree(path,json.dumps(manifest).encode())

    def test_snapshot_tree_rejects_path_traversal(self):
        with tempfile.TemporaryDirectory() as t:
            manifest={"schema":"luce.android.source-snapshot/1","version_code":20,"files":{"../outside":{"sha256":"0"*64}}}
            with self.assertRaisesRegex(ValueError,'Unsafe'):
                repair.verify_snapshot_tree(Path(t),json.dumps(manifest).encode())

    def test_manifest_refuses_version_downgrade(self):
        old=activity().encode()
        manifest={"schema":"luce.android.source-snapshot/1","version_code":19,"files":{str(repair.MAIN):{"sha256":repair.sha(old),"encoding":"utf8-lf"}}}
        with self.assertRaisesRegex(ValueError,'Expected H5.12.3 code20'):
            repair.manifest_patch(json.dumps(manifest).encode(),old,old)

    def test_manifest_accepts_crlf_source_encoding(self):
        old=activity().encode().replace(b'\n',b'\r\n')
        new=activity().replace('saveFirst();','saveFirst(); // patched').encode().replace(b'\n',b'\r\n')
        doc={"schema":"luce.android.source-snapshot/1","version_code":20,"files":{str(repair.MAIN):{"sha256":repair.sha(old.replace(b'\r\n',b'\n')),"encoding":"utf8-lf"}}}
        changed,_,newhash=repair.manifest_patch(json.dumps(doc).encode(),old,new)
        self.assertEqual(newhash,repair.sha(new.replace(b'\r\n',b'\n')))

    def test_repo_preview_and_apply_diff_and_backup(self):
        with tempfile.TemporaryDirectory() as t:
            path=Path(t)/'LensDrop'
            path.mkdir()
            java=path/repair.MAIN
            java.parent.mkdir(parents=True)
            java.write_text(activity())
            gradle=path/repair.GRADLE
            gradle.parent.mkdir(parents=True,exist_ok=True)
            gradle.write_text(self.gradle)
            original=java.read_bytes()
            manifest={"schema":"luce.android.source-snapshot/1","version_code":20,"files":{str(repair.MAIN):{"sha256":repair.sha(original),"encoding":"utf8-lf"}}}
            snapshot=path/repair.SNAPSHOT
            snapshot.write_text(json.dumps(manifest))
            def git(*args):
                subprocess.run(['git','-C',str(path),*args],check=True,capture_output=True)
            git('init','-b','test/h51231')
            git('config','user.email','hotfix-test@example.com')
            git('config','user.name','Hotfix Test')
            git('add','.')
            git('commit','-m','Synthetic source fixture')
            cmd=[sys.executable,str(HERE/'fix_first_folder.py'),'--repo',str(path)]
            p=subprocess.run(cmd+['--mode','preview'],capture_output=True,text=True)
            self.assertEqual(p.returncode,0,(p.stdout,p.stderr))
            self.assertEqual(original,java.read_bytes())
            p=subprocess.run(cmd+['--mode','apply'],capture_output=True,text=True)
            self.assertEqual(p.returncode,0,(p.stdout,p.stderr))
            self.assertIn('!config.get("folder").isEmpty()',java.read_text())
            self.assertEqual(json.loads(snapshot.read_text())['files'][str(repair.MAIN)]['sha256'],repair.sha(java.read_bytes()))
            names=subprocess.run(['git','-C',str(path),'diff','--name-only'],capture_output=True,text=True,check=True).stdout.strip().splitlines()
            self.assertEqual(sorted(names),sorted([str(repair.MAIN),str(repair.SNAPSHOT)]))
            self.assertEqual(original,(path.parent/'LensDrop_h51231_backup'/('MainActivity_'+repair.sha(original)[:16]+'.java')).read_bytes())
            second=subprocess.run(cmd+['--mode','apply'],capture_output=True,text=True)
            self.assertNotEqual(second.returncode,0)

    def test_mask_removes_brace_strings(self):
        v='private void x(){String a="} ; {";/* } */ if(true){foo();}}'
        m=repair.mask_noncode(v)
        opening=m.index('{')
        self.assertEqual(repair.matching(m,opening,'{','}'),len(v)-1)


if __name__=='__main__':unittest.main(verbosity=2)
