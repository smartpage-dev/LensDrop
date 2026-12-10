# LensDrop H6.1 Beta 2.1 — Live Upload & Photographer UI

Android Photographer `0.3.0-beta.2.1-h6.1`, code 29, `app.lensdrop.transfer`. Field-repair source candidate, not a verified APK. Parent is exact Beta 2 full source, SHA-256 `c6fc1b5d567589b4aba55238775791b1492f4f1cb9a3ee85a3d0e3541e7f20e2`.

## Upgrade using GitHub Desktop
1. Preserve your current Beta 2 repository and export private USB files if needed. Stay on **experimental/lensdrop-beta2** (exact existing branch; no new branch required).
2. Extract the full Beta 2.1 source ZIP at repository root, replacing matching files including hidden `.github`. Or use the guarded incremental patch against exact Beta 2. Do not clear the repo, data, `.git`, or credentials.
3. Commit `Beta 2.1 - live uploads and photographer UI`, push, and start a NEW **LensDrop Android APK** workflow for `experimental/lensdrop-beta2`. Do not rerun the old commit. Use the same persistent test signing key as the installed APK; if signing differs, preserve the existing app and data instead of uninstalling. Accept SDK licenses if you agree.
4. Require all tests, assembleDebug, lintDebug and signature checks. Download `LensDrop-Beta21-APK-...`; check BUILD_INFO, version code 29 and SHA. Install as an in-place upgrade only if the signing identity matches. No registry or outbox format migration from Beta 2. Existing receipts, drafts, original masters and saved policy identities remain.
5. No Hostinger or Windows station changes. Cloud/station and standalone Camera Probe remain byte-identical to the parent. Beta 3 guest QR/print integration is not part of this update.

## New screen
Event > USB Direct · Photos & uploads. Main view has a compact event/camera/status summary, three-column photo gallery, Select page/Clear, fixed Upload selected/Pause or Resume uploads, Start camera/Finish. Select page adds only local-only/cancelled captures on that displayed page (30 photos per page); it does not re-upload receipt-confirmed items or admit other pages automatically. Tap a photo to preview (a bounded quick preview while acquisition is active; verified original/variant details after finish). Settings contains image profile, Manual/Auto new, 4R copy. Advanced & diagnostics holds the USB opt-in, storage/thermal-related controls, readiness/reconnect, SD recovery, retry, cancellation and archive export. The first Start also asks for explicit experimental USB consent if not yet enabled. Original-only remains the safe default; select optimized delivery before Start if desired.

## Live workflow
1. Join your test event; connect S9 in PC(Tether); set your preferred output in Settings. Keep SD originals. Start camera, wait Ready to shoot.
2. Take 5 photos; leave the camera session running. Select the desired thumbnails or Select page. Tap Upload selected, confirm destination. If uploads are paused, choose Queue & resume to explicitly enable dispatch, or Queue only to retain the intent while paused.
3. Shoot additional photos without using Finish. The worker prepares and uploads one photo job at a time during quiet windows (at least 1 second since last observed camera activity, with 2-second polling); committed optimized outputs may now be created before camera session end. Queued output needed for admitted uploads gets priority; otherwise prepare pending local photos. The single shared auxiliary lane alternates available encode and upload work, at background thread priority.
4. New observed camera work, stop/drain, permissions/reconnect, foreground/event changes or phone resource limits defer media work at its next checkpoint. An in-progress Android encode or HTTP call can finish before the next checkpoint; the USB worker is independent. Sustained bursts may leave insufficient quiet windows and the upload queue can grow. After activity subsides the queue resumes, with the same IDs and assets. A deferred job is not a failed or cancelled job. No original fallback.
5. Finish only when you actually finish shooting. Keep cable attached during drain. Wait for completion, compare SD inventory and check upload receipts. To recover or export, finish camera and let current media work settle, then Settings > Advanced. Pause upload and image preparation if necessary. Close USB desk to return to legacy Photographer functions; USB acquisition/upload is still foreground-only.

## Acceptance checklist (physical device required)
- [ ] Upgrade without losing 14 prior receipts / local captures if using the same paired device/event and key. Verify no old jobs retransmit.
- [ ] Optimized delivery: 5 new pictures, select 3, upload while camera remains Ready to shoot. Verify prepared and receipt-confirmed before Finish; 2 remain local.
- [ ] Take more photos while preparation or upload is active; check no rejected/missing SD originals, no PTP overlap, and queue resumes after quiet period.
- [ ] Auto new: run 30 new photos in spaced shots and a burst; compare queue receipts, SD and local masters; record timing, thermal and memory versus Beta 2.
- [ ] Pause/resume independently; network loss mid-chunk, restart and reconnect. No duplicate intent or reroute; existing cloud byte dedup semantics retained.
- [ ] Verify original-only and optimized paths; print working output never uploaded as delivery. No fallback to original for missing derivative.
- [ ] Verify touch layout on actual phone (including large font, rotation, gallery selection, advanced panel, previews, disabled settings during run). Check first arming timeout if reproduced.
- [ ] Verify Watch Folder, FTP/FTPS, QR/ticket/printing unaffected. Test the real cloud review/no-projector behavior with new distinct images.

## Limitations and decisions
Beta 2 field archive contains 14 committed local masters, 14 derived images and 14 UPLOADED records; 86/86 export manifest hashes match. It does not prove SD completeness or independent live cloud visibility. An initial arming timeout occurred, followed by a successful run of 14 observed C108s. Camera protocol is unchanged and this repair does not address the initial arming failure. Resource guards remain enabled; live encoding also checks memory, and storage accounting reserves space for one concurrent bounded writer. This intentionally leaves extra headroom near the storage cap. Beta 2 private camera ingress and its existing deduplication/visibility caveat are retained. UI is native source, not a rendered Android screenshot. Native build/lint and live concurrency/thermal acceptance remain open. Preserve SD originals and existing queues; no production approval.
