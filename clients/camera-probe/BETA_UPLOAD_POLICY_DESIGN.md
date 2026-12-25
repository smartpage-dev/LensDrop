# Beta integration design — camera acquisition independent of cloud upload

Status: approved product requirement for future implementation, **not implemented in the experimental probe**. Detailed contract below is a proposed design to validate against the stable Photographer/Cloud APIs and audit before integration. Preserve existing H6 RC2 deployment/data and current intake paths. No cloud endpoint or database changes in Alpha 2.2.

## Photographer experience

1. Pair/select a specific authorized event. Show event and camera connection status in the fixed action area. Choose USB Direct as an optional intake source; keep Watch Folder, SAF and FTP Gateway.
2. Start automatic acquisition. Save every eligible validated JPEG locally, regardless of internet access or upload policy. Display thumbnail immediately when available, exact original in private storage, and separate camera/download and cloud/upload status.
3. Event/device upload policy (local default MANUAL_SELECT for new USB integration until deliberately enabled; retain existing defaults for older intake paths):

| Policy | New locally saved photo | Photographer actions |
|---|---|---|
| AUTO_ALL | Enqueue an immutable upload intent for the pinned authorized event | Pause/resume uploader; review queue; cancel before dispatch where supported. |
| MANUAL_SELECT | Local only; no upload intent and no guest visibility | Tap to enlarge; multi-select; select all displayed/filtered local-only photos explicitly; confirm count and destination; enqueue selected photos only. |

Both policies allow ongoing USB acquisition while network upload is paused/offline. Selected queued photos remain queued and resume after network/app restart. A mode change applies prospectively to new captures; never silently upload a backlog when switching to AUTO_ALL. Show explicit “Upload existing local photos” count and confirmation if requested. Switching to MANUAL_SELECT does not silently cancel existing committed upload intents; show their status and provide separate pause/cancel controls. Do not remove local copies merely because cloud upload succeeded.

## State and identity (proposed)

- Local asset: stable local capture ID, source (USB/watch/SAF/FTP), verified original SHA-256, byte length, path, dimensions/orientation, optional derived preview, capture and received timestamps. Store content identity separately from capture identity; equal bytes may represent repeated capture references. No PTP handle as a durable cloud identity. Keep accepted original and immutable event association.
- Upload intent: stable event-scoped job ID/idempotency key, authorized event/device context, local asset reference, policy snapshot, explicitly selected time (if manual), retry state. Enqueue transactionally or use an outbox with restart reconciliation; reuse intent ID on retry across routes. Do not assume server idempotency scope before verifying existing contracts. Never silently redirect outstanding intents when event changes.
- UI states: acquiring / locally saved / local only / selected (draft) / queued / uploading / uploaded / retry waiting / failed / cancel requested / cancelled. Selection alone is not consent to transmit. Uploaded state requires server acknowledgment and reconciliation. Unknown outcomes remain unresolved; do not create duplicate jobs.
- Event boundary: pin event before enqueue; if a photographer changes events, existing assets/intents remain scoped to original event or unassigned; explicit assignment required for unassigned captures. No accidental cross-event cloud upload. Authorization/expiry/revocation checked at dispatch; fail closed. Do not store guest access tokens in logs.
- Delivery separation: Cloud receipt does not imply public album publication, slideshow approval, personal QR assignment or print eligibility. Existing event review permissions remain. Group QR and Single Selected Photo QR assignment are explicit and independent of upload policy; local selection for cloud upload must not silently change receiving group or generate guest links. Preview thumbnails are derived, never substitute for originals.
- Reliability: one USB worker, bounded photo/preview tasks, existing durable network queue, small resource budget, local storage reserve. Offline capture and manual selection persist. Stop intake distinct from pause upload. Reconnect uses new session/verified identity and never blindly replays stale handles. No forced camera writes/deletions, no implicit source data cleanup, no unverified catch-up.

## Proposed UI

Fixed top: Event · USB status · saved / pending intake · upload mode (Auto all / Select photos). Three-column scrolling local gallery with multi-select, tap-to-enlarge, per-photo local/cloud status and a distinct Upload selected (N) action. Fixed bottom: Start/Stop intake, pause/resume uploader, Upload selected, existing Group/Single QR and print controls where applicable. Confirm destination and count before manual enqueue; indicate offline queued status rather than success. Keep auto mode switch protected by a clear explanation of future-only behavior.

## Acceptance before Beta

- G1/G2 and model-specific USB acceptance complete; preserve stable application/package identity, DB migrations additive and backup tested.
- Auto mode: all 30 validated local assets become exactly one authorized intent each; offline reconnect retries same intent; no cross-event delivery.
- Select mode: capture 10, select 3, upload exactly 3; seven remain local after restart and reconnection. Unselected assets must not appear in cloud album, slideshow, QR endpoints or print queue. Selecting then cancelling does not upload.
- Switch modes both directions with existing pending and local-only files; no automatic bulk release, reroute or duplicate. Explicit backlog upload confirmation and destination. Test event switching, revocation, permission failure, low storage, duplicate notifications, crash before/after queue commit and uncertain server response.
- Verify uploaded original SHA-256, existing guest links, private/public permissions and print identities; no regressions in Watch Folder, SAF, FTP, queue, gallery, QR and LAN/cloud printing. Test uploader resource use during USB burst. Field signoff before release.

## Alpha 2.4 update: output variants
The isolated probe now offers explicit offline original/pass-through and derived JPEG output, independent delivery and print profiles, source SHA + profile version + purpose identity, bounded approximate file size and derivative manifest. The production adapter must migrate this contract to the existing event-scoped durable local/upload ledger. Generate only selected delivery variants in Manual mode, automatically generate new captures in Auto mode; derivative errors never fall back to sending original. Keep acquisition independent of cloud and print. Camera-side resizing is not established. Retain originals by default; any low-storage deletion requires separate verified policy and explicit approval. Print station fit/crop and actual print output are not implemented in the probe.

## Alpha 2.5 superseding integration note
The final standalone candidate now implements automatic local output jobs and separate derived storage, including proof-gated post-disconnect optimized-only cleanup. See `Shared_Engine_Contract.md` and `Alpha2_5_Release_Notes.md`. Existing cloud/upload behavior is still design-only. Beta must use an independent capture ID and source/variant identities, preserve required print output and independently verified master retention, and support explicit automatic or selected cloud upload without coupling acquisition to publication.
