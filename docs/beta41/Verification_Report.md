# Beta 4.1 verification report

Status: engineering source candidate; APK not built here; production approval false.

Parent: exact extracted Beta 4 full ZIP, SHA256 `90756c5eb85b8fd83118996723a39f305e9981647fdc9a3e6634dc3d61e4eebf`; the parent Android source snapshot passed before editing. Owner reported the Beta 4 APK appears to work, but the newly attached GitHub log ZIP and standalone report files could not be mounted/read in this execution. The exact device upload-pause cause is unverified. Source review confirmed separate Activity lifecycle and ambiguous queue-only/paused workflow. The update uses an explicit upload-and-resume action, detailed waiting states, and same-host USB Single and Group modes. No device logs, private photos, tokens or live deployment data were used.

## Completed checks

- Android source integrity: 193 manifest files, pass.
- Frozen Camera Probe: 97 files, pass.
- Retained Cloud/Station source: 334 exact files, pass. A shared README change was restored, not exempted.
- Java parse: all 94 production Java files, syntax only (no Android SDK type resolution or lint).
- USB capture registry/outbox/scheduling: 160 host assertions, pass; 10 retained camera engine suites, pass.
- Guest journal: 37 host assertions (24 retained + 13 new), actual atomic record files with Context/JSON doubles. Covers persistent group identity, changing receiving target without redirecting previous pending captures, independent Single link, event isolation and redacted counts.
- Guest UI/source contracts: 12 retained, 16 new Beta 4.1, 12 updated Beta 4 contracts, pass. These are static source assertions, not device UI tests.
- Thermal profile: 162 pure JVM assertions, pass.
- Diagnostic trace: 49,169 assertions, including 49,152 gate parity combinations; combined snapshot 34 assertions, pass.
- Build integrity: 23 tests, pass.
- Other completed commands: UI setup, policy, print profile, direct folder, source switch, gallery, gallery UI, instant QR, slideshow QR, source switch UI contracts, slideshow UI contracts.
- Six legacy test commands hit the local time limit: reliability, Claude P1, ticket, ledger, print policy, archive workflow. Partial logs retained; no complete pass claimed. Their GitHub workflow gates remain mandatory, unchanged.

## Decisions and limits

- USB acquisition stays foreground-only and serial. Single/Group pages now own the same USB acquisition adapter; guest QR and the configured Bluetooth ticket confirmation are in-host dialogs. No background camera service, no changes to frozen PTP commands or USB validation.
- Single uses automatic latest or held selection. Explicit Upload & QR creates a durable request; optional Auto new applies to future captures. A real QR requires a verified cloud photo/link. No legacy early offline Single QR yet.
- Group uses explicit selected capture IDs and a pinned target before upload. Do not infer receiving group from delayed acquisition order. History display is independent. Old Beta3 cloud-only group members need the advanced legacy cloud view. Automatic assignment to a receiving group, full early-QR parity and cloud release verification remain future work.
- A known printer with permission is required for inline QR tickets. Existing TicketLedger/TicketTransport reused; physical output not inferred and no auto resend. Full-quality photo print still uses the existing separate activity and requires idle camera.
- Thermal and camera-priority guards unchanged; upload can still wait during a burst, high thermal status or network retry. New explicit upload action enables queue, but preserves a subsequent intentional pause. New group/capture intents remain local and additive; no schema migration to legacy queue.
- Native SDK compile, lint, UI geometry, actual camera connectivity/throughput, Hostinger guest-link delivery, physical Bluetooth ticket, SD completeness and long-run acceptance are not established. Run all GitHub gates and use START_LensDrop_Beta41.md for field validation. No cloud or station deployment change.
