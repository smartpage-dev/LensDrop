# H5.12.3.1 First-Folder Hotfix - Test Report

## Scope

Limited, fail-closed code transformation based on a suspected first-save-to-switch routing error. Source versions other than H5.12.3 `versionCode 20` are intentionally refused. The actual production H5.12.3 file is NOT available as a raw byte source in this session. This is not a source-integrated build.

## Tests (local, no network / no live app)

- Python `tools/h51231/test_first_folder.py`: **19 passed**.
- Pure Java `tools/h51231/FirstFolderRouteContractTest.java`: **8 passed** with JDK 21.
- Positive policy cases: first save not switch; same folder not switch; actual change with saved folder remains switch.
- Negative safety cases: wrong code version; missing warning; unexpected callback; ambiguous switch guards; existing protection; malformed source manifest and mismatched source SHA.
- Repository integration test: Git preview changes no file, applying from a clean review branch changes only `MainActivity.java` and Android source snapshot digest, creates byte-identical backups, second application refuses; synthetic Git repository only.
- No Android Gradle, native app sign/install, physical camera, print station, cloud or live event tests executed.

## Release gate

Do not deploy until an actual full H5.12.3 checkout passes source hash validation and the hotfix is reviewed. New GitHub Actions runs must report a successful Android build/lint and source verification. Validate on a spare phone with the original signature and preserved app data. Publish code21/version bump only after an agreed source-integrated release.
