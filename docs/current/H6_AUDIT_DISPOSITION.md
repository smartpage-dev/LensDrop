# H6 RC1 — Independent audit disposition

Engineering fixes and local verification are not field acceptance. All six stages descend from H5.13.2.3 Admin R1 + Station Queue Resume R1. No live user data or hardware was used in this verification.

| Finding | Implementation / disposition | Outstanding qualification |
|---|---|---|
| LD-001 | Verified, recoverable print cache release, 60 synthetic 12 MiB orders; preserve originals and job history | Real storage load and Windows retention check |
| LD-002 | Bounded FIFO for photographer finalize | Hostinger real-image throughput |
| LD-003 | Expire unused reservations, retain received chunks and identities | No automatic purge of recoverable originals |
| LD-004 | Preserve mismatched pre-issued upload privately and flag conflict | Native phone end-to-end recovery |
| LD-005 | Staff invite/approval checks, no unauthorized restoration or privileged takeover; audit records | Live staff workflow |
| LD-006 | Irreversible print submission boundary, reject unsafe regressions | Actual spooler failure/recovery |
| LD-007 | Concurrent bounded guest streaming, retry with same request ID, progress | Real network tests; reload persistence not added |
| LD-008 | Hold cloud physical jobs in safe mode; retain LAN receipts without terminal simulation | Native Windows/phone field test |
| LD-009 | Closed as refuted by the independent reproducer | No decoder relaxation |
| LD-010 | SQLite exclusive writer lock; stale lock and separate-process crash recovery | Windows/Hostinger validation; unresolved legacy lock requires offline review |
| LD-011 | Persisted per-invitation limits and global ceiling | Hostinger managed-socket test |
| LD-012 | Explicit guarded local physical-mode transition | Physical printer tests mandatory |
| LD-013 | JPEG completeness check; permanent errors recorded for attention | Camera model/FTPS tests and operator attention UI remain |
| LD-014 | Duplicate finalize transaction and camera inbox record | Native camera and duplicate import tests |
| LD-015 | Neutral public filenames and reduced station link payloads; private new camera intake | Existing offline QR token contract retained, no automatic rotation |
| LD-016 | Current release metadata and expanded syntax checks | Historical checks retained where applicable |
| LD-017 | Reuse validated protected credentials on routine saves | Full asynchronous DPAPI implementation not completed |
| LD-018 | Personal-delivery states and English/Traditional Chinese; guest progress and messages | Slideshow and full legacy UI bilingual parity incomplete |

Remote cancellation and remote pause/resume are deferred until a capability-negotiated, acknowledged two-phase protocol is implemented. Local guarded physical activation is retained. Native Android backlog/error wording, complete accessibility and official brand-asset review, and full DPAPI asynchronous refactor remain future work. Rejected guest retention has not been changed. H6 is RC1, not a certified production release.

## Upgrade evidence
The exact archive chain was exercised with a synthetic schema-14 cloud database, original photo and hash, Single and Group QR identities, photographer/station tokens, print-signing key, partial cloud and local transfers, and terminal/uncertain print records. Each release preserved them. The final schema is 17. No production database was modified. See the verification evidence for the actual test output.
