# LensDrop H6.1 Beta 1 — verification report

Candidate: `0.3.0-beta.1-h6.1`, Android code 27, `app.lensdrop.transfer`.
Status: **source integration candidate; not a built or production-approved APK**.

## Integrity and isolation

- All 22 supplied handover manifest entries verified; all six nested ZIP CRC checks passed.
- Exact locked source archive SHA-256: `904dbf7a21628f12117bad0972ca34be22e6bf1bfe76d94b2e8a3af699e7d2ad`.
- All 1,065 baseline files retained. Eleven existing files deliberately modified: Android entry/gallery, manifest/build/version, Android documentation, CI and source-integrity/version/UI checks. The new USB classes, independent registry, tests and handover documentation are additive. No legacy database schema, cloud runtime or station runtime change.
- 160-file current Android source snapshot passes. 23 source-integrity test cases pass. Java 17 syntax parsing passes for 80 Android Java sources. Syntax parsing does not establish Android API type checking or successful dexing.
- Retained cloud/station source snapshot: all 334 exact files pass. Frozen standalone Camera Probe source gate: all 97 files pass. 24 copied USB engine classes match the locked reference after namespace-only adaptation. Historical `CURRENT_RELEASE.json` is unchanged; `BETA_RELEASE.json` identifies this candidate separately.

## Executed tests

The new host-side capture registry test passed 28 assertions, including distinct capture UUIDs for identical content, event isolation, restart persistence, independent delivery and print variants, and preservation of original after failed output. Ten adapted locked-engine host suites passed, including PTP framing/allowlist, enumeration, metadata, MPF, automatic controller, reconnect identity, burst scheduling, interrupt cancellation and output-store behavior. Host ImageIO is not the Android encoder.

| Regression script | Observed outcome |
|---|---|
| `RUN_BUILD_INTEGRITY_TESTS.sh` | PASS (exit 0) |
| `RUN_CLAUDE_P1_TESTS.sh` | PASS (exit 0) |
| `RUN_DIRECT_FOLDER_TESTS.sh` | PASS (exit 0) |
| `RUN_GALLERY_TESTS.sh` | PASS (exit 0) |
| `RUN_GALLERY_UI_TESTS.sh` | PASS (exit 0) |
| `RUN_INSTANT_QR_TESTS.sh` | PASS (exit 0) |
| `RUN_LEDGER_TESTS.sh` | PASS (exit 0) |
| `RUN_POLICY_TESTS.sh` | PASS (exit 0) |
| `RUN_PRINT_POLICY_TESTS.sh` | PASS (exit 0) |
| `RUN_PRINT_PROFILE_TESTS.sh` | PASS (exit 0) |
| `RUN_RELIABILITY_TESTS.sh` | INCOMPLETE (bounded timeout; exit 124) |
| `RUN_SOURCE_SWITCH_TESTS.sh` | PASS (exit 0) |
| `RUN_TICKET_TESTS.sh` | INCOMPLETE (bounded timeout; exit 124) |
| `RUN_UI_SETUP_TESTS.sh` | PASS (exit 0) |
| `RUN_USB_BETA_TESTS.sh` | PASS (exit 0) |
| `RUN_WORKFLOW_TESTS.sh` | INCOMPLETE (bounded timeout; exit 124) |
| `SLIDESHOW_QR_TEST.sh` | PASS (exit 0) |

The reliability, ticket and archive workflow regressions did not complete within bounded local execution. The workflow log includes a host SQLite bridge closure. This is not a passing result or proof of a pre-existing defect; rerun all three in CI without bypassing them. All regression scripts remain mandatory in the Beta Android workflow. No cloud/station live service tests were performed because their source is unchanged. No GitHub repository, device, server, or production installation was modified.

## Remaining release gates

Native Android SDK/Gradle build and lint were unavailable in this execution environment. CI must pass assembly, lint, complete regression tests and signature verification before the APK is installed. Upgrade data preservation, physical S9 permission/USB/session behavior, stop/drain, detach/reconnect, independently retained SD reconciliation, Android encoder fidelity, sustained throughput, thermal behavior, storage recovery and coexistence with legacy routes are unverified on real hardware. A complete field checklist is provided in `Field_Acceptance.md`; keep the frozen Probe acceptance gaps open.

## Deliberate limitations

Foreground desk only; serialized automatic output when acquisition is idle; original masters retained even with optimized requested; local-only gallery; selected SD recovery does not imply historic capture-handle matching. No automatic deletion, direct-camera recovery inventory/correction UI, prior-scope reassociation, verified archival rotation, new guest delivery/upload/print admission, background service, or non-S9 model certification. Production use is not approved. See `Implementation_Plan.md` for the full disposition and `START_LensDrop_Beta1.md` for migration, setup, testing and rollback.
