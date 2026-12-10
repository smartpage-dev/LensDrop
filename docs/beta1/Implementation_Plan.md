# H6.1 Beta 1 — source assessment and implementation disposition

## Locked basis

The supplied full source contains the H6 RC2 cloud/station and existing Photographer code 26, with a separate Camera Probe code 12. The owner locked Alpha 2.5.2 source and design, not hardware acceptance. The handover full archive hash was verified prior to editing. Historical stable release/snapshot and Probe records remain intact.

## Actual retained code assessment

| Path | Assessment / integration decision |
|---|---|
| `Config`, `TransferMethod`, `MainActivity`, `EventService`, `UploadEngine` | Existing scope is origin + event + device; legacy source methods and upload defaults remain unchanged. USB has a distinct opt-in entry, no watcher discovery of private USB data. |
| `QueueDb`, `WatchLedger`, `GalleryLedger` | Existing photo schema 11, URI/size/mtime identity and delivery relationships are not appropriate for independent USB captures. Leave all SQL and migrations unchanged; use additive versioned private filesystem registry. |
| `GalleryActivity` | Add read-only USB source section and desk entry; existing legacy grid, star/hide, delivery/print actions preserved. |
| `DeliveryActivity`, `SingleDeliveryActivity`, `PrintEngine`, `TicketActivity`, `PrintQueue` | Unchanged. USB captures not admitted to any of these consumers in Beta 1. |
| `clients/camera-probe` | Frozen, byte-identical. Twenty-four engine/reference classes copied with namespace-only transformation. New Beta registry and policy are not the standalone hash-keyed `AutoOutputQueue`. No releaseOriginal invocation or cleanup authority. |
| Cloud/station | All source files retained; no new endpoints or schema. No deployment. |

## Controlled increment

1. `transfer.usb.DirectPtpSession`, `PtpWire`, `InterruptPump`, `AutoIntake` retain the locked model gate, event/scheduler/validation rules and exclusive serialized USB session. `UsbDeskActivity` introduces process-wide lease, fresh UUID per run, foreground lifetime, stop/drain, permission revalidation, opt-in same-serial reconnect and journal. No stale handle replay. Existing legacy service remains independent; mixed-mode resource contention requires physical testing.
2. `BetaCaptureStore` stores immutable capture UUID, event/device scope, session UUID, origin kind, name, exact original hash/length, geometry/orientation, time and policy. Source content objects may be shared within one scope; each fresh handle gets a distinct capture record. Atomic file write, file fsync, directory fsync. Commit before terminal journal record; if interrupted, orphan or unresolved journal evidence is retained. No guessed association when repeated bytes make a gap ambiguous.
3. Registry is durable automatic output outbox. Each profile is immutable for a capture. `OutputStore` writes versioned source/purpose/profile variant metadata and bytes atomically; existing variants are verified before reuse. Android encoder normalizes orientation, requests sRGB, preserves aspect, no upscale. Separate optional print-working profile. Explicit retry, no original fallback. Capture/encode/recovery/export share one exclusive lane; this intentionally defers encoding until acquisition is idle. Bounded thumbnail lane and thermal/storage gates. Optimized mode retains master in this increment; no verified release/consumer-hold subsystem yet.
4. USB desk and existing Photographer gallery provide event-scoped local tiles and explicit preview. Separate status distinguishes local saved and output pending/ready/fault. Local-only by construction; no CloudApi, WatchLedger or PrintQueue calls from USB adapter. No guest assignment.
5. Recovery imports independently selected SD JPEGs and same-scope unregistered masters, without linking historical handles automatically. Export includes hashes and completion marker. Direct-camera inventory recovery, correction/association UI and independent SD proof workflow remain deferred; original gaps and unseen completeness remain open.

## Deliberate design choices / limits

- No USB acquisition foreground service or unattended background shooting. Leaving desk closes session; automatic output resumes while reopened. Native lifecycle and permission behavior must be tested.
- Independent local worker controls, no concurrent encoder and active USB; three recent preview attempts only when low backlog and heat permits. Real throughput, memory, heat, and USB contention not measured.
- Preset delivery profiles 1600/Q78, 2400/Q85, 3000/Q90, optional print 1800/Q90. Custom sizes/targets and post-proof master release not exposed yet. Original is default. No camera-side resizing.
- Source store version 1 is additive. No change to legacy schema or config defaults. Prior-scope browsing/reassociation, retention/export rotation, and device re-enrollment continuity are follow-up work. Export alone does not authorize deletion.
- All new USB assets remain local. Beta 2 implements durable event-pinned upload intents, prospective AUTO_ALL or MANUAL_SELECT, no historical admission, no fallback. Beta 3 implements explicit QR/ticket/print consumers and independent delivery/print profiles. Do not merge Probe R&D changes automatically.
