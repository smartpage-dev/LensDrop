# LensDrop H6.1 Beta 1 - Build Repair 1

2026-12-10. Source-only repair; native APK assembly, lint and S9 hardware acceptance are still required.

## Failure and fix

GitHub run 131029043847 (retry log `logs_131029043847 (1).zip`) resolved the earlier Maven 429 problem and reached `:app:compileDebugJavaWithJavac`. `UsbDeskActivity.java:70` failed twice with `package androidx.core.content does not exist`. The original Photographer `app/build.gradle` declares ZXing but not AndroidX Core. The frozen standalone Camera Probe already declares `androidx.core:core:1.15.0`.

Repair 1 adds that exact dependency to the Photographer module, removes the conflicting redundant `android.useAndroidX=false` property (the existing final effective value was true), adds three source-contract assertions, records repair provenance in BETA_RELEASE.json, and updates the corresponding four Android source-manifest entries. No Java, manifest XML, workflow, legacy schema, frozen Probe, cloud or station files are changed. USB permission receiver remains non-exported and uses ContextCompat. No lint suppression or test bypass. Keep versionName `0.3.0-beta.1-h6.1`, versionCode 27 and applicationId `app.lensdrop.transfer`: the original candidate has not reached a verified APK in the supplied logs; distinguish builds using commit and manifest hash.

## Install source repair using GitHub Desktop

1. Stay on `experimental/lensdrop-beta1`; do not merge to stable. Back up the current checkout.
2. If it is the exact original Beta 1 source, extract the small Build Repair 1 overlay into the repository root (same directory containing `BETA_RELEASE.json` and `clients/`). Replace matching files. If uncertain, use the full Build Repair 1 source archive instead, preserving `.git`, personal signing material and other private data separately; do not mix older source revisions.
3. Review GitHub Desktop changes. The expected repair is five changed files and this new guide. Commit `Beta 1 build repair 1 - declare AndroidX Core` and push the branch.
4. Go to Actions > LensDrop Android APK > Run workflow. Select `experimental/lensdrop-beta1`. Start a NEW run (re-running an older job builds its old commit). Select persistent-test only if it matches the installed app's certificate; temporary-test is for disposable devices. Accept SDK licenses if you agree.
5. Require green source checks, host tests, assembleDebug, lintDebug, APK signature and artifact upload. Download the APK only after the workflow passes. If anything fails, provide the new logs ZIP. Never disable lint or uninstall an installed app to bypass signing errors.
6. After a successful build, follow START_LensDrop_Beta1.md and docs/beta1/Field_Acceptance.md for the original physical camera test sequence.

## Parent and validation

Original full Beta 1 ZIP SHA-256: `5b3e637cd72a2e995636c36557d0fdb81ee89ff95a87c22cc4b6069ddb63804e`.

Local repair checks: Android snapshot 160 files; frozen Probe source gate 97 files; retained cloud/station 334 exact files; build-integrity suite 23 tests; UI/source contracts 57 checks; USB host suites (registry and 10 adapted engine suites) passed. Previous GitHub retry passed the host suites before the Java failure. No Android SDK/Gradle native build is available locally, so these checks do not prove dependency resolution or APK compilation. Hardware acceptance remains pending. No new Hostinger deployment or Windows Print Station installation required.
