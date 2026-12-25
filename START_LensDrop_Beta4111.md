# LensDrop Beta 4.11.1 / code 53 — S1II compatibility candidate

Android version `0.3.0-beta.4.11.1-h6.1`, application ID `app.lensdrop.transfer`. Parent Beta 4.11 archive SHA-256: `071ac2811286cfca231d22497fc678a006c09741e6b81c2ef652a122102248f4`.

## Scope
- Recognize exact Panasonic DC-S1M2 model, reported VID/PID 04da:2382 and PTP extension 0x1c. S1IIE aliases remain distinct. Other unrecognized identities stay blocked.
- S1II uses existing conservative non-S9 readiness and C108/required operation/interrupt/storage checks; no S9 fast mode, overlap or automatic reconnect. This is experimental, not a hardware pass.
- Classify model/capability rejection separately from transport/session and Android runtime errors. Report optional GetStorageInfo 0x2008 and other response failures without replacing reported IDs. No new enumeration strategy, format guessing or write commands.
- Existing observed JPEG count is retained; current compatibility PASS means prerequisites only. Camera Probe RD3.1 Alpha 4 evidence shows successful session and storage discovery but GetObjectHandles 0x2006, no physical capture. Its R&D fallback is a separate task.
- Express Next/Resume, photo ownership, print presets, thermal tickets, data schemas, signing configuration and upload behavior unchanged. Cloud H6 RC2/schema 18, Windows H6 RC3 and locked Camera Probe component sources unchanged.

## Build/install
Extract full GitHub source into the existing repository root, retain .git, branch experimental/lensdrop-beta4. Commit and push. Start a NEW LensDrop Android APK workflow. Use the same signing identity; do not uninstall or clear data. No new Hostinger or Windows deployment if already on RC2/RC3. Never use the old workflow run to build the new commit.

## S1II acceptance (DC-S1M2 firmware 1.5)
1. Connect with PC(Tether), test camera connection in Advanced. Expect Profile: S1II, experimental label, prerequisite PASS only if all requirements met. 0x2008 storage metadata warning can coexist with valid reported IDs. If prerequisite fails, stop and export report.
2. Start USB, wait Ready, take one JPEG. Verify local full-resolution file, preview, automatic Single QR receipt and guest album. Compare original bytes/count against SD independently.
3. Repeat with JPEG-only, RAW+JPEG and each supported recording slot; check non-JPEG classifications. Record expected shutter count and retain cards. Do not infer card completeness from logs.
4. Shoot five to ten JPEGs, verify all expected outputs and no unintended duplicates. Test Finish & Leave.
5. Group A → B → A, stop shooting during each pending switch and wait Ready. Check same guest URL and correct counts against originals. Delayed unannounced camera objects remain an unresolved risk.
6. Export diagnostics and report observed results including exact camera firmware, card mode, expected photo count and actual count.

Native APK build/lint and physical testing are mandatory. No production approval. No claim that 0x2008 or 0x2006 is fixed by this profile addition. Keep SD originals. Prior Beta 4.11 limitations and test guide still apply.
