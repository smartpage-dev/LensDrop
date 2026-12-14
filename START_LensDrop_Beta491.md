# LensDrop H6.1 Beta 4.9.1 — Printer recovery and local performance

Version `0.3.0-beta.4.9.1-h6.1`, code 50, application ID `app.lensdrop.transfer`. Exact parent Beta 4.9 SHA-256 `44d3d7ed0ad6e0d46ebf58d6e9707e34787e3636619c87d83211296cb877c4c2`. Cloud H6 RC2/schema18, Windows Print Station and locked Camera Probe unchanged. No new database schema migration. Preserve app data and existing signing key. Do not downgrade or clear data.

## Install
1. Extract the full GitHub source ZIP into the existing repository root (retain `.git`, include hidden `.github`, do not mix files from older versions). Commit and push to `experimental/lensdrop-beta4`.
2. Run the existing **LensDrop Android APK** workflow on that branch, choose the same persistent test signing identity if that is how the installed APK was signed, and accept SDK licences. Native Gradle/lint/signature verification remain mandatory.
3. Download `LensDrop-Beta491-APK-*`, install over code 49 using the same signing key, then check version code 50. No Hostinger or Windows deployment.

## P0 — printer connection and safe retry
- In USB Single or Group QR > Settings > Advanced, tap **Prepare / test ticket printer (NO PRINT)**. Only the selected, paired secure SPP device is opened, checked and closed. No data, print command or ticket ledger entry is written. This is a connection snapshot, not a persistent warm socket or printer-paper readiness check.
- If a confirmed print fails at the connection stage **before any write**, after the failed state has been recorded, use **Retry last unsent ticket (same guest)**. The new preview reuses the pinned guest, artwork and raster, with a new ticket ID and linked parent. It checks current scope, printer, credentials, local selection and the prior ledger row; explicitly confirm ONE retry. Changing the selected photo meanwhile does not change the retry's guest. The retry shortcut is process/workspace-local; after leaving, use the existing Ticket history and intentional reprint workflow (same guest, current layout).
- If transmission was attempted (even with zero counted bytes), the result may be UNKNOWN: inspect paper and scan before any intentional reprint. Nothing replays automatically. Printer profile qualification still applies.
- Connection reasons now distinguish unavailable Bluetooth, not paired, permission, invalid address, socket creation/connection IO, deadline, cancelled/context, other. Raw Bluetooth exception text, device address, guest URL and photo identifiers are not exported. Reasons are hints, not definitive root cause.
- Existing Safe/Balanced/Fast profiles, Cinema/Classic and all photo presets stay unchanged. No persistent keep-alive or new printer command: this is intentional pending physical printer testing.

## P1 — preview and camera
- A process-only LRU holds up to eight packed USB ticket rasters (~126 KiB maximum raster bytes). Hash verification is performed on the exact registered original before every lookup; key includes scope, capture, hash and all raster settings. Watch Folder/SAF continues copy+hash verification; no cache bypass. No original JPEG or decoded full-size bitmap is retained by this cache. Retry of a previously confirmed unsent packet uses its pinned raster and rechecks the guest selection.
- Preview measurements: preparation, original verification, decode (or combined SAF copy/hash/decode), render, cache hit, pinned-raster reuse. Reported times are app timing only.
- New optional **S9 overlap burst readiness (keep 2s stability interval)** in Advanced. Default OFF. With Fast S9 OFF, enable overlap and restart acquisition; the serial worker preflights up to four observed handles, overlaps the existing two-second interval, requires matching fresh metadata, and rechecks before and after reading. Failed/stale preflight, retries, S5IIX and S1IIE retain the conservative path. Fast 500ms S9 remains separately opt-in and takes precedence. This is not a measured acceleration or new hardware certification.
- Preview traces: process-random opaque capture aliases correlate CAPTURE_PREVIEW_KEY with LOCAL_PREVIEW_FIRST / LOCAL_PREVIEW_REVISIT, LOCAL_PREVIEW_DECODE_MS, LOCAL_PREVIEW_CACHE_HIT. FIRST means first bound in this workspace for a new local capture, not proof of a visible screen frame. Aliases change on process restart and are not raw guest/UUID/image hashes. Bounded history may evict old entries. Legacy preview age trace remains for comparison.

## P2 — memory
- USB thumbnail LRU reduced from 12 to 8 MiB; evict cache under Android memory callbacks without recycling attached bitmaps. Clear dialog image references on dismissal; black/white ticket preview uses RGB_565 without changing packed raster bytes. Reported PSS still includes native, UI and runtime allocations beyond these caches.
- Ticket raster cache is cleared on relevant memory callbacks and workspace close. Guest raster fingerprints are no longer included in last/history exports; older stored records are redacted at read time. Synthetic diagnostic pattern hashes remain available.

## Field tests
1. QR-only print and scan, then Cinema Retro Mini and Full width with Safe. Use same photo. Inspect paper for seams; software send is not paper completion.
2. With printer powered off, confirm one ticket. Confirm a connection failure and zero writes in diagnostics. Restore power, use the new no-print probe, select a different photo, then Retry last unsent ticket. Check preview still shows the ORIGINAL guest/photo, confirm once, scan paper. Verify no unsolicited ticket.
3. Cancel a test or disconnect during image transmission; inspect paper; no automatic replay. Reprint explicitly only after inspection. Do not treat zero counted bytes after a write attempt as proof nothing printed.
4. Take seven S9 JPEGs in burst with normal settings (Fast OFF, overlap OFF), then same settings with overlap ON; restart capture between tests. Compare event-to-save and CAMERA_PREFLIGHT_USED. Optionally compare separately with Fast 500ms ON. Confirm exact shot count against SD and guest associations. Test S5IIX and S1IIE normal paths.
5. Reopen the same verified photo's print preview several times, cancel previews, then print; compare preview_raster_cache_hit and timing. Change aspect or brightness; expect miss. Move between Single/Group and gallery while upload pending; confirm queue drains, no wrong QR, check per-photo aliases and memory samples.
6. Export `LensDrop-diagnostics-Beta491.json` from Support > Status & recovery > Export diagnostics (USB + transfer). Send logs and paper samples. Network A/B with VPN off/on only where permitted.

## Acceptance limits
Host logic tests and source integrity are not native APK compilation or physical field tests. Printer connection cause, persistent socket reuse, paper smoothness, S9 overlap latency and S1IIE hardware remain unverified. No automatic reconnect of uncertain sessions, auto-print, automatic retry, cloud policy change or upload concurrency change. No claims of complete SD-card acquisition or production certification.
