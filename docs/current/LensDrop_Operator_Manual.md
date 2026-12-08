> **H6 RC2 update:** Read [RC2 operator and deployment update](H6_RC2_Operator_Update.md) first. The original manual below remains the functional reference; version-specific historical recovery/deployment instructions are superseded.

# H5.13.2.1 current release notice

Read the [hotfix operator supplement](HOTFIX_Operator_Guide.md) first. The material below is the historical H5.13.2 manual and its version/upgrade/test facts are superseded.

# LensDrop H5.13.2 · Operator & deployment manual

**Engineering pilot / source only.** This is a release-specific supplement to the preserved detailed user guide in `docs/user-guide/LensDrop_Full_User_and_Setup_Guide_v0.2-alpha_r1.html`. Current behavior and deployment instructions here override older H5.12.x status text. It does **not** certify a physical camera, native Android APK, Hostinger live deployment, Bluetooth thermal ticket printer, or Windows photo driver.

## Current release facts

| Item | Value |
|---|---|
| Current stage | **H5.13.2** |
| Source baseline | User-confirmed working **H5.12.3.2**, SHA-256 `6ea9e14d924fb8d3aed9af8f8aa906fe67b85adc9f6709d701e2375a8a388057` |
| Photographer Android app | `app.lensdrop.transfer`, versionCode **23**; native source only |
| Android Photo QueueDb | schema11, unchanged and additive migration history preserved |
| Android PrintQueue | schema **4**; additive `route_locked` column, no destructive reset |
| Hostinger Cloud | SQLite schema **14**, sequential migration from schema11 |
| Cloud tests | **187/187** passed (local process using available native `sharp` test dependency) |
| Windows station tests | **58/58** passed (Node core; no driver output) |
| Camera gateway core tests | **2/2** passed (credential matching + spool retry/isolation; FTP listener hardware not tested) |

## Compatibility and data safety — do first

1. **Stop** Android photo transfer and print workers, and do not wipe app storage or uninstall the working app. Record the installed application ID and signing certificate. Previously working H5.12.3.2 is the starting baseline.
2. **Back up Hostinger private durable data** while the server is stopped: include SQLite database, `-wal`/`-shm` if present, uploads, originals, delivery/thumb assets, event identities, and the applicable environment values (store secrets privately). Verify that the backup can be read; do not create a new data directory for upgrades.
3. Back up the Windows Print Station durable data under `%LOCALAPPDATA%\LuceStudio\LensDropPrintStation`, configuration, printer profiles and the gateway's configured `data_dir`; do not put runtime secrets or photo data in your GitHub repository.
4. **Deploy sequentially**, H5.13 → H5.13.1 → H5.13.2 → H5.14. Upgrade Cloud first and check it starts with the **existing** event IDs and historical photo counts. Then upgrade Android using the **same persistent signing identity**; never downgrade a database to an older client. Print Station and Camera Gateway are separate LAN services.
5. Keep `LENSDROP_INITIALIZE_STORAGE=0` on the existing Hostinger instance. Set `LENSDROP_DATA_DIR` to exactly the same previous persistent private path. Existing `LENSDROP_ADMIN_KEY`, `LENSDROP_STORAGE_ID`, event grants, queue and photo settings must remain unchanged.
6. Before applying a small patch, use `PREVIEW_PATCH.cmd` on **an extracted source copy**. `APPLY_PATCH.cmd` refuses changed/missing prerequisite files, saves overwritten source files to a timestamped backup, and never accesses live Hostinger or Android databases. Full GitHub source is a fallback if the working repo does not match the expected exact predecessor.

## System topology

```text
Camera -- private event LAN --> Windows Camera Gateway -- HTTPS delegated upload token --> Cloud
Camera -- manufacturer's Android transfer application --> Android Watch Folder -- HTTPS --> Cloud
Android paired photographer <--> Event-scoped Cloud (private inbox, photo/group/Single QR authority)
Guest Upload QR --> private review --> Event Album [separate toggle] and/or Slideshow [separate toggle]
Android print queue -- pinned route --> Windows Print Station (LAN) OR Cloud print route
Staff/Admin Lite -- event-scoped role --> pairing | guest moderation | read-only print monitor
```

## Current feature procedures

