# LensDrop H6.1 Beta 2.1.1 - combined field diagnostics

Source candidate only; native APK build and actual S9 live-upload acceptance remain required. Parent: exact Beta 2.1 full GitHub ZIP SHA-256 `9035fc76550776b3ec1980f880921bb5c593d4cf3d76c78e7f85ac2df3074230`.

## Install

- Keep `experimental/lensdrop-beta2` in GitHub Desktop; use the same signing key and application ID `app.lensdrop.transfer`. Version `0.3.0-beta.2.1.1-h6.1`, code 30.
- Replace source with the full GitHub ZIP or apply the guarded patch from the exact Beta 2.1 tree. Commit and push; start a NEW LensDrop Android APK workflow on this branch. Download `LensDrop-Beta211-APK` after all gates pass. No Hostinger or Print Station update or database migration. Do not uninstall, clear app data or downgrade to work around signing problems.
- No change to USB capture, encoding, queue dispatch policy, cloud route, guest QR or printing behavior. Camera Probe and Cloud/Station retained.

## Export a support report

1. Test USB Direct on a paired test event: start camera; wait for ready; take five images using optimized output; admit three while still armed; continue shooting; observe receipt status before Finish.
2. If an upload is stuck, leave the camera ready for a quiet period and note whether the queue is Preparing, Queued, Retrying or Needs attention. If practical, note the approximate time and any UI warning separately.
3. Press Finish and allow the camera session to finish normally; use Back. Do not clear any app data. In Photographer **Support > Status & recovery**, tap **Export diagnostics (USB + transfer)**. Save `LensDrop-diagnostics-Beta211.json` and send that file. The main export includes the selected event's USB summary and the legacy transfer snapshot separately. If you change events, return to the affected event before exporting.
4. Use the separate private USB archive only if specifically needed for original/derivative integrity or deep PTP analysis. It includes photographs and private local records; do not send it casually. The new JSON does not contain these images/identifiers.

## Contents and limitations

- Version now taken from the installed package; legacy queue version and counts explicitly labelled. Existing legacy wrap-up counts export unchanged.
- USB summary: capture count and source, image-output states, upload-intent states, waiting for delivery output, locally recorded receipt bytes, orphans, aggregate journal saved/rejected/skipped/unarmed/unresolved/interrupted counts. Existing Beta 2/2.1 records are included if readable. Counts are not a server re-verification and logical byte counts include separate captures with identical image bytes. USB summary is a best-effort non-atomic read of the selected event; incomplete reads are flagged. No registry is created by reading.
- Recent activity: up to 384 fixed-schema entries **per selected event**, with evicted-entry count, wall-clock timestamps, monotonic attempt/latency durations, camera state/pending counts, admission, processing, dispatch, receipt, resource/thermal pauses, queue operations, error categories. Numeric payload definitions and code legends are embedded. Camera event-to-saved duration is not shutter-to-phone time; upload attempt duration is not end-to-end queue residence. `GATE_OPEN` means the policy allows work, not proof of an available job or network success. Gate transitions are sampled at the existing 2-second foreground poll, not a full trace of sub-second gate changes. Old history cannot be reconstructed beyond existing registry/journal summaries.
- The ring is held in memory, persisted best-effort to private preferences at roughly 5-second checkpoints while foregrounded and on normal lifecycle/finish. A hard crash or killed process can lose the newest entries; there is no system crash stack, packet capture, or guaranteed complete trace. Reports remain manual exports; no telemetry sent automatically. Previous per-event histories are not joined together in an export.
- The camera-card completeness flag remains false. Never use this report as a reason to delete SD originals. USB acquisition and uploads remain foreground-only. Thermal guards and immutable receipt identity unchanged.
