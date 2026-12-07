# LensDrop H5.13.2.2 — Printer Manager and PDF rehearsal

## Start here: existing H5.13.2.1 Print Station with R2 pairing

1. Finish or reconcile pending print jobs. Exit the station tray app. Back up the portable program folder and `%LOCALAPPDATA%\LuceStudio\LensDropPrintStation` (or your configured private station data path).
2. Extract the H5.13.2.2 PORTABLE patch directly into the program folder containing `LensDropStation.exe`, merging `src` and `public` and replacing the supplied files. No EXE or Node runtime is included or replaced. Do not extract into LocalAppData. Do not re-pair.
3. Restart `LensDropStation.exe` under the same Windows account. Reload its dashboard with Ctrl+F5. Check identity MSI_LAPTOP and H5.13.2.2 footer. In Setup & pairing, keep **Pause queue execution** and **Simulation safety** enabled; save local configuration. Keep the existing IPv4 endpoint.
4. In **03 Printer profiles > Printer Manager**, select Create new profile, Built-in PDF output, label `4x6`, and 4 x 6 in. Click **Save profile & sync**. The published label is `PDF test - 4x6`. Wait for cloud sync feedback. If pending, use Sync with cloud in Setup & pairing. Do not configure the Mitsubishi preset with Microsoft Print to PDF.
5. With that PDF profile selected and the queue still paused, click **Local test output** then **Download test PDF**. A synthetic test chart is generated locally; no guest photo, cloud job or physical paper involved.
6. For a full event test, review ALL pending jobs first. Leave Simulation safety checked, uncheck Pause queue execution, save, sync. This permits PDF jobs while blocking physical submissions. Use a test event or a controlled maintenance window; do not resume a live queue with unreconciled work.
7. Open the same event in Cloud Admin, refresh setup, close/reopen photo preview, select MSI_LAPTOP and `PDF test - 4x6`, one copy and an existing eligible guest collection, then Confirm ONE print request. Verify in station Print queue: PDF generated (NO PAPER). Download generated PDF. Cloud records simulated, never physical confirmation. A job UUID creates one file, with one page per copy; replay cannot overwrite or create a second file. A different intentionally submitted job has a different UUID.
8. PDFs remain in the private station data folder `pdf-output` (normally `%LOCALAPPDATA%\LuceStudio\LensDropPrintStation\pdf-output`). Limit 1000 PDFs / 2 GiB; review and manually archive/delete finished files when necessary. Image-cache cleanup does not delete PDFs. Treat guest PDF files as private.

## Other outputs

- Built-in PDF generates sized contain-fit pages, not physical paper. Microsoft Print to PDF is intentionally not invoked (its interactive Save As workflow is unsuitable for unattended queues). Existing 4x6 / 2x6 Mitsubishi presets remain separate.
- Simulation produces neither a file nor paper. Generic Windows uses a real installed physical printer and one of its enumerated supported paper sizes, with the current driver preferences. No guarantee of borderless/cutter support, no forced cut mode. Built-in PDF and simulation support custom dimensions within configured limits. Local test output only supports PDF/simulation; physical tests use an authorized print job after explicit simulation-off, hardware setup and queue review. No physical output is confirmed automatically.
- No output is sent merely by pairing, viewing, or creating a profile. Pause before edits, save then sync, refresh Android prepared station if testing LAN. Old profile revisions require review rather than silent substitution. Preserve existing printer profiles and job identities.

## Hostinger and GitHub

The existing schema-14 H5.13.2.1 cloud understands the profile/print contract; initial local PDF rehearsal does not need a cloud update. The H5.13.2.2 Hostinger ZIP adds refreshed Photo Desk config and clearer statuses. For full deployment back up data, deploy into the same app using the existing root `server.js`, Node 22.13+, `npm run build`, `npm start`; retain existing environment variables, initialization disabled and persistent storage outside replaceable source. No schema migration. Reopen Admin after hard refresh.

For your `test/h5123-clean-apk` branch, use Full GitHub Source if unsure which R1/R2 patches were committed. Back up/commit local work, extract source over the repository root, preserve `.git` and private data, review changes then commit and push. Guarded Small Patch applies ONLY over exact H5.13.2.1 Pairing R2; extract outside the repository, run PREVIEW_PATCH.cmd, then APPLY_PATCH.cmd (Python 3 required). Do not force conflicts. The photographer Android code26 and app storage are unchanged; no APK rebuild is needed. Future Windows Print Station workflow builds incorporate the new station code and bundled Node Windows smoke tests. The gateway source contains a writable-flush fix; no camera hardware test here. Do not overwrite this with older H5.14.1; forward-port required.

## Acceptance checks

Verify pairing retained, local PDF downloadable with expected 4x6 dimensions, profile appears in cloud, one cloud request generates one PDF, status simulated, physical print/collection counts unchanged, restart retains profile and job, and existing Mitsubishi settings are retained. Actual Windows filesystem, DPAPI, native printers, LAN and live Hostinger deployment need field acceptance. If a test fails, keep station paused and send the redacted error, not credentials or private photos. No new native EXE or APK is included.
