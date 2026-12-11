# LensDrop H6.1 Beta 4 - USB thermal profiles and direct guest navigation

Engineering source candidate: `0.3.0-beta.4-h6.1` / Android versionCode **33**. Parent: exact Beta 3 full source (verified against its published SHA-256 manifest). The last phone diagnostic supplied by the owner was Beta 2.1.2/code 31 on API 33; it is not Beta 3/4 device acceptance evidence. The frozen Alpha 2.5.2 Camera Probe, H6 RC2 cloud and Windows Print Station are unchanged. No APK is included.

## Build and installation
1. Back up the existing repository and phone data; use the same signing key/application ID (`app.lensdrop.transfer`). Do not uninstall, clear data or downgrade to work around signing.
2. Create branch `experimental/lensdrop-beta4` from your current experimental branch. Extract the **full** Beta 4 ZIP at repository root including `.github`, replacing matching files; use the guarded patch only if your repository contains the exact Beta 3 source. Full source is recommended when upgrading from Beta 2.1.2 or a mixed branch.
3. Review changes, commit and push. GitHub Actions > **LensDrop Android APK** > Run workflow on the exact Beta 4 branch. Use the existing persistent test signing configuration. Run all mandatory tests, compile, lint and signature checks. Download `LensDrop-Beta4-APK-*` after success.
4. Install as an update. No cloud or station redeployment or queue-schema migration is required for the retained H6 RC2 environment. Check the version in the Photographer header.

## Where to find USB Group and Single QR
The new **Event > USB Direct / USB 直連** card has three separate actions before the legacy transfer/gallery cards:
- **USB Direct · Photos & uploads**: camera acquisition, image preparation, selection and uploads. No Watch Folder is required for USB.
- **USB Group QR · 3-column gallery**: a scrollable multi-row group gallery. Create or choose a group, add explicitly selected verified USB photos, open individual photo previews and use group QR, single QR, QR ticket and photo print actions where eligible.
- **USB Single Photo QR**: one enlarged photo with previous/next, individual QR, ticket and print actions.

Inside **USB Direct · Photos & uploads**, the two distinct Group QR and Single QR buttons appear above the scrollable photo gallery. They are enabled when the camera/session and local acquisition lane are idle. Finish the camera and wait for intended uploads to show verified receipts before opening guest delivery. USB uploads/preparation remain foreground-only, so they may defer when you leave the desk. The guest pages have an always-visible **USB Direct · Shoot / Upload** return shortcut; it reuses the existing desk where possible. The retained Watch Folder guest workflows are in their own card.

Guest links still require verified cloud uploads; creating and assigning groups requires online cloud access. Guest delivery uses the existing cloud permissions, receipt verification, explicit assignment, history and printing paths. No automatic assignment by capture time. The active legacy receiving group is not changed. Group photo actions require an exact verified local match for local printing or Single QR; cloud-only previews remain subject to Beta 3 limits. Neither the Group nor Single shortcut starts a live camera session in parallel; simultaneous shooting and guest delivery, unified receiving groups and offline assignment are not implemented in this increment.

## USB thermal settings
Open **USB Direct > Settings > USB thermal**. A saved USB-specific profile is independent of the existing Watch Folder thermal configuration in Setup.

| USB profile | Moderate / warm phone behavior |
| --- | --- |
| Extra limits off (default for installations/upgrades with no USB-specific preference) | No extra warm-status media pause or pacing; existing camera priority and resource constraints still apply. |
| Adaptive | Media work is paced by at least a 1-second gap between completed jobs while warm; automatic thumbnail decoding is suppressed; routine gallery poll refresh is reduced to roughly 6 seconds. |
| Conservative | Image preparation, upload and local worker tasks pause while warm; automatic thumbnails are suppressed and routine gallery refresh is reduced. Camera can still acquire if the hard gate is clear. |

Warm means Android Moderate or battery reading >=40 C (below the hard limit). All modes keep the hard stop for Android Severe or higher, battery >=43 C, both thermal readings unavailable, and unplugged battery <=15%. Android's own thermal protection is never changed. The app does not bypass the hardware limits. This means a Severe status at a seemingly moderate battery temperature still blocks USB acquisition/media until the device cools. Adaptive/Conservative remain available if heat becomes a concern. The default is an explicit choice to remove early USB throttling, not a guarantee of thermal suitability.

The camera Start control is disabled during a hard pause, with the reason visible; actual start/permission/reconnect paths recheck the same gate. If the camera has been interrupted, stop shooting, keep SD originals, cool the phone, compare the card and manually restart. Enabled USB uploads can resume when safe while the desk remains foregrounded; the camera is never automatically restarted solely due to cooling. Existing durable upload intents and masters are retained. Memory, storage, USB identity, queue, cancellation and camera-first scheduling constraints are not removed.

## Test checklist
- API 33 and API 36: verify both USB QR shortcuts and the distinct layouts; do not confuse with legacy Group/Single.
- Check the new default and switch profiles; reopen the desk and verify the selection persists. Do not intentionally heat a phone. If Moderate occurs naturally, confirm uploads can proceed in Extra limits off and are paced/paused in the other profiles. At Severe stop shooting, confirm the reason/disabled Start, queue retained and no repeated acquisition start. Resume after cooling; verify receipt without reselecting.
- Shoot five JPEGs, upload three, finish camera and create Group A with exactly three verified members. Scan group QR, enlarge a thumbnail, create a single QR, scan and verify single membership; reopen original Group A via history. Simulate and physically verify ticket and photo printing before use.
- Test upgrade preservation, reconnect, offline/retry, full JPEG burst, SD-card completeness and retained Watch Folder/FTP and print workflows. Prior Beta 3 native/guest acceptance is not established by the supplied code31 report.
- Export Support > **Export diagnostics (USB + transfer)** as `LensDrop-diagnostics-Beta4.json`. New fields: `usb_thermal_profile`, profile/reason legends, `THERMAL_PROFILE`, `RESOURCE_GATE`, `CAMERA_START_BLOCKED`, `CAMERA_RESOURCE_STOP` and reason-coded `RESOURCE_PAUSE`. Fixed numeric codes only; no guest links, photos, filenames, credentials or raw thermal error strings. Existing diagnostics remain bounded and manual.

## Release limits
Focused Beta 4 increment: optional thermal throttling, clear USB entry points and thermal status diagnostics, not a complete professional workspace overhaul. No native SDK build/lint, physical API33 thermal recovery, real cloud guest delivery or printer acceptance has been run here. Four existing legacy test scripts timed out locally; run all GitHub gates, do not disable them. See `docs/beta4/Verification_Report.md`.