### H5.13 — Camera FTP/FTPS + Photographer Inbox

A dedicated Windows FTPS gateway signs in with per-camera credentials and uploads privately to the linked photographer and event using a one-time delegated cloud gateway token. Android adds Watch Folder / Camera FTPS / Both and a private Camera Inbox for explicit assignment.

### H5.13.1 — Moderated Guest Photo QR + independent visibility

Guests visit an event-specific upload QR and submit JPEGs to private review. Admin approves for Event Album, Slideshow, both, or rejects. Album, Slideshow and guest-upload acceptance have independent controls.

### H5.13.2 — Scoped Admin Lite + staff desk + print safety

Event-bound staff bearer tokens grant pairing, guest review or read-only print monitoring independently; operators can observe potentially ambiguous physical print results. Android pins print routing once a LAN or cloud job is submitted, preventing automatic cross-route duplicates.

### H5.13 Camera FTP/FTPS setup (available in this release and later)

1. In Cloud Admin, pair the **photographer phone** to the intended event using the existing staff QR and approval. Confirm event and exact photographer identity; do not create a second photographer record solely for the camera.
2. In Camera Admin, create a separate upload-only Camera Gateway token for this identity. A camera username/password is local to the Windows gateway and is **not** the Android pairing credential or Cloud Admin Key. Restrict who can see the one-time token.
3. On a Windows machine on the isolated camera LAN, use `clients/camera-gateway/README.md` and `camera-gateway.example.json` to configure the gateway. Install Node 22 and the pinned `ftp-srv` dependency with `npm install` on that Windows machine. Provide a valid TLS key/certificate, an existing private `data_dir`, LAN bind and passive port ranges. Run `node tools/account.cjs add <camera-user>` from a private terminal with its environment credentials; then start `node server.cjs` and firewall all FTP/FTPS ingress to the camera LAN.
4. Choose **Camera FTPS** or **Both** in LensDrop Android's transfer-method selector. Use **Watch Folder** for cameras that do not support FTPS. For plain FTP-only cameras, an explicit insecure isolated-LAN opt-in is available in the gateway, but *FTP credentials and JPEGs cross that LAN in plaintext*; no public port-forwarding.
5. Make a **fresh** JPEG on the camera, check the Windows gateway's durable `jobs/`, `spool/`, `seen/` folders, Cloud **Camera Inbox**, and the phone's **Photographer Event Inbox**. Only explicitly assign a Single or existing Group QR after verifying the correct event. Source originals remain on the camera and gateway; a photo is **not automatically published**.
6. Rotate/revoke the delegated gateway token if a computer is lost or reconfigured. Existing Android photographer pairing and its QR identity should remain unchanged. Check a failed upload after restart and correct event scope before considering it complete.

### Thermal and local photo watch folder

The working H5.12.3.2 app retains its watch-folder first-folder exclusion and thermal protection. A message `Transfer requested. Paused: phone is too warm. Queue retained.` means the transfer engine has preserved the queued job. Let the phone cool, reduce charging/ambient heat, and resume after the safety gate allows it; **do not clear app data or the queue**. Use Camera FTPS mode to shift camera-network intake to the LAN gateway when appropriate. Watch Folder must still be set to **New photos only**; old files are excluded from the initial baseline.

### H5.13.1 Guest uploads and independent public surfaces (available)

In Cloud Admin, configure a guest-upload link with an expiry and per-link submission limit, then enable and display its guest QR. Guests submit JPEGs (up to 12 MiB) and receive a private review receipt, not a public guest page. Staff review each submission: approve for Album, Slideshow, both, or reject. The Event Album switch independently determines whether the public album route exposes content; the Slideshow switch independently controls projection. Turning the album off must not turn off slideshow or guest uploads. Personal Group/Single delivery remains independent of public album settings. Do not confuse "Upload QR" with guest **delivery** QR.

### H5.13.2 Admin Lite, Desk and printing (available)

