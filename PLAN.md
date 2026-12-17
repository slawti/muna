# Muna milestones

**Milestone 7 in verification.** Backup export/restore and calendar spacing are user-verified on Pixel 8a. Device performance measurements and remaining edge-case checks remain in [PROGRESS.md](PROGRESS.md).

1. Establish the native Android shell, separate theme resources, draft bookmark mark, project documents, and Rust rule crate.
2. Deliver one secure round trip: unlock, add date, close, reopen, unlock, see the countdown. Verify failed authentication, background timeout, phone lock, and recent-app privacy.
3. Add Home, Contacts, Workout and Settings tabs with retained position. Implement contact-owned recurring dates, personal notes, Past, and confirmed deletion.
4. After the foundation phase, redesign Home, editors and Settings using [DESIGN.md](DESIGN.md).
5. Edit and reorder workout splits and exercises; record optional actuals. Keep history independent of template edits and finish retries. **Deferred by the user (2026-12-17); revisit later.**
6. Export and restore a portable, authenticated, password-encrypted backup. Confirm replacement semantics before enabling destructive restore.
7. Verify offline operation, accessibility, themes, responsiveness, encryption, and cross-device restore on Android hardware. Notifications are undecided; food tracking is out of scope.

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
- [ ] Measure large-vault save times, frame delays and memory on the Pixel 8a using the [device checklist](PERFORMANCE.md#pixel-8a-timing-checklist-user-run).

### Milestone 7 verification queue

- [x] Install latest adaptive-refresh build on Pixel 8a and verify APK checksum.
- [x] User confirms scrolling and motion feel smooth.
- [x] Fix and verify calendar day-outline spacing.
- [ ] Measure large-vault saves, frame timing, missed frames and peak memory.
- [ ] Compare Smooth Display on/off and Battery Saver behavior; check idle frame activity.
- [ ] Itemize wrong-password, damaged-file, cancellation and lock-mid-flow backup checks.
- [ ] Verify cross-device or fresh-install restore.
- [ ] Verify TalkBack, 200% font scale, all themes and large-list accessibility.

## Milestone 4 — Home, editors and Settings

Implementation approved. Device checks remain separate from host results.

- [x] Record design direction, behavior and acceptance checks.
- [x] Preserve existing vault records, add date notes and local times, support editing and confirmed deletion from Home and Past, and limit birthday edits to the birthday.
- [x] Recycle Home and Contacts rows using stable IDs and compare host timings.
- [x] User confirmed Pixel 8a behavior after fixes. Large-list device timings, TalkBack and 200% font checks remain unreported.
- [x] Build shared themed sheets, calendar, time picker and animations for dates and contacts.
- [x] Update the logo, appearance controls, defaults, Settings categories and optional bottom tabs.
- [x] Review integration, run automated checks and build the APK. Give the user a Pixel 8a checklist from [SPEC.md](SPEC.md).

## Milestone 6 — Backup

Replacement semantics approved 2026-12-17: full replacement after explicit confirmation; merge deferred.

- [x] Build: versioned Argon2id + AES-256-GCM backup format in Rust with bounded parameters and validation on both paths.
- [x] Build: export and restore through the system file picker, password sheets, count-bearing replacement confirmation, staged atomic restore under the device key.
- [x] Build: Rust format tests, encrypted JVM restore and JNI round-trip checks, four-ABI debug build.
- [x] User confirmed the Pixel 8a build. Cross-device restore, lock mid-flow and the wrong-password path were not itemized; recheck before the milestone 7 verification pass.

## Deferred GitHub presentation

Keep the current banner pending approval of the proposed black background, white bookmark and small black **m**.
