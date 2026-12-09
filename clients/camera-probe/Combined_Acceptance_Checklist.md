# H6.1 Alpha 2.2 combined field acceptance checklist

Record build commit/APK hash, phone/Android, DC-S9 firmware, USB cable, SD card, free space, test start time and battery. Test on spare SD card, not a live event. Actual photos on camera must remain unchanged. No deliberately overheating hardware or formatting cards.

| Phase | Procedure | Evidence / pass criterion |
|---|---|---|
| Install | GitHub assembly + lint; update experimental APK | Correct version code 8; old private copies retained if same signing key |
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

A clean export/journal is not a complete physical shutter inventory. Keep diagnostic BIN/JSON if rejection occurs. Send both ZIPs, logs and the actual physical counts/settings. One previously verified original, eight Alpha 2 and 29 Alpha 2.1 locally accepted candidates do not establish Alpha 2.2 acceptance. Compare queue/processing latency and relative backlog against Alpha 2.1; do not assume throughput improvement.
