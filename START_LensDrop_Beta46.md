# Beta 4.6 provisional multi-camera integration

Parent: 0.3.0-beta.4.4.2-h6.1 (code 41); new: 0.3.0-beta.4.6-h6.1 (code 43). Same application ID and branch; use the same signing key. No cloud, station, probe, ledger or schema changes.

See Settings > Advanced & diagnostics > Test camera connection. Export or copy the report. Test S9 first. For S5IIX/S1IIE use PC(Tether), JPEG, SD card, USB power supply off if practical, close other camera apps. If connection and prerequisites pass, enable the experimental checkbox for the current workspace and shoot after Ready. Compare each image with SD originals; no data deletion. No verified non-S9 automatic reconnect. Unknown profiles only get DeviceInfo. C108 must be advertised, not just standard ObjectAdded. No assertion of card completeness.

All existing tests remain required, plus UsbCameraCompatibilityTest and check_camera_compatibility.py in RUN_USB_BETA_TESTS.sh. GitHub native assemble and lint remain mandatory.
