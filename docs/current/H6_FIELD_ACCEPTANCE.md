# H6 RC1 field acceptance — mandatory before paid live use

Record the exact H6 ZIP SHA-256, device models, hosting environment, Windows account, printer driver/media and dates. All tests below remain NOT RUN in this engineering delivery unless separately documented. Use synthetic photos or consenting test subjects only. No destructive tests on production.

| Gate ID | Environment / practical test | Pass criterion |
|---|---|---|
| HOSTINGER | Staging copy of actual persistent data, current Node version, same environment; deploy sequentially and restart | Version marker correct, all original hashes/QRs/events/paired identities retained, no mixed assets, initialization disabled after correct data path confirmed |
| BACKUP_RESTORE | Stop writers; verify private backup and restore isolated copy with signing key | Existing QR, photos, phone/station authorization, history and pending uploads survive; record restore time |
| WINDOWS_NATIVE | GitHub Windows build, Windows 11 same account, clean and upgrade launch; DPAPI and restart | Native executable and helpers run, local settings durable, existing pairing and printer profiles retained |
| WINDOWS_CRASH | Forced station shutdown during a synthetic test; restart; repeat with safe printer fixture | Uncertain submission held, no duplicate output, stale lock recovers or explicit error |
| PDF | Cloud-selected photograph to station PDF with simulation safety enabled | Correct 4x6 page/image and copy count, no physical print or collected status |
| PHYSICAL | Actual configured Windows printer with paper; local reviewed go-live, 50 jobs, check 4x6 and 2x6 if supported | Exact sheets/copies, correct rotation/crop/cut, held/rejected unauthorized jobs; no duplicates; manual physical confirmation only |
| PRINT_INTERRUPTION | LAN and cloud, 3 phones and staff desk, interrupt connection during transfer/submission | Same job identity, no blind fallback or reprint, review uncertain outcomes |
| ANDROID_BUILD | GitHub APK build/lint and Admin Lite build if used; same signing identity | Green builds, Android installs over existing app without clearing queue |
| ANDROID_INTAKE | DCIM/Camera, LUMIX Lab, Pixelcake, non-Latin folders, actual OS versions used | New JPEGs observed once, existing files excluded, no loss after restart, SAF permission retained |
| ANDROID_SOAK | Two-hour session, thermal pause and Wi-Fi/mobile data loss | Queue retained, resumes, originals not deleted; receipt counts reconcile |
| CAMERA_FTPS | Each intended camera model, FTPS certificate, interrupted STOR and supported commands | Verified one receipt per new shot, incomplete/invalid input flagged, no private auto-publication |
| EVENT_BURST | Hostinger staging, 10 photographers ×30 real representative 24 MP JPEGs, guest burst five users | All 300 receipts and five guest submissions within agreed targets; zero blocked/duplicate files; record actual p95, memory/disk usage |
| GUEST_PRIVACY | Actual public/guest pages, independent album/slideshow/guest upload, revoked QR, group/single reprint | No unintended publication or bearer leakage, private QR identities stable, revocation enforced |
| STAFF_SCOPE | Restricted Admin Lite pairing vs owner re-pair and printing grants | Unauthorized creation/approval/reactivation refused, intended nonprivileged staff work preserved |
| UI_ACCEPTANCE | Authenticated desktop/mobile Admin, station and real native screens | Correct navigation, no duplicate panels, readable controls, bilingual coverage gaps accepted or fixed; operator completes rehearsal unassisted |

Record each as `pass`, `fail`, or `not_run`, with date, evidence file hash and brief findings. If a capability will not be used, record the explicitly restricted event configuration and owner approval separately; the supplied checklist does not treat skipped tests as passed. Any unresolved P1/P2 issue blocks production sign-off. Do not upload private originals, credentials, raw pairing tokens or backups into an AI chat.
