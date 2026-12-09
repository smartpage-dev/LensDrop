# Direct Camera roadmap - USB first (2026-12-09)

Owner decision: USB-C direct acquisition is the primary active approach. Direct wireless camera connectivity (formerly proposed H6.2) is moved to an unscheduled backlog. It is not a dependency, release commitment or replacement for USB. Historical references in earlier releases are retained for traceability but superseded by this roadmap.

| Milestone | Scope and acceptance |
|---|---|
| H6.1 Alpha 1.1/1.2 | S9 USB, PTP, C108 and object retrieval demonstrated. Historical release. |
| H6.1 Alpha 1.3 | One unique S9 FW2.1 SD-card original verified byte-identical; repeated download of same image matched. |
| H6.1 Alpha 1.4 | MPF-aware diagnostic acquisition and native preview; manual controlled tests, local export and batch equivalence. Source candidate; device gates pending. |
| H6.1 Alpha 2 | After G1: event-driven continuous USB intake; durable intake journal; reconnect, duplicate prevention, interruption recovery, bounded storage and heat. |
| H6.1 Beta | After G2: integrate the verified adapter into Photographer upload queue, gallery, group/single QR, print and offline recovery. USB remains optional. |
| USB model expansion | S5IIX and S5II next, then S1II, S1IIE, S1RII. Separate protocol profile and acceptance for each; S9 results do not certify other cameras. |
| Advanced USB camera features | Optional live view, remote controls and other camera manufacturers, conditional on proven reliability and original preservation. |
| Unscheduled backlog | Direct wireless camera protocols and automatic wireless discovery. No active H6.2 wireless work. Revisit only on explicit prioritization. |

Stable H6 RC2 remains independent. Watch Folder, SAF, FTP Gateway, cloud delivery, group/single QR and printing remain available. No forced camera takeover, camera file deletion, remote shutter or capture destination change in Alpha 1.4. G1 is 30 unique byte-identical captures across three settings plus the manual reconnection/thermal/event gates in README; G2 adds 500-shot / >=2h soak, durable ledger and integration audit. One successful image and multiple downloads of it count as one, not multiple. Keep acceptance separate per camera/firmware/phone.
