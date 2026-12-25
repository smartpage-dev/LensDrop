# Alpha 2.5.2 — final standalone acceptance checklist

Do not approve freeze solely on local host tests. Keep original test data until all evidence is exported and matched. Use a test SD card and detailed normal scenes, not only black frames.

## Install & core USB
- [ ] Apply exact Alpha 2.5.1 patch predecessor on experimental branch; GitHub assembly AND lint pass; APK artifact hash/commit and code 12 recorded.
- [ ] Original-only mode retains baseline behavior; 30 distinct camera originals across 3 size/quality settings independently match byte-for-byte (include portrait and landscape).
- [ ] Burst 30+ photos, press Stop & Drain with pending >0; keep cable until completed; verify shutter/SD count and journal. Reconnect opt-in, unexpected detach, abort and interrupted transfer; no stale handle replay; reconcile gaps through SD/recovery inventory.
- [ ] 500 shots / >=2 hours representative event shooting, including larger detailed JPEGs, rapid shots, RAW+JPEG companion skips. Log throughput, PSS, CPU, battery, temperatures, storage and backlog. No silent misses; compare SD.

## Outstanding recovery (new final patch)
- [ ] Existing eight historical unresolved handles remain visible on upgrade; no automatic association.
- [ ] Disconnect with observed pending queue; reconnect and shoot; prior originals/journals retained. Distinguish physical detach from unexpected attached completion.
- [ ] Check current-session inventory if available; explicitly download a missing JPEG. If unavailable, use independently copied SD originals in Outstanding Photo Recovery (multiple selection). Skip known saved hashes; verify new recovered originals and export recovery-v1.tsv.
- [ ] Restart; original and ledger survive. Only independently identified capture associations are confirmed; wrong size/geometry, reused hash, already saved hash or missing original refused. Leave legacy unknown associations unresolved instead of guessing.
- [ ] Confirm exact SD-set equivalence and actual shutter count, not just fewer unresolved associations. Unobserved gap completeness remains separate.

## Automatic output
- [ ] With camera unplugged: Saved photos and journals > Automatic Output settings. Set Original + optimized, Balanced 2400/Q85, optional print 1800/Q90. Save before connecting. Confirm run policy shown. Take 5–10 real detailed captures while foreground.
- [ ] Outputs automatically generate without manual Image Output Desk. USB acquisition takes priority; output pauses under queue/heat. Stop & Drain, close session, unplug, open Automatic Output Desk; Refresh queue and gallery, Resume/retry if pending. Verify dimensions, orientation, file size, color, JPEG quality visually. Compare delivery and actual 4R print.
- [ ] Test Web 1600/Q78 and custom target; changing settings does not rewrite old jobs. >3000 px should defer to offline retry; no upscale; 24 MP cap; target unmet visibly reported in output manifest. Separate print requirement generated before release.
- [ ] Cancel/leave screen/kill app during generation, restart, open Direct Probe; pending jobs resume (or explicit offline retry for blocked/large). Completed valid variants reused; original remains on failed/cancelled generation. Confirm no lost/duplicate source records and no derivative hash-based capture merging.
- [ ] Export original candidate ZIP + journals BEFORE any proof cleanup; retain corresponding SD originals separately. Export verified delivery and print ZIPs. `AUDIT_OUTPUT_ZIP.cmd` (optional --originals and --decode) verifies variant and retention ledger.

## Optimized-only retention
- [ ] Set OPTIMIZED only for NEW captures. Take 3–5 photos and generate required copies. Verify source still on camera SD and phone temporary original still retained until proof. Ensure independent SD/backup exists. Export original evidence first.
- [ ] Close session/unplug. Using card reader or independently copied SD originals on phone, tap Verify SD originals & release temporary originals. First select wrong unrelated image: no source removed. Select exact matching SD JPEGs and confirm independent copy: only matched OPTIMIZED jobs with ALL verified outputs may release. BOTH/old/unregistered/unmatched/pending remain. Do not delete SD originals.
- [ ] Refresh queue: optimized-only status, preview, delivery/print export after local original gone. Compare before/after actual storage, verify camera SD still holds all originals. Export retention ledger. Original ZIP after cleanup is intentionally incomplete; use earlier export and SD originals for acceptance.
- [ ] During proof/release, cancel or interrupt with a test copy; verify source remains or valid durable release marker plus all required output copies remain. Test retry after restart. Directory fsync failure must refuse deletion; inspect logs if device filesystem refuses sync.
- [ ] Confirm manual Output Desk Clear derived copies cannot erase automatic gallery. Test target unmet and disk cap, no automatic purge. Verify old policy/records are unaffected by new settings. Note any UI, resource or visual issues.

## Freeze decision
- [ ] Independent source review of lifecycle, queue, storage durability, source/variant IDs, USB read-only ownership, retention proof, resource and failure boundaries; fix critical findings.
- [ ] Record exact source hash, APK hash, camera/phone/firmware and hardware evidence. Freeze only after acceptable results. Production LensDrop and other booth integrations require their own acceptance. No universal camera compatibility claim.
