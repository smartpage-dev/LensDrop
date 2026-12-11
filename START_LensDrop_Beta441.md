# LensDrop Beta 4.4.1 - recovery contract build repair

Version `0.3.0-beta.4.4.1-h6.1` / code 40. Same app ID `app.lensdrop.transfer`, branch `experimental/lensdrop-beta4`, signing identity and existing databases. No Hostinger or Print Station update. See `START_LensDrop_Beta44.md` for all combined Beta 4.4 functionality and field checks.

GitHub run logs_131956513623.zip stopped in `check_source_switch_ui.py` at the old `RecoveryJob will not reschedule after user stop` assertion. Beta 4.4 replaced the legacy-only condition with a combined, scope-bound USB or legacy recovery gate. The new source contract checks both inputs, both stop paths and timeout, and the exact shared recovery predicate has JVM tests. No test gate removed. Native APK compilation and lint remain required.

## Build
1. Use the complete Beta 4.4.1 archive or guarded patch from exact Beta 4.4 source. Do not overwrite a repository's `.git` folder or local data.
2. Commit/push to `experimental/lensdrop-beta4`; manually start LensDrop Android APK, accept SDK license terms, use the SAME signing identity as the existing app.
3. Download `LensDrop-Beta441-APK-*` after all gates pass. Do not uninstall or clear data to resolve a signing mismatch. No APK bundled.
4. In a test event verify automatic and admitted manual uploads continue after leaving the capture page. Check queue pause/resume and Stop ALL from the page and notification. Verify no further dispatch or periodic recovery after an explicit stop; in-flight work may reach a safe checkpoint. Resume explicitly, check identical guest QR and receipts. Check event/credential change retains prior work without cross-event dispatch. Repeat after Android backgrounding; Android system restrictions still apply.
5. Export `LensDrop-diagnostics-Beta441.json`.

Retains Beta 4.4 privacy/publication policy and all stated limitations. No native or physical-device certification in this repair.
