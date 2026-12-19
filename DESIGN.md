# Muna Android design guide

These are [Milestone 4 targets](SPEC.md#milestone-4-acceptance-checks). The Rust migration kept the existing screens. See [progress](PROGRESS.md) for verified behavior.

## Identity and color

- Keep the bookmark silhouette. Use a black background, a white bookmark and a small black lowercase **m**. Keep the mark independent of the accent.
- Default to Dark with the existing Blue preset (`#44658B`). Preserve saved choices. Offer Light, Dark and OLED black.
- Use the existing dark canvas `#1B1D1E`, surface `#272A2B` and white primary text. Light uses white, `#F5F6F5` and black. OLED uses black surfaces with visible outlines.
- Use the accent for primary actions, selected days, active tabs and focus. Derive readable text and outline colors for each surface. Keep text contrast at least 4.5:1 and control boundaries at least 3:1. Pair color with labels, shapes or checkmarks.

## Layout and type

- Keep the nearest countdown prominent: 44sp serif countdown, 24sp serif title. Use 36sp serif page headings, 18sp sans-serif row titles and 15sp details. Use sentence case.
- Reuse 20dp page margins, 12dp card spacing and padding, and 16dp corners. Use flat surfaces and clear pressed, selected and keyboard focus states.
- Support 200% font size, scrolling and TalkBack. Keep touch targets at least 48dp. Give each Home row one accessible edit action with its name and date.

## Shared controls

Use 16dp side margins on list and Settings pages. Align Search and + with card content. OLED uses #141617 surfaces over black. Build and filter search indexes on the vault worker; clearing input restores all rows immediately.

Bind edits to stable record IDs. Keep drafts visible after a failed save and prevent duplicate submissions while saving. Refresh rows after the vault confirms the write. Discard drafts and pending UI callbacks on lock.

- **Lists:** keep one quiet header row at the top of each list: a borderless search field that filters the current tab and a single small “+” for the matching editor. No filled primary buttons inside list pages and no separate app title bar. Search matches date titles, times and notes on Home, names and notes on Contacts, and any fixed word the row itself displays. Build the lowercase search text once per search session, then filter on each keystroke. Clearing the field restores the full list. Row order always comes from the Rust projection. Leave the right screen edge free of fast-scroll overlays.

- **Home:** show countdown, name, local date and optional time. Keep notes inside the editor. Use the same tap behavior under Past. Birthday rows open a birthday-only editor.
- **Editors:** use an expandable bottom sheet with rounded top corners, title, labeled fields, Cancel and Save. Expand for the keyboard, long notes and pickers. Keep actions reachable without dragging. Separate destructive actions and confirm the named item.
- **Pickers:** use one in-app calendar for dates and birthdays. Include month navigation, direct year selection, a distinct today outline and a filled selection. Match the time picker to the sheet and device clock format. Cancelling a picker restores the draft.
- **Motion:** use the existing 180ms tab transition as the baseline for sheet slides and selection changes. Respect disabled animations. On lock, close all sheets immediately and clear private drafts. Keep system authentication under Android control.
- **Settings:** show a list of categories with a short current-value summary and a chevron. Back returns to the category list. Give each new category its own screen.
- **Appearance:** group theme choices, named accent swatches, a visual color picker and hex entry. Preview a countdown, selected tab and button together. Show invalid input inline. Offer Apply and Reset to defaults.
- **Bottom navigation:** keep Home and Settings visible. Give each optional destination a labeled switch. Keep icons and labels centered as tabs change. Hiding a tab changes navigation only.
- **Data:** keep the testing-only Clear all action on its own screen. State that every record is deleted, then require two destructive confirmations that repeat the warning and the backup reminder. Clear records only; leave theme, tab visibility and exported backups untouched.
