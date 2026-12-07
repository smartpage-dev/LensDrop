# LensDrop H5.13.2.3 | Operator quick start

Operations workspace, guided setup and visible waiting jobs. Basis: H5.13.2.2 PDF UI repaired, including R1/R2 and revoked-station recovery. Cloud schema 14, Photographer APK code 26 and all Android schemas unchanged. No new native binary. Do not install the older H5.14.1 over this checkpoint.

## Upgrade an existing paired station
1. Pause station execution. Review cloud jobs and local ledger; do not retry uncertain physical submissions. Exit the tray application. Back up the program folder and `%LOCALAPPDATA%\LuceStudio\LensDropPrintStation` (or configured data path). Preserve DPAPI credentials under the same Windows account.
2. Extract the cumulative PrintStation PORTABLE Patch into the folder containing LensDropStation.exe and replace application files. Do not replace the executable, runtime, or private data. Restart and Ctrl+F5. Footer: H5.13.2.3.
3. For the new Cloud Admin workspace, stop active transfers and back up the entire persistent private cloud data directory and environment. Deploy the H5.13.2.3 Hostinger ZIP to the same Node application: Node 22.x >=22.13, entry server.js, root `.`, build `npm run build`, start `npm start`, one process. Keep existing admin/secret settings, storage ID, data path, `LENSDROP_INITIALIZE_STORAGE=0`. Do not reinitialize. Hard-refresh the Admin browser.
4. For GitHub, use the full source and preserve `.git` plus local private data. Commit/push on your current test branch. The small guarded patch requires the exact PDF UI repaired source; preview then apply only if clean. No Android rebuild or station EXE rebuild needed for this overlay. A new native Windows package can be built separately using the existing workflow.

## Four guided setup steps
In Print Station Overview, Continue opens the first incomplete step. Existing pairing is reused.
- Pair station: for a new station only, create a five-minute Windows Print Station invite in Cloud Admin > Devices & access, paste full invite locally, claim, enter local six-digit code in Admin, then check approval. For a revoked station use the existing recovery action with a fresh same-event invite; review unresolved jobs first. Do not revoke a functioning station. Replacement IDs require reassigning phone permissions.
- Network: in Setup & pairing, choose the detected private IPv4 address on the event LAN, use selected address and Save network & sync. If there are multiple interfaces, verify the correct address; do not guess. Station LAN HTTPS port 54173, local dashboard loopback port 54172. This does not change profiles.
- Profile: keep execution paused and Simulation safety enabled. In Printer profiles click Create / select 4 x 6 PDF profile. Reuses a matching PDF profile or creates a new one without overwriting others. Use Local test output and download synthetic test PDF. Confirm cloud publication with Sync & refresh. Simulation profile creates no file; built-in PDF creates a file without a Windows driver.
- Rehearse: open Print queue. Review waiting cloud records, local jobs, and any physical orders. Click Resume safe test queue; confirm. This action requires simulation safety and a valid paired/published setup. It refuses unresolved physical-profile jobs in the checked queue and fails closed when the checked page is full. It never enables physical output. Use advanced controls only after physical-driver acceptance. If blocked, review and reconcile existing orders rather than repeatedly submit.

## Existing cloud request and PDF test
The screenshot showed a paused station with Simulation - 4x6 selected. An earlier successful submission may already be waiting; check Cloud Admin > Print management > Cloud print jobs & storage. No local receipt is expected while paused. In the updated station Print queue, Sync & refresh shows up to the first 20 deliverable cloud jobs without downloading their photos. This is not a complete ledger of all prepared, historical, or unresolved cloud orders. Use the Admin ledger for those. A cloud waiting record is not a local receipt; stale/failure status is shown. Resolve earlier requests according to their actual state. If a Simulation job runs it has no PDF. Do not resend an uncertain job.

After verifying a PDF profile is published and safe queue running:
1. Cloud Admin > select the same event > Photo desk > open a photo with an existing released guest collection. Refresh setup if needed.
2. Select MSI_LAPTOP (not paused), then explicitly select the PDF FILE profile, not NO FILE / NO PAPER (Simulation). Choose one sheet copy and the correct existing collection. Confirm ONE print request. The revised UI blocks new submissions to paused stations. The old cloud API and existing deferred orders remain compatible.
3. In local Print queue use Sync & refresh or allow normal polling. Waiting metadata disappears as the local ledger receives the same job. Download generated PDF from the job. Output also stored under `%LOCALAPPDATA%\LuceStudio\LensDropPrintStation\pdf-output` (or configured data path). One page per copy. Cloud outcome is simulated/nonphysical, not proof of printed or collected paper.
4. After the test, pause again if not continuing. If no job: check Cloud Print management for order ID/state, station identity, profile revision and heartbeat; local Waiting on cloud and local queue; verify PDF profile and queue status. Do not clear storage, re-pair, or repeatedly click confirm.

## Cloud workspace map
Global: selected event, connection, status indicators, refresh. Only the selected pane is displayed.
| Page | Contents |
|---|---|
| Overview | Event counts, photographer monitoring and quick actions |
| Event setup | Create event, lifecycle, setup steps |
| Devices & access | Staff pairing, Admin Lite grants, advanced legacy token |
| Photographs | Private archive and per-photo actions |
| Camera inbox | FTP/FTPS gateway and camera inbox |
| Personal delivery | Single and Group guest QR links |
| Guest uploads | Guest upload QR, moderation |
| Photo desk | Photo preview, guest collection, QR ticket, print request |
| Print management | Station status, phone print permissions, routing, cloud job list, cache maintenance |
| Gallery & slideshow | Event Album switch, publication controls, branding, slideshow |
| Diagnostics | Export, wrap-up and diagnostic reports |

Design: warm ivory, forest green, muted brass, restrained typography inspired by LUCE STUDIO; no official brand assets were supplied. Existing guest-facing designs retained. English and Traditional Chinese navigation retained; not every new guide message has been localized. Physical driver setup remains advanced and requires operator verification.

## Boundaries
No live Hostinger access or MSI laptop execution performed by developer here. Chromium tests used production scripts via instrumented bridge to real local backends because direct-origin navigation was blocked. Windows native packaging checks use simulated build tools; real driver/DPAPI/firewall and live migration require device acceptance. No cloud schema migration or Android changes. Existing permissions, histories, revocation, route locks and safety controls remain. For a rollback pause/exit, retain backups, restore matching source and data when appropriate; never blindly restore a live print ledger after physical execution. Do not share invite tokens or Admin credentials in screenshots.
