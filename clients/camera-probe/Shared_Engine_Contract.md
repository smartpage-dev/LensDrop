# Luce Camera Intake & Image Output Engine — design freeze candidate v1

Status: reference implementation from LensDrop H6.1 Alpha 2.5.2 (final recovery candidate), acceptance pending. Not a published Android library, prebuilt SDK or universally compatible camera driver. Adopt by adapter, not by merging booth apps.

## Shared boundaries

| Layer | Contract | Ownership |
|---|---|---|
| Source adapter | Stable capture identity, byte stream, expected size/metadata, source retention evidence, cancellation | USB PTP (S9 proven baseline), folder, SAF, booth camera capture; each app/model validated separately |
| Intake | Complete local staged master, structural/decode validation, SHA-256, durable commit; no camera writes | Shared concept; current JPEG/MPF validator and Android decoder reference |
| Capture record | Immutable capture ID, source hash, byte size, orientation, geometry, event/module binding held by caller | Production adapter must create independent UUID; Alpha uses source SHA for storage identity |
| Output job | Snapshot policy version, delivery and optional print profile, source identity; durable queue and retry | `AutoOutputQueue`, `OutputProfile`, `OutputStore` |
| Encoder | Decode from master, normalize orientation, preserve aspect, no upscale, requested sRGB, bounded JPEG encodes; verify dimensions/hash | `OutputStore.Encoder`, Android `AndroidOutputEncoder`; Windows adapter not supplied |
| Retention | ORIGINAL, BOTH, OPTIMIZED; verify all needed variants, durable sync and independent source retention before local source cleanup | Alpha SD-picker proof; booth-generated sole master must never be removed without separate verified archive |
| Delivery | Optional auto-new or explicit manual selection, event-pinned durable queue; no automatic upload of old or unselected images | Individual app or Luce SDK; not included in Alpha |
| Print | Independently choose print variant; explicit paper fit/crop, driver and print authority | Local ticket/print engine or shared Print Station; no cloud dependency for standalone booth |

## State and failure rules

`MASTER_COMMITTED -> JOB_RECORDED -> DERIVATIVE_PENDING -> READY_BOTH / READY_SD_CONFIRM -> OPTIMIZED_ONLY` (only verified independent proof + durable outputs). A failed encode, target-size miss, interrupted USB session, low space or thermal pause must be observable; failure never changes requested profile to original, never grants upload/guest rights. Approximate target miss is recorded, not a strict cap. An interrupted registration may leave a valid unregistered master; keep it and reconcile manually. `SOURCE_MISSING` or invalid release evidence is a fault; do not infer success. Profile changes apply only to new jobs; user-created derivative copies have no authority to delete sources.

Actual source hash identifies exact bytes; output SHA verifies each derivative, **not guest/capture identity**. Distinct source hashes may produce identical output hashes (actual 2.4 field example). Two real captures may even have identical source bytes; production must give each capture a distinct ID and can share underlying bytes by reference-counting. Current Probe's source-keyed queue is not a complete production asset database.

## Integration rules

- One exclusive USB/PTP worker per camera. The S9 C108 and MPF policy are model-specific until verified. Never overlap USB bulk commands, replay stale handles, change camera settings or delete SD objects. For other sources use their own safe event/stream interfaces, not S9 hardcoding.
- One bounded encoder lane, resource gating, persistent jobs, immutable output variants, separate gallery read path. Native calls may not be instantly cancellable. Production needs measured contention, service lifecycle, per-event quotas, backup/eviction and recovery. Alpha 2.5 larger than 3000 px runs through offline retry only.
- Keep master archive independent of derivative storage. USB originals on SD must be independently confirmed; when the source is a booth-generated image, retain the sole high-quality master (or transfer to independently verified durable archive first). For a composited 4R/strip/AI result, treat that rendered master as a new asset and apply output policy separately.
- Never alter app-specific session/group/guest assignment, event branding or approval. Acquisition and output produce local assets; upload/QR/print are separate consumers. Thermal QR ticket capability remains independent of cloud and full-quality printing.
- Proposed common defaults: ORIGINAL safe alpha default, Event Balanced 2400/Q85 optional delivery, 4R 1800/Q90 optional working print, Web Small 1600/Q78, High 3000/Q90; custom long edge and JPEG quality. A 4R working copy is not a fixed crop/driver-ready spool. The app chooses defaults by use case.
- Release gate: source manifest, reproducible host tests, Android assembly/lint, hardware/soak/recovery, representative visual/print tests, independent audit. Freeze a numbered contract/source after acceptance; subsequent fixes increment revision. Each booth app remains in its own project/repository and integrates after independent acceptance.

## Reference package usage

The shared handoff contains the complete standalone Android reference project, host contract test suite and this specification, not a binary library. The Java core has no cloud/guest APIs. It still uses the experimental package name and file conventions; use an explicit adapter to app-owned directories and identity records. `AutoOutputQueue(File jobs, File originals, File derivatives, DirectorySync sync)` permits explicit roots; `DirectorySync` is injectable. Android directory fsync adapter uses `android.system.Os`. Source and output validation are intentionally strict; additional source formats require a separately reviewed validator/encoder. Production implementations must protect output variants from garbage collection while pending upload/print or the only retained local copy.

## Outstanding capture recovery extension
Historical run+handle is evidence only, not a portable camera object ID. `RecoveryLedger` records independently selected SD originals or fresh current-inventory candidates by exact SHA and size in a separate durable ledger. Operator-confirmed association is distinct from cryptographic proof; unresolved and never-observed captures remain visible. No silent upload, deletion or stale replay. Recovered originals are retained in the standalone reference. Production requires event-pinned recovery, auditable correction and independent completeness checks. See `LensDrop_Beta_Transition.md`.
