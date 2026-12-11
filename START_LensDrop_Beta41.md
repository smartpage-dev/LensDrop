# LensDrop H6.1 Beta 4.1 — Single / Group USB Direct workflow

Engineering source candidate: **0.3.0-beta.4.1-h6.1 / code 34**. Parent: Beta 4 full source (source gate passed, ZIP SHA256 `90756c5eb85b8fd83118996723a39f305e9981647fdc9a3e6634dc3d61e4eebf`). Retain the same application ID `app.lensdrop.transfer`, signing key and phone data. Cloud H6 RC2/schema18, Windows Print Station, Watch Folder/FTP and frozen Camera Probe stay unchanged. This is a source update, not a compiled or field-accepted APK.

## Upgrade

Stay on `experimental/lensdrop-beta4`. Back up the repository and phone data. Extract the full source ZIP at the repo root (including .github), replacing matching files, or apply the guarded patch only against exact Beta 4. Commit/push and launch a **new** LensDrop Android APK workflow (not rerun old commit). Download `LensDrop-Beta41-APK-*` only after mandatory source, unit, compile, lint and signature gates pass. Install over Beta 4 with the same signing key. Do not uninstall or clear data. No Hostinger/Station redeploy or existing queue schema migration.

## USB Single Photo QR

1. Event > USB Direct > **USB Single Photo QR**. Do not open the advanced Photos & uploads desk first.
2. Tap **Start USB Direct** in the fixed controls. Confirm experimental mode and Android USB permission if requested. Connect supported DC-S9 in PC(Tether) mode. Wait for Ready.
3. Shoot. The newest local photo appears. Previous / Latest / Hold switches the displayed capture without switching the USB session. Manual mode: tap **Upload & QR**, confirm the selected photo. This commits the upload intent, enables/resumes dispatch and pins the Single request. Wait for verified upload and private guest-link receipt; QR appears above the photo. Uploads can wait for the next safe camera quiet period.
4. Optional: Settings > Upload mode > Auto new & resume. Future USB captures in Single mode receive automatic upload and Single QR requests. Prior local/recovered photos are not silently uploaded. If previously configured Auto is intentionally paused, resume it from Settings.
5. Show QR or scan the inline QR; **Print QR** opens the same-host ticket confirmation for that exact link. Configure the paired printer and grant Nearby devices permissions in Support before starting the camera. One explicit ticket; paper result remains unconfirmed until physically checked. No automatic resend. Holding a Single QR keeps its identity while more captures arrive.
6. Keep shooting without Finish. Finish only when ending acquisition. Full-quality photo printing uses the existing PrintActivity and still requires the camera to be idle; tap the photo to enlarge and access this action. QR tickets do not require that activity switch.

## USB Group QR

1. Event > USB Direct > **USB Group QR**. Tap New group to create/retry an online group, then Start USB Direct. Group creation can also occur during a quiet camera session.
2. Shoot. Three-column grid shows the current group's pinned captures plus unassigned event captures, clearly distinguished. The current-group summary counts linked vs selected. Check the intended thumbnails, then **Add & upload**, confirm the named group. It durably pins each selected local capture to this guest before admitting its upload. Already uploaded captures can be selected and linked without reupload. A failed/pending link retains its target. Recovered and historical unassigned captures can only be assigned explicitly.
3. Once cloud receipts exist the same worker links the captures to the pinned group. Show Group QR or Print QR from the same screen. Tap thumbnails to enlarge and access the correct group QR, group ticket, Single QR / ticket or (when idle) full-quality photo print. Pending members are not yet guaranteed available on the guest page; Admin release rules remain active.
4. New group requests keep older pending targets unchanged. Use History > View photos or Show QR for a previous cached group without changing the active receiving group. Current returns to current group. Prior Beta3 cloud-only groups without local capture pins may have no local history thumbnails; use the advanced existing cloud guest history when camera is idle. New group creation/assignment require internet; no early/offline guest QR for unverified USB photos in this release.
5. Continue shooting. Do not assume delayed camera events belong to a new guest: explicit selection, not arrival order, determines assignment. Automatic receiving-group attribution is deliberately not yet implemented; this is same-screen integration, not full legacy Watch Folder early-QR parity.

## Upload status and thermal

Normal **Upload now / Add & upload / Upload & QR** enables dispatch automatically; no ambiguous Queue only option. The separate Pause uploads button is intentional: when button says Pause uploads the uploader is currently enabled. Resume uploads reenables the saved queue. When paused by operator, waiting for camera/quiet period, waiting for output, network retry or thermal gate, the status distinguishes these reasons. Existing resource gates remain: optional USB extra limits off by default; Severe Android status, battery >=43C, both readings unavailable, or unplugged <=15% battery block USB work. Moderate alone no longer blocks under default profile. The camera-first policy is retained; large bursts can delay all media and guest work. If Android reports Severe, cool the device and reconcile SD originals before manual camera restart.

## Acceptance

- Build and lint via GitHub first. Start both modes directly from Event and ensure only one USB owner. Take multiple shots; single QR after verified receipt, hold it and shoot again. Manual upload while armed; verify exact photo in guest browser. Test Auto mode and intentional pause/resume.
- Group A: select three captures and tap Add & upload. While pending, create Group B after confirmation; verify no redirection, no silent assignment, correct history link. Test tap-to-enlarge, Group and Single QR, and real paper ticket scan while camera remains connected. Verify no automatic resend and proper unknown outcome on disconnect.
- Test offline/restart, idempotent upload and assignment, previous group history, event switch/permission/thermal stops, full-resolution burst, SD completeness, legacy Watch Folder/FTP/printing. Keep SD originals.
- Export Support > Export diagnostics (USB + transfer): `LensDrop-diagnostics-Beta41.json`. Existing USB trace and ticket counts retained; adds live pending delivery intent count and group creation pending, no guest paths or capture identifiers. Export while session ended, because the acquisition engine is foreground-only.

## Limitations

No native SDK build/lint or physical S9/Bluetooth/Hostinger test here. Same-screen guest actions are foreground-only; leaving the activity still interrupts USB; no background service. Cached guest links may have changed since verification. Single links require verified cloud uploads; no early offline Single QR. Group assignment uses explicit selections (not automatic active-group attribution). Physical photo printing and printer setup still use existing separate activities when acquisition is idle. New local guest intents are additive, no downgrade recommended. The new user-provided GitHub ZIP and loose report files were not mountable in this environment; the exact upload-pause cause is unverified. Source inspection establishes the plausible queue-only, operator, camera and resource gates; this update clarifies these states instead of removing safeguards.
