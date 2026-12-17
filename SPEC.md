# Muna acceptance examples

- On a cold start the app shows no personal information. Cancelling or failing system authentication leaves the vault closed. A phone lock or one minute in the background requires authentication again.
- After unlock, saving a date and restarting must show the same date after the next unlock. No plaintext records, keys beside records, personal logs, network permission, automatic vault backups, or recent-app previews.
- At 23:59 on December 31, January 1 is one local day away. At midnight it becomes Today. A one-time entry moves to Past the following day. Sort upcoming dates soonest first.
- A birthday recurs annually. For a February 29 birthday, use February 28 in non-leap years. Editing it on Contacts changes one Home item; notes remain on Contacts. Cancelling deletion preserves the entry.
- Completing the final split day returns to the first. Retrying the same completion cannot advance twice. Editing a template never changes past logs.
- A backup opens on another device using its password. Wrong passwords, damaged files, cancellation and interrupted writes must leave the existing vault intact. Replacing existing data requires a confirmed product decision.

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
- Date and contact editors share expandable sheets and the custom calendar. Select a distant year, cancel a picker, and check the previous draft. Check long notes, keyboard access, 200% text, TalkBack, disabled animations and all three themes on the Pixel 8a.
