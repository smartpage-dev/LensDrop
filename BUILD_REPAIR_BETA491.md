# LensDrop Beta 4.9.1 — GitHub CI HTTP 429 repair 2

## Apply
1. Open the existing LensDrop repository in GitHub Desktop and select
   `experimental/lensdrop-beta4`. This patch is for the complete Beta 4.9.1
   source candidate (versionCode 50) only.
2. Extract this ZIP into the repository root, replacing BOTH
   `.github/workflows/android-debug.yml` and `ANDROID_SOURCE_SNAPSHOT_CURRENT.json`.
   Do not replace or remove `.git`, other app files, or settings.
3. Commit `Beta 4.9.1 CI repair 2 - retry Maven HTTP 429` and push.
4. Start a NEW **LensDrop Android APK** workflow on the beta branch, accepting SDK
   licenses and using the same test signing identity as the installed APK.
   Do not rerun the old commit: it does not contain the repair.
5. On success download the verified APK artifact. On failure export the new logs.

## Scope
The workflow runs both mandatory Gradle tasks with at most two Gradle workers.
It retries only when a failed Gradle invocation reports the observed HTTP 429
message, up to three total attempts with 45s and 90s backoff. Other failures
stop immediately; a persistent 429 remains a hard failure. Per-attempt and
combined logs are retained by the existing log upload step.
The snapshot manifest is updated for the workflow change (build_repair 2).

No Java, Android resources, app version, signing behavior, Gradle/AGP versions,
dependency repositories, cloud, station, or Camera Probe source changes.
Existing cross-run cache isolation remains unchanged. No alternative Maven
mirror or integrity/lint bypass. No cloud/Windows redeployment needed.

## Validation
- Updated Android source gate: 278 files.
- Cloud/station source gate: 334 files.
- Camera Probe source gate: 97 files.
- Existing snapshot and extracted Java navigation tests: 23 passed.
- Seven mocked Gradle outcomes using the exact workflow Bash block passed:
  initial success, one rate limit then success, two rate limits then success,
  persistent rate limit, native compiler failure, rate limit then lint failure,
  and non-429 dependency failure.
- YAML parsed and Bash syntax checked. These are local checks, not a real Gradle
  build, Maven availability test, Android lint, APK signature, or field test.
  The external rate limit can persist; this repair cannot guarantee downloads.

Baseline uploaded full ZIP SHA-256:
3c050eb29b351083d2af477ab086a9b47b3420d9f26303de23a43c22136e097a
