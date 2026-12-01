# LensDrop H5.12.3.1 - First Folder Save Guard / Engineering Hotfix Kit

**Status: REVIEW ONLY. Not an APK or a certified deployable full GitHub source.**

## Issue being addressed

A photographer pairs to an EXISTING event, selects a shared photo folder, and presses **Save Photo Source**, but sees:

> Pair an event and save the first folder before switching.

That warning is legitimate for a folder **switch**, not for the FIRST saved folder under a valid pairing. In H5.12.3 (code20), an already-paired event may exist with an empty saved photo-folder field. A first folder selection must enter the initial-save path, not the switch-confirmation path. The exact error-producing H5.12.3 source was **not available for byte-level inspection here**; this is a plausible, narrow fix, not a confirmed diagnosis.

## What this patch attempts

Where the current source contains the known warning and a uniquely identifiable condition routing **Save Photo Source** into the **folder switch** method, the patch adds one condition:

```java
!config.get("folder").isEmpty() && (existing_folder_switch_condition)
```

This means an empty **saved** folder cannot trigger a switch, while an already-saved folder remains subject to all existing switch, pairing, transfer, queue, and ownership guards. The selected draft folder must still be validated and saved through the existing first-save code. The patch DOES NOT rewrite the source/queue database, migrate photo metadata, change Group QR assignments, alter print jobs, or bypass any existing cloud identity checks.

The tool also verifies the existing `ANDROID_SOURCE_SNAPSHOT_H5_12_3.json` inventory (all entries) and updates only the MainActivity digest in that manifest. It leaves app versionCode20 unchanged **for engineering test builds**. An actual production versionCode21 release requires testing and its own coherent release metadata/CI update.

If the real Android source uses a different method structure or the problem originates elsewhere, the tool prints **STOP** rather than trying an unverified replacement.

## Safe instructions (Windows / GitHub Desktop)

1. Back up the local LensDrop GitHub checkout and keep a working copy of your existing signed APK. Do **not** delete app data, reinstall by uninstalling, or reset pending queues.
2. Open GitHub Desktop, pull the latest LensDrop source and create a new review branch, e.g. `review/h51231-first-folder`. Leave the working tree clean.
3. Extract THIS kit OUTSIDE the repository. On Windows drag your local repository folder onto `PREVIEW_FIX_WINDOWS.cmd`. It verifies versionCode20 and the H5.12.3 Android source snapshot, then displays a no-write diff.
4. If preview finds precisely one verified switch guard, review that condition. Drag your repository folder onto `APPLY_FIX_WINDOWS.cmd`. The script writes exactly two files: Android `MainActivity.java` and `ANDROID_SOURCE_SNAPSHOT_H5_12_3.json`, and saves byte-for-byte backups OUTSIDE the checkout.
5. Review GitHub Desktop's changed files; if any diff differs from the single guard plus a single manifest digest, STOP. Commit on the review branch and push. Run the existing **LensDrop Android APK** workflow on the **new commit**, not Re-run an older run. Verify source-check, JVM tests, Java compile, APK assembly, and Android lint. The workflow may have additional expectations about release metadata that need separate reconciliation.
6. **Test using a disposable event and spare Android phone first.** You need the SAME signing identity as the currently installed APK for an in-place upgrade. Do not uninstall/clear storage to work around an APK signing mismatch. No APK or production deployment is supplied in this kit.

On macOS/Linux, use:

```sh
python3 tools/h51231/fix_first_folder.py --repo /path/to/LensDrop --mode preview
python3 tools/h51231/fix_first_folder.py --repo /path/to/LensDrop --mode apply
```

When running `--mode apply`, the tool requires a **clean Git review branch**, refuses `main`/`master`, refuses unsafe source files and refuses every Android snapshot mismatch. It does not auto-commit or push.

## On-phone acceptance checks BEFORE any live event

- Existing event -> pair new photographer -> choose first accessible JPEG folder -> Save Photo Source. Expected: saved successfully, NO switch warning.
- Stop camera export before baseline creation. Start/Resume and wait for 'Watching is ready'; pre-existing images excluded, new images queued and uploaded.
- Re-select same folder: no unnecessary switch or lost watch baseline.
- Change to a different folder in the same event: confirmation and existing pending-image safeguards remain active.
- Attempt source change with queued/unstable old photos: refuse safely without deleting/reassigning them.
- Pair a different event/device with a previously claimed source: normal ownership protections continue.
- Restart app; verify saved folder, previous QR/group history, queue job IDs, cloud receipts and print ledger are preserved.
- Check both Wi-Fi and mobile, background-stop behavior, and QR/Print Station regression.

## Important limitations

- This session could inspect the older H5.11 Android MainActivity and the H5.12.3 engineering guide, but **not the byte-exact latest H5.12.3 MainActivity**. The archived `LD513_GITHUB.zip` is present in the project Library index but its raw bytes could not be materialized in the code runtime.
- The automatic source guard was tested against **synthetic H5.12.3-shaped fixtures**, not the real H5.12.3 source. The kit must be checked against the actual checkout before it can be called a working hotfix.
- Local checks are **19 Python tests + 8 pure Java policy checks**; no native Android SDK build, real phone, Hostinger, Print Station, USB camera, or physical printing was performed.
- This engineering kit does not include a Full GitHub Source ZIP, a signed APK or Hostinger/Windows deployment package. It does not modify the H5.13 FTP/Guest Upload candidate.

If preview says **STOP**, do not force it. Attach `LD513_GITHUB.zip` or your current full GitHub source ZIP directly in this chat; the exact classes can then be patched, re-tested, and packaged as a proper app release.
