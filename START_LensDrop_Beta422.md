# LensDrop H6.1 Beta 4.2.2 - native build repair + photo-first Single QR

Version `0.3.0-beta.4.2.2-h6.1` / code 37. Source candidate only. Cloud H6 RC2, Windows Print Station and frozen Camera Probe unchanged. No database changes beyond those already in Beta 4.2.

## Build and install

1. Recommended: use the full GitHub source ZIP, particularly if skipping unsuccessful Beta 4.1/4.2/4.2.1 builds. Otherwise use the guarded patch only on exact Beta 4.2.1. Extract the patch and run `python apply_patch.py --root PATH_TO_REPO` to check, then repeat with `--apply`. Preserve `.git`, runtime data and private signing files. Do not mix releases.
2. Commit and push on `experimental/lensdrop-beta4`. Run **LensDrop Android APK** on that branch. All previous mandatory tests, assembly, lint and signing checks remain enabled. New Single QR visibility source checks run in the automatic delivery regression step.
3. Use the signing key of your existing APK. If previously using temporary-test signing, verify compatibility before installing; it can change between runs. Do not uninstall or clear data to resolve a signature mismatch. Use persistent-test only with the original compatible private keystore.
4. After successful assembly, lint and signature verification, download `LensDrop-Beta422-APK-*`, check code 37, and upgrade over the existing installation. No Hostinger or Print Station redeployment.

## What changed

- GitHub log `logs_131891317343.zip`: source and both regression stages pass; native `:app:compileDebugJavaWithJavac` fails with five `cannot find symbol` errors for `IOException` in `UploadEngine.java`. Import `java.io.IOException` restored. No change to the guarded upload implementation.
- Both USB Direct Single Photo QR and Watch Folder Single Photo QR open with QR hidden. The entire QR container collapses (View.GONE), with photo preview directly below the normal header/status. USB preview uses 300dp hidden and 180dp visible (previously 180dp whenever a link existed).
- `Show QR` opens the code above the same photo. `Hide QR` collapses it again. Watch Folder replaces Full QR; USB uses its existing Show QR control. The inline QR WebView is created only when shown and released when hidden. Existing local QR token, cloud registration, upload, hold/latest, history and ticket logic remain unchanged.
- Visibility stays selected as new photos arrive during the page session; configuration recreation restores the visibility choice, and a fresh page starts hidden. While shown, QR follows the displayed photo; a held photo remains held. Print QR is independent of the visibility toggle. QR may still be issued locally before cloud upload/release completes. Group pages and manual USB desk are unchanged.

## Field acceptance

- Open both Single QR modes, take photos, verify automatic arrival/upload while QR stays hidden. Open QR and confirm it sits above the correct photo. Hide QR and check image moves up. Repeat with a new incoming photo, hold, previous, latest, printer and offline recovery. Scan actual links; distinguish local issuance from online availability. Test Group QR (three columns, Next Group), ensure unchanged. Export `LensDrop-diagnostics-Beta422.json`. Keep SD-card originals.
- Native Android compilation, lint, actual device rendering, USB and physical printer acceptance remain unverified locally. This is not a production certification.