Use Cloud Admin to issue a **revocable, event-scoped Staff Access Token**, and select the minimum permission: pairing, guest_review, or print_monitor. On Admin Lite Android, open the Cloud `/admin-lite` route and enter only this staff token (not the full cloud Admin Key). Pair by staff QR and six-digit admin approval; re-pairing should preserve photographer identity and history. At Staff Desk, inspect the read-only Print Integrity panel and reconcile ambiguous physical outcomes **before** any manual reprint. A photo-print request commits to one route: LAN or Cloud. Do not change route to force a retry after a potentially successful physical submission. Thermal QR-ticket transport remains a **separate** one-tap/manual verification path: require a real prepared guest link before printing, do not assume printer acceptance is paper output, and manually inspect cutter/paper and ticket scan.

### H5.14 Unified event operations (planned for next stage, not included)

Not available until H5.14. Use the existing event/print dashboards for now.

## Deployment packages and setup

**Hostinger Node Cloud:** extract `Hostinger_Cloud_Deploy.zip` to the proper Node app source root (not into the private persistent media directory). Node22.13+, 1 instance, `npm install` to obtain `sharp@0.34.1`, `npm run build`, `npm start` with entry `server.js`. Use existing private durable disk; set `LENSDROP_INITIALIZE_STORAGE=0` for upgrades. Cloud schema migrates additively. Do not copy `sample.env` values over live environment variables.

**Windows Camera Gateway:** extract `Windows_Camera_Gateway_Source.zip` on the intended camera-LAN PC, set dedicated private settings/credentials, install dependency using `npm install`, test with known camera before the event. It is a separate Node process and **not** an automatic Windows service or a precompiled installer.

**Windows Print Station:** preserve its local data/driver mapping and existing installed runtime. Source package is provided for cases where staff-desk or station updates are relevant. This source package is not a compiled Windows executable. Use your repository's manual Windows build workflow; test simulate first, then physical printer and media profiles separately. Existing printer profiles and spooler outcomes are not reset by source changes.

**Android Photographer:** use the full GitHub source with hidden `.github/workflows` and dispatch `LensDrop Android APK` manually. Required GitHub runner JDK17, SDK35, AGP8.9.1, Gradle8.11.1. The workflow verifies a **new exact source manifest**, then compiles and lints. A debug APK with a temporary signing key might not be upgradable over the app that holds your working queues. Keep the *same* persistent signing key for an in-place update and install on a spare test phone before touching event phones.

**Admin Lite Android:** H5.13.2 onward requires the matching newly deployed scoped Cloud service. Build through the existing manual Admin Lite workflow. It is a separate application ID and APK; it is not installed by the Photographer APK build.

## Acceptance tests to perform on your actual site

- [ ] Backups restored or verified, original Cloud events/photos/QR links intact after sequential migrations.
- [ ] Original H5.12.3.2 first-folder/new-photos-only logic still excludes old files; watch start/stop and phone thermal pause/resume preserve queues.
- [ ] Android same-app-ID and same-signing-key update preserves staff pairing, per-event QR identities, saved printer settings and pending jobs.
- [ ] Two photographers upload from separate cameras and events; no cross-event inbox photos; LAN connection/FTPS cert/passive ports proven on hardware.
- [ ] Intentional network outage mid-upload survives Windows/phone restart; exact cloud upload receipt reconciles without duplicate public photos.
- [ ] Guest upload rejects oversized/wrong-format input and only exposes explicitly moderated photos on the intended public surface.
- [ ] Album disabled and slideshow enabled; then slideshow disabled and album enabled; personal QR still behaves independently.
- [ ] Admin Lite staff token cannot access Admin Key endpoints or another event; revocation ends access without resetting pairing.
- [ ] Photo print at both LAN/cloud routes, simulated ambiguous response, controlled manual reconciliation, correct 4×6/2×6 profile and actual cutter output.
- [ ] QR-ticket printed with verified immutable guest URL; scan on guest phone; transport disconnect/retry safely reviewed without blind duplicates.
- [ ] H5.14 diagnostics redaction, stale-photographer monitoring, and operator checkpoints under multi-photographer event load.

## Known limits

No native Android APK was built or installed in this environment; no camera FTP/FTPS server was exercised with a real camera; no Hostinger live credentials/deployment were accessed; no Windows executable compiled; no photo/thermal ticket printer, duplex cutter or Bluetooth hardware was tested. The cloud/station automated suites do not establish live interoperability. Keep H5.12.3.2 backups for rollback; **database schema upgrades do not support a blind application-only rollback**. This is a controlled engineering release requiring your field acceptance.
