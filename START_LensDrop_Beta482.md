# LensDrop H6.1 Beta 4.8.2 — low-resolution photo tickets + S1IIE normal connection

Version `0.3.0-beta.4.8.2-h6.1`, code 48, `app.lensdrop.transfer`.
Exact parent: Beta 4.8.1 full source ZIP, SHA-256 `e5d116bd823aca236c7cee1f041e0c9dfbcc7594b2a2c00336d4ccd702237cbf`.
Branch: `experimental/lensdrop-beta4`. GitHub artifact: `LensDrop-Beta482-APK-*`.

## Update

Use the full ZIP to replace source in the existing repository (preserve `.git`), commit and push; run the existing Android workflow on the branch. Install using the same signing identity. Do not downgrade, uninstall or clear data. No Hostinger or Windows Print Station deployment is required. No database migration. Existing ticket settings stay unchanged until explicitly edited. Older APKs cannot interpret the new preset names, so do not downgrade after saving them.

## Camera

S9, S5IIX and S1IIE now share normal discovery/connection setup. Use PC(Tether), JPEG, Android USB permission, and the existing USB Direct Start controls. No additional experimental S1IIE switch. S1IIE must still match a recognized Panasonic model and vendor extension, advertise the required standard operations and C108 event, expose interrupt IN and report storage IDs. Non-S9 readiness remains conservative and automatic reconnect remains limited to the prior S9 conditions. Unknown models remain diagnostic-only. The read-only compatibility test is optional, not an activation requirement.

S9 previously field-tested; S5IIX owner-reported JPEG acquisition on both slots; S1IIE enabled for testing through the same capability-gated path, NOT independently hardware-verified. Firmware, shutter event acquisition, card-slot behavior and USB endurance still need individual acceptance. No fabricated connection test result. Retain SD originals and reconcile after any interrupted run.

## Ticket designer

Open QR Ticket Designer, include photo, select Raster size and save layout. Game Boy 8:7 examples:

| Preset | Logical | Printed raster | Packed raster |
|---|---:|---:|---:|
| Compact (existing) | 128x112 | 256x224 | 7168 B |
| RetroBooth Full (existing Full width) | 128x112 | 384x336 | 16128 B |
| Retro Mini (new) | 64x56 | 192x168 | 4032 B |
| Direct Dot (new) | 128x112 | 128x112 | 1792 B |

Retro Mini area-averages the existing 128-wide gray crop to 64 wide, then uses the same four-tone 3x3 dot kernel as the RetroBooth Full reference. Direct Dot sends one physical monochrome dot per logical pixel with ordered Bayer dithering; it is not the four-tone block algorithm. Gentle mode caps its darkest uniform tone to 75% black dots. Aspect, brightness, auto contrast, alignment and row-balanced option remain configurable. The exact existing Full reference kernel uses Auto contrast ON, Gentle OFF, Row-balanced OFF, Brightness 0, Contrast 100. Android image decoding/crop is not claimed to be pixel-identical to browser canvas. Originals and guest photos are not modified.

### Recommended initial field comparison

1. Keep Safe profile and 8:7. Print QR-only control; scan it.
2. Print synthetic diagnostic at current Compact + Gentle, then at Retro Mini + Gentle with identical remaining settings.
3. Print Retro Mini using Classic (Gentle OFF, Row-balanced OFF) to compare the original RetroBooth dot pattern. Keep battery and paper conditions the same.
4. Repeat with Row-balanced ON. Check seam count, photo appearance and complete QR/footer. Direct Dot is an optional much smaller print.
5. Compare the exact preview to the paper, record actual elapsed time, and use a non-guest diagnostic for speed testing. Do not assume smaller images eliminate physical seams.
6. Faster profiles still need 20 consecutive complete/scannable diagnostic prints for the specific printer, event, preset, aspect and renderer, plus the existing density check and explicit confirmation. Existing Compact qualification cannot authorize a new geometry. Safe remains the default; no automatic retry or escalation.
7. Print one verified guest photo using the preferred preset, inspect paper and scan its QR before handing it over.
8. Test S1IIE normal start, one JPEG, group/single QR, both slots as applicable, burst and idle behavior. Keep originals.
9. Export `LensDrop-diagnostics-Beta482.json` after each print or camera scenario; report contains the last print's actual geometry/preset/profile.

## Limits

Source candidate; native APK and lint through GitHub, real printer and S1IIE field acceptance pending. Prior Beta 4.8.1 Safe/qualified transport, immutable guest link, unconfirmed physical outcomes, pause behavior, upload service and thermal safeguards retained. No change to frozen Camera Probe, Cloud or Station. No native RetroBooth transport available for comparison.
