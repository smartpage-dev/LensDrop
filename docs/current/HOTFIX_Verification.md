# LensDrop H5.13.2.1 corrected upgrade - verification report

## Exact inputs
- H5.13.1.1 CI-repaired source SHA256: `2d4d11978edd2809451de3ac7c288247de8632a99063e2ef72d6a29ec7c40331`; archive CRC passed.
- H5.13.2.1 complete source extracted from original hotfix package; archive CRC passed. Cloud deployment and Windows station source payloads retained byte-identically. No live database, credentials, repository or device accessed.

## Fresh local results
| Test | Result |
|---|---|
| Cloud full Node suite (Node 22.16, local sharp 0.34.1 link) | 188/188 |
| Windows station Node core | 58/58 |
| Exact predecessor cloud migration (synthetic fixture, schema13 ->14) | PASS; 9 retained tables and guest JPEG bytes, existing guest upload and personal QR, restart |
| Browser interactions (instrumented Chromium + real local backend) | 10/10 |
| Android source snapshot | 128/128 |
| Android source-integrity regression | 23/23 |
| Android gallery UI source contracts | 27/27 |
| Direct folder rules | 16/16 |
| WatchLedger/QueueDb | 24/24 |
| Archive / selection / print correlation | 28/28 |
| Recovery / identity / ledger | 26/26 (including exact predecessor print schema3 -> 4, legacy route guard and fresh route lock) |
| JPEG/retry | 22/22 |
| QR-ticket ledger | 28/28 |
| Source switch | 28/28 |
| Windows packaging contracts | 8/8 (simulated native tooling) |
| Current cloud/station source guard | 151 files |
| Other Android workflow source/policy scripts | All invoked successfully, evidence included |

Initial cloud rerun was 185/188 because three isolated fixture tests deliberately remove NODE_PATH. Retested with local installed dependency link and all 188 passed; dependency is not bundled. Initial schema1 recovery fixture failed because it incorrectly retained the schema4 column; corrected fixture and added exact frozen H5.13.1.1 source migration. Earlier interrupted stress-test run was rerun to completion. The gallery repair is unchanged from the user's successful build. No test gates disabled. Current Windows/Admin Lite manifests replace stale H5.12.1 check; old historical manifests remain. Source package has versionCode26, cloud schema14, photo schema11, print schema4. Native Admin Lite wrapper is 0.1.0-alpha.1, not a newly compiled 0.1.0-alpha.2 APK.

## Safety decisions and limits
Existing hybrid jobs with unknown previous routes are held for operator review, not automatically replayed. Existing job records and photos preserved in tested migration. Browser QA was instrumented using a real local backend (not true-origin production CSP, clipboard or physical printing). No Android SDK compile/lint, native Windows EXE/DPAPI run, signed APK, live Hostinger upgrade, actual SAF permission grant, camera FTPS connection, or physical print was verified here. User's live data may differ from synthetic fixtures. The build artifacts and live acceptance tests must be completed before field use. Keep stopped-server backups. Use the corrected next-stage bundle rather than old H5.14.1, which lacks the latest fixes.
