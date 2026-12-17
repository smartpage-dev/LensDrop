# LensDrop H6.1 Beta 4.10 — Performance & Reliability

**Controlled Android source candidate, not production certified.** Version `0.3.0-beta.4.10-h6.1`, code 51, package `app.lensdrop.transfer`, branch `experimental/lensdrop-beta4`. Parent: exact supplied Beta 4.9.1 full source (SHA-256 `3c050eb29b351083d2af477ab086a9b47b3420d9f26303de23a43c22136e097a`) plus CI HTTP429 Repair 2. Cloud H6 RC2/schema18, Windows Print Station H6 RC2 and locked Camera Probe unchanged. No database migration or APK built locally.

## Install
1. Back up repository, APK, private signing key, app data, pairing and SD originals. Do not uninstall to fix signing mismatch.
2. Pull and select `experimental/lensdrop-beta4` in GitHub Desktop. Extract full source into repository root (retain `.git`, include `.github`, do not mix older source). Commit and push.
3. Start a NEW `LensDrop Android APK` workflow, accept SDK licences and use the same persistent test signing identity as the installed APK. Temporary signing may not match the installed APK; preserve data and reconcile/export first if signing mismatch. The workflow runs all mandatory tests, source verification, native assembly, lint and signature checks. CI HTTP429 Repair 2 retained (3 attempts, 45/90s delays, 2 workers). Dependency availability is not guaranteed.
4. Download `LensDrop-Beta410-APK-*` only after success, install over code 50 with matching signer and confirm code 51. No Hostinger or Windows redeployment for retained H6 RC2.

## Changes
- Local preview: committed capture sets pending refresh flag; coalesced 150ms minimum gap instead of 1s commit throttle. Pending refresh or navigation survives active read, rescheduled after UI result. Periodic 2s and restricted/warm 6s cadence retained. Full gallery reads still occur; no guaranteed screen latency.
- Finish & leave: Back during acquisition offers Stay, Interrupt & leave or Finish & leave. Last option waits in foreground for normal drain, confirmed PTP CloseSession and cleanup, matching scope and no active ticket. Button shows Finishing. System Home, USB disconnect, Android lifecycle or explicit interrupt still conservatively interrupt camera; no background acquisition. Unconfirmed close leaves operator at desk. Reconcile SD whenever uncertain.
- Image profile persistence: original/optimized mode, delivery preset and optional print variant per event/device and USB workspace (manual, single, group); new preference defaults to Original only. Applies next session, not old captures. Overlap setting locked during active run. Single QR adds Older/Newer/Latest/Hold. Three-column Group grid, enlarged view, pinned QR and ticket actions preserved.
- Saved media: after successful derivative creation, if existing guards permit, verify exact output and advance durable automatic ledger in same step rather than separate scheduler cycle. If interrupted, existing ready path resumes. No change to network concurrency, immutable identity or receipt semantics. The two registration passes per photo in Beta 4.9.1 include pre-issue and post-upload reconciliation; both mandatory and retained.
- Memory: bounded preview worker queue 90 to 8; thumbnail admissions remain 3, bitmap LRU 8 MiB. Existing thermal and memory pressure guards remain. Detail preview requests may defer when saturated; Group/Single enlarged preview now explains the deferred/busy state while retaining QR actions. Older/Newer buttons stop at known gallery bounds. No leak-free claim.
- Diagnostics: `LensDrop-diagnostics-Beta410.json`; new process-random per-capture alias for upload start, receipt and single QR verification ages (wall clock, -1 if invalid). Aliases reset across processes; no raw IDs, filenames, URLs or tokens. Added drain-background, unconfirmed close and derivative ready-admission events. Schema 2 and bounded trace retained.

## Test on real hardware
| Test | Expected evidence |
|---|---|
| Single QR, five separated S9 photos | Correct photo and QR on second phone; compare first preview binding and capture aliases. |
| Seven-shot S9 burst | Separately test Fast 500ms and conservative overlap, restart between; compare queue wait and exact SD count. |
| Finish & leave | Stop shooting, Back > Finish & leave; keep screen foreground and cable connected. Exits only after normal confirmed close. Remaining uploads continue. Test explicit interruption separately; reconcile SD. |
| Group QR | Two groups 4+3 shots; history display independent of receiving group; enlarge photo and validate group/single QR. |
| Preferences/navigation | Choose optimized 1600 and print variant; reopen same scope/workspace, confirm persistence; Older/Newer/Hold/Latest correct. |
| Network/background | Finish normally, exit with uploads pending, switch network or disconnect temporarily; confirm receipt recovery and no wrong guest. |
| Printer | QR-only and Cinema; off-printer zero-write failure, power on, no-print probe, explicit same-guest retry. Inspect paper and scan; no automatic resend. |
| Endurance | 100+ shots over 30–60 min, report PSS, temperature, queue lag and SD counts. Test S5IIX and S1IIE separately. |

## Acceptance limitations
Native compilation, lint, signature, physical printer, actual timing gains, cloud membership, group flow and endurance remain pending. No new camera protocol, Live View, remote shutter/focus/exposure, non-Panasonic support, FTP changes, persistent Bluetooth socket, automatic print or SD completeness claim. Newer Camera Probe RD source not supplied; experimental integration deferred. Existing physical USB serialization, JPEG validation, original retention, hard thermal protections and mandatory cloud checks retained.
