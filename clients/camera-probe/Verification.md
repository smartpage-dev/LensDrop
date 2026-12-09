# H6.1 Alpha 2 - source verification

This release is an experimental source candidate for hardware testing. No Android APK has been built in this environment; no S9 test has been run on Alpha 2. Prior Alpha 1.3 byte-identical original and user-reported Alpha 1.4 preview/export establish only the earlier release evidence.

## Executed tests (JDK 21 compiling pure Java at --release 17, Python 3.13, Pillow 12.3.0)
- CopyVerifierTest passed: exact-byte commit, size bounds, hash naming, dedupe and corruption refusal.
- PtpWireTest 56 assertions; ProbeEnumerationTest 6; DiagnosticTest 74; MpfIndexTest 433 synthetic assertions; CandidateArchiveTest 8.
- AutoIntakeTest 22 assertions: drain/exclusion, C108-only, repeated event suppression, three-attempt retry, failed/skipped/duplicate distinctions, interrupted pending record, torn terminal line, fresh-session non-replay, exact-byte journal ZIP export, 30 distinct synthetic saved files and duplicate notification suppression. Test injects a fake serial Source; it does not exercise Android UsbRequest, decode, UI or device buffering.
- AuditFixtureTest 13/13; PtpWireUsbSemanticsTest 10/10 including 64 MiB stream and broken wire refusal. Windows reference/batch Python tests 3/3.
- Re-ran private reference MpfIndexTest: 448 assertions (433 synthetic + 15 private reference checks). Two S9 JPGs and received BIN passed structural checks, desktop ImageIO decoding of both images and unchanged exact commit. P1023335 and BIN byte-identical. Private photos not in deliverable.
- JDK syntax parse of all 19 main Java files passed (not Android type-check/compile). PTP wire command allowlist, JPEG parser/MPF validator and existing acceptance logic unchanged.

## Native/field gates outstanding
CI assembly, lint, install/upgrade, Android USB interrupt pump and cancellation, Android decode and gallery, SAF exports, S9 physical event buffering and rapid shots, interruption/reconnection and resource use. User requested 30-shot G1 test with Alpha 2 instead of Alpha 1.4; no acceptance waived. Manual reconnect/re-arm only, interrupted handles journaled, no unattended replay or catch-up. G2 soak and audit before Beta. See README, Release Notes and external package verification report for patch/package checks. Do not deploy to stable production.
