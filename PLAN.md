# Muna milestones

**Milestone 7 complete for the agreed scope.** The first Pixel profiling and optimization rounds are complete. Next: measure memory use and prioritize Rust for portable work.

## Next session: Phase 2 — Pixel 8a performance

- [x] Measure authenticated reopen, search, save stages, scrolling, idle frames and process peak RSS in [Muna Benchmark](app/src/benchmark/java/app/muna/BenchmarkActivity.java).
- [ ] Continue the [measurement plan](PERFORMANCE.md#phase-2-pixel-profiling) for navigation, rendering, backups and resource use.
- [x] Run the isolated benchmark at 100, 1,000 and 10,000 synthetic records on the Pixel. Record the current build baseline and any manual gaps in PROGRESS.md.
- [ ] Rank repeatable delays by user impact. Optimize one measured bottleneck at a time and repeat the same checks. Keep encryption and storage unchanged pending separate approval.

### Rust-first follow-up (proposed, awaiting approval)

Start from the [session handoff](PROGRESS.md#session-handoff-2026-12-25). Build should propose steps 1–3 for approval before editing. The user handles authentication and manual checks on the physical Pixel 8a. Never use an emulator.

1. **Measure memory and clean up.** Separate Java heap, native allocations and process RSS at lock, unlock, first search, save and idle. Recheck callers before removing `Records.empty()` and `VaultSession.today()`. Keep `Snapshot.today`. Instrumentation is added and dead helpers are removed; the Pixel 8a run is pending.
2. **Refresh only when needed.** Trace `ACTION_TIME_TICK` against intermittent Home idle frames. `VaultSession.refreshDay()` currently decodes a full view before reusing unchanged rows. Expose Rust `project_at` for projection-only refresh, then measure skipping unchanged minutes. Preserve the index when rows and label match. Remove `Records.ids` once its refresh check is redundant. Verify timed events, midnight, birthdays, clock and time-zone changes using local calendar inputs.
3. **Prototype Rust search.** Move indexing and filtering from `Search.java` into Rust. Retain Android request cancellation and localized labels. Compare Home-first and Contacts-first, Unicode matching, notes privacy, ordering, rapid input, clearing, edits and lock. Avoid decoding every searchable field into cached Java strings.
4. **Evaluate a Rust-owned session.** Measure retaining parsed rows and compact UTF-8 storage with offsets instead of per-field Java arrays. Decode visible and edited fields on demand. Account for JNI copies, native lifetimes, clearing on lock and failed writes. Keep Android UI, authentication, Keystore, lifecycle and accessibility native.
5. **Reduce duplicate work.** Return a validated count from Rust for backup confirmation instead of decoding a full preview. Review duplicate date/contact validation and intermediate ciphertext copies. Preserve explicit restore confirmation, exact staged verification, sync and atomic replacement.
6. **Reassess persistence separately.** Measure remaining serialization and full-file writes. Changing encryption or the storage format requires separate approval and migration tests.

For each change compare 100, 1,000 and 10,000 synthetic records against the same build conditions. Repeat apparent regressions, especially at smaller sizes. Report median, p95 and memory separately. Proposed 10,000-row goals: median save under 50 ms, authenticated unlock under 60 ms, first Home search under 20 ms, peak RSS under 250 MiB and no unnecessary minute refreshes. These are stretch goals, not verified results.

## Milestones

1. Establish the native Android shell, separate theme resources, draft bookmark mark, project documents, and Rust rule crate.
2. Deliver one secure round trip: unlock, add date, close, reopen, unlock, see the countdown. Verify failed authentication, background timeout, phone lock, and recent-app privacy.
3. Add Home, Contacts, Workout and Settings tabs with retained position. Implement contact-owned recurring dates, personal notes, Past, and confirmed deletion.
4. After the foundation phase, redesign Home, editors and Settings using [DESIGN.md](DESIGN.md).
5. Edit and reorder workout splits and exercises; record optional actuals. Keep history independent of template edits and finish retries. **Deferred by the user (2026-12-17); revisit later.**
6. Export and restore a portable, authenticated, password-encrypted backup. Confirm replacement semantics before enabling destructive restore.
7. Verify offline operation, accessibility, themes, responsiveness, encryption, and cross-device restore on Android hardware. Notifications are undecided; food tracking is out of scope.

### Save-path candidates (unmeasured)

A read of the edit path found these before any storage change. Each needs the Pixel baseline above and a before/after run on the same dataset. None alters the file format or the security checks.

- [x] Build: build the edit's view blob from the rows the edit already parsed, instead of parsing the serialized document a second time through `view_at`. Assert equality with `view_at` across synthetic documents.
- [x] Build: return the changed row and projection from an edit and reuse unchanged `Record` objects in Java. Decode time and process peak RSS are in PROGRESS.md.
- [ ] Measure per-edit allocations separately from process peak RSS.
- [x] Measure staged verification with bounded buffers and exact byte comparison. Keep the [SECURITY.md](SECURITY.md) comparison.
- [ ] Trace intermittent Home idle frames on the Pixel, including whether they coincide with minute changes.
- [ ] Build: encrypt into the staged stream so no intermediate ciphertext copy is allocated.
- [ ] Build: index the ID lookup used by edits instead of scanning the row list.
- [ ] Run: repeat the benchmark and record whether [indexed storage](ARCHITECTURE.md#storage-evolution) is still needed at 10,000 records.

### Optimization phases

Ordered by impact, largest cost last because it changes storage. The estimates are projections from host timings and the 2026-12-19 Pixel runs; the instrumented baseline decides the order. Numbers are in [PERFORMANCE.md](PERFORMANCE.md#optimization-phases).

**Phase 0 — instrument.** Stage marks in the benchmark APK for queue wait, Rust edit, JNI transfer, decode, encryption, staging write, `sync`, verification, replacement and frame commit. Split the host edit benchmark into parse, validate and sort, serialize, blob and copy. Report document size and bytes moved per stage. Test whether a direct buffer removes one JNI copy of a large document.

**Phase 1 — copies and passes, no format change.** Single-parse edit; incremental view that reuses unchanged rows; staged verification over bounded buffers; encryption straight into the staged stream; one cipher per session; ID-indexed lookup; pre-sized Rust buffers; lazy row text decoding.

**Phase 2 — shrink the document.** Compress before encryption with a bounded decompressed size, so the write, `sync`, read-back, encryption, decryption and JNI copies shrink together. Keep existing files readable through a version bump and a migration test. Use the same container for backups.

**Phase 3 — stop rewriting the vault.** Prefer a paged encrypted store: fixed-size pages, per-page nonce derived from the page index, an encrypted index from record IDs to pages, and a metadata page committed last. An append-only log with compaction is the fallback. Requires a journal, interruption and migration tests, and the approval recorded in [ARCHITECTURE.md](ARCHITECTURE.md#storage-evolution).

**Phase 4 — startup and unlock.** Time cold launch against its target. Build only the visible tab and defer the other list and the search index to first use.

**Phase 5 — search and lists.** Touch only if Phase 0 shows a repeatable delay. The first index is already 6.93 ms at 10,000 records.

**Phase 6 — backup.** Keep Argon2id at 64 MiB and 3 passes. Consider a higher parallelism lane count at equal memory cost if the header allows it.

**Do not.** Rewrite the interface in Rust, weaken KDF parameters, drop staged verification or `sync`, or tune against an emulator.

## Architecture and performance foundation

Work in small, independently verified steps. Preserve the existing Contacts build's behavior throughout.

- [x] Document Rust and Android responsibilities in [ARCHITECTURE.md](ARCHITECTURE.md), safeguards in [SECURITY.md](SECURITY.md) and proposed budgets in [PERFORMANCE.md](PERFORMANCE.md).
- [x] Build: establish a working host Rust test runner. All five original tests passed using the [Windows GNU command](AGENTS.md).
- [x] General: add deterministic synthetic legacy records, Rust regression tests and repeatable benchmarks at 100, 1,000 and 10,000 records. Capture the Rust baseline before refactoring. Provide separate Pixel 8a steps for Android timings.
- [x] Build: separate vault session and storage logic from `MainActivity` with the current file format intact. Move portable validation and ordering rules into Rust. Measure JNI batching and verify equivalent results on the host. User confirmed Pixel functional checks passed.
- [x] Build: introduce stable record IDs and a versioned schema. Synthetic migration, retry, failed staging and corruption checks passed. See PROGRESS.md for remaining device checks.
- [x] Build: move vault work off the UI thread, serialize writes and test locking during active work. Host checks passed for stale callbacks after unlock. User confirmed Pixel 8a checks passed.
- [x] Build: move edits, ID allocation and document serialization to Rust. Encrypted retry and concurrency checks passed.
- [x] Build: compare host measurements and document the storage decision. Keep encrypted files pending Pixel save and memory measurements. Require separate approval before replacing the storage engine.
- [x] Build: run automated checks, build the debug APK and record the user's Pixel 8a functional results separately.
- [x] Measure large-vault save times, frame delays and memory on the Pixel 8a using the [automated benchmark](PERFORMANCE.md#automated-pixel-benchmark).

### Milestone 7 verification queue

- [x] Install latest adaptive-refresh build on Pixel 8a and verify APK checksum.
- [x] User confirms scrolling and motion feel smooth.
- [x] Fix and verify calendar day-outline spacing.
- [x] Measure large-vault saves, frame timing, missed deadlines and peak memory.
- [x] Compare Smooth Display on/off and check idle rendering on the results screen and while asleep.
- [x] Check Battery Saver against the manual 60 Hz baseline.
- [x] Check idle frame activity on Home and Contacts.
- [x] Verify synthetic backup round trip, wrong-password rejection and damaged backup rejection in memory on Pixel.
- [x] Verify restore UI errors, cancellation and locking mid-flow preserve the existing synthetic vault.
- [x] Verify the welcome prompt appears on first unlock after a fresh install on Pixel 8a.
- [x] Verify restored records persist after reopening Muna and the welcome prompt stays dismissed.
- [x] Verify all themes, the new dark and OLED contrast and Clear all records on Pixel 8a.
- [x] Check large-list scrolling on Pixel 8a. Fast scroll was removed: an accidental touch on the right edge teleported the list.
- [x] Confirm a sealed backup exposes no readable titles, names, notes or schema keys (host check).
- [x] Verify search filtering and Rust record views on Pixel 8a.
- [x] Retest first search, rapid clearing, header alignment, wider cards and OLED contrast on Pixel 8a.

## Milestone 4 — Home, editors and Settings

Implementation approved. Device checks remain separate from host results.

- [x] Record design direction, behavior and acceptance checks.
- [x] Preserve existing vault records, add date notes and local times, support editing and confirmed deletion from Home and Past, and limit birthday edits to the birthday.
- [x] Recycle Home and Contacts rows using stable IDs and compare host timings.
- [x] User confirmed Pixel 8a behavior after fixes. Large-list timings are in PROGRESS.md.
- [x] Build shared themed sheets, calendar, time picker and animations for dates and contacts.
- [x] Update the logo, appearance controls, defaults, Settings categories and optional bottom tabs.
- [x] Review integration, run automated checks and build the APK. Give the user a Pixel 8a checklist from [SPEC.md](SPEC.md).

## Milestone 6 — Backup

Current behavior: full replacement after explicit confirmation. Follow-up requested 2026-12-19: offer a choice to keep existing records when restoring. Decide how to select records and handle duplicates before implementation.

- [x] Build: versioned Argon2id + AES-256-GCM backup format in Rust with bounded parameters and validation on both paths.
- [x] Build: export and restore through the system file picker, password sheets, count-bearing replacement confirmation, staged atomic restore under the device key.
- [x] Build: Rust format tests, encrypted JVM restore and JNI round-trip checks, four-ABI debug build.
- [x] User confirmed same-device restore, cancellation, lock mid-flow and error handling on Pixel 8a. Portability remains in the Milestone 7 queue.

## Deferred GitHub presentation

Keep the current banner pending approval of the proposed black background, white bookmark and small black **m**.

## Roadmap for later

Phase 2 starts with the benchmark plan above. Phases 3–9 remain proposals for later review. Deferred and optional features can wait until after the first stable release.

1. **Verification (complete).** See the [Milestone 7 verification queue](#milestone-7-verification-queue).
2. **Optimize performance.** Profile 10,000-record saves, peak memory, startup and unlock time. Optimize Rust–Android transfers where measurements justify it. Repeat the [Pixel 8a benchmarks](PERFORMANCE.md#automated-pixel-benchmark). Require evidence and separate approval before replacing encrypted file storage.
3. **Harden vault security.** Distinguish first use from missing vault files. Test interrupted writes, low storage, migration and recovery without losing existing records. Review authentication, automatic locking, encryption and dependencies against [SECURITY.md](SECURITY.md).
4. **Clean up the codebase.** Review Rust and Android responsibilities, simplify oversized components, remove redundant code, expand automated tests and update technical documentation.
5. **Polish the UI.** Review every screen across themes for typography, spacing, alignment, motion and transitions. Check empty states, error messages, keyboard behavior and system navigation.
6. **Revisit Workout (deferred).** When approved, support custom splits, exercise ordering, sets, reps, weights, progression and session completion. Preserve history independently of templates and include it in encrypted storage and backups.
7. **Consider optional features.** Seek approval before adding date or birthday reminders, notifications, backup merging or further customization. Food tracking remains out of scope.
8. **Prepare the first stable release.** Complete the security review and full regression tests. Optimize, version and sign the release APK. Update privacy documentation, clean up GitHub, refresh the README and screenshots, and revisit the banner before publishing.
9. **Maintain the app.** Fix bugs, track Android compatibility, update dependencies, monitor performance and prioritize future features based on actual use.
