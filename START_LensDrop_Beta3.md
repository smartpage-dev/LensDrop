# LensDrop H6.1 Beta 3 — guest delivery

Engineering source candidate, 0.3.0-beta.3-h6.1 / code 32. Parent: exact Beta 2.1.2 full source (SHA-256 7ba74c0ce4605bf1461f223ecad450caeaf40c5f146ac1283f1c6eb49ea26d76). The standalone H6.1 Alpha 2.5.2 Camera Probe remains frozen. Hostinger H6 RC2 and Windows Print Station H6 RC2 are unchanged. No native build or physical print is certified by this package.

## Build / install
1. Back up the repository and phone data; do not clear app data or downgrade. Start from the working Beta 2.1.2 branch and create `experimental/lensdrop-beta3` in GitHub Desktop.
2. Extract the full source at repository root, including `.github`, replacing matching files. Alternatively apply the guarded patch against the exact Beta 2.1.2 tree. Review changes, commit and push.
3. Run **LensDrop Android APK** on the exact new branch and commit. Use the same persistent test signing key as the installed APK. Run all source, regression, native compile and lint gates; do not bypass them. Download `LensDrop-Beta3-APK-*`. Application ID remains `app.lensdrop.transfer`.
4. Install as an update. No Hostinger or station redeployment is needed if the matching H6 RC2 services are already deployed. Keep the existing Watch Folder, FTP, legacy delivery and printing options available.

## Group gallery and Single Photo QR
- Acquire photos as before, then finish the USB session before entering guest delivery. Upload selected photos (or use Auto admission as configured), wait for verified cloud receipts. The USB desk is foreground-only; media processing may pause while away.
- Open **Guest delivery / QR & print** or the Group gallery / USB Single Photo QR shortcuts. Use **New group** or an existing group from history, then **Add photos**. Choose uploaded USB photos, confirm the exact target and refresh to verify the members. Creation and assignment require online cloud access. No inferred assignment based on capture time or active legacy receiving group. If a request is interrupted, retry the same pinned target; a different target is rejected. Partial batch results require review.
- Group gallery: three columns and scrollable rows; tap a photo to enlarge. Show Group QR on demand. Print the group's QR ticket, or for an unambiguous verified local USB match create a separate Single QR or print that exact photograph. A cloud-only/ambiguous item uses an enlarged thumbnail and group actions; use Staff Photo Desk for full-quality cloud-only printing. The existing legacy Group QR screen is also thumbnail-first. The legacy Single screen remains unchanged.
- Single workspace: one large photo, Previous/Next navigation, explicit Single QR, QR ticket, and photo print. A Single link can coexist with a group. USB Single QR requires a verified cloud receipt.
- Ticket: review selected group or single link, then explicitly confirm printing in the existing ticket desk. Local Bluetooth paper printing still needs hardware validation. Cached saved QR may be stale offline; do not assume a guest can open it until scanned.
- Photo print: use the explicitly selected verified original or existing configured 4R derivative; no silent substitution. Choose printer profile, quantity and existing route and confirm. USB printing does not create a new archive upload or guest assignment. Confirm physical output before intentional reprint.
- Event album/slideshow use existing publication controls; private delivery does not automatically publish. Existing admin review/release settings apply. Server deduplication may combine identical image bytes into one cloud photo. Local selection is paginated (30 per page); group display up to 60 members and history up to 100 groups under retained API limits. Legacy group view retains its existing 24-member display cap.

## Field acceptance
1. Verify existing Watch Folder/FTP, pairing and legacy Group and Single QR paths are unaffected.
2. USB: shoot 5 photos, upload 3 and verify receipts, finish acquisition. Create group A and add all 3; scan the QR on a separate phone and verify exact membership and guest access under event policy. Create group B; confirm no A photo is silently moved. Reopen A from history; verify unchanged link.
3. Tap a thumbnail, enlarge, create separate Single QR and scan; confirm it only serves that photo. Verify original group still has its 3 photos.
4. Test group and single tickets in simulation first, then actual Bluetooth printer; scan printed QR. Test exact USB original/4R print preview and station simulation before physical print. Verify repeat prompts and no duplicate automatic dispatch.
5. Test network interruption during group creation and assignment, restart and retry same target; inspect partial results and confirm no accidental publish. Test old cached links as potentially stale. Keep SD originals; compare capture completeness separately.
6. Export `LensDrop-diagnostics-Beta3.json` through Support. It contains prior USB diagnostics plus guest journal counts and all-source ticket counts, not QR links, photos or tokens. New USB guest trace is aggregate, not full print/capture correlation or crash trace.

## Boundaries
This is a controlled Beta 3 increment, not a fully unified source gallery or simultaneous capture/guest-delivery UI. USB guest creation and assignment are online-only; no offline assignment queue or pre-upload USB QR. USB gallery workspace is separate from the preserved legacy receiving group; current cloud-only group preview is thumbnail resolution unless exact local match. Existing event policies and server limits apply. Native build/lint, real cloud end-to-end delivery, hardware ticket/print and outstanding Beta 2.1.2 endurance/auto upload/SD-card checks remain required. See `docs/beta3/Verification_Report.md` for evidence.
