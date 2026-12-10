# Alpha 2.5.1 verification — public Android SDK build repair

GitHub run 130919501154: one compile error, `OsConstants.O_DIRECTORY` unavailable; no native APK produced. All host-side suites passed before failure. Exact Alpha 2.5 full archive matches its published SHA-256.

Local repaired source: Cloud/Station 334 files, Photographer 128 files, Camera Probe 92 files. All 967 RC2 files byte-identical. New directory durability mock test: 40 assertions; open, fstat, non-directory, fsync and close paths covered. Full existing host suite: PTP 56, MPF 433, burst 100, interrupt 58, output 49, automatic output 37, recovery/drain 31, automatic intake 22, options 26, diagnostics 74, enumeration 6, export 8; 13 JPEG fixture verdicts, 10 USB wire simulations, 12 Python compare/audit cases. Local tests used JDK 21 with --release 17; mock API tests do not substitute for native SDK build or real fsync.

No Android SDK or Gradle available locally. Actual native APK assembly/lint and real device directory synchronization pending GitHub and hardware. Preserve app data; original retention proof, derivative verification, and sync checks remain mandatory. No production or shared engine freeze approval.
