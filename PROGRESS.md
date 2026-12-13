# Secure date flow

The debug APK builds with the Rust countdown library for four Android ABIs. Home accepts a name and local date, sorts upcoming dates, and separates past entries. Android Keystore protects the vault key with per-use system authentication. The app writes AES-GCM ciphertext to app-private, backup-excluded storage.

## Emulator evidence (Android 15, API 35)

- Unlocked with the test device PIN. Saved a date for today and saw `Today` on Home.
- Force-stopped and reopened the app. Cancelling the system prompt showed `Muna is locked` and no date. Authenticating again restored the saved date.
- Returned after 62 seconds on the launcher. Muna required another unlock.
- `cargo check --tests` passed. Android's Rust countdown ran through the app; host Rust unit tests have not run.

## Next checks

Pixel 8a: the debug APK installed and launched successfully. The user confirmed the app works on the phone; individual authentication and privacy checks were not reported separately.
Both Rust unit tests passed on the Pixel 8a (arm64 Android): countdown across a date boundary and workout split wraparound.

Verify biometric unlock, immediate screen-lock handling and recent-app privacy on a physical device before release. Backup and restore are not implemented; losing the device key loses access to saved dates. Next feature milestone: Home and Contacts.
