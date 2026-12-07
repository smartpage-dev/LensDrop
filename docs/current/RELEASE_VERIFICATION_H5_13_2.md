# LensDrop H5.13.2 test & verification evidence

**Overall status: SOURCE-TESTED ENGINEERING PILOT, NOT FIELD-ACCEPTED.**

- Input ZIP SHA-256: `6ea9e14d924fb8d3aed9af8f8aa906fe67b85adc9f6709d701e2375a8a388057`; original ZIP entries 846, all CRC valid, no duplicate or traversal entry.
- Cloud suite: **187/187 passed** with local Node process, a working test build of `sharp@0.34.1` made available from the tool environment. A real fresh dependency install from npm and live Hostinger deploy were not tested.
- Windows Print Station suite: **58/58 passed** (protocol, durable queue and read-only print state; not native Windows app, driver, paper or cutter).
- Windows Gateway core: **2/2 passed**, including exact credential matching, spool retry and new same-photo/different-event isolation, with a stable scan cache. `ftp-srv` network listener and real FTPS TLS negotiation NOT executed in this environment.
- Android source guard: 123 tracked source/build files with SHA-256 and strict extra-source rejection. 23 source guard negative-control tests passed in H5.14. The app has **not** been compiled using Android SDK; no native APK, lint, UI instrumentation or signing certificate verification performed here.
- Existing QR-ticket ledger: 28 JVM/SQLite bridge checks passed; instant QR: 10; source policies: 16; source-switch: 28; gallery UI contracts: 26; additional H5.14 UI syntax parsing: 50 Java source parses (not full Android typechecking).
- The legacy watch-ledger and workflow stress tests timed out during this review; results for those suites are **unverified** rather than marked passed. Their outstanding coverage must be rerun on a suitable test runner before physical rollout.

## Release implementation scope

Scoped Admin Lite + staff desk + print safety — Event-bound staff bearer tokens grant pairing, guest review or read-only print monitoring independently; operators can observe potentially ambiguous physical print results. Android pins print routing once a LAN or cloud job is submitted, preventing automatic cross-route duplicates.

## Preservation/migration boundaries

- Cloud schema11 original → schema14 sequential additive migrations. No destructive ledger table reset in this release lineage.
- Android QueueDb schema11 unchanged. Existing watch folder baseline, first-folder fix, queue identities and delivery QR IDs preserved by not changing package ID or deleting DB. User-confirmed H5.12.3.2 behavior must be smoke-tested again on the upgraded APK.
- Android PrintQueue schema4 additive `route_locked` migration; pin per job once request is committed; ambiguous physical outcome must be human reconciled.
- Original pairing tokens/historical re-pair relationships untouched by gateway-token additions. Admin Lite event-scoped tokens are **separate** grants in H5.13.2.
- Windows station settings remain outside source tree; backups required and no auto resubmission of uncertain physical print jobs.

## Risk and hold points

1. FTP/FTPS actual camera interoperability, TLS certificate trust, passive-mode firewall, Windows gateway `ftp-srv` installation, plain FTP restricted LAN and throughput soak: **NOT TESTED**.
2. Android versionCode23 native build, compatible signing identity, phone pairing/QR generation, thermal handling, background/watch-folder handling and multi-hour run: **NOT TESTED**.
3. Hostinger cloud persistent SQLite data upgrade/restart, File Store quota, public HTTPS, guest upload cross-network paths: **NOT DEPLOYED/NOT LIVE TESTED**.
4. Windows native Print Station binary, local staff desk UI in an actual browser, dual routes, Mitsubishi CP9550DW or Fujifilm ASK-300 drivers and real 4×6/2×6 cutting: **NOT TESTED**.
5. BLE/USB QR-ticket thermal printer output and cutter; verification of paper ticket QR URL, power-loss/outcome ambiguity: **NOT TESTED**.
6. Original H5.12.3.2 developer baseline stage metadata did not match user-confirmed working version. Preserved source exactly before additive modifications; new per-stage source manifest guards GitHub uploads. No direct live data/records were modified.

## Release confidence

Can report automated local cloud/station/gateway regression PASS plus source manifest verification. Cannot claim deployment-ready app binary, hardware compatibility, production reliability, or full physical end-to-end delivery. Retain original baseline and take stopped-server backups before irreversible schema changes.
