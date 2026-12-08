# H6.1 Alpha 1.1 verification

## Reported failure
User GitHub Actions screenshot: Alpha 1 `assembleDebug` ran; `lintDebug` failed with one `UnspecifiedRegisterReceiverFlag` error in `MainActivity.java:33` and 15 warnings. Full warning report not supplied. No successful artifact delivery shown.

## Correction
The legacy unprotected pre-33 registration is removed. Use AndroidX Core 1.15.0 `ContextCompat.registerReceiver` with `RECEIVER_NOT_EXPORTED` on all supported API levels. Existing package-scoped immutable PendingIntent, OS permission check, unregister lifecycle, read-only camera behavior and package ID are preserved. Code 2 distinguishes this experimental hotfix. No lint suppression, disabled lint, or APK delivery on a failed gate. The experimental workflow now attempts to upload available lint reports on failure; successful artifact and workflow names remain unchanged. No default-branch source change is required if the workflow is already registered.

## Verification boundary
The original Alpha 1 archive and source gates were checked. The hotfix is source-only. See the separate hotfix test report for executed checks. Android SDK/Gradle and AndroidX dependency resolution are unavailable in this runtime; actual assembly and lint must be confirmed in GitHub Actions. The 15 original warnings cannot be assessed individually from the screenshot. Actual permission grant/denial, PTP/SAF, reconnect, physical shutter detection, hardware and power measurements remain unverified. Test on a spare card; record OS, firmware and cable. All six target models NOT RUN. No production deployment or changes to stable Photographer, Cloud, Print Station or Gateway.

References: https://developer.android.com/reference/androidx/core/content/ContextCompat ; https://developer.android.com/develop/background-work/background-tasks/broadcasts ; https://developer.android.com/develop/connectivity/usb/host
