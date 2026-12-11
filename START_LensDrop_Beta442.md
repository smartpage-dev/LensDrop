# LensDrop Beta 4.4.2 - burst local preview repair

Version `0.3.0-beta.4.4.2-h6.1` / code 41. Same app ID, signing key and branch `experimental/lensdrop-beta4`. Upgrade from Beta 4.4.1. No cloud, Windows station, frozen Camera Probe or database changes.

## Why
Beta 4.4.1 skips gallery refresh with more than one camera object pending, and defers local thumbnail decoding until the camera queue is empty and no saved-media job holds the media owner. Long bursts and continuous background uploads can therefore delay previews. This is confirmed in the exact source, not a measurement from the reported device. Supplied logs are build verification, not current device diagnostics.

## Change
Refresh local records during bursts on a coalesced save callback (1 s minimum while cool) and normal polling (2 s, 6 s under warm thumbnail policy). Show cached thumbnails even while new decoding is deferred. One local decoder, at most three pending gallery jobs, 250 ms refill, 3 s bounded retry. Local JPEG only, no cloud receipt required. Existing selected thermal profile, 32 MiB Java heap headroom and system low-memory guard apply. Larger optional previews retain the old camera/media idle guard. Automatic and manual upload admission, queue ownership and guest assignment unchanged. New diagnostic trace LOCAL_PREVIEW_READY is capture age at visible decode (not a first-display guarantee or a pure decoding duration); LOCAL_PREVIEW_FAILED records failure, both record observed camera pending count. No raw identifiers or guest links.

## Build and test
Use full source or guarded patch from exact Beta 4.4.1. Commit/push to existing branch, run LensDrop Android APK, use same signing identity. Artifact `LensDrop-Beta442-APK-*`. Do not uninstall or clear data. No bundled APK.

In a test event, shoot 20-30 JPEGs in USB Group mode. Observe tiles while camera pending and uploads remain. Compare count to SD originals. Repeat Single QR (latest/hold/previous) and standalone USB Direct; pause uploads or disconnect internet and ensure validated local photos still appear. Reconnect and verify retained QR/group and receipts. Check thermal warnings and memory; a safety pause or missing JPEG can still delay a thumbnail. Open queue/gallery or minimize after Finish and verify admitted jobs continue under Android service limits. Export `LensDrop-diagnostics-Beta442.json`. Compare camera and preview trace, then inspect actual upload and guest delivery results. Native compile, lint, phone rendering, burst throughput and physical acceptance remain mandatory.
