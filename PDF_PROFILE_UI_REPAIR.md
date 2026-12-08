# H5.13.2.2 PDF Profile UI Repair

Exact baseline: revoked station recovery R1. Only two installed application files change. No cloud, APK or EXE rebuild or data migration required for this repair.

1. Pause and exit the station fully. Back up the program folder and existing LocalAppData data. Extract the portable patch into the folder containing LensDropStation.exe. Replace public/index.html and public/printer-manager.js. Restart the same station as the same Windows user. Ctrl+F5. Footer includes printer UI repair. Never reset pairing or revoke the working station.
2. In Setup & pairing, keep Pause queue execution and Simulation safety checked. Save the existing LAN configuration. Sync with cloud.
3. In Printer profiles select existing PDF test - 4x6 (do not create another unnecessarily), choose 4 x 6 in (400 x 600), label 4x6, Save profile & sync. Check local profile list and revision; run Local test output and download the test PDF.
4. In Cloud Admin select the same event. Refresh pairing / print status and verify the active station shows the same PDF profile. If missing, sync again and refresh. Verify station is not revoked; do not create another invitation for a sync problem.
5. Review pending print jobs before unpausing. Keep simulation safety checked, uncheck Pause queue execution, Save local configuration, Sync with cloud. In Cloud Admin Staff Photo Desk click Refresh setup and reopen the desired photo. Select the active station and PDF profile, one copy, and the existing guest collection if assigned. Confirm ONE print request once.
6. In Print Station Print queue, wait for PDF generated (NO PAPER). Download generated PDF or open the pdf-output directory under the existing station data folder (default %LOCALAPPDATA%\LuceStudio\LensDropPrintStation). A test is reported as simulated, not physically printed/collected. If the result is not yet visible, check the same order, not a new request. Pause again after rehearsal if desired.

## Verification and scope
78/78 station Node regression tests passed. Nine Chromium UI checks passed using instrumented browser transport and a real local cloud and station backend, including profile creation/edit, local PDF, unpause, cloud Photo Desk selection and request, actual queued 4 x 6 PDF download, and one simulated order with no collection. Browser origin/session bootstrap was instrumented because direct local navigation was blocked. No physical output or live Hostinger access; Windows-specific runtime and credential protection not re-tested.

Source update: copy the GitHub overlay only onto exact Recovery R1, preserving .git. Use full source otherwise. No production runtime files are bundled.
