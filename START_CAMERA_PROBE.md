# LensDrop H6.1 Alpha 1.3 - S9 diagnostic acquisition

**Experimental only.** Use the `experimental/h6.1-alpha1` branch with the exact Alpha 1.2 source. Extract the small patch outside the repository; run PREVIEW_PATCH.cmd then APPLY_PATCH.cmd, commit all logical changes and push. Run a NEW `LensDrop Camera Probe - H6.1 Alpha 1` workflow on this branch, accepting the Android SDK licenses. Download `LensDrop-H6.1-Alpha1.3-CameraProbe-DEBUG` after assembly and lint pass. Same package `app.lensdrop.cameraprobe`, version code 4. Do not merge this branch into stable or modify the default workflow registration. If debug signing differs, export existing test copies first and uninstall only Camera Probe (never Photographer).

Read `clients/camera-probe/README.md` and open `clients/camera-probe/Visual_Quick_Guide.html`. The independent audit disposition and acceptance gates are in `clients/camera-probe/Audit_Disposition.md` and `Verification.md`.

No Hostinger, Print Station or production Photographer update. Neither automatic import nor original equivalence is yet approved. No Panasonic vendor commands, camera writes, remote shutter or upload. Native Android build/lint and S9 field verification remain pending.
