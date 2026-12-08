# H6 RC2 field acceptance — all NOT RUN until signed by operator
Retain the original H6_FIELD_ACCEPTANCE.md requirements. Record exact commit, host runtime, phone OS, station Windows build, printer driver/firmware and test event. Use simulation before physical print. Never test with irreplaceable media.

| Test | Required outcome |
|---|---|
| Upgrade existing Hostinger data | Events, originals, QR links, credentials and partial uploads retained |
| Legacy Photographer APK | Existing pairing, Watch Folder, SAF, group/single QR and upload resume work without reinstall |
| FTP Gateway | Real camera selected-transfer + retry, no source deletion |
| Remote cancellation while station offline | Pending only, no optimistic success; station acknowledgement after reconnect |
| Cancel before submission | Durable cancellation across station and cloud restart; no spool invocation |
| Cancel after native submission | Rejected or outcome unknown; no second print |
| Missing local history | Quarantine cloud redelivery and local LAN replay even after hold release; operator investigates, no replacement without reconciliation |
| Remote hold | Pending while offline; acknowledged hold after reconnect; persists restart |
| Remote hold release | Station remains locally paused; explicit local enable only |
| Printer | Correct profiles, orientation, size/copies, physical output, out-of-paper, jam, power loss; unknown outcomes not automatically retried |
| Security | Owner-only controls; other event/station cannot acknowledge; no public secrets; confirm deployment HTTPS |
| GitHub | Current manifests pass; retired restore workflows cannot write; exact Windows artifact built and logged |
| Real event | Extended test at realistic throughput, hot phone, poor network, storage pressure, guest upload and slideshow |

Operator/date: __________    Result: PASS / FAIL / NOT RUN    Approval: __________
