# Beta 3 verification report — source candidate

## Verified baseline
- Parent exact Beta 2.1.2 full source SHA-256: `7ba74c0ce4605bf1461f223ecad450caeaf40c5f146ac1283f1c6eb49ea26d76`.
- Locked Alpha 2.5.2 baseline SHA-256: `904dbf7a21628f12117bad0972ca34be22e6bf1bfe76d94b2e8a3af699e7d2ad`.
- Version `0.3.0-beta.3-h6.1` / code 32, same Android application ID. The retained stable release pointer remains H6 RC2. No schema change to existing capture, upload, photo or print queues; new independent USB guest journal schema 1.

## Completed local checks
| Check | Evidence |
|---|---|
| Android source snapshot | 186 verified files |
| Frozen standalone Camera Probe | 97 checked files |
| Retained cloud/station source gate | 334 exact files |
| Source-integrity unit tests | 23 passed |
| Java parsing | 91 production files, syntax only |
| New guest journal | 24 host assertions, actual atomic files with Context/JSON doubles |
| New guest UI/identity source contracts | 12 passed, static checks only |
| New pinned group/Single ticket integration | 10 host assertions, actual SQLite bridge, no printer |
| Existing USB capture, outbox, scheduling | 28 + 72 + 34 + 26 assertions passed |
| Retained USB engine | 10 host suites passed |
| Diagnostics | 49,169 trace assertions (includes 49,152 gate combinations) + 32 snapshot assertions |
| Legacy UI/setup | 57 UI contracts; 39 mocked scanner assertions |
| Legacy gallery, print profiles, source switching, P1 | completed with exit 0; 27, 31, 28, 7 assertions respectively |
| Legacy ticket ledger | 28 assertions printed successful summary; full shell command exceeded time limit, not a completed command pass |

The new pinned ticket test was run independently and passed. The full ticket script includes that test, but the full command did not finish locally. Existing other legacy suites were not all rerun locally and remain mandatory in GitHub Actions. Logs contain host tests and source checks, not an APK or a device test.

## Not verified / deliberate decisions
- Native Android compilation, lint, APK signing, actual phone UI, live cloud guest/album/print route behavior, Bluetooth output and station hardware output require separate tests. Cloud Node dependencies (including Sharp) were unavailable for local E2E execution. Existing cloud API contract inspected; no deployment was performed.
- Group creation and assignment require online access and verified cloud upload receipt. The new journal pins assignment to a target before dispatch; partial or ambiguous results require review and same-target retry. No offline pre-upload guest QR or automatic reassignment. The legacy receiving group remains independent.
- Existing group screen uses thumbnail-first layout. USB/cloud group screen is separate, uses existing 60-member / 100-history API caps and 30-per-page eligible selection. Cloud-only or ambiguous local matches use enlarged thumbnails and group actions, not guessed full-resolution assets. Local USB print offers exact original or configured verified derivative, never silent substitution. Existing cloud publication/review policy remains authoritative. Server dedup can share cloud identity.
- USB session must finish before navigating to guest delivery. Capture and media scheduling are not altered. Saved QR can be stale offline. Local ticket/print confirmation is not physical output confirmation. USB guest diagnostic counts omit URLs and IDs; full correlation trace remains future work.
- The previous Beta 2.1.2 field run did not prove automatic/optimized upload recovery, full-size sustained burst acceptance or SD-card completeness. Keep all SD originals. Not production-approved.
