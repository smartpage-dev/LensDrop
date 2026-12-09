# Alpha 2.4 — combined Alpha 2.3 USB reliability and Alpha 2.4 Image Output Engine

Baseline H6.1 Alpha 2.2 exact full source, SHA-256 checked. Same experimental branch and Android package `app.lensdrop.cameraprobe`, version code 9, version name `0.1.0-alpha.2.4-h6.1`. No stable production migration. All 967 RC2 files are unchanged.

### Implemented
- Stop & Drain quiet interval 2 / 5 / 10 s, default 5; journal records pendingAtStop when worker observes Stop, not exact UI tap. Existing 5-minute cap remains between transactions. Explicit emergency abort confirmation retains gap evidence. Stop-before-arm recorded separately.
- Opt-in reconnect: cancel outstanding auto-reconnect permission wait and recheck exact unique camera selection before opening. No stale handle replay; still manual SD reconciliation for unseen gaps. Reconnect field behavior unverified.
- Read-only logical recovery inventory snapshot TSV; export separately after disconnect. Bounded candidate listing only, no completeness claim and no automatic import.
- Defer optional live-preview decode for observed backlog >4; newest placeholder may refresh when acquisition ends. Original USB bulk transport, PTP command allowlist and MPF validation remain unchanged.
- New offline Image Output Desk: Original, Web Small, 4R, Event Balanced, High Quality, Custom; independent delivery/print profiles, target KiB optional (up to four encodes), no upscale, aspect preservation, source-linked output manifest and separate derivative store, explicit selection, generation, cancel/retry/idempotent reuse, ZIP export, explicit derivative-only deletion. Camera and phone originals are retained. Original preset does not re-encode or store a second private copy. Derivative processing requires closing session and unplugging USB.
- Output archive hash/source-association audit utility, optional desktop decode with Pillow. No cloud, actual print, automatic during-capture conversion, background deferred processing, low-storage deletion or verified camera-side compressed retrieval.

### Deferred or unverified
Native Android assembly/lint, encoder output correctness (orientation/color/render quality), USB reconnect/drain with real active queue, complete storage enumeration, physical-count/SD-original equivalence, actual 4R print quality, extended resource/500-shot/2h soak and independent review. Original mode may retain GPS/EXIF; derivative mode does not copy it. Exact presets are proposed defaults; output size is approximate and may exceed source. A print working copy is not printer-ready cropping or print job. Wireless remains backlog.
