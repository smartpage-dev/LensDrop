# LensDrop H5.13.2.1 - Print Station pairing repair R1

## Problem observed
Cloud invitation remained open; local Print Station showed station_error after confirmation and no six-digit code. The original generic handler masks several possible errors. The exact failure on the laptop is not yet established.

## Changes
- Validate the full HTTPS invitation and return a specific error on malformed input.
- Protect and save claim recovery credentials before contacting the cloud; save state before changing in-memory pairing identity. Reuse the same claim on repeated submission of the same invitation.
- Retain a recoverable claim after a lost response or failed approval save. Serialize pairing requests; refuse to overwrite protected pairing data that cannot be unlocked.
- Explicit native-helper subprocess pipes, hidden window, 20-second timeout instead of 5 seconds, reject empty/invalid protected output. Keep current-user Windows DPAPI; no plaintext credential storage, no TLS bypass.
- Distinguish native helper failures, settings write failures, network/DNS/TLS errors and cloud responses. Redacted pairing error codes are logged to station.log.
- Disable premature Check Admin approval and show action progress. Add a bundled Node-to-native DPAPI JSON round-trip test to the Windows GitHub packaging gate.

## Verification
- All 65 station tests passed on Linux (58 existing + 7 new). New cases use actual station HTTP routes and settings writes with a synthetic subprocess helper and mocked cloud transport, not actual DPAPI or a live Hostinger account.
- Windows packaging contract tests: 8/8 passed. Current cloud/station snapshot: 152 files; Android snapshot: 128 files. JavaScript syntax checks passed.
- The existing station EXE and bundled Node runtime are unchanged. Windows DPAPI, live Hostinger pairing and printer hardware are not verified here. The added Windows CI smoke check runs on the next Windows workflow, not in this test environment.

## Portable overlay (recommended immediate test)
1. Pause printing and close the tray application using Exit; ensure its worker stops. Back up your portable application and %LOCALAPPDATA%\LuceStudio\LensDropPrintStation (private; never upload this backup).
2. Find the extracted application directory containing LensDropStation.exe, src, public and runtime. Extract the PORTABLE overlay into that directory and replace only src/station.cjs and public/app.js. Do not place the ZIP or its folder inside src. No new EXE required.
3. Launch LensDropStation.exe under the same Windows account, open the dashboard from its tray icon, and press Ctrl+F5. If there is an existing saved claim, try Retry saved claim first. If it reports expired/invalid and the old invitation is not an approved station, revoke that invitation only and create a new Windows Print Station invitation in the same event. Paste its complete link and click Claim station invitation, confirm, then use the displayed six-digit code in Cloud Admin. Refresh Admin, approve matching device, and click Check Admin approval in the station.
4. If the claim still fails, record the exact new error (e.g. cloud_tls_verification_failed or station_credential_helper_failed) and the redacted `Station pairing:` line from station.log. Do not share the link, code, settings.json, cert/key or the full data folder. Do not reset data, disable TLS, or revoke working devices.

## GitHub overlay (carry forward)
Copy the GITHUB overlay into the existing H5.13.2.1 corrected source repository on test/h5123-clean-apk. Preserve .git. Commit and push. Run the Windows Print Station workflow on that branch if you want a newly packaged EXE bundle including the repair. No Hostinger deployment or photographer APK rebuild is needed for this repair. No schema or package identity changes.

## Integrity
The portable and GitHub overlay paths and old/new SHA-256 values are listed in PATCH_MANIFEST.json. Only use over the exact H5.13.2.1 corrected baseline. If a file differs, retain your current version and check the build provenance rather than overwrite unrecognized modifications.
