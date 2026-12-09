# LensDrop pre-Beta: image acquisition and delivery profiles

Status: approved feature direction from Brian; proposed presets and technical policy for implementation and hardware acceptance. This is a design checkpoint, not an APK or implemented source release.

Baseline: H6.1 Alpha 2.2 Camera Probe. SHA-256 of inspected standalone source archive: `865a41099795afe7a194cbae98ef303aa6ce2f1d64f642a7289c73c44d7f5e56`.

## Purpose
Keep the highest-quality original JPEG (and optional RAW) on the camera SD card. Retrieve eligible JPEGs over USB without changing camera recording settings. Offer independently configurable delivery and print versions while preserving the original acquisition evidence and the existing automatic/manual upload requirement.

## Proposed presets (output copies; not camera recording controls)

| Profile | Maximum long edge | JPEG quality | 3:2 landscape example |
|---|---:|---:|---|
| Original | No resize | No recompression | 6000 x 4000 |
| Web small | 1600 px | 78/100 | 1600 x 1067 |
| 4R output | 1800 px | 90/100 | 1800 x 1200 |
| Event balanced (recommended) | 2400 px | 85/100 | 2400 x 1600 |
| High quality | 3000 px | 90/100 | 3000 x 2000 |
| Custom | 800-6000 px | 60-100 | Preserve aspect ratio |

Preset values are proposed, not user-confirmed exact thresholds. Original is the conservative default in the experimental probe until a smaller profile is explicitly selected. In the future production UI, Event balanced is the suggested delivery preset; Manual select remains the proposed default for new USB intake. Do not change existing sources' defaults automatically.

4R is 4 x 6 inches: at 300 pixels/inch this is 1200 x 1800 px. For non-3:2 images, apply explicit fit/crop at print rendering, not by distorting or silently cropping delivery photos. For printing with crop headroom, a 2400 x 1600 working copy can be preferable; render a separate 4R asset at the station's required resolution. Do not upscale a smaller source by default in the delivery pipeline. A quality number is an encoder setting, not a percentage of original fidelity.

## Independent controls

- Acquisition source: original USB JPEG (verified transfer path). No change to camera capture size/quality or card data. JPEG-only intake retains existing RAW companion skip policy. An experimental camera-side compressed retrieval mode must remain disabled until read-only protocol and device acceptance establish support; do not infer a supported PTP command from LUMIX Lab's UI.
- Delivery profile: original or preset/custom long edge and JPEG quality. Preserve orientation, aspect ratio, convert correctly to sRGB for compatibility where appropriate, do not just relabel ICC, retain required capture provenance in local ledger. Do not copy GPS to delivery by default; keep camera originals untouched. Optional approximate byte target can be developed separately with bounded attempts and explicit outcome; do not claim a hard cap without enforcement.
- Print profile: separate from cloud copy, e.g. 4R high-quality print asset with explicit crop/fit and driver/station-aware resolution. Generate from original or sufficient validated working copy, never from a smaller delivery derivative if original available.
- Original retention: experimental source bytes retained in app-private storage for acceptance. Future production low-storage option can remove local originals only after verified derivative commit and explicit policy/confirmation, while preserving SD card and accounting for queued original/print requests. Default retain, no automatic deletion on limit. Surface original + derivative storage use.
- Upload policy: independent Auto upload all or Manual select. Auto handles new captures only, not unselected backlog. Manual generates/enqueues delivery variants only when selected, with preview/status and explicit event assignment. Switching policy must not publish old photos silently. Cloud receipt != guest publication. Preserve group/single QR and print identities.

## Processing contract

1. Receive and validate original using existing PTP, MPF and SHA-256 policy. Durable atomic original commit precedes derivative creation.
2. Snapshot profile version and event scope for each queued job. Use source hash + profile version + purpose as derivative identity; persist dimensions, encoder quality, actual bytes/hash, status and source hash. Separate original/derived file labels and paths. Do not reuse a reduced file as an original.
3. Decode the primary JPEG with bounded sampled/target-size decode, honor EXIF orientation exactly once, preserve aspect, encode JPEG in single bounded worker, use temp file and validate/atomically commit; avoid repeated recompression. Embedded MPF preview (1620 x 1080 in tested S9 samples) remains display-only unless separately verified for intentional fast-share use. Standard thumbnail is not assumed to be the MPF preview.
4. Prioritize USB event collection and original commit. Defer derivative work on high queue depth, storage pressure or severe thermal status; retry safely after restart. Cloud/print must not block acquisition. No automatic fallback from selected profile to original upload on generation failure.
5. Show original resolution/bytes, delivered resolution/bytes, pending/ready/failed profile status. Provide export original vs optimized copy in Probe. Original evidence export unchanged.

