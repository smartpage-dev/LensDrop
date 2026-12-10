# Beta 2.1.1 diagnostics verification

- Input diagnostic export was the old H5 queue snapshot, even though installed_build identified Beta 2.1 / code 29. It did not include USB capture, image output or upload state.
- New combined export reads existing USB records with the non-creating store constructor; fixed-status aggregate and fixed numeric ring only. No raw exception, URI, URL, event/device identity, name, photo, receipt ID, hash or USB serial in the USB report.
- Host trace tests: 49,169 assertions, including 49,152 gate parity combinations, bounded retention, normal persistence roundtrip, concurrent writes and unknown/raw-string rejection.
- Host snapshot tests: 27 assertions, using Context/JSON doubles and real registry/outbox/journal. Covers no registry creation, historical counts, waiting output, receipt state, redaction of injected private values, per-event separation and reopening persisted trace. Android preference I/O and actual UI not instrumented.
- Native assembly, lint, real S9 concurrency and crash-loss window still require GitHub/device acceptance. No live cloud or Windows changes.
