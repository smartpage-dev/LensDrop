# Independent audit disposition - Alpha 1.3
Source: user-supplied files (1).zip, Claude technical review dated 2026-12-09 and four companion source/test files. Review package SHA matches the review's stated value. Review considered the experimental subset, not production. All tests cited here are local simulation, except earlier user field screenshots. No new S9 hardware was contacted.

| Finding | Disposition | Implementation or limitation |
|---|---|---|
| A-01 / M2 | Accepted with narrower contract | Primary JPEG streaming classifier, strict primary EOI at EOF, dimensions and Android sampled decoder with partial listener false. Reject trailers, no trimming. Audit prototype's recursive EXIF/MPF parsing not adopted: unverified standards and recursion/bounds risk. APP metadata skipped by declared length; EXIF/MPF presence only. No full-resolution decode claim. |
| A-02 / M1 | Accepted | Exact SHA of received bytes (including partial when available), optional private .bin + .json quarantine, caps, explicit export/delete, no auto-expiry (preserve evidence until operator deletes). Two individually atomic moves, not a jointly atomic crash transaction. No silent eviction. First-copy orphan .part cleanup. |
| A-03 / M4 | Accepted with change | Drain 2s quiet, max drain 10s, 15s armed window, cap 512 events and 12 metadata candidates, session-local seen set, elapsed timestamps. Reject monotonic-handle assumption (handles opaque). Delayed events may remain; one-shot operator correlation required. Finish listening separate from CloseSession. |
| A-04 | Open blocker | Compare exact payload to actual matching SD JPEG; 557568-byte alignment not proof of padding. D1-D4 diagnostic tools included. No original claims before match. |
| A-05 / M3 | Accepted | Parse all fixed ObjectInfo fields and strings, log non-filename metadata, compare all fields. Test 138/146-byte layouts. |
| A-06 / M6 | Accepted | Log 201E/CloseSession and transaction IDs, physical reconnect guidance; no foreign session adoption/close, no vendor reset, no USB class Cancel/Reset; broken wire forbids further commands. |
| A-07 / M7 | Accepted, field latency pending | Cached PowerManager; expensive guard throttled 250 ms, cheap cancel every call, onPause/detach close requested. Bulk timeout remains 5s; <=500ms not proven. |
| A-08 | Accepted | Reviewer USB packet simulation adapted to assert results; added split header 8+4, 64 MiB boundary and broken-wire rejection. Framing preserved except vendor allowlist removed. |
| A-09 | Accepted | Two identical metadata reads 2s apart before acquisition; unchanged after, manual reread to refresh. No blind retry. |
| A-10 | Partial/deferred | In-session per-handle hash comparison; sticky conflict, content-addressed local copies, log and rejected-payload evidence. Durable cross-restart intake ledger deferred until Alpha 2. |
| A-11 | Deferred | Split interrupt-container reassembly not needed by observed S9 packet format; unknown other-model behavior; fail closed. |
| A-12 | Verified by inspection | Existing immutable permission callback relies on UsbManager.hasPermission, not extras. Retained. |
| A-13 / M9 | Partial | CI commit embedded, installed base APK SHA logged on start if readable and within cap; CI artifact checksum; actual installed-vs-CI match pending. Action tag pinning deferred; no unverified commit hashes inserted. |
| A-14 | Accepted | Experimental release metadata records observed 1.2 evidence and pending 1.3 build/field test. |
| A-15 | Implemented, visual test pending | AndroidX system-bar and display-cutout insets on both probe screens. |
| M5 | Accepted | Manual re-read and repeat-download/hash comparison; PC comparator included. |
| M8 | Accepted | Vendor session button and wire 9102/9103 allowlist removed entirely; no replacement speculative commands. |

## Deferred recommendations and deliberate decisions
D5 GetPartialObject beyond declared end, vendor ACK/init, camera recording destination changes, live view, remote shutter, continuous/automatic import, background service, automatic reconnection, cross-restart ledger, other camera models and production integration all deferred. No structural trailer class is accepted as original, including possible MPF. No automatic repair. JPEG structure plus sampled decode is a diagnostic acceptance check for a local candidate only. SD equality remains separate. Thumbnail preview deferred (not necessary to diagnose raw transfer and could hide corruption). G0/G1/G2 remain open pending native/field tests. No production update.

## Alpha 1.4 follow-up (supersedes prior MPF deferral only)
A-04 is resolved for one supplied shot (P1023335) by exact byte comparison. A-01 narrowed MPF policy is implemented using both actual S9 originals and synthetic negative fixtures; no generic trailer relaxation. All other safety gates still apply. A-10 durable ledger, A-11 other-model interrupt framing, A-13 native build and field acceptance remain open. See Alpha1_4_Field_Evidence.md, ROADMAP.md, Verification.md.
