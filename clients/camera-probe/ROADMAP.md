# LensDrop USB-first roadmap — H6.1 Alpha 2.2

Owner decisions: USB-C is the active camera approach; wireless connectivity is unscheduled backlog. Combine experimental updates and hardware testing where practical; do not waive original-file or reliability gates. Beta must offer independent local acquisition and cloud upload selection.

| Stage | Status / gate |
|---|---|
| Alpha 1.1–1.4 | DC-S9 USB/PTP, C108, first byte-identical SD original, MPF/preview/export demonstrated. |
| Alpha 2 | 8 automatic locally validated JPEGs; 11 observed handles, 3 non-JPEG skipped; SD-original matches pending. |
| Alpha 2.1 | 29 automatic locally validated JPEGs; 31 observed handles, 2 skipped, no unresolved journal; 2.157 s mean observed-event-to-save. Rapid shooting demonstrated; actual shutter count, SD equality, reconnect and other settings pending. |
| Alpha 2.2 | Current experimental source: durable FIFO, bounded interrupt batches, staged readiness checks, Stop & Drain, timing and audit improvements. Native build and field acceptance pending. |
| Alpha 2.x | Resolve field issues, verified recovery inventory, independent audit, G1 30 unique byte-identical originals across 3 settings plus interruption tests, G2 500 shots / at least 2 hours soak. |
| Beta | Optional USB intake adapter into stable LensDrop Photographer; local gallery, two upload policies, durable queue, explicit QR assignments and printing. See BETA_UPLOAD_POLICY_DESIGN.md. Gate integration independently; no production merge yet. |
| USB model expansion | S5IIX, S5II, S1II, S1IIE, S1RII; separate model/firmware acceptance. |
| Advanced USB | Optional live view, camera controls, additional manufacturers after reliability. |
| Backlog | Wireless direct camera connectivity; no active milestone. |

Existing Watch Folder, SAF, FTP Gateway, pairing, data, QR identities, Cloud, Station and Photographer workflows stay independent and supported.
