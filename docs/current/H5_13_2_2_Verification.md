# H5.13.2.2 verification

Basis: exact H5.13.2.1 Pairing R2 source archive, SHA-256 `10f117990fc52caa6db5f0359847e3ae3ac0ef26f4443b95697e44bc8dc41bb4`. Archive CRC and path checks passed before extraction.

- Print Station suite: 72/72 passed on Linux/Node 22.16. Targeted PDF integration rerun after stale-profile guard passed, including local test, invalid virtual queue, profile revision, cloud publication, actual cloud fixture job, signed LAN grant/job, private download, simulated status, nonphysical confirmation rejection, no duplicate file, stale settings protection. Full station suite rerun after final stale-profile safeguard: 72/72 passed (station-tests-final.log).
- PDF unit tests: 4 passed (part of 72). Synthetic sample parsed by pdfinfo: PDF 1.4, two pages, 288 x 432 points (4 x 6 inches); first page rendered and inspected.
- Camera Gateway suite: 2/2 passed. Writable-handle flush corrected; Windows native and FTP camera not tested.
- Final cloud build: passed on Node 22.16/sharp 0.34.1. Cloud backend unchanged; UI refresh changes syntax-checked. Full cloud regression was interrupted after 125 passing tests, no failure seen in completed tests. NOT a full suite pass. Prior H5.13.2.1 results are historical, not attributed to this release.
- No native Windows executable compilation, real Windows driver, physical paper output, actual DPAPI invocation, live Hostinger or real Android LAN test. New Windows CI smoke test exercises PDF creation/replay on bundled Node; has not run on Windows. No native APK modifications. Full browser interactive QA not completed; source and API integration tests are not a substitute for real UI acceptance.
- PDF/simulation profiles explicitly use the existing simulated protocol state; PDFs have private local files and a separate ledger attention code. Direct virtual Windows printing not included. Local physical test button deliberately not included; use authorized queue. Generic physical Windows printer support requires driver verification. Existing CP presets remain unchanged. No new schema. Production/field approval pending. Older H5.14.1 lacks these fixes.

See release log files and SHA-256 inventory. Backups required before deployment. Source-only patch test and ZIP verification are recorded separately in PACKAGE_VERIFICATION.txt.
