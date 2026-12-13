# LensDrop H6.1 Beta 4.9 - Cinema Ticket and event performance

Version `0.3.0-beta.4.9-h6.1`, code 49; same application ID `app.lensdrop.transfer`.
Exact parent Beta 4.8.2 SHA-256 `a2d5bd4c7943ec885de788b1280eca0eccb477c04a1ce81de9f6b75b4635d6e6`.
Branch `experimental/lensdrop-beta4`. APK artifact `LensDrop-Beta49-APK-*`.

## Update safely

Replace the repository source with the full ZIP while preserving `.git`. Commit and push. Run the existing Android workflow on the branch, using the SAME signing identity as installed. Do not downgrade, uninstall or clear app data. No Hostinger or Print Station deployment, no queue DB schema bump. Native build/lint and field acceptance are required.

## Cinema Ticket / QR Ticket Designer

Open QR Ticket Designer > Edit / preview / test ticket layout. Existing saved layouts migrate as Classic. Choose Cinema Ticket or explicitly apply one of the Cinema presets. Retro Mini preset sets 16:9 / 192x108 / 2592 raster bytes; RetroBooth full width preset sets 16:9 / 384x216 / 10368 raster bytes. The full-width Classic (Auto contrast ON, Gentle OFF, Row-balanced OFF, brightness 0, contrast 100) kernel is the previous RetroBooth rendering reference, not a new claim of native printer equivalence. The preset enables photo, centers existing fields, shows event and guest, hides paper-only ref and ticket numbers, and applies reference tonal defaults. Existing editable header/footer text, transport profile and saved layout are unchanged until Save. Per-field visibility/alignment remain configurable. Blank banner, date, tagline and photo caption omit those lines. Cinema moves guest identifiers after photo and before QR; uses native ESC/POS inverse header, double-height titles and dashed separators. T58 support for native styling must be checked physically. Actual image bitmap in guest confirmation is pinned to its existing verified identity; no unrelated source or URL is substituted. QR preview encodes the same URL as the native printer command (may use a different mask); sample designer link is non-live. Diagnostic pattern uses fixed test tones and a non-guest test link.

For fast paper tests start Cinema Retro Mini + Safe. Compare the same 16:9 image with Direct Dot (128x72 / 1152 bytes), Full width, then Gentle and row-balanced individually. Verify complete photo, separator, header, QR and footer, scan paper. Keep current printer power and paper conditions. 20 consecutive operator-confirmed diagnostic successes remain required for Balanced/Fast, scoped to printer/event/profile/size/renderer/layout theme. Classic qualification does not qualify Cinema. Safe fallback shown in print confirmation. No automatic reprint, speed escalation, or physical paper confirmation by software.

## Performance and diagnostics

- Saved USB service keeps legacy 500ms control tick. Expensive saved-media scans back off for up to five seconds when idle/retry-delayed; pending check honors shared cooldown before network-pass logging. New captures, user retry, resume and camera/UI changes invalidate the in-process hint; durable jobs/deadlines and resource guards remain authoritative. This is bounded polling reduction, not a fully event-driven service or a new upload protocol.
- S9 only: optional Fast 500ms readiness now persists for the event. Up to four observed burst handles can have read-only metadata preflight; reuse age only if the fresh metadata matches, sample is <=30s old and first attempt. Final metadata reread, file validation and retry fallback remain. Non-S9 and retries retain conservative 2s. No S1IIE hardware test is claimed.
- Group/manual gallery reuses existing tile/image views across insertion/reorder only for same capture ID, hash and selection eligibility. No guest assignment or deletion change.
- USB upload retry reason events distinguish timeout, DNS, TLS, connect, server/protocol/permission and generic I/O categories, where known. Existing retry policy unchanged; category is not proof of network cause.
- Recent 20 completed local print attempts available in QR Ticket Designer and `ticket_raster_history` diagnostics. Legacy last report retained. New history omits guest image fingerprints; no raw URLs, printer address or image. Reports do not establish physical output.

## Acceptance

1. QR-only Classic regression, then QR-only Cinema; scan both.
2. Cinema Retro Mini diagnostic, Direct Dot, Full width; compare exact photo pixels/physical scan lines, reverse banner and text sizes.
3. Repeat one selected photo with Gentle / Row-balanced individually; export `LensDrop-diagnostics-Beta49.json` after tests. Check last 20 history.
4. Test normal S1IIE PC(Tether) JPEG single, group, both card slots as applicable, burst and idle; S9 and S5IIX regression. Keep SD originals; reconcile interrupted runs. Optional compatibility report is not activation.
5. S9 compare conservative vs Fast using same 10-photo burst; no shooting until ARMED. Compare all SD originals with local saved and cloud receipts.
6. Test intermittent network, retry backoff and resume while taking new pictures; confirm new jobs and all pending jobs eventually upload. No change to VPN routing.
7. Test 3-column group gallery through repeated insertions, history, preview, next group, and background upload. Verify no guest link changes and no duplicate tickets.

Source candidate only. Native Android SDK/lint, physical printer, S1IIE and S9 faster readiness acceptance are pending. No cloud, station, or frozen Camera Probe modifications.