## Camera-side reduced transfer research

Official Panasonic LUMIX Lab documents a Compress JPEG option and USB connection support for DC-S9/DC-L10; this does not establish the command for our custom PC(Tether) direct PTP session. Test advertised operation capabilities and any documented, read-only reduced transfer path in an isolated diagnostic. If supported, compare decoded dimensions, color, EXIF, source association, actual bytes, USB duration and camera/card side effects. Otherwise explicitly label mode as phone-side resize; it reduces upload/storage for delivery copies, not camera-to-phone transfer bytes. Do not change camera picture size or quality to simulate reduced retrieval.

## Desktop feasibility check (executed; not native Android)

Twelve files were selected evenly from the hash-sorted 234-image Alpha 2.2 export. File hashes were checked against names. Pillow decoded primary JPEG, applied EXIF orientation, resized with Lanczos, encoded optimized JPEG and decoded all 48 derivatives. Original average 559,147 B, range 557,568-560,640 B. Embedded indexed preview average 35,179 B. No ICC profile was reported by Pillow for those 12 files. No test images or derivatives distributed.

| Profile | Dimensions | Mean derivative bytes |
|---|---|---:|
| Web small, Q78 | 1600 x 1067 | 10,334 |
| 4R, Q90 | 1800 x 1200 | 12,996 |
| Event balanced, Q85 | 2400 x 1600 | 22,784 |
| High, Q90 | 3000 x 2000 | 35,534 |

Outputs in each profile were almost identical in encoded length. These unusually compressible, similar test images are not representative of event photos and are not valid file-size, Android speed, battery or visual-quality predictions. JPEG encoder behavior varies; even reduced-size output can exceed a highly compressed source. Test detailed outdoor, people/group, noisy high-ISO, portrait, non-3:2, color-managed and larger source files. Actual print checks are needed.

## Updated sequence

- Alpha 2.3: USB reliability hardening (active-backlog stop/drain, reconnect, missed-photo inventory, diagnostics) and image-output profiles as a pre-Beta feature. If necessary split into 2.3 reliability and 2.4 profile release rather than merge unverified changes into production.
- Pre-Beta gate: native Android builds/lint, byte-identical SD comparison of original intake across 3 settings (30 unique originals), reconnect/interruption, 500 shots and at least 2 hours soak, separate derivative and print acceptance. Include fast vs conservative intake, live preview on/off, larger JPEGs, original retention, profile change during backlog, restart/idempotency, disk full/thermal guard, failure without accidental original upload.
- Beta 1: optional USB intake into production Photographer, unified local gallery and profile settings, existing Watch Folder/SAF/FTP untouched.
- Beta 2: Auto upload all / Manual select, durable selected-photo queue and independent cloud delivery profiles, no silent backlog upload or wrong-event delivery.
- Beta 3: guest QR/group/single-photo assignment, galleries, independent ticket/photo print and 4R profile.
- Further USB camera model expansion and optional advanced controls after reliability; wireless remains unscheduled backlog.

## References
- Panasonic LUMIX Lab image import / Compress JPEG: https://av.jpn.support.panasonic.com/support/global/cs/soft/lumix_lab/en/cts/b1.html
- Panasonic S9 PC(Tether): https://eww.pavc.panasonic.co.jp/dscoi/DC-S9/html/DC-S9_DVQP3138_eng/0137.html
- Pixelcake custom export: https://i.pixcakeai.com/guide/32483
- Android target-size decode: https://developer.android.com/reference/android/graphics/ImageDecoder.html

No source files, APK, GitHub repository, Hostinger or Print Station changed in this design checkpoint. Native camera-side resizing is unverified. The exact preset values and low-storage policy are design recommendations requiring acceptance.
