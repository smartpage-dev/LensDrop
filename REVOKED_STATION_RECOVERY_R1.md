# LensDrop H5.13.2.2 - Revoked Station Recovery R1

This is a station-only repair to the Printer Manager release. It includes the H5.13.2.2 portable files (including R1/R2 settings-save fixes). It does not require new native binaries, a new APK, or a new cloud deployment. If the cloud is still H5.13.2.1, the new claim is compatible; H5.13.2.2 cloud is still recommended for its Photo Desk refresh improvement.

## Install and recover
1. Pause printing and completely exit the tray application. Back up the complete program folder and `%LOCALAPPDATA%\LuceStudio\LensDropPrintStation` while stopped. Do not delete or edit settings, keys, or ledger files.
2. Extract the cumulative portable ZIP into the directory containing `LensDropStation.exe`. Replace files; keep EXE/runtime/data intact. Restart as the same Windows user and hard-refresh the newly opened dashboard (Ctrl+F5). Footer: `H5.13.2.2 Print Station / revoked-pairing recovery R1` (middle-dot separator in UI).
3. Open Setup & pairing, press Sync with cloud, and refresh. An authoritative old credential rejection (`station_token_invalid_or_revoked`) enables **Re-pair revoked station**. Temporary DNS, TLS, or other errors do not authorize replacement.
4. In cloud Admin select the ORIGINAL event; create a fresh Windows Print Station invitation (do not reuse one shared in a screenshot; revoke that open invitation). Use the same label if desired. Copy the full link, paste in station's invitation field, click Re-pair revoked station and confirm.
5. Enter the actual six-digit code in cloud Admin after Refresh pairing / print status. Return to station and Check Admin approval. Keep paused and simulation safety enabled. Sync with cloud. This creates a new station ID, not a reactivation of the revoked ID. Old cloud records and local job history remain under their old identities. Any phone printing permission pointing to the old station must be explicitly assigned to the new station; refresh the phone's prepared station config.
6. In Printer profiles create a Built-in PDF output profile, 4 x 6 (400 x 600), label 4x6; Save profile & sync. Test locally while paused. After successful output review, resume queue only if no pending jobs require review and leave simulation safety on. Refresh Cloud Staff Photo Desk and choose the new station/profile. Never test physical output by pretending a virtual printer is the Mitsubishi driver.

## Safety and limits
- The recovery requires explicit confirmation, a fresh exact cloud rejection of the old token, same cloud, and original event. A wrong-event invitation may be claimed but its code is not displayed and it cannot be finalized by the station. Revoke that incorrect invitation and create one for the original event.
- The old local pairing is detached only when new protected claim credentials are durably saved. If the claim response is lost, Retry saved claim recovers the same credentials. Failed saves retain old settings. Existing profiles, certificate, database and job IDs are not reset.
- Resolve receiving, ready, submitting, uncertain, failed and expired jobs before recovery. Do not cancel or retry an uncertain physical outcome blindly. Cloud-only jobs remaining under the revoked ID do not automatically migrate. Historical jobs remain local and are not spooled or reported with new credentials.
- Same-event recovery only; event switching and in-place station-ID restoration are outside this patch. Windows DPAPI and live Hostinger behavior still need device verification.

## GitHub
If already on exact H5.13.2.2 source, copy the small source overlay into the existing repository (preserve `.git`); otherwise use the full source ZIP. Commit/push on `test/h5123-clean-apk`. Native rebuild is optional for this repair; new builds retain it. No Android build is needed.
