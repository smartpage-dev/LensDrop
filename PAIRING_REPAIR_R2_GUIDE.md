# LensDrop H5.13.2.1 Print Station Pairing Repair R2

## Root cause and scope
R1 surfaced station_settings_access_denied. The exact R1 saveFile code opened settings.json.new read-only before fsync. Microsoft documents that Windows FlushFileBuffers requires GENERIC_WRITE (https://learn.microsoft.com/en-us/windows/win32/api/fileapi/nf-fileapi-flushfilebuffers). The old implementation can therefore fail on normal Windows accounts even if the directory is writable. R2 writes and flushes the same writable descriptor and closes it in finally, then renames over settings.json; it retains DPAPI and the atomic replacement strategy. A failed pre-rename flush does not replace the last good settings. The fixed temporary filename is retained so an unlocked leftover .new file is safely overwritten. No databases, credentials, queues, certificate or settings files are included or reset. Other causes of EPERM, such as an actual file lock, remain possible; the laptop has not yet verified R2.

## Portable update
1. Close the station from its tray icon (Exit), finish/reconcile print jobs first. Back up its program directory and %LOCALAPPDATA%\LuceStudio\LensDropPrintStation privately. Do not send that backup.
2. Extract the PORTABLE ZIP into the folder containing LensDropStation.exe. Replace src/station.cjs and public/app.js (the latter is unchanged from R1 and included for cumulative compatibility). Compare PATCH_MANIFEST.json if you have other edits. Do not overwrite a file with an unrecognized hash. No EXE rebuild is necessary.
3. Launch the same EXE under the same normal Windows account; open the dashboard via its tray icon and Ctrl+F5. If Retry saved claim is enabled, try it first while the invitation remains valid. Otherwise generate a new 5-minute Windows Print Station invitation in the same event, revoke only the unsuccessful invitation if needed, copy the full link and click Claim station invitation, confirm. Enter the station's six-digit code in Cloud Admin after refreshing status, then Check Admin approval.
4. If it still fails, provide only the new error and the exact redacted `Station settings write: <operation> <OS code>` line from station.log in the LocalAppData folder. Do not share settings.json, .new files, tokens, invitation links, codes or keys. If there is no such line, confirm you reopened the updated application from the correct directory. No security changes or administrator elevation recommended.

## GitHub update
Apply the cumulative GITHUB overlay to test/h5123-clean-apk (H5.13.2.1 corrected or R1), preserve .git, commit and push. Alternatively use the corrected full source. No Hostinger redeployment or Android build needed. The next Windows workflow will exercise the actual saveFile on native Windows with two successive writes and verify contents and temporary-file removal, as well as the existing DPAPI round trip. Do not mistake a source-test pass for a native test.

## Verification
- Station regression: 67/67 passed on Linux using Node 22.16.0 and installed sharp dependency. Pairing subset: 9/9.
- The new Windows access-rule emulation fails against the exact old R1 code (negative control) and passes R2; a separate fault injection verifies handle closure, existing settings retained and retry.
- Windows packaging contract: 8/8 passed (mocked build tools); native Windows smoke is added, not executed here.
- Cloud/station manifest 152/152; no cloud, Android or native EXE changes. Android guard unchanged.
- No live Windows filesystem, DPAPI, Hostinger pairing or physical printing tested here. A similar read-only flush pattern exists in the optional Camera Gateway; that is not modified by this station-only patch and should be corrected before field use.
