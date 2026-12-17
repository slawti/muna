# Muna progress

**Next: architecture and performance foundation**, before the Home and Settings redesign. See [PLAN.md](PLAN.md) for the ordered checklist.

## Foundation status

- Documentation complete: [architecture](ARCHITECTURE.md), [security](SECURITY.md), [performance](PERFORMANCE.md) and [acceptance checks](SPEC.md#foundation-acceptance-checks).
- Implementation has not started. No baseline measurements or database selection yet. First resolve the Windows Rust linker issue and establish automated regression tests against the Contacts build.
- Earlier emulator results below are historical. All new manual device checks belong to the user on their Pixel 8a.

## Secure date flow

The debug APK builds with the Rust countdown library for four Android ABIs. Home accepts a name and local date, sorts upcoming dates, and separates past entries. Android Keystore protects the vault key with per-use system authentication. The app writes AES-GCM ciphertext to app-private, backup-excluded storage.

## Previous build: emulator evidence (Android 15, API 35)

- Unlocked with the test device PIN. Saved a date for today and saw `Today` on Home.
- Force-stopped and reopened the app. Cancelling the system prompt showed `Muna is locked` and no date. Authenticating again restored the saved date.
- Returned after 62 seconds on the launcher. Muna required another unlock.
- `cargo check --tests` passed. Android's Rust countdown ran through the app; host Rust unit tests have not run.

## Previous build: Pixel 8a

The debug APK installed and launched successfully. Before the redesign, the user confirmed fingerprint unlock, immediate relock after locking the phone, and recent-app privacy on the Pixel 8a.
Both Rust unit tests passed on the Pixel 8a (arm64 Android): countdown across a date boundary and workout split wraparound.

Backup and restore are not implemented; losing the device key loses access to saved dates.

## Redesigned build: build and resource checks

- `:app:assembleDebug` and `cargo check --tests --manifest-path core/Cargo.toml` passed. Host `cargo test` could not link because `link.exe` is unavailable.
- The light and dark resource colors for body text, secondary text, countdowns, primary actions, and selected tab labels measured at least 6:1 contrast against their backgrounds.

## Redesigned build: Android 15 emulator (API 35)

- At 200% font scale in portrait, unlocked with the system PIN and saw the empty Home state. Switched through all four tabs and checked the selected tab and each placeholder.
- Used the editor and date picker to save dates before, on and after today. Home showed Today above the event name and date, then 1 day left and 3 days left in order. Yesterday appeared under Past.
- Scrolled to Past, switched to Contacts, and returned to the same Home scroll position. Add a date and the bar stayed in place.
- Force-stopped and reopened the app. Home and its tabs stayed hidden until authentication restored the saved date. Reopened Home in dark mode; locking from Settings and cancelling authentication left only the lock screen.
- No redesigned-build Pixel 8a or TalkBack checks yet. The one-minute background timeout and an in-place upgrade from a previous install were not exercised in this run.

## Appearance build

- The debug APK built and installed in place on the Pixel 8a. A cold launch succeeded. Physical-device checks beyond launch are pending for this build.
- On the API 35 emulator at 200% font size, the upgrade retained previously saved dates. Light, Dark, and OLED black were selectable in Settings. A preset applied immediately; a malformed custom color disabled Apply, and a valid hex color produced a preview.
- OLED mode and the custom accent persisted across force-stop and PIN unlock. The locked UI contained neither tabs nor dates. Scrolled Home returned to the same past entry after switching tabs, including with system animations disabled.
- The user confirmed verification of the appearance build. Individual device checks were not itemized.

## Contacts build

- `:app:assembleDebug` and `cargo check --tests --manifest-path core/Cargo.toml` passed. Host tests could not link without `link.exe`.
- Android 15 emulator (API 35, x86_64): all five Rust tests passed, including year rollover, February 29 and March 1.
- Saved a contact with a birthday today and a private note. Home showed Today and one birthday without the note. Renaming the contact updated that same countdown.
- A cold restart showed only the lock screen. PIN unlock restored the birthday and the note remained on Contacts. Cancelling deletion preserved the contact. Confirming deletion removed both contact and countdown.
- Pixel 8a: in-place installation succeeded. The user confirmed the Contacts build works. Individual checks and TalkBack results were not reported.

## Home and Settings redesign

- Recorded the selected behavior in [SPEC.md](SPEC.md), shared style in [DESIGN.md](DESIGN.md) and remaining work in [PLAN.md](PLAN.md). Documentation only; implementation awaits approval.
