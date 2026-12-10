# Beta 2.1 verification report

## Field evidence (Beta 2, owner supplied, no photos or credentials copied into release)
- Installed app reports 0.3.0-beta.2-h6.1 / code 28; Android API 36.
- Export: 86 of 86 SHA-256 manifest entries verified. 14 captures / 14 masters (58,136,064 bytes) / 14 delivery variants (4,382,463 bytes) / 14 recorded UPLOADED receipts. All 14 state records READY_RETAINED_MASTER. Export marker present. Independent SD completeness or cloud publication not established.
- One initial arming failure; subsequent session journal ended with 14 C108 observations and 14 saved, zero rejected, zero pending, peak pending 6. Mean observed-to-saved latency 3851ms, max 10484ms.
- Generic H5 diagnostic reports 30 C battery / thermal None / 98%; cloud snapshot unavailable; generic legacy counters do not count USB photos.
- Root cause: old poll only invoked autoOutput() under !busy; USB launch sets busy for whole session; optimized uploads wait on outputReady. Not a server transport failure.

## Implementation
- Shared bounded auxiliary worker; live windows only after arm, zero pending, 1s quiet; camera ownership unchanged. Capture priority at guard checkpoints; upload/encode independent from session stop. Single media writer, fair scheduling, queued derivative priority, thermal/battery and memory checks, conservative storage reserve. Deferred network operation preserves DISPATCHED identity; no false receipt or fallback. UI first-start consent and explicit queue-and-resume or queue-only, simple cards, fixed actions, collapsed settings, quick preview and thumbnail refill.
- Version code 29 / same app ID / same registry 2 and upload outbox 1. Same branch experimental/lensdrop-beta2 by design. No cloud/station changes; no new dependency.

## Executed locally
- Android source snapshot 166 files passed; standalone Probe 97 files exact; Cloud/Station 334 files exact.
- JDK Java parser: 83 application sources, syntax only; no Android API type-check.
- BetaCaptureStore 28, BetaUploadStore 72, USB live policy and real host-store/outbox simulation 34 assertions passed. Ten retained camera host suites passed (including 433 MPF assertions). Simulated preemption during staged derivative, same immutable identity on restart and simulated receipt while armed; no real camera/network used.
- Legacy regression commands: 12/18 completed with exit code 0; 6 timed out at 17s under concurrent execution. Timeouts not failures or passes: RUN_CLAUDE_P1_TESTS, RUN_LEDGER_TESTS, RUN_RELIABILITY_TESTS, RUN_TICKET_TESTS, RUN_UI_SETUP_TESTS, RUN_WORKFLOW_TESTS. Some printed completion summaries but did not exit in budget. All mandatory in GitHub Actions; no gates removed.
- Native APK assembly/lint and visual device QA: NOT RUN (Android SDK/Gradle unavailable here). Real live-cloud test and physical USB concurrency/thermal endurance: NOT RUN. Initial arming timeout not repaired; retain SD and reconcile.
- Full package and patch verification: see checksums and packaging log; no private field-test media in packages.
