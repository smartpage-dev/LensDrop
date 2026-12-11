# LensDrop H6.1 Beta 4.2.1 - shared delivery build repair

Version 0.3.0-beta.4.2.1-h6.1 / code 36. Build repair only: no change to the intended Beta 4.2 automatic USB delivery, data schema, cloud or print station. Based on the exact Beta 4.2 full source. No APK included. Native build/lint and hardware acceptance still required.

## Build and install

1. Use the complete source ZIP if unsure of the current repository state. Otherwise apply the guarded patch only to the exact Beta 4.2 source. Extract the patch and run `python apply_patch.py --root PATH_TO_REPO` to check, then repeat with `--apply`. Preserve .git and private runtime/signing data. Do not mix versions.
2. Commit and push on `experimental/lensdrop-beta4`. Run **LensDrop Android APK** on that branch, accepting SDK licenses if you agree. The previous branch, source integrity, Java and SDK steps already succeeded in the uploaded log.
3. Preserve the signing key used by your installed application. The uploaded failed run selected temporary-test; this mode does not restore a persistent signing key and can cause signature mismatch on future installs. Persistent-test requires the original compatible private test keystore in LENSDROP_TEST_KEYSTORE_BASE64. Do not uninstall, downgrade or clear data to resolve a mismatch; retain existing data and verify the signing identity first.
4. Download `LensDrop-Beta421-APK-*` only after successful native assembly, lint and signature verification. Check code 36. Beta 4.1/4.2 do not need to be installed first.
5. No Hostinger or Windows redeployment required. Keep H6 RC2 Cloud and Print Station unchanged.

## Why the previous build failed

The supplied GitHub run failed in RUN_CLAUDE_P1_TESTS.sh (11 javac errors), before native Gradle compilation. SingleSync and DeliveryCoordinator depended on UsbUploadBridge.Guard and UsbUploadBridge.Deferred, but this standalone host suite intentionally excludes the Android USB bridge. The new pure Java MediaWorkGuard interface and nested Deferred exception are shared by the delivery engine and manual USB bridge. The same checked exception propagates through callers; a scheduler yield is not treated as a network failure. The host runner compiles the actual new class, not a substitute stub. Two additional tests exercise guarded preissue/registration and group assignment resume with unchanged tokens and targets.

## First phone test

Follow the automatic delivery checklist in START_LensDrop_Beta42.md (historical code/artifact labels there are superseded by this guide). Start USB Single QR, connect the camera, take photos without manual admission, scan QR after online upload, hold an older QR and continue shooting. Repeat in Group QR, wait for all previous shots to appear before Next Group, and verify group membership after upload. Keep originals. Test configured QR ticket printer. Export LensDrop-diagnostics-Beta421.json. No automatic USB operation has yet been demonstrated on a physical device for this build.
