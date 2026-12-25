# Beta 4.11.1 verification

Parent: exact Beta 4.11 full GitHub ZIP, SHA-256 071ac2811286cfca231d22497fc678a006c09741e6b81c2ef652a122102248f4. All nine parent published checksums and full source CRC passed.

## Completed checks
- USB beta suite, including 53 camera compatibility policy assertions and 15 source contracts. Exact S1II identity, rejected unobserved PID/vendor/alias, required PTP operations/event/storage, storage metadata error labeling, no fast mode or overlap for S1II. Existing S9/S5IIX/S1IIE mappings retained.
- Seven further targeted host scripts completed with exit code zero: Beta 4.11 (100 timing/geometry assertions, 11 source contracts, exact A-B-A-C SQLite test), Beta 4.10, Beta 4.9.1, USB diagnostics, USB automatic delivery (39 SQLite ledger assertions), print profiles (31 geometry assertions), source integrity (23 tests).
- Android snapshot 288 files; cloud/station 338 files; locked Camera Probe 97 files. All passed.
- 129 production Java files parsed using javac syntax API; not Android type checking or native compilation.
- No change to cloud/station/Camera Probe component files, GroupSwitch411, WatchLedger, upload engine, print policy, DB schemas or signing workflow. Shared README and release metadata/hash gates refreshed.

## Limits
Targeted regression only; not a completed full historical suite. No Android SDK build, lint, device or hardware acceptance. No Windows build or deployment. The new S1II profile is experimental, strictly scoped to the observed USB identity, using existing conservative acquisition and C108 gate. The Camera Probe evidence from RD3.1 Alpha 4 confirms a session and storage discovery, not physical shutter or JPEG success. This release does not fix GetObjectHandles 0x2006 or GetStorageInfo 0x2008; no new PTP operations or enumeration strategy. The existing observed-quiet group boundary cannot prove all buffered camera objects were announced. Stop shooting during transitions and keep SD originals. Existing Beta 4.11 deferred items remain deferred.
