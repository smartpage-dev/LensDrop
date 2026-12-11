# LensDrop H6.1 Beta 4.2.3 - QR ticket / automatic upload overlap repair

Version `0.3.0-beta.4.2.3-h6.1` / code 38. Source candidate, not APK. Cloud H6 RC2, Windows Print Station and frozen Camera Probe unchanged. No new database schema changes.

## Build and install

Use the full GitHub source ZIP on `experimental/lensdrop-beta4`, or apply the guarded overlay ONLY on exact Beta 4.2.2 using `python apply_patch.py --root PATH_TO_REPO` then repeat with `--apply`. Preserve .git, application data, runtime files and private signing keys. Commit/push and run **LensDrop Android APK**. Download `LensDrop-Beta423-APK-*` after all mandatory tests, native compilation, lint and signing checks succeed. Verify code 38. Use the existing compatible signing key, never uninstall/clear data to work around a signing mismatch. Hostinger and Print Station do not need redeployment.

## Findings and fixes

- Reported shooting/printing/upload interaction not yet confirmed on device. Attached Beta422 documentation/checksums describe the release, not a field diagnostic. Exact parent source reproduction: open Single QR ticket preview with provisional local label, register same immutable QR token and assign cloud label, confirm print. Original ledger throws `Single label changed. Reopen ticket preview.` The same local-to-official label transition exists for groups. Shared ledger now accepts only an expected provisional label format (deterministic exact early Single label, or local Group/Photo format with registered canonical label), AFTER exact scoped identity and URL validation. Preserve the original confirmed paper label, immutable ticket and printer selection. Reject changed URL, wrong scope, wrong official label, cancelled group, ambiguous identity or automatic resend. No photo job state is changed by ticket creation.
- USB upload guard race: a new capture between two guard checks could be converted to a counted resource/user retry. USB chunk checkpoints now propagate the existing local Deferred exception directly, including a final pre-chunk check. Retain attempt count and immediate eligibility when camera quiet window permits. Watch Folder gate behavior unchanged. No guarantee of simultaneous media throughput during continuous shooting; hard thermal and foreground safeguards remain.
- Existing Bluetooth ticket lane remains independent of cloud upload lane. New redacted timestamped `TICKET_*`, `AUTO_MEDIA_*`, `AUTO_UPLOAD_*` events share the existing bounded activity timeline. Ticket traces cover confirmation, ledger save, connect, write, sent-unconfirmed, failure/unknown; automatic upload traces cover actual committed receipts, deferrals and retries. No guest URL, token, printer address, filenames, credentials or photo data exported. Trace is best-effort, not a complete crash or hardware audit.
- Both Single QR pages still open photo-first with QR hidden; automatic early QR generation, hold/history, group assignment and print identity remain unchanged. An early QR ticket may precede registration or upload; paper output and online guest availability are distinct.

## Field acceptance

1. USB Single QR, configured Bluetooth printer, normal temperature: take photo A. Immediately press Print QR while upload is pending. Wait briefly in confirmation then print. Confirm exactly one ticket and scan the paper. Continue shooting B/C while printing. Check that paper remains A's link, not latest photo. Verify all selected guest links and actual upload receipts after camera quiet.
2. Repeat while holding a previous photo and with Show QR hidden/visible. Repeat in USB Group QR; allow locally observed camera queue to clear before Next Group, then check pending old uploads and tickets still belong to the original group.
3. Repeat in Watch Folder Single QR, and test temporary network loss/recovery and printer unavailable. No automatic ticket retry. Inspect paper before intentional reprint.
4. Finish acquisition and use Support > Status & recovery > Export diagnostics (USB + transfer). Send `LensDrop-diagnostics-Beta423.json`; include whether printing failed, uploads paused, or scanned page was empty, and approximate time of occurrence. Keep camera originals. QR visibility does not imply cloud readiness; paper sent does not establish physical output.

## Limits

Local SQLite interleaving tests, source contracts and host regression tests are not native Android/Bluetooth instrumentation. Full ticket test command exceeded local timeout; all CI checks retained. Exact device symptom, native build/lint, physical paper, radio coexistence and guest access remain unverified. Do not treat as production certification.
