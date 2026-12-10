# H6.1 Alpha 2.5.1 — Android public SDK build repair

GitHub run 130919501154 reached `:app:compileDebugJavaWithJavac`, then failed on `AndroidOutputDurability.java:12` because `android.system.OsConstants.O_DIRECTORY` is not available in the public SDK. The existing host-side tests passed, including 37 automatic-output assertions, 49 image-profile assertions, 433 MPF assertions and 100 burst-queue assertions. Lint and APK assembly did not complete.

The repair opens the private target with public `O_RDONLY`, `O_CLOEXEC`, `O_NOFOLLOW` and `O_NONBLOCK`, checks the open descriptor using `Os.fstat()` and `S_ISDIR()`, and calls `Os.fsync()` only on a directory. Open/stat/sync errors still propagate as IOException; descriptor closure remains in finally. There is no hidden API, hard-coded Linux flag, or no-op durability fallback. Original-retention policy and USB/processing algorithms are unchanged. The added host test exercises success, open failure, stat failure, non-directory rejection, sync failure, and close failure using API-shaped mocks, not a real Android filesystem.

Public API references:
- https://developer.android.com/reference/android/system/OsConstants
- https://developer.android.com/reference/android/system/Os
- https://developer.android.com/reference/android/system/StructStat

## Upgrade
Apply this patch only to the exact Alpha 2.5 source on `experimental/h6.1-alpha1`. Preview and apply using the supplied CMD scripts. Commit and push; dispatch `LensDrop Camera Probe - H6.1 Alpha 1` on the experimental branch with SDK license acceptance. Expected artifact `LensDrop-H6.1-Alpha2.5.1-CameraProbe-DEBUG`, version code 11, version name `0.1.0-alpha.2.5.1-h6.1`. Do not uninstall or clear app data. No Hostinger, production photographer, station or wireless change. Prior Alpha 2.5 full source and shared engine archives are superseded for future builds.

## Acceptance
Native Android build/lint and real directory sync still require verification. Test Original + optimized first, then optimized-only using independently matched SD JPEGs, and verify a failed sync never authorizes pre-deletion cleanup. Existing design freeze checklist remains in force. No production approval or design freeze claimed.
