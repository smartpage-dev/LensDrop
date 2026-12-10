# LensDrop Camera Probe — locked baseline record

Date: 2026-12-10. Owner decision: stop feature development on the integration reference, begin LensDrop transition, and continue Camera Probe R&D in a separate project.

**Lock type: immutable source baseline and functional design. Not production certification.** The original release manifests and historical candidate labels are preserved verbatim. This dated record authorizes integration development against the locked bytes, not waiver of the recorded acceptance gates. No source or APK was modified; no remote Git tag, branch, deployment or ChatGPT project was created.

## Identity

- Source release: H6.1 Alpha 2.5.2; retained H6 RC2 production baseline.
- Package `app.lensdrop.cameraprobe`; version `0.1.0-alpha.2.5.2-h6.1`, code 12.
- Existing branch `experimental/h6.1-alpha1`. Proposed annotated Git tag `camera-probe-h6.1-alpha2.5.2-locked` (only after confirming your actual checkout equals the archive).
- Proposed shared design name: Luce Camera Intake & Image Output Engine v1.0 design baseline. Source remains Alpha 2.5.2, not a released binary SDK or production v1.0 APK.
- 21 published checksums matched; six original ZIPs passed CRC checks; full source has 1,065 entries. Earlier release verification reports 967 stable RC2 files unchanged.

| Exact archive | SHA-256 |
|---|---|
| `LensDrop_H6_1_Alpha2_5_2_Full_GitHub_Source.zip` | `904dbf7a21628f12117bad0972ca34be22e6bf1bfe76d94b2e8a3af699e7d2ad` |
| `LensDrop_H6_1_Alpha2_5_2_Camera_Probe_Build_Source.zip` | `d55ab2ba8cc867ca322b04b04d2e6c59fec987fa4c61fa4e19d70d20b4fb0892` |
| `Luce_Camera_Intake_Output_Engine_Alpha2_5_2_Technical_Archive_Candidate.zip` | `ccfae1c6da37081e5b9750a284dfd155c81aaca4c4812efeb2feff3cf9f0f482` |

## Field evidence and exceptions

Rechecked the latest private field ZIP (not included): 18/18 original lengths and SHA-256 hashes and 18/18 primary and embedded MPF frames decoded; four acquisition journals. Saved counts 2, 7, 3, 6. Active-backlog Stop & Drain completed with pendingAtStop=2 and quiet pending=0. Seven known outstanding names: P1033730.JPG, P1033731.JPG, P1033732.JPG, P1033742.JPG, P1033743.JPG, P1033744.JPG, P1033745.JPG. Two interrupted sessions report USB bulk receive failed/timed out; neither missing-photo recovery nor unseen-capture completeness is established. AutoReconnect enabled in two completed runs, not proven across an actual unattended detach/reconnect. Latest export uses 2.5.1 filenames and 2.5.2-style recoveryMeta; installed APK SHA/commit cannot be inferred. No recovery ledger or automatic output ZIP in that export. Prior 2.5.1 evidence has 74 saved and eight legacy unknown handles; do not combine these into one independent capture count. No native assembly/lint certificate for exact 2.5.2 supplied.

## Required before production approval

Keep the full original acceptance checklist. In particular: exact APK/commit + assembly/lint; actual recovery imports and independent SD comparison; automatic reconnect; automatic delivery/print variant generation and safe cleanup; 30 distinct SD-identical originals across three camera settings; representative portrait/landscape and print/color results; 500-shot / two-hour soak; independent audit. A freeze is not a claim that these have passed. Integration development may proceed in an opt-in Beta; production activation remains gated.

## Change control

Never rewrite these archives, backfill a success claim into the historical manifests, or merge experimental R&D automatically. Version defect fixes as new candidates. Compare each proposed shared-engine revision against this record; rerun compatibility, safety and migration checks before accepting into LensDrop or any other booth. Keep private photos, raw journals, SD contents, credentials and signing keys outside the transferable archives.
