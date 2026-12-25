# LensDrop Print Station H6 RC3 — multi-format commissioning

Station `0.2.0-rc.3.h6`, Cloud H6 RC2/schema 18, Photographer Beta 4.10/code 51 unchanged. Engineering source candidate only. Native Windows compilation, actual driver dialog, media support, cut behavior and physical acceptance are outstanding. The displayed driver names were observed in the owner's screenshot, not queried on hardware.

## Install / upgrade

Build the full repository on the existing `experimental/lensdrop-beta4` branch with **LensDrop Windows Print Station** GitHub Actions. Download the Windows x64 artifact only after success. Extract the complete portable app into a NEW program folder. Before switching, pause the old station, reconcile any pending/uncertain jobs, exit the tray and back up `%LOCALAPPDATA%\LuceStudio\LensDropPrintStation` while the worker is stopped. Run under the same Windows user. Do not erase the data directory, rotate pairing, clear jobs, change private endpoint or start both versions. The existing identity and database schema are retained. No cloud or Android update required for existing functionality.

## Configure once, select per job

1. Load the physical Mitsubishi queue (`MITSUBISHI CP9550D/DW(USB)` in the owner's example). Connect it and install the correct paper AND ribbon kit. The screenshot reports offline; do not enable physical operation until Windows reports ready.
2. Pause and resolve outstanding legacy jobs that depend on global driver preferences. Open the Mitsubishi preset panel. Choose a preset below and select **Open driver preferences for this preset (NO PRINT)**. This opens the Windows driver's per-document dialog, not a global settings editor. Select its paper form, cut, orientation and other settings. Confirm/OK; no print is requested. If unavailable, the old Capture current Windows driver settings button remains available; manually select the exact driver mode while paused, capture and restore the intended Windows default once all profiles are saved. Capture cannot certify cutter behavior.
3. Inspect the captured paper name, nominal dimensions and checksum. Confirm driver mode only when you have selected the intended form and verified media compatibility. Save the profile. Repeat for each preset. Keep a distinct profile for each input type and cutter type. Sync. Cloud publishes only the six public fields; local driver bytes are never sent to the booth.
4. Test one job at a time with the provided synthetic calibration artwork, using existing authorized print requests, then the mixed sequence below. Reopen booth/phone setup to refresh the published profile revisions. Enable physical printing only through the guarded local review. Do not use a PDF or simulated job as proof of physical output.

| Preset ID | Expected driver form | Input artwork | Pieces per sheet cycle |
|---|---|---|---|
| cp9550-photo-4x6 | 10x15 (4x6), normal cut | Any supported JPEG; contain | 1 |
| cp9550-strip-pair-auto | Legacy operator-confirmed dual cut | Finished 1:3 strip | 2 intended |
| cp9550-strip-pair-manual | Normal 4x6, no dual cut | Finished 1:3 strip | 1 sheet, 2 manual strips |
| cp9550-strip-pair-type1 | 5x15x2 Type1 | Finished 1:3 strip | 2 intended |
| cp9550-strip-pair-type2 | 5x15x2 Type2 | Finished 1:3 strip | 2 intended |
| cp9550-sheet-pair-type1 | 5x15x2 Type1 | Finished 2:3 sheet, already paired | 2 intended |
| cp9550-sheet-pair-type2 | 5x15x2 Type2 | Finished 2:3 sheet, already paired | 2 intended |
| cp9550-photo-6x8 | 15x20, matching 6x8 nominal canvas | Any supported JPEG; contain | 1 |
| cp9550-photo-6x85 | 15x21, matching 6x8.5 nominal canvas | Any supported JPEG; contain | 1 |
| cp9550-photo-6x9 | 15x23, matching 6x9 nominal canvas | Any supported JPEG; contain | 1 |

New Type1/2 profiles require the exact named dual form and a full 4x6 logical driver page (nominal tolerance). If Windows reports only a 2x6 logical page, **stop**: the driver may require different pagination semantics, not implemented here. Do not substitute a fabricated size or rename a normal form. Export the observed paper name, dimensions, raw kind, landscape, driver version and a screenshot of its dialog; no guest images, tokens or opaque bytes needed. Larger forms are optional: a 6-inch roll alone is not proof that its ribbon kit supports all lengths. 3.5x5 and 5x7 are not added as dedicated 6-inch-kit presets. Existing generic and test profiles remain available (12 active profiles maximum in current cloud contract).

## Calibration and mixed sequence

Use `calibration/PHOTO_4x6_1200x1800.jpg`, `calibration/STRIP_2x6_SINGLE_600x1800.jpg`, and `calibration/PAIR_4x6_RC3_1200x1800.jpg`. For the precomposed sheet, left and right labels must both survive with their own content. Inspect orientation, sheet size, crop/border, center cut, both strips, and copy count. Record exact paper/ribbon kit, driver version, form and pass/fail for each. These images are test targets only; there is no automatic physical calibration or adjustable cutter offset in this build.

Sequence: 4R x1; Type1 duplicate x1; 4R x1; Type2 precomposed x1; 4R x1; verified dual mode x2. If media supports it, test each larger size separately, then 4R again. Never change global printer settings between these jobs. Stop immediately if the wrong form/cut is used, a printer jams or output is uncertain. Confirm physical output manually; do not automatically resend uncertain jobs. A failed-before-submit job can only be retried through the existing authorized operator flow, not after an ambiguous physical submission. If the preset must be changed, create a new revision and explicitly cancel/reselect affected old jobs.

## Booth integration contract

Existing authenticated LAN/cloud protocol stays unchanged: immutable job fields `id,event_id,device_id,station_id,sha256,bytes,profile_id,profile_revision,copies`. Use the exact published profile ID and revision, never send a printer name or Windows DEVMODE. Copies are sheet cycles (1–5 and grant limit). A duplicate preset accepts ONE finished 1:3 JPEG; a precomposed preset accepts ONE 2:3 JPEG; do not pre-pair an image destined for a duplicate preset. The station validates source shape before native submission. A 2:3 ratio alone cannot prove correct artwork/cut alignment. Normal full-photo jobs use contain, not forced crop. Do not infer print completion from driver submission. Existing Android Beta 4.10 recognizes only the original three CP9550 IDs for its special preview/quantity rules; use the original presets there until a companion update, or use the new formats through a client that implements this contract. The unchanged cloud Staff Desk has its legacy duplicate-prefix check but does not show the new precomposed strip-count/ratio guidance. RC3 local Staff Desk has both. No booth credentials are shared or bypassed. Thermal QR ticket printing remains independent.

## Pending

Native compilation / Windows DEVMODE dialog and restore, physical cutter Type1 vs Type2 behavior and logical page sizes, larger media support, live multi-booth integration, adjustable calibration offsets, universal vendor snapshot editor, full async DPAPI, broader bilingual/accessibility work, guest reload persistence, camera/FTP and Android enhancements. These are not certified by source tests.
