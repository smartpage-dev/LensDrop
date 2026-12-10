# Beta 1 field acceptance gates — OPEN

Host tests do not demonstrate real camera acquisition, Android decoder behavior or printer output. Preserve `clients/camera-probe/Combined_Acceptance_Checklist.md` and the locked exceptions. Use a disposable test event, backup and SD card.

| Gate | Required evidence |
|---|---|
| Build provenance | Exact Git commit, APK SHA, successful assembly and lint, actual installed certificate/version. |
| Upgrade/rollback | Same signing key update code26->27, pre/post legacy DB/queue/QR/print counts, no lost permissions/settings. Disable USB and repeat legacy workflows. No clear-data workaround. |
| USB model/identity | DC-S9 firmware, phone/Android/OTG model; permit/deny; one camera only; fresh session on reconnect. Unsupported devices fail closed. |
| Master equality | 30 distinct SD-identical originals across three camera settings; portrait/landscape and RAW+JPEG; verify each exported master hash and independent shutter count. |
| Stop/drain and recovery | Active backlog pending >0, quiet completion, actual detach and manual reconnect, opt-in unattended same-serial reconnect while foreground, deny changed/absent serial; compare SD; explicit recovery imports and orphan recovery; no inferred link. |
| Durability | Kill during raw stage, master rename, capture record commit, delivery generation, print generation; reopen; pending/recovered state and unchanged masters; wrong event/device excluded. |
| Output | All three modes; independent 4R variant; compare dimensions, color and portrait orientation; inspect JPEG and MPF primary; failed derivative has no fallback; low-space and thermal stop; master retained for every mode. |
| Endurance | 500 shots/2 hours under real conditions; record pending, PSS, CPU, battery, temperature, storage; independent SD count/hash. Select adequate 8 GiB budget and account for inherited derivative cap. No production activation if capacity insufficient. |
| Legacy regression | Watch Folder/SAF new-only baseline, FTP/FTPS inbox, archive/guest approvals, group/single QR, event gallery/slideshow, QR tickets, LAN/cloud print, offline retry; USB assets never appear in those cloud/guest/print ledgers. |
| Scope/security | Change event or device; previous USB data remains scoped; denial/revocation does not make local USB uploads possible; verify export privacy and incomplete export markers. |
| Independent review | Audit source, Android lifecycle, storage durability, mixed-source resource contention, recovery and complete evidence. |

Known original lock exceptions remain: seven outstanding filenames in the last field evidence, two USB bulk failure runs, eight legacy unknown handles, installed APK identity unproven, no verified exact Alpha 2.5.2 native build or automatic reconnect proof. No claim these are closed by this package.
