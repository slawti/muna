# Muna acceptance examples

## Milestone 7 motion checks

- With 10,000 records, unlock and immediately type “birthday” in Home and Contacts. Check that letters appear promptly. Clear mid-search and verify late results never replace the full list. Check Search and + alignment, 16dp page margins and subtly lighter OLED cards and buttons on black.

- On Pixel 8a, check scrolling, tab transitions, editor sheets and calendar selection with Smooth Display on and off. Verify Battery Saver can limit refresh and idle screens stop producing continuous frames. Record frame timing per [PERFORMANCE.md](PERFORMANCE.md#adaptive-refresh-checks).

## Core behavior

- Open date and birthday calendars. Select a day beside today. Check for visible gaps between outlines in both directions, including the selected and today outlines. Verify all seven columns align with their weekday labels.

- On a cold start the app shows no personal information. Cancelling or failing system authentication leaves the vault closed. A phone lock or one minute in the background requires authentication again.
- After unlock, saving a date and restarting must show the same date after the next unlock. No plaintext records, keys beside records, personal logs, network permission, automatic vault backups, or recent-app previews.
- At 23:59 on December 31, January 1 is one local day away. At midnight it becomes Today. A one-time entry moves to Past the following day. Sort upcoming dates soonest first.
- A birthday recurs annually. For a February 29 birthday, use February 28 in non-leap years. Editing it on Contacts changes one Home item; notes remain on Contacts. Cancelling deletion preserves the entry.
## Future workout and backup checks

- Completing the final split day returns to the first. Retrying the same completion cannot advance twice. Editing a template never changes past logs.
- A backup opens on another device using its password. Wrong passwords, damaged files, cancellation and interrupted writes must leave the existing vault intact. Replacement semantics approved 2026-12-17: full replacement after explicit confirmation; merge deferred.

## Foundation acceptance checks

### Automated checks

- Rust assigns each new record an ID. Reject caller-supplied IDs, type changes, exhausted counters and edits to deleted IDs. A failed save leaves the prior record and ID counter intact. Retrying the draft succeeds once.

- Run the Rust tests on a host and build the Android debug APK. Preserve date ordering, leap-day recurrence, Past, contact-only notes and workout wraparound.
- Open synthetic legacy records containing duplicate names and dates. Migrate, save and reopen twice. IDs stay unique and stable. Editing one record after reordering changes only that record. Each birthday appears once.
- Reject malformed records, duplicate IDs and unsupported versions without overwriting input. Simulate failed writes and interruption before and after replacement. Reopening returns the complete old or new state. Retrying migration creates no duplicates.
- Submit two edits in succession. Both persist in order. Lock with a write pending, then unlock again. No stale result updates the UI or overwrites the newer session. Check cancellation and commit outcomes separately.
- Compare deterministic results on all [benchmark datasets](PERFORMANCE.md). Record timings and memory where measurable, missing evidence and the storage decision. Verify bulk processing and file writes stay off the UI thread.
- Compare save median, p95, stage medians and process peak RSS at 100, 1,000 and 10,000 records before and after changing edit handling. Investigate repeatable small-vault regressions. Check add, replace and delete against a full reopen, including IDs, order, private text and failed staging.
- Reject an edit even when it would remove or replace a malformed or duplicate row. After deletion, compare shifted birthday and Past indices with a fresh open. Keep the original document available until the encrypted replacement succeeds.
- Verify matching and changed ciphertext at the first and last byte, across buffer boundaries, with truncation and with extra bytes. Test JNI reconstruction for edits at the start and middle, repeated edits, deletion and append. Check that both lists share an index while the snapshot and localized birthday label match, and rebuild it after data or label changes.

### User checks on Pixel 8a

- Before testing, add a distinctive date and export the current records under a separate filename. In airplane mode, use local files. Cancel the picker, password sheet and replacement prompt with Back in separate attempts. Check that the distinctive date survives each cancellation, a damaged file, a wrong password and locking before confirmation. Confirm replacement only after checking the counts. The distinctive date should disappear and stay gone after restart.
- Open Muna Benchmark and authenticate for setup. Keep it foregrounded and unlock again when 100, 1,000 and 10,000 records are ready. Verify the final report shows unlock timing, first and warm search, zero matches and clear on both lists, save timing, frame counts, peak RSS, memory at lock, unlock, first search, save and idle, and backup PASS. Follow [PERFORMANCE.md](PERFORMANCE.md#automated-pixel-benchmark).
- At 10,000 records, expect two deliberate pauses. Check each ten-second idle sample for zero frames and zero missing samples. Confirm the synthetic backup checks pass. Test picker cancellation and locking separately.

- Use isolated synthetic data for migration and failure testing. Confirm authentication, retained dates and notes, contact edits and persistence after restart. Never use the personal vault for destructive tests.
- Check scrolling, tab changes and save responsiveness with a large dataset. Lock during an edit and verify immediate privacy, then unlock and check the last committed state. Repeat the one-minute background check.

## Milestone 4 acceptance checks

### Home and privacy

- Open an existing vault. A date without notes or time still works. Tap any upcoming or past date, edit its name, date, optional time and private notes, then save. After restart and unlock, exactly one updated record appears in the correct section. Notes stay inside the editor and encrypted vault.
- On the same local day, 09:00 sorts before 14:00. At 09:00 the first entry moves to Past while Home remains open. An untimed entry stays through the day and moves at midnight. Removing a time restores this behavior. Recheck on resume and clock or time-zone changes.
- Move a past date into the future and back. Delete either kind of one-time entry only after confirmation. Cancelling an edit or deletion leaves the saved record intact. A failed write preserves the prior vault.
- Tap a birthday on Home. Change its day or confirm removal of the birthday alone. The contact and private notes remain intact and hidden from the birthday editor. The annual rule above still applies.
- Lock while editing or picking a date. All private UI disappears immediately. Unlocking shows only saved changes.

### Appearance and navigation

- A fresh install uses Dark and Blue (`#44658B`). Upgrade preserves explicit theme and accent choices. Reset appearance restores Dark and Blue without changing tab visibility or vault data.
- Apply a preset, a visually selected color and a valid hex color. Each survives restart. Invalid hex cannot be applied. Verify readable previews, selected states and logo colors against [DESIGN.md](DESIGN.md).
- From Settings, open Appearance and Bottom navigation separately, then return with Back. Hide Contacts and Workout, restart, and restore them. Home and Settings remain accessible. Contact records and Home birthdays survive.
- Home and Contacts show one quiet header row at the top of the page: a borderless search field and a small “+”, with no separate app title bar. Type part of a title, name, time, note or a word the row displays (“birthday”) and confirm only matching rows remain, in the same order. Clear the field and confirm the full list returns. No-match shows “Nothing found”. Adding a date or contact still opens the editor. No manual Lock button appears; locking stays automatic. Dragging along the right screen edge must not jump the list.
- Date and contact editors share expandable sheets and the custom calendar. Select a distant year, cancel a picker, and check the previous draft. Check long notes, keyboard access, disabled animations and all three themes on the Pixel 8a.

## Milestone 6 acceptance checks

### Automated checks

- Rust round-trips a valid vault document through the backup format. Wrong passwords, header or ciphertext bit flips, truncation, bad magic, version or KDF identifiers, and out-of-bounds KDF parameters all fail without returning data. Password length bounds and the file size cap hold. The decrypted document passes version 2 validation before restore.
- The encrypted JVM checks cover restore: invalid documents and failed staging leave the prior vault byte-for-byte intact; retry succeeds; reopen shows exactly the backup records.
- Rust's view blob carries the same projection as before plus every display text, and Java rejects a truncated or oversized blob instead of showing partial rows.

### User checks on Pixel 8a

- After the first successful unlock of a fresh install, expect “Restore from a backup?” once. Start fresh, Back or cancelling the picker leaves Home open. Unlock again while empty and verify the prompt stays gone. Existing installs skip it. Restore remains available in Settings.
- On a separate fresh install, choose Restore backup from the prompt and verify the picker, password, replacement counts and restored records after restart.
- Use a test profile with synthetic records. Export with a password, pick a file location, and confirm the exported file opens after re-entering the password. A wrong password reports failure and changes nothing.
- Restore on a second device or fresh install: unlock first, pick the backup, enter its password, read the replacement counts, cancel once and verify nothing changed, then confirm and verify every record, note and time matches. Restart and unlock to confirm persistence.
- Lock during export or restore and verify all sheets close and no partial state appears after unlock. Finish the file picker within one minute or expect a relock; retry after unlocking.
- Verify the backup file contains no readable names or notes, and that no plaintext temporary file appears in app storage.
- Open Settings, then Data. Confirm Clear all records opens two warnings in turn, each naming what is deleted and reminding you to back up. Cancelling either leaves every record. Completing both clears the lists, keeps the theme and visible tabs, and stays empty after restart. Restore a backup afterwards.
