# LensDrop H5.13.1.1 | Operator hotfix guide

**Source-tested engineering update.** Current cloud `0.2.0-alpha.13.1-hostinger.5.13.1.1` (schema 13), photographer Android `0.2.0-alpha.11-h5.13.1.1` (versionCode 25). No new database migration versus H5.13.1; existing additive migrations remain. The Android package ID is unchanged (`app.lensdrop.transfer`). Actual native APK build and phone tests are pending.

## 1. Update safely

For the user currently running H5.13.1, install **H5.13.1.1** first. Later use H5.13.2.1 then H5.14.1. Do not install the original H5.13.2/H5.14 Android APKs after this update: their version codes 23/24 are lower and they omit these fixes. If your GitHub source is still H5.12.3.2, use the full source, not the small patch. Patch is only for its named predecessor. Do not run the historical H5.12.2 source-sync workflow.

1. Stop photography, Android uploads/printing and Windows jobs; take a verified stopped-server backup of the existing private Hostinger database plus media and configuration. Keep the private persistent data path and environment variables. `LENSDROP_INITIALIZE_STORAGE=0`. Preserve `LENSDROP_ADMIN_KEY`, `LENSDROP_STORAGE_ID`, and existing pairing credentials.
2. Redeploy only the new Hostinger Cloud ZIP to the existing Node app. Node 22.13+ in 22.x, ZIP root, entry `server.js`, `npm run build`, `npm start`, single instance, same private data dir outside app tree/public_html/hbuilds. Check `/health`, existing events and links. Hard-refresh Admin (`Ctrl+F5`). Do not restore the old database unless performing a deliberate full rollback with a stopped server.
3. GitHub Desktop: preserve `.git` and existing private secrets/settings, update with complete source or exact-base patch. Commit, push, run **LensDrop Android APK** manually and accept SDK licenses. Use **the same existing signing identity** (persistent-test only if that is what you used previously). Do not uninstall or clear storage. If Android rejects the signing key, stop; do not uninstall as a workaround. Check existing pairing, queue and QR history after in-place installation.
4. Windows Print Station is optional for this fix. The separate source includes photographer filter and desk feedback; native print engine/version unchanged. Preserve station configuration and print ledger. Reuse previous gateway and Admin Lite packages unless deploying a new feature stage.

## 2. Guest Upload QR

Admin → select the event → **03 Photos & guests** → Guest Photo Upload QR. Wait for selected-event name and successful load. Save/rotate/approve controls are disabled while loading, and temporary failures can be retried with Refresh moderation. Existing upload links are not rotated automatically.

Enable guest upload, choose lifetime and quota, click **Save guest upload link**. The address is generated and read-only. Open guest upload, Copy link, Download QR PNG or Large QR. Remaining submissions and expiry are displayed. Rotate only if intentionally invalidating the old link. Guest photos remain private pending moderation; use Enlarge photo, then approve Album, Slideshow, both, or reject. Global Album and Slideshow visibility remain independent. Private personal delivery is not changed by guest-upload settings.

## 3. Existing personal QR ticket reprint

In cloud Admin → **03 Photos & guests → Photographs**, or **04 Staff printing → Staff Photo Desk**, choose a photo and click **Re-print QR ticket**. In the Staff Photo Desk, use the photographer dropdown (All photographers / sources by default); filtering is done server-side before pagination. Status filter and photographer filter can be combined. Group lookup temporarily disables the photographer filter; return to All event photos to use it again.

The ticket dialog shows existing released, active Single/Group destinations for that photo. Choose the intended destination if both exist; confirm the label and short REF; click Print one QR ticket. The app revalidates the existing link before opening the browser print dialog. Select your QR-ticket printer, correct paper width and one copy; disable headers/footers if applicable. Confirm physical output manually. This is **manual browser printing**, not a Bluetooth/RAW station command; it never creates a new delivery, changes group membership, grants printing entitlement, or creates a photo print job. A hidden/test photo, revoked/unreleased link, or unassigned photo will not produce a valid reprint. For unassigned photos use existing assignment/release workflows first. The Windows local desk has photographer filtering, not this Admin-key browser QR reprint action.

