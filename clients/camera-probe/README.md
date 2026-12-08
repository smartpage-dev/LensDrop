# LensDrop Direct Camera - H6.1 Alpha 1 (EXPERIMENTAL)
Independent package `app.lensdrop.cameraprobe`, code 1, Android 10+; no Internet permission, no camera write/delete/remote shutter, no upload/QR/print integration. Photographer APK code 26 remains unchanged. This is a source candidate, not a compiled APK or certified Panasonic adapter.

## Build and test
On the experimental branch, run GitHub Actions **LensDrop Camera Probe - H6.1 Alpha 1** with SDK license acceptance. Download the debug APK artifact only after both assemble and lint pass. Locally use JDK 17, Gradle 8.11.1, Android SDK 35/build-tools 35.0.0; run `gradle --no-daemon :app:assembleDebug :app:lintDebug` from this directory. Debug signing may differ between runs; uninstall ONLY the Probe app if required (export private copies first), never the Photographer app.

## S5IIX first test (non-production test card)
1. Photograph 3 small JPEGs on a spare card; record model, firmware, Android version and cable/OTG arrangement. Close LUMIX Lab/Tether/other camera clients. Use a data cable, and camera battery power where possible.
2. Set USB mode Select on connection. Try PC(Storage) first. Panasonic's manual describes this as a mass-storage export mode, not PTP. Scan USB devices; record VID/PID and interface class. If storage volume appears in Android Files, use the Probe's **Storage-mode test** to choose a JPEG manually. A successful SAF copy only establishes document-provider read access, not a PTP camera session or physical-shutter detection. Use the existing SAF workflow independently if desired.
3. Disconnect safely, then try PC(Tether). Scan, request USB access, inspect. If a standard class-6 still-image interface and Android MTP/PTP session are available, record capabilities, storage count and bounded JPEG list. If unavailable, report the interface and failure; do not send unknown vendor commands. Panasonic only documents LUMIX Tether on supported computers; Android standard PTP is an experiment.
4. Choose a listed JPEG, copy; match original SHA-256 on a PC (PowerShell `Get-FileHash -Algorithm SHA256`). Repeat the same copy; identical bytes reuse the local SHA-addressed file. Export via system picker to a test folder NOT watched by LensDrop. Verify bytes and opening in an image viewer. Copies live in the Probe private storage, not LensDrop's queue. Clear ONLY Probe data after exporting if storage limit reached.
5. Repeat with reconnect, denied permission, low free space, hot phone, both card slots. Copy diagnostic text only; no images or serial numbers in the report. Do not disconnect during transfer except a deliberate test with expendable media; native MTP calls may block until USB returns, and no automatic transfer recovery is claimed.

## Boundaries
Manual single-worker operations; no polling/wakelock/background service, no full JPEG bitmap allocated. At most 4 storages and 200 object metadata requests per inspection; Android's native handle enumeration itself may allocate an array for all handles. Partial-object path uses 256 KiB chunks, and the standard GetObject fallback streams to a private file but native transfer is not interruptible or bounded by Java per chunk. 64 MiB per JPEG, 128 MiB free reserve, 512 MiB private storage budget with headroom. Boundary markers and length do not prove full decodability; compare SHA against source and open exported file. Crashes can leave private .part files; no automatic cleanup/auto-resume or camera-side deletion. Manual reconnect requires scan/permission/reinspection; object handles may change. Probe can finish an explicitly started native operation after leaving screen. No shutter event loop in Alpha 1; only ObjectAdded advertisement is reported. SAF copies may come from another provider, not necessarily USB.

## Official references checked
- S5IIX owner manual, USB mode p.620, mass storage p.731, Tether p.736–739: https://help.na.panasonic.com/wp-content/uploads/2023/06/DCS5M2X_DVQP2992ZA_ENG.pdf
- Android USB host: https://developer.android.com/develop/connectivity/usb/host
- Android MTP/PTP API: https://developer.android.com/reference/android/mtp/MtpDevice
- MtpDeviceInfo and MtpObjectInfo reference: https://developer.android.com/reference/android/mtp/MtpDeviceInfo and https://developer.android.com/reference/android/mtp/MtpObjectInfo

## Target model matrix
S5IIX first; S5II, S9, S1II, S1IIE, S1RII follow only after separate tests. All currently NOT RUN. Alpha 2: supported transport, event monitoring, persistent baseline, recovery/duplicates. Beta: opt-in adapter integration only after evidence. H6.2 wireless feasibility; H6.3 optional live view and control.
