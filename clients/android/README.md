> **Beta 4.10 / code 51**: [start and field-test guide](../../START_LensDrop_Beta410.md). Native APK and hardware acceptance remain required.

# Current experimental source: H6.1 Beta 4.4.2

Version `0.3.0-beta.4.4.2-h6.1` / code 41. See [burst preview repair](../../START_LensDrop_Beta442.md). Earlier notes below are historical. No APK included.

# Current experimental source: H6.1 Beta 4.4.1

Version `0.3.0-beta.4.4.1-h6.1` / code 40. See [current build repair guide](../../START_LensDrop_Beta441.md) and [Beta 4.4 combined guide](../../START_LensDrop_Beta44.md). Earlier notes below are historical. No APK included.

# Experimental H6.1 Beta 4.2.3 Android source

Version `0.3.0-beta.4.2.3-h6.1` / code 38. See [Beta 4.2.3 ticket/registration race repair](../../START_LensDrop_Beta423.md). The retained H5 notes below are historical. No APK included.

---

# CURRENT: LensDrop H5.13.2 Android source-only candidate

Version `0.2.0-alpha.12-h5.13.2`, versionCode **23**, app ID `app.lensdrop.transfer` unchanged, Photo QueueDb schema11 preserved. Android PrintQueue schema 4. Build with GitHub Actions (same signing key); debug APK NOT included here. See `../../docs/current/LensDrop_Operator_Manual.md`. The historical H5.12.3 description below is not the current version.

---

# H5.12.3 Android watch-folder turnover & explicit stop — engineering staging

Application ID unchanged `app.lensdrop.transfer`; versionCode **20**, versionName `0.2.0-alpha.9-h5.12.3`, local QueueDb schema **11** (additive), PrintQueue schema unchanged. Cloud/Windows runtime unchanged. Source-only: the native APK build, real camera, Android background-policy behavior and hardware printing remain field validation gates.

New: **Stop ALL background transfers** (including print polling and periodic recovery), **Stop transfers and close LensDrop**, Foreground Service notification stop action, and a **Switch to selected folder** operation. Pause the source export and stop all workers first, choose another shared JPEG folder and confirm. The switch preserves queued jobs, group / Single QR identities and previous source observations; it resets only the active watch baseline and trusted auto-assignment. Old jobs may still upload when you resume if their original MediaStore URI remains accessible. Fresh baseline excludes ALL pre-existing files in the new folder; do not resume camera export before the baseline says Watching is ready.

A switch is rejected if any image is still being discovered (unstable `watch_items.pending`). Wait for it to finish in the old folder; do not clear app data. A durable pending transition record recovers after app restart if configuration write was interrupted. `source_history` prevents reusing a folder across unrelated events/device scopes. Source migration is one-way; do not install code19 against the upgraded queue database. Production hardware and migration testing required.

Previous historical source notes below.

---

# H5.2 Android update

Version 0.2.0-alpha.6-h5.2 / code7, application ID app.lensdrop.transfer. New authorized-profile picker, strip source validation, two-up nominal preview and explicit sheet/strip copy counts. Read ../../docs/h5_2/CP9550DW_SETUP.html. Compile through the existing manual LensDrop Android APK workflow with the SAME signing identity. No APK supplied; no runtime or printer test of H5.2 has been completed here. The older instructions below are historical. Existing H5 cloud remains compatible.

## Historical H5/H4 component notes

# H5 update - read the current guide first

This component is part of H5. Read the root docs/h5/LensDrop_H5_Setup_Guide.html and RELEASE_STATUS.json before the retained earlier instructions below. Cloud schema5; Android native compilation and Windows native compilation remain unverified. H5 supersedes earlier statements that no print source or staff-QR source exists. No compiled APK/EXE is bundled.

---

# LensDrop Android H4 - source-only engineering alpha

**No APK. No Android SDK build or physical-phone validation.** This is source code, not a ready-to-install photographer app. Cloud H4 is required for personal delivery. Read `../../cloud/docs/h4/LensDrop_H4_WatchFolder_and_PersonalQR_Guide.html` first.

## Build

Application ID/namespace `app.lensdrop.transfer`; versionCode 4; versionName `0.2.0-alpha.5-h4`; minSdk 29; compileSdk/targetSdk 35. JDK 17, AGP 8.9.1 and Gradle 8.11.1 required. No Gradle wrapper binary/Android SDK is bundled. No new Android runtime package dependency was added; the existing QR encoder and license are bundled as assets.

```sh
gradle wrapper --gradle-version 8.11.1
./gradlew :app:assembleDebug
```

Use `gradlew.bat` on Windows. A successful build would produce `app/build/outputs/apk/debug/app-debug.apk`; this file was not produced here. The build scripts only invoke an installed toolchain. Do not ship an unreviewed debug build. Signing, store declarations and security review are unfinished.

## Changed workflow

Pair event/device, choose an exact **primary shared MediaStore JPEG folder**, then Start watching. Pairing alone does not start discovery. A transactional catalogue baseline excludes existing identities persistently. It replaces the previous timestamp/10-second-overlap policy. Restart resumes the same baseline and reconciles missed arrivals as candidates. No arbitrary SAF/SD-card/private-app/recursive/RAW/HEIC source support is claimed.

