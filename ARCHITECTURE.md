# Muna architecture

Use Rust by default for new business rules and native Android for the interface and operating system integration. Choose each language by responsibility. There is no Rust percentage target. Move existing behavior incrementally, with tests at each step.

## Current implementation

- [Rust core](core/src/lib.rs) calculates local day differences, annual birthdays and workout split rotation. [Rules.java](app/src/main/java/app/muna/Rules.java) exposes the JNI calls for migration, ordered results and record edits. Workout tracking remains planned.
- [MainActivity](app/src/main/java/app/muna/MainActivity.java) coordinates authentication, lifecycle, navigation and screen refreshes. [VaultSession](app/src/main/java/app/muna/VaultSession.java) owns unlocked records and publishes edits after [Vault](app/src/main/java/app/muna/Vault.java) completes encrypted atomic replacement.
- Dates and contacts share an encrypted version 2 document with `records` and a monotonic `nextId`. [Rust](core/src/records.rs) validates and converts legacy arrays. Contact edits and deletes use stable IDs. Array positions are local to each render. On open Rust emits the ordered projection followed by every record's ID and six nullable UTF-8 texts. Edits return the full projection and only the added or replaced row; deletes return no rows. [Records](app/src/main/java/app/muna/Records.java) checks the edit identity and builds a fresh array sharing unchanged row objects. Android publishes it after durable replacement. The serialized document still crosses JNI in full.
- [VaultWork](app/src/main/java/app/muna/VaultWork.java) serializes vault operations across activity recreation. Lock drops the UI snapshot, revokes outstanding work and suppresses old callbacks. A save past its final cancellation check may finish before key cleanup and the next unlock.

- [Search](app/src/main/java/app/muna/Search.java) builds a lowercase index and filters the Rust projection on the serial vault worker. Both lists reuse one index per `Records` snapshot and localized birthday label. Each list tracks its latest query. Clearing restores the full projection immediately and invalidates pending results. The UI and worker synchronize access to lazily decoded record text.

## Target responsibilities

| Module | Owns |
| --- | --- |
| Android UI (`app/`) | Screens, navigation, themes, accessibility, animations, localized formatting and reusable controls. |
| Android platform (`app/`) | Lifecycle, system authentication, Keystore, device clock and time zone, app-private files and any future notifications. |
| Vault session | One owner for unlock state, work ordering, durable writes, locking and error handling. Keep key use close to platform cryptography. |
| JNI adapter | Translate validated, bounded requests and results between Java and Rust. Keep Android types out of business rules. |
| Rust core (`core/`) | Record validation, identity, calendar and contact rules, sorting, search, workout history and statistics. Portable backup sealing and opening live in `core/src/backup.rs`. |

Keep the activity focused on lifecycle and UI events. Add modules when behavior needs them. Keep portable rules usable in host tests without Android. Avoid parallel Java and Rust implementations of the same rule.

## How an edit should work

1. The UI submits a change by stable record ID. A birthday refers to its owning contact. Never persist a second birthday entry. Keep private notes out of Home results.
2. The current unlocked session serializes changes against the latest committed state. The core validates each change. Pass explicit local dates and clock inputs for deterministic rules, including leap days and time-zone changes.
3. Run parsing, bulk calculations, encryption and disk work off the UI thread. Return only the fields the screen needs. Batch JNI calls by operation when measurements justify it. Include marshalling and copying in comparisons.
4. Publish changes after durable success. Update affected rows by ID and preserve scroll position. A failure leaves the last committed state available. Ignore callbacks from expired sessions, including after a fresh unlock.

## Storage evolution

Rust owns version 2 serialization, ID allocation, add, replace and delete. Android sends the committed document and one draft, then uses the returned index and ID to refresh its view data after durable save. The unlocked session keeps a UTF-8 document alongside the view data. It clears the byte buffer on replacement and close.

Keep existing encrypted files for this milestone. Host edits at 10,000 records cost about 40 ms before encryption and rendering. Measure end-to-end Pixel saves and memory before considering indexed storage. A replacement requires separate approval, migration tests and protection for journals and temporary files.

## Rejected: full Rust interface rewrite

Keep the native Android interface. Replacing the screens with a Rust UI toolkit was considered and rejected. Reopen only if a measured delay appears that the platform layer cannot address.

- Save time is dominated by AES-GCM, the staged write, `sync`, read-back verification and document copies. None of that depends on the interface language, and the Rust edit is already the largest single stage at 10,000 records.
- Scrolling already holds the display rate with no missed deadline at 10,000 records, so the interface has no frame budget to recover.
- Keystore, `BiometricPrompt`, the system file picker, lifecycle, insets, input methods and accessibility stay Kotlin or Java no matter which renderer draws the screen, so the platform layer and its JNI boundary remain.
- Android accessibility trees remain uneven across Rust toolkits. Slint published one in late 2026 and several others provide none. Losing TalkBack, font scaling or localized date formatting would be a regression.
- A portable Rust vault would replace hardware-backed key unwrap with a password KDF, which is weaker and slower to unlock.

Cross-platform frameworks are rejected on maturity for this milestone. Exact is pre-1.0, ships no Android distribution and builds from a repository checkout.

See [SECURITY.md](SECURITY.md) for failure handling and [PLAN.md](PLAN.md) for sequencing.
