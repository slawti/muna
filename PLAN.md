# Muna milestones

Workspace: `C:\Projects\muna`. Track evidence in `PROGRESS.md`.

1. Establish the native Android shell, separate theme resources, draft bookmark mark, project documents, and Rust rule crate.
2. Deliver one secure round trip: unlock, add date, close, reopen, unlock, see the countdown. Verify failed authentication, background timeout, phone lock, and recent-app privacy.
3. Add Home, Contacts, Workout and Settings tabs with retained position. Implement contact-owned recurring dates, personal notes, Past, and confirmed deletion.
4. Redesign Home, editors and Settings using [DESIGN.md](DESIGN.md). See the work breakdown below.
5. Edit and reorder workout splits and exercises; record optional actuals. Keep history independent of template edits and finish retries.
6. Export and restore a portable, authenticated, password-encrypted backup. Confirm replacement semantics before enabling destructive restore.
7. Verify offline operation, accessibility, themes, responsiveness, encryption, and cross-device restore on Android hardware. Notifications are undecided; food tracking is out of scope.

## Milestone 4 — documentation first

Pause before app changes until the user approves implementation.

- [x] Record design direction, behavior and acceptance checks.
- [ ] Build: preserve existing vault records, add date notes and local times, support editing and confirmed deletion from Home and Past, and limit birthday edits to the birthday.
- [ ] General: build shared themed sheets, calendar, time picker and animations. Apply them to dates and contacts.
- [ ] General: update the logo, appearance controls, defaults, Settings categories and optional bottom tabs. Coordinate shared resources with the editor work.
- [ ] Build: review integration, run automated checks and build the APK. Give the user a Pixel 8a checklist from [SPEC.md](SPEC.md).

## Deferred GitHub presentation

Decide README and banner changes with the user later. Proposed banner: black background, white bookmark, small black **m**.
