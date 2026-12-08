# H5.13.2.3 verification

Exact predecessor: H5.13.2.2 PDF UI repaired, including revoked-station recovery R1 and pairing R2. SHA-256: 9fc26849853029a236b9181b9fa29d792b9fd803363323906b1abb50e5660255.

| Check | Result |
|---|---|
| Full station regression | 80/80 passed |
| New paused metadata / safe resume integration cases | 2/2 included in 80 |
| Full cloud regression | 188/188 passed |
| Station/cloud PDF browser rehearsal | 12/12 passed |
| Cloud Admin browser workflow / navigation | 12/12 passed (including final contrast/layout refinement) |
| Cloud app preflight | Passed Node 22.16.0, sharp 0.34.1, SQLite |
| Cloud/station source integrity | 160 exact files |
| Android source integrity | 128 exact files, code26 unchanged |
| Windows packaging contracts | 8/8 simulated-tool tests |
| Source patch/ZIP integrity | See PACKAGE_VERIFICATION.txt |

Station integration: real local cloud backend, one cloud photo print request generates one 4x6 PDF with nonphysical simulated result, no collection claim; paused metadata retrieval leaves local ledger unreceived until resume. Safe resume checks the first page and refuses unresolved physical-profile jobs, or full page requiring further review. Network save preserves profile/identity. Browser tests used Chromium via instrumented fetch bridge to actual local backends, not a direct-origin live site. Desktop/mobile owner checks assert one owner for feature sections and one visible pane. Existing QR, guest upload, and photographer filter exercised. Screenshots use only synthetic fixtures. Logs included. Final UI CSS and note placement tested again in Admin; station unchanged after station/browser runs except release metadata.

No real Windows native build or execution, actual printer, live Hostinger deployment or user acceptance. No new APK or EXE. Built-in PDF is intentionally not Microsoft Print to PDF. Guest-facing templates unchanged. Layout is Luce-inspired, not an official brand match. New labels are not fully bilingual. Paused cloud view is a bounded read-only list of deliverable jobs, not a comprehensive remote ledger; unpause does not turn Simulation into PDF. A profile-specific PDF order is required. The user's earlier print request was not independently inspected; actual cloud job state must be confirmed in Admin. Existing cloud schema and Android unchanged.
