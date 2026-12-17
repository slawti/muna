# Muna milestones

Workspace: `C:\Projects\muna`. Track evidence in [PROGRESS.md](PROGRESS.md).

**Next: architecture and performance foundation.** Start with automated tests and baseline measurements before changing the vault or starting Milestone 4.

1. Establish the native Android shell, separate theme resources, draft bookmark mark, project documents, and Rust rule crate.
2. Deliver one secure round trip: unlock, add date, close, reopen, unlock, see the countdown. Verify failed authentication, background timeout, phone lock, and recent-app privacy.
3. Add Home, Contacts, Workout and Settings tabs with retained position. Implement contact-owned recurring dates, personal notes, Past, and confirmed deletion.
4. After the foundation phase, redesign Home, editors and Settings using [DESIGN.md](DESIGN.md).
5. Edit and reorder workout splits and exercises; record optional actuals. Keep history independent of template edits and finish retries.
6. Export and restore a portable, authenticated, password-encrypted backup. Confirm replacement semantics before enabling destructive restore.
7. Verify offline operation, accessibility, themes, responsiveness, encryption, and cross-device restore on Android hardware. Notifications are undecided; food tracking is out of scope.

## Architecture and performance foundation — next, between milestones 3 and 4

Work in small, independently verified steps. Preserve the existing Contacts build's behavior throughout.

- [x] Document Rust and Android responsibilities in [ARCHITECTURE.md](ARCHITECTURE.md), safeguards in [SECURITY.md](SECURITY.md) and proposed budgets in [PERFORMANCE.md](PERFORMANCE.md).
- [ ] Build: establish a working host Rust test runner. The last Windows run lacked `link.exe`. Run the existing tests and record any blocker separately from `cargo check`.
- [ ] General: add deterministic synthetic legacy records, behavioral regression tests and repeatable benchmarks at 100, 1,000 and 10,000+ records. Capture the baseline before refactoring. Provide separate Pixel 8a steps for Android timings.
- [ ] Build: separate vault session and storage logic from `MainActivity` with the current file format intact. Move portable validation and ordering rules into Rust. Measure JNI batching and verify equivalent results.
- [ ] Build: introduce stable record IDs and a versioned schema. Test migration, retry, rollback and failure cases with synthetic data before touching existing user data.
- [ ] Build: move expensive work off the UI thread, serialize writes and test locking during active work. Protect against stale callbacks after unlock.
- [ ] Build: compare measurements, document the storage decision and list unresolved risks. Require separate approval before replacing the storage engine.
- [ ] Build: run [foundation checks](SPEC.md#foundation-acceptance-checks), build the debug APK and give the user a Pixel 8a checklist. Record automated results and user-reported findings separately.

## Milestone 4 — Home, editors and Settings

Pause before app changes until the user approves implementation.

- [x] Record design direction, behavior and acceptance checks.
- [ ] Build: preserve existing vault records, add date notes and local times, support editing and confirmed deletion from Home and Past, and limit birthday edits to the birthday.
- [ ] General: recycle Home and Contacts rows, refresh changed IDs and verify large-list performance against foundation measurements.
- [ ] General: build shared themed sheets, calendar, time picker and animations. Apply them to dates and contacts.
- [ ] General: update the logo, appearance controls, defaults, Settings categories and optional bottom tabs. Coordinate shared resources with the editor work.
- [ ] Build: review integration, run automated checks and build the APK. Give the user a Pixel 8a checklist from [SPEC.md](SPEC.md).

## Deferred GitHub presentation

Decide README and banner changes with the user later. Proposed banner: black background, white bookmark, small black **m**.