## 4. Android: LUMIX Lab and Pixelcake watch folders

The original watcher queries primary shared MediaStore JPEG records in the exact saved folder. Native camera usually indexes automatically; third-party exports may not be registered or may be stored in a different path. The actual cause on your phone must be confirmed. This hotfix adds explicit **direct folder access (SAF)** for primary internal shared storage. It does not request broad file access or write access.

1. In Android Files, make a test JPEG in the vendor app, then confirm its actual path. Use full photo access in Android permission settings. Do not assume app-private or cloud-only files are local.
2. LensDrop → Setup → Photo source. Select **Phone watch folder** or **Both phone folder + Camera FTPS**. **Stop ALL transfers** and wait until no transfer checkpoint is busy. Keep the existing event and pairing.
3. Choose photo folder. If not listed, Advanced → Edit folder path manually; enter `DCIM/LUMIXLab/` or `Pictures/像素蛋糕/` (exact spelling, trailing slash). Save the first folder; for a different existing folder use **Switch to selected folder (preserve old queue)**. Do not start transfers yet.
4. Click **Grant direct folder access (LUMIX Lab / Pixelcake)**. Read the confirmation, then Choose folder. Android folder picker → Internal storage → exact selected folder → Use this folder → Allow. It must match the saved relative path exactly. A new direct access baseline excludes JPEGs already in the folder; pending discoveries must settle before changing method. Restoring the same grant retains its baseline. Old queued jobs and QR history remain. Automatic group assignment turns off when the access method changes.
5. Check `Watch access: Direct folder (SAF)` and `baseline ready`. Start/resume. Only now shoot/export a NEW JPEG with a unique name in the chosen folder. Do not overwrite the baseline test file. Normal direct polling is roughly every 5 seconds (slower under thermal protection), then the existing stability check applies. Check matched JPEG count, last scan, candidates and queue, and verify the photo reaches the correct event. Depending on Archive All and assignment mode, select a candidate and confirm guest destination manually; detection does not automatically mean publication. Direct mode preserves the existing recovery-gap rules for automatic assignment.
6. Force-close and reopen/restart the phone; check saved folder grant, resume, export another unique JPEG and check no old photos duplicate. If permission is lost, stop and re-grant the same exact folder. Do not reset database. On error or zero matched JPEGs, verify exact path, actual file extension, saved-to-device status, full photo access and Android folder permission. If queue is retained but thermal protection pauses, let phone cool or adjust the existing explicit setting with care.

**Limits:** direct mode only handles immediate `.jpg`/`.jpeg` files (case-insensitive), not subfolders, HEIC/PNG, SD card, app-private folders, cloud-only images or missing size/modified metadata. Existing filename overwrites are intentionally not treated as new uploads. Returning to a different MediaStore folder uses the normal safe folder switch; there is no automatic provider fallback or reset of the same-folder baseline. Existing changed-source Recovery tool is MediaStore-only; direct-source recovery is not expanded here. For DCIM/Camera, leave the working MediaStore route unchanged. Never delete photos or clear app data to diagnose.

## 5. Acceptance checklist

- Existing events, historical photos, Single/Group QR links, staff permissions, pairing, printer settings intact.
- Guest QR panel opens, save link works, copy/open/PNG/full screen work, one submitted photo appears privately and moderation respects independent audience settings.
- Photographs and Staff Photo Desk reprint the exact same guest URL when scanned; one paper ticket, no photo-print job created. Photographer filter shows only that photographer, including older pages.
- DCIM/Camera still works. Separately run steps 1–6 for DCIM/LUMIXLab and Pictures/像素蛋糕. Verify the photo preview/assignment path, offline retention, reconnect, restart, distinct new file, and no duplicate prior photos.
- Do not promote to production/next release if any check fails. Record exact path, Android model/version, access method and the status message; keep old data intact.

The existing full operator guide and historical release reports are retained in the full source. This supplement overrides older version numbers and deployment order. Prior source-only limits remain.
