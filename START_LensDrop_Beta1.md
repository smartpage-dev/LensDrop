# LensDrop H6.1 Beta 1 — controlled Android candidate

**Source only. Native APK assembly/lint, installation and field acceptance are not certified by this package.**

- App: `app.lensdrop.transfer` (same Photographer installation identity), version `0.3.0-beta.1-h6.1`, code `27`.
- Locked reference: H6.1 Alpha 2.5.2, SHA-256 `904dbf7a21628f12117bad0972ca34be22e6bf1bfe76d94b2e8a3af699e7d2ad`.
- Branch: **`experimental/lensdrop-beta1`**. `CURRENT_RELEASE.json` remains the original H6 RC2 stable record. `BETA_RELEASE.json` describes this Android candidate.
- Cloud H6 RC2 schema 18, Windows Print Station H6 RC2, standalone Camera Probe and existing Android photo schema 11 / print schema 4 are unchanged. No Hostinger deployment or station installer is needed for this increment.

## 1. Source and GitHub build

1. Back up your existing repository and phone queues/photos; keep the existing APK/signing key and the locked handover. Do not work on `stable/h6-rc2` or replace the frozen Probe project.
2. In GitHub Desktop, create a new branch named `experimental/lensdrop-beta1` from the exact locked source. If you have that exact extracted tree, use the guarded patch's check then apply commands. Otherwise use the full source ZIP as a complete checkout; do not mix older H5/H6 folders. Include hidden `.github` and the current Android source snapshot.
3. Commit the complete change and push this branch. The existing manual `LensDrop Android APK` workflow path remains `.github/workflows/android-debug.yml`. On GitHub Actions, choose that workflow and select **experimental/lensdrop-beta1** in Run workflow. If the workflow is not visible, ensure the original manual workflow exists on your repository default branch; do not merge beta runtime source to main just to expose it.
4. Select **persistent-test** only with the same private test signing key as the installed Photographer build (`LENSDROP_TEST_KEYSTORE_BASE64`); choose temporary-test only on a disposable test phone with no existing queue/data. Accept Android SDK licenses after reading the terms. The workflow verifies source, runs host tests, requires `assembleDebug` and `lintDebug`, and verifies the APK signature.
5. Only after green CI, download `LensDrop-Beta1-APK-...`. Check `BUILD_INFO.json` for code 27, package, commit and APK SHA. If the build fails, send the full `LensDrop-Beta1-logs-...` archive. Do not bypass tests, copy older code, or clear app data.
6. Install on a test device. An in-place update requires the **same signing certificate**, higher version code and a compatible installed build. If signature mismatch occurs, stop. Do not uninstall to make it work. Native upgrade and legacy-data preservation still require physical validation.

## 2. First S9 trial

- Join your test event normally. Existing Watch Folder, SAF and FTPS settings and upload/QR/print queues are unchanged. For the first hardware trial, pause legacy transfer processing and avoid other camera/Files apps to minimize contention.
- Connect one LUMIX DC-S9 in PC(Tether) mode with a suitable USB-C data/OTG cable. Do not shoot yet. The locked PTP gate only allows the observed Panasonic `04da:2382` / DC-S9 profile; no other camera model support is claimed.
- On Photographer **Event > USB Direct · local acquisition (Beta 1)**, tick the explicit enable box. Choose Original only first, then Start and grant Android USB permission. Wait until **ARMED / 可以拍攝**.
- Take five JPEGs with the physical shutter. Observe pending count and local capture names. Stop shooting, press **Stop & Drain**, leave cable connected until completion. Keep the SD originals. Any detach, thermal stop or incomplete drain requires independent SD comparison.
- For the output trial, start a new run with Original + optimized, Event Balanced 2400/Q85 and optional 4R 1800/Q90. Stop & Drain; leave the USB desk foreground so the durable local output worker processes one job at a time. No cloud transfer is performed for USB assets. You may pause automatic output separately. A failed requested derivative never falls back to original. Tap a tile to verify and preview the master or selected derivative. 4R working copy is not a driver-ready crop or physical print.
- The Photographer **Open photo gallery** includes a read-only **Show local USB captures** section; it is separate from Watch Folder tiles and cannot generate QR or print jobs. The USB desk also shows USB thumbnails; active acquisition prioritizes transfer, with only a bounded recent-thumbnail attempt when backlog/heat permits.

## 3. Recovery, export and storage

- Manual Start always opens a fresh session. No historical handles replay. Optional auto reconnect waits up to two minutes only after a detected physical detach, with the same usable USB serial and foreground event scope. Do not shoot during the gap. Wait for new ARMED. Unexpected attached failures require manual physical reconnect.
- After stopping and unplugging, choose **Recover selected SD JPEGs** and independently select copied SD originals (up to 100 per batch). Confirm the destination event. Known hashes are skipped; imported files are explicitly recovery candidates, not guessed historical handle associations. **Recover unregistered local masters** explicitly adopts validated same-scope orphan files. Unobserved capture completeness remains unknown.
- **Export private event USB archive (ZIP)** exports the event/device-scoped registry, masters, committed variants and journals. Check `EXPORT_COMPLETE.txt`, validate `MANIFEST_SHA256.txt`, compare with independently retained SD. Failed exports may leave an incomplete destination; never use that as sole master proof. Keep the archive private.
- Global private USB budget 1/4/8 GiB (4 default, session setting); 128 MiB free-space reserve on intake; conservative 64 MiB JPEG maximum; 3,000 capture records per scope, 128 journals per scope, inherited 512 MiB derivative cap per scope. No automatic eviction, SD write, or master deletion. Export is not deletion. Storage exhaustion or journal cap stops new work; long-term verified archival/rotation is not implemented yet.
- If the app closes mid-run, journal and committed local registry remain. Resume local outputs by reopening the same event/device USB desk. Retry / verify output jobs explicitly. Corrupt committed variant directories are not silently replaced; preserve and inspect evidence. Leaving the desk ends acquisition, and background capture/output is not supported in this increment.
- Event scope is the existing server origin + event ID + device/entity ID. Re-pairing with a different identity does not expose old USB records to the new scope. Export before turnover; explicit previous-scope reassociation is future work.

## 4. Rollback

Disable USB (leave the desk) and use the legacy Photographer controls. The legacy queue schemas and configuration keys are not changed. Retain all app-private USB files and external exports. Source rollback is the untouched stable branch. Android does not normally permit reinstalling code 26 over code 27; if a binary rollback is needed, prepare a controlled higher-code build of the stable source with the same signing key and validate data preservation. Never uninstall or clear storage while data matters.

See `docs/beta1/Implementation_Plan.md`, `docs/beta1/Field_Acceptance.md`, `docs/beta1/Verification_Report.md` and the frozen Probe acceptance checklist. Beta 2 covers explicit/automatic upload admission; Beta 3 covers USB asset integration with guest QR and print. This candidate is not approval to use USB at a paid event.
