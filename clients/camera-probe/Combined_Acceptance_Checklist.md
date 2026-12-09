# H6.1 Alpha 2.4 combined field acceptance checklist

Record build commit/APK hash, phone/Android, DC-S9 firmware, USB cable, SD card, free space, test start time and battery. Test on spare SD card, not a live event. Actual photos on camera must remain unchanged. No deliberately overheating hardware or formatting cards.

| Phase | Procedure | Evidence / pass criterion |
|---|---|---|
| Install | GitHub assembly + lint; update experimental APK | Correct version code 9; old private copies retained if same signing key |
| Quick connect | One S9 in PC(Tether); tap Connect & start; permission; wait ARMED | No forced takeover; no pre-arm acquisition |
| Fast smoke | 5 Large/Fine single shots (wait for count) | 5 locally accepted files; journal timing, preview |
| Conservative A/B | Stop, select 2 s profile, start; 5 more matched setting shots | Compare actual observed-to-save timing; no loss |
| Settings matrix | Complete 10 Large/Fine, 10 Medium/Fine, 10 Large/Standard distinct shots | 30 unique matching originals; orientations and detailed scenes |
| Rapid sequence | 3 then 10 then 30 rapid captures, track physical shutter count | No unexplained missing/extra JPEGs; buffered events reconciled |
| Stop & Drain | Stop shooting while observed queue has work; wait for DRAINING to finish; repeat stop before arm | Every observed handle terminal or explicit unresolved/GAP; no stale replay, no premature END; inspect stopDrain records |
| RAW+JPEG | Take a few known companion captures | JPEG saved, RAW/non-JPEG skipped; no camera writes |
| Reconnect | Enable opt-in before Start; 10 disconnect/reconnect trials, including one interrupted copy | GAP/unresolved records preserved; matching usable serial reopens/re-arms or explicit confirmed fallback; no stale replay |
| Missed recovery | Mark a gap capture; inspect logical recovery list after stop or use SD originals | Recover only explicitly selected fresh-session object / original via SAF; no duplicate local file; report listing failure |
| Restart | Stop or interrupt experimental app, reopen offline saved desk | Original copies and journals survive; no stale-handle auto replay |
| Controls | Denied permission, stop before arm, close session, unplug/export, optional low-space limit | Explicit status, no silent deletion, no corrupt export |
| Resources | >=30 min shooting and idle; live preview ON/OFF; record start/end and journal samples | Battery %, thermal status, PSS, CPU and free space; no unsupported battery guarantee |
| Exact comparison | Export phone ZIP + journals; copy actual SD JPGs separately | AUDIT_S9_EXPORT and COMPARE_S9_BATCH; review unmatched or duplicate records; per-run actual shutter count |
| Beta gate | After G1 fixes, perform >=500 shots / >=2h soak and audit | No unexplained losses; verified interruption recovery; no production changes before gate |

A clean export/journal is not a complete physical shutter inventory. Keep diagnostic BIN/JSON if rejection occurs. Send both ZIPs, logs and the actual physical counts/settings. One previously verified original and the 8 / 29 / 234 locally accepted Alpha 2 / 2.1 / 2.2 candidates do not establish Alpha 2.4 acceptance. Compare queue/processing latency and relative backlog against Alpha 2.1; do not assume throughput improvement.

## New Alpha 2.4 checks
| Test | Procedure / acceptance |
|---|---|
| Active drain | 30 rapid shots; stop shooting and tap Stop & Drain while pending >0. `pendingAtStop` recorded by worker may be lower than at UI tap; capture screenshot of queue. Test 5s default, compare 2/10s if required. Compare actual shutter count and SD hashes. |
| Emergency abort | On expendable test photos only, confirm abort during backlog. Preserve GAP/unresolved records; explicit recovery, no silent END or automatic stale replay. |
| Reconnect | Same camera serial available vs missing; permission denial/cancel; 10 trials including mid-copy. Verify fresh arm, no replay, inventory export after explicit logical scan; reconcile all gap photos from SD. |
| Output default | Stop, close and unplug. Open Image Output Desk. Delivery Original (no extra private copy); Print 4R preset. Export source candidate ZIP separately. |
| Output presets | Use detailed landscape and portrait, group portraits, noisy high-ISO, larger Fine JPEG, medium JPEG and square/non-3:2 source. Generate Web Small 1600/Q78, Event Balanced 2400/Q85, 4R 1800/Q90, High Quality 3000/Q90. Check original exact bytes, displayed orientation, aspect ratio, no upscale, actual file sizes. |
| Custom and target | Test 2400/Q95 custom and 300 KiB target; include impossible 1 KiB target. Confirm actual quality in manifest and explicit target unmet (no original fallback). JPEG may be larger than source. |
| Separate purpose | Generate Delivery and Print for the same source; independent settings/identity. For 3:2 4R expect 1800×1200 or 1200×1800 if source large enough. Non-3:2 preserves aspect. |
| Cancel/restart | Start larger batch and cancel or leave desk. Reopen, retry same selection/profile, completed variants reused and no partial batch reported complete. No automatic restart of unfinished job. |
| Safety | Reattach camera during offline generation; confirm stop. Use ordinary low-space scenario only (do not fill device intentionally); severe heat stops. Confirm derivative-only cleanup never changes original candidates/journals. |
| Output evidence | Export generated ZIP for each selected preset; send together with original candidate ZIP, SD originals and notes about actual counts/settings, color and orientation. Audit output hash/source association. Optional Pillow decode. |
| Actual prints | Compare 4R and Event Balanced copies using actual printer/driver fit/crop in existing station workflow; no direct printing in probe. |

Do not treat local export, hash association, structural validation or a clean run as proof of all shutter events or SD equivalence. Output generation is deliberately offline in this alpha; native color accuracy and performance are field gates.
