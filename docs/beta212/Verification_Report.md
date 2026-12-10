# LensDrop H6.1 Beta 2.1.2 verification report

Status: engineering Android source candidate only. No native APK built locally, physical test or production approval. Exact Beta 2.1.1 parent archive was checked against its published SHA-256 manifest. The reported installed code 30 and successful pre-Finish cloud receipts are prior user field evidence, not acceptance of this new build.

## Completed checks
- Android snapshot: 177 files; full SHA-256 gate passed.
- Frozen Camera Probe: 97 exact files; retained Cloud / Station: 334 exact files.
- Capture store: 28; upload outbox: 72; live scheduling simulation: 34; new completion-driven planner: 26 assertions. Ten retained Probe-derived host regression suites passed.
- Diagnostic trace: 49,169 assertions including 49,152 gate parity combinations; combined diagnostic snapshot: 32 assertions. Numeric reason/stage and aggregate timing tests included.
- Java grammar parse: 86 production Java sources. This is not Android type checking or lint.
- Build integrity: 23 tests passed. Existing UI/resource: 57 contracts; source switch: 15 checks; Java policy: 16; print policy: 15 tests passed.
- Full source and guarded overlay tested for exact parent/overlay integrity, wrong-parent refusal and byte equivalence after apply (packaging check recorded in verification logs).

## Limits and pending gates
- No Gradle / Android SDK native build in this environment. Existing GitHub regression, assembleDebug, lintDebug and APK signature gates remain mandatory. Other legacy suites were not rerun in full locally; prior evidence is not proof of this build.
- Real Android lifecycle/USB permission, S9 transfers under load, thermal and memory behavior, network receipts, new UI and selection require phone testing. No new measured throughput result. The manual-origin priority is based on the durable original Auto flag, not inferred selection order. Media jobs remain serial and foreground-only; a sustained capture backlog can still defer uploads/preparation.
- Adapted Photographer PTP adapter and AutoIntake changes are numeric timing/failure-stage instrumentation only; the locked standalone Probe and protocol/validation/guard decisions remain unchanged. Failure stages are diagnostic context rather than definitive causes. Trace aggregates apply only to retained entries, and abrupt process death can lose unflushed entries. Original camera completeness is not certified. Keep SD originals.
- No cloud/station deploy, no registry/outbox/database migration, no QR/print admission for USB captures, no data deletion or automatic telemetry. Keep the same signing key and app installation.