JPEG outputs must be accessible, finished and uniquely written. In-place edits of excluded files stay excluded; changes to imported identities are flagged. Late-indexed physical files can still appear as new catalogue candidates. Source-folder metadata is reconciled in pages; this is not an incremental-only scanner or a measured 10,000-photo phone benchmark.

New candidates require confirmation by default. Group mode binds confirmed photos to one permanent QR; Single mode binds one selected photo to one permanent QR. Prepare a bounded pool of three unused links per mode while online. Show history does not change receiving; explicit Resume does. Undo restores the prior receiver and retires empty accidental QRs; nonempty/observed assignments never move. Trusted-order automatic assignment is opt-in for each group and resets on group/resume/mode changes. Recovery candidates are never guessed into the current group.

Skip retains originals, does not upload, and counts separately. Existing selected/blocked jobs must be resolved before switching event. A different event still needs a different dedicated source folder. Queue v3 migration preserves old jobs as event-only uploads. Keep application ID, signing identity and app data on upgrade; never clear storage/uninstall to recover work.

## Resource and lifecycle boundaries

One active upload, 1 MiB chunks, streaming hashes, 256 MiB staging budget and at least 1 GiB free-space reserve. Small previews, local QR rendering, no native AI processing. Battery/thermal gates are provisional values, not measured promises. Other apps can keep filling their own download folders after LensDrop pauses.

The dataSync foreground service and deferred JobScheduler recovery remain. UIDT, guaranteed all-day screen-off work and immediate force-stop/reboot recovery are not implemented. Full folder/provider, Wi-Fi/cellular, permission and eight-hour device testing is required. The QR WebView is offline with no JS/native bridge; a physical WebView test and full SDK build remain outstanding.

## Test commands

`sh RUN_LEDGER_TESTS.sh` compiles the actual QueueDb/WatchLedger/WatchRules/SessionRules using small test doubles and executes SQL through Python's SQLite library. Requires JDK 17+ and Python 3. **24 cases passed**. This is NOT Android SQLite, ContentResolver, UI, instrumentation or APK validation.

`sh RUN_POLICY_TESTS.sh` runs the existing **10 pure-Java assertions**. Java syntax parsing also completed; it is not full application type checking.

## Not implemented

FTP receiver, direct camera USB/PTP/SDK, camera-card reconciliation, Pixelcake/LUMIX private-library access or guaranteed auto-export, floating QR overlay, remote printing/Print Station, PIN guest access, iOS app and signed release APK. Guest pages and cloud approval controls are in the cloud package. The small Node personal-QR rehearsal tool is a desktop API aid, not a mobile substitute.


## H5.13.2.1 hotfix
See `START_CURRENT_RELEASE.md` at repository root and `docs/current/HOTFIX_Operator_Guide.md`. Current version: 0.2.0-alpha.12-h5.13.2.1 (code 26) / cloud 0.2.0-alpha.13.2-hostinger.5.13.2.1. Earlier version text is historical. No new database schema. Native build and hardware verification pending.

## H6.1 Beta 1 (controlled local candidate)
See repository root `START_LensDrop_Beta1.md` and `BETA_RELEASE.json`. The retained Photographer identity is unchanged; version 0.3.0-beta.1-h6.1, code 27. Older release instructions remain historical.

## H6.1 Beta 2
See root `START_LensDrop_Beta2.md`. Code 28, 0.3.0-beta.2-h6.1. Beta 1 guide remains historical.

## H6.1 Beta 2.1
See root `START_LensDrop_Beta21.md`. Code 29, 0.3.0-beta.2.1-h6.1. Same experimental/lensdrop-beta2 branch and registry/outbox format; no cloud/station update.

## H6.1 Beta 2.1.2 - responsive media queue and stage diagnostics
See `START_LensDrop_Beta212.md`. Code 31; same Beta 2 branch, app ID, capture registry and outbox. Photographer Support exports a combined redacted JSON.

## H6.1 Beta 4.4 (combined operational test candidate)
See repository root `START_LensDrop_Beta44.md`. Code 39, same experimental/lensdrop-beta4 branch and app ID. Native and hardware acceptance required.

## Beta 4.7
See [START_LensDrop_Beta47.md](../../START_LensDrop_Beta47.md) for S5IIX profile and QR Ticket Designer testing.

See [START_LensDrop_Beta48.md](../../START_LensDrop_Beta48.md) for the cumulative Game Boy ticket designer and diagnostic print.

## Beta 4.8.1
See [START_LensDrop_Beta481.md](../../START_LensDrop_Beta481.md) for audit repairs, profile qualification and field tests.

See [START_LensDrop_Beta482.md](../../START_LensDrop_Beta482.md) for low-resolution ticket presets and normal S1IIE connection.

See [START_LensDrop_Beta49.md](../../START_LensDrop_Beta49.md) for Cinema Ticket, performance changes and field acceptance.

See [START_LensDrop_Beta491.md](../../START_LensDrop_Beta491.md) for printer connection recovery, optional S9 burst readiness overlap and preview telemetry.
