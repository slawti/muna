# Muna progress

**Milestone 7 complete for the agreed scope.** Next session: [extend Muna Benchmark on Pixel 8a](PLAN.md#next-session-phase-2--pixel-8a-performance). The new automated measurements are pending.

## Save path review (2026-12-24, host only, unmeasured)

Reading the edit path found four costs the earlier "one Rust pass" note did not cover. [records.rs](core/src/records.rs) serializes the edited document and then parses it again through `view_at` to build the blob, so one edit makes two validation and ordering passes. [VaultSession.update](app/src/main/java/app/muna/VaultSession.java) decodes every row for a one-row change, while `refreshDay` already reuses rows when IDs match. [Vault.save](app/src/main/java/app/muna/Vault.java) allocates the ciphertext, a second copy to prefix the IV, and a third full read of the staged file for the comparison SECURITY.md requires.

No code changed and no timing was taken. Candidates are queued in [PLAN.md](PLAN.md#save-path-candidates-unmeasured). The 41.58 ms median desktop edit at 10,000 records bounds the Rust side of those changes. A full Rust interface rewrite was evaluated and rejected in [ARCHITECTURE.md](ARCHITECTURE.md#rejected-full-rust-interface-rewrite).

## Search responsiveness and unlock stages (2026-12-19)

Pixel 8a: user confirmed the Rust view build passed its checklist. Unlock felt faster but still had a delay. First search stalled text entry. After indexing and filtering moved to the serial vault worker, the user approved the updated build, including search, header alignment, wider cards and OLED contrast. Device latency remains unmeasured for this build.

Local checks: rapid input and clear tests passed at 100 and 10,000 records. Encrypted JVM checks, fixture and list tests, 28 Rust tests, debug and benchmark builds and debug unit test compilation passed. Two Rust timing tests skipped.

Synthetic Windows host medians in ms (Temurin 17, SunJCE, warm file cache, ephemeral key, 30 warmups and 101 samples per size):

| Records | Read | AES-GCM decrypt | Rust view | Java decode | Total | First index | Home filter | Contacts filter |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 1,000 | 0.60 | 3.91 | 1.45 | 0.12 | 6.09 | 0.62 | 0.07 | 0.04 |
| 10,000 | 2.52 | 65.51 | 21.19 | 1.34 | 90.69 | 6.93 | 0.47 | 0.28 |

Total covers file read through decode. Search measured separately before moving work off the UI thread. Android authentication, Keystore, startup and rendering excluded.

## Rust view blob (2026-12-19, host only)

Unlock no longer rebuilds the whole document as a `JSONObject` tree. Rust now emits one binary blob per open and per edit: the ordered projection, then each record's ID and six nullable UTF-8 texts. `Records` in Java decodes it directly, so the previous redundant parse, the mirrored edit array and the per-row JSON lookups are gone. Validation, ordering and display fields come from one Rust pass, and Rust tests assert the blob against the previous projection.

Host timings, median: 1,000 records 1 ms for Rust view plus decode versus 5 ms for the old Java parse; 10,000 records 15 ms versus 38 ms. The 10,000-record Rust batch total is now about 19.6 ms, of which the 4 KB-per-record note fixture is a large part. `SearchTest`, `FixturesTest`, the encrypted JVM checks and 28 Rust tests pass. Debug APK built and installed. Device checks pending.

## Search, quiet list controls and fast scroll (2026-12-19)

Fast scroll was tried and removed: an accidental edge touch teleported the list. Replaced the filled “Add a date” and “Add a contact” buttons with one quiet header row at the top of each list: a borderless search field plus a small tinted “+”. Removed the Muna masthead from Home, so the search row now uses that vertical space; the lock button is gone and locking stays automatic. Search filters the tab in front of you; Home matches titles, times, notes and the words its rows display such as “birthday”. Lowercase search text is built once per search session, then each keystroke only scans it. Row order still comes from the Rust projection.

Unlock cost measured on the host at 10,000 records: Rust projection 9 ms, Java `JSONObject` parse of the same document 33 ms. The Java parse is the larger half at that size. Local checks: 27 Rust tests passed, two timing tests ignored, `SearchTest` passed under `java -ea`, debug APK built and installed on the Pixel. Device behaviour not yet confirmed.

## Theme contrast and clear all (2026-12-19)

Pixel 8a: user confirmed the darker dark mode, the lifted OLED blocks and both Clear all confirmations work. Clearing keeps theme and tabs and stays empty after restart.

Dark mode background deepened to `#121415` with `#1E2122` cards. OLED keeps pure black behind `#0F1112` blocks so cards and settings rows stand apart from the background. New Settings → Data screen with Clear all records: two destructive confirmations, each stating that every date, contact and note is deleted and reminding the user to export a backup first. Clearing restores an empty version 2 document through the same staged write as restore, so theme, tab visibility and exported files are untouched. Encrypted JVM checks now assert the clear survives a reopen. Debug APK built; Pixel checks pending.

## First unlock prompt (2026-12-19)

Pixel 8a: user confirmed the welcome prompt appeared after a fresh install, stayed dismissed and restored records persisted after restart.

Debug and benchmark APKs built. 27 Rust tests passed; two timing tests skipped. Encrypted JVM tests confirmed a new vault triggers the welcome flag and reopening an empty vault skips it. TalkBack and 200% font checks removed from this milestone at user request.

## Pixel 8a restore UI (2026-12-19)

User confirmed the offline checklist passed. Wrong password, damaged file, Back at confirmation and locking before confirmation preserved the original date. Confirmed replacement loaded the synthetic records, which survived restart. Restoring the original export also passed. The user requested more restore choices for a future update.

## Restore preparation (2026-12-19, host only)

27 Rust tests passed, two timing tests ignored. Encrypted JVM checks and FixturesTest passed. Debug APK built (SHA-256 `1D0A4399BE0C9EF3BCD33D9C437EF75287F5542BF43747D6F37E389A5A4E8DE6`); its only requested permission is USE_BIOMETRIC. Lint reported 20 warnings and one GestureBackNavigation error. Lint ignores the activity's explicit opt-out. Check Back gestures on the Pixel.

Generated `valid.muna` and `damaged.muna` under `app/build/outputs/pixel/` using the synthetic 100-record fixture and test password `muna-test`. Host JNI reopened the first byte-for-byte and rejected the second after a final-byte change.

## Idle lists and backup checks (2026-12-19)

Pixel 8a, Android 17, user completed the updated [benchmark](PERFORMANCE.md#automated-pixel-benchmark) at 17:50:49. APK SHA-256 `3DB75C9635F9397679B0F7A6208DC6D4598199D46DB012E0FF78EF0252CCBCC7`. Home and Contacts each produced zero frames and zero missing samples over ten idle seconds at 10,000 records. All 7,089 measured scrolling frames met their deadlines. No missing samples.

Save median/p95 in ms: 100 records 16.68/25.00, 1,000 records 25.92/35.21, 10,000 records 105.84/167.19. Process peak RSS reached 484,072 KiB before backup checks.

The 100-record synthetic backup reopened byte-for-byte. Wrong password and a changed final byte each caused rejection. The session still held 10,000 records. This in-memory test skipped file selection, restore confirmation and replacement. Local checks: 27 Rust tests and encrypted JVM checks passed. Debug and benchmark APKs built.

## Milestone 7 — isolated benchmark (2026-12-19)

Local checks: 27 Rust tests passed, two timing tests ignored. Encrypted JVM checks passed. `core/tests/FixturesTest.java` passed JNI projection and edit checks at all three sizes. Debug and benchmark APKs built.

User completed one [benchmark run](PERFORMANCE.md#automated-pixel-benchmark) on Pixel 8a, Android 17. Base `e53af93` plus working changes, benchmark APK SHA-256 `340D9CB23787FAB2C3B2535FB30E46BB83D041690790C758D132B7AD9998481B`. Five warmups and 30 measured encrypted title edits per size, ten seconds scrolling per list. Times are median/p95 in ms.

| Records | Save to frame commit | Home frame | Home late | Contacts frame | Contacts late | Process peak RSS (KiB) |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | 15.24/19.35 | 5.81/8.70 | 0/1193 | 5.85/8.57 | 0/1184 | 252548 |
| 1,000 | 25.14/33.00 | 6.36/9.09 | 1/1192 | 5.78/8.02 | 1/1185 | 294012 |
| 10,000 | 96.34/112.85 | 6.23/9.06 | 0/1192 | 6.39/8.88 | 0/1184 | 493660 |

Zero missing samples. At 10,000 records p95 exceeded the provisional 100 ms target. Profile save stages before changing storage. Peak RSS includes fixture setup and prior sizes. Bytes written, physical presentation, display settings and time zone unavailable.

### Smooth Display comparison (2026-12-19)

User repeated the same benchmark with Smooth Display off (60 Hz cap), Battery Saver off. Recent presentation intervals clustered at 16.7–16.8 ms versus 8.3–8.4 ms with Smooth Display on. One late frame in 3,576 samples versus two in 7,130. Zero missing samples. Same process, so peak RSS carried over.

| Records | Save median/p95 ms | Home median/p95 ms | Contacts median/p95 ms | Late frames |
| ---: | ---: | ---: | ---: | ---: |
| 100 | 16.68/34.30 | 6.77/10.28 | 7.56/10.35 | 1 Contacts |
| 1,000 | 33.39/36.26 | 7.12/10.27 | 7.49/10.22 | 0 |
| 10,000 | 115.71/136.04 | 7.01/10.54 | 7.72/10.82 | 0 |

`gfxinfo` recorded zero new frames over ten seconds on the visible results screen in each mode and while asleep with Smooth Display on. CPU wakeups and battery drain remain unmeasured.

### Battery Saver (2026-12-19)

Pixel 8a, same APK and process. Android recorded Battery Saver on at 17:44:41, benchmark completion at 17:45:59 and Battery Saver off at 17:46:04. Presentation intervals clustered at 16.7–16.8 ms. Two late frames in 3,576 samples, zero missing. Peak RSS carried over.

| Records | Save median/p95 ms | Home median/p95 ms | Contacts median/p95 ms | Late frames |
| ---: | ---: | ---: | ---: | ---: |
| 100 | 17.10/32.59 | 6.52/10.43 | 7.24/9.49 | 1 Home |
| 1,000 | 33.38/37.76 | 6.96/10.12 | 7.30/10.63 | 1 Home |
| 10,000 | 115.07/176.02 | 7.09/10.50 | 7.65/10.04 | 0 |

At 10,000 records, median save time was within 1 ms of manual 60 Hz. Save p95 was 39.98 ms higher. One run per mode with different charging conditions cannot establish the cause. No energy measurement.

## Milestone 7 — adaptive refresh (2026-12-17)

Added per-view high frame rate requests for Android 15+. Debug APK built and 27 Rust tests passed. Installed and checksum verified on Pixel 8a (Android 17, API 37). User confirmed scrolling and motion feel smooth. Frame timing, idle and Battery Saver checks remain pending. See [adaptive refresh checks](PERFORMANCE.md#adaptive-refresh-checks).

User reported touching calendar outlines. Inset each day background by 2dp while preserving full cell tap targets. User confirmed the fix works on Pixel 8a. Latest pushed commit: `1558f97`.

## Milestone 6 (2026-12-17)

27 Rust tests passed (14 library, 10 backup format, 3 legacy), plus GNU check and formatting. Encrypted JVM checks passed, now covering restore (invalid document and failed staging preserve the vault byte-for-byte, retry and reopen verified) and the JNI backup round trip (seal/open, wrong password, ciphertext bit flip). Four-ABI assembleDebug passed. APK installed in place on the Pixel 8a; checksum verified.

Pixel 8a (user-reported): after installation the user confirmed the backup flows work. Individual checks were not itemized; cross-device restore on a second device, lock mid-flow and the wrong-password path remain unreported.

New dependencies: argon2 0.5, aes-gcm 0.10, getrandom 0.2 (RustCrypto stack, MIT/Apache-2.0, 26 transitive crates in the lockfile). Defaults: Argon2id 64 MiB / 3 passes / 1 lane; header authenticated as AAD; KDF bounds enforced before derivation. Host timing (Ryzen 5 7520U, release GNU, 153-byte document): seal 172.7 ms, open 174.2 ms. Pixel cost unmeasured.

Restore replaces all records only after a confirmation showing both counts, then re-encrypts under the current device key through the existing staged atomic write. Backup files contain records only, never keys. The file picker counts as background time: finishing it after one minute relocks the app and discards the pending flow.

## Milestone 4 (2026-12-17)

17 Rust tests, GNU check, formatting, encrypted JVM migration/retry/reopen tests including local time and date notes, ListRowsTest (10,000 rows), SettingsColorTest and four-ABI assembleDebug passed. Run the two Java assertion tests with `java -ea` after compiling them alongside ListRows.java and SettingsColor.java. No device results yet. Follow [SPEC.md](SPEC.md#milestone-4-acceptance-checks).

Desktop JNI benchmark below, version 2 edit median/p95 ms: 100 records 0.40/1.05, 1,000 records 2.96/3.96, 10,000 records 41.58/52.38 (foundation 40.18/44.36). Legacy batch median at 10,000: 7.30 ms. Android rendering and encrypted storage excluded. List adapters refresh visible rows after writes using stable IDs.

Install in place. Earlier readers reject dates containing the new optional time or notes fields. Do not downgrade, uninstall or clear storage.

### Pixel-reported fixes (2026-12-17)

User reported: calendar days missing or misplaced in some months; delete confirmation showed an Expand action and reused the delete button position; Settings tab kept the last category open. Fixed: calendar rows now use equal-weight columns without horizontal scrolling; confirmation is a centered sheet with a red destructive button, separate Cancel below and no Expand; tapping the Settings tab returns to the category list. Rebuilt and installed in place. Layout fixes have no headless test seam; device recheck pending.

Pixel 8a (user-reported): after the fixes, the user confirmed everything works. Individual checks were not itemized; TalkBack, 200% font and large-vault timings remain unreported.

## Foundation status

### Rust record edits (2026-12-17)

The encrypted JVM checks passed again after the move to Rust, including a failed edit followed by a successful retry and reopen.

Pixel 8a (user-reported): existing records, contact creation, editing and deletion, adding dates and persistence after restart all passed. Large-vault timings and peak memory remain unmeasured on the device.

16 Rust tests, check, formatting and four-ABI debug build passed. Desktop JNI benchmark command and host as below (`dd39a5b` plus working changes). Version 2 contact edit, 20 warm-ups and 101 samples, median/p95 ms: 100 records 0.31/0.40, 1,000 records 2.22/2.57, 10,000 records 40.18/44.36. Includes JNI copies, input and output validation, mutation, serialization and sorting. Excludes encryption, file sync, Java view updates and rendering. No prior equivalent edit measurement. Repeated legacy batch median at 10,000: 7.13 ms versus 6.96 ms previously. Retain current storage pending device timing and peak memory measurements.

### Background vault work (2026-12-17)

14 Rust tests and the four-ABI debug build passed. The encrypted JVM test below verified two ordered saves, cancellation before replacement, skipped queued work, cleanup before the next open and suppression of old callbacks.

Pixel 8a (user-reported): rapid saves, locking immediately after Save, record integrity after unlock, reauthentication after 65 seconds in the background and responsiveness during saves all passed. No device timings were collected.

### Stable record IDs (2026-12-17)

14 Rust tests passed, plus GNU `cargo check --tests`, formatting and the four-ABI debug build. `core/tests/Migration.java` passed on the desktop JVM using synthetic AES-GCM data and an ephemeral wrapping key. Covered duplicate contacts, retry after failed staging, abandoned stage, reopen after replacement, edits after index shifts, deleted IDs, unsupported versions and ciphertext corruption. Rust tests checked field preservation, duplicate IDs and migration retries. Limits: 16 MiB legacy, 20 MiB version 2, 100,000 records. Physical disk exhaustion and power loss remain unverified.

Pixel 8a (user-reported): migration, existing records, independent edits to same-name contacts, deletion and restart passed.

Reproduce from the project root after the [GNU setup](AGENTS.md). The desktop test uses the Gradle cache's `org.json:json:20180813` JAR. If absent, set `$json` to a local copy of that JAR.

```powershell
cargo build --release --manifest-path core/Cargo.toml --locked
$json = (Get-ChildItem "$home/.gradle/caches/modules-2/files-2.1/org.json/json/20180813/*/json-20180813.jar").FullName
$cp = "$json;$env:ANDROID_HOME/platforms/android-36/android.jar"
$src = 'app/src/main/java/app/muna'
javac -cp $cp -d core/target/migration "$src/Backup.java" "$src/Records.java" "$src/Rules.java" "$src/Vault.java" "$src/VaultSession.java" "$src/VaultWork.java" "$src/Search.java" app/src/benchmark/java/app/muna/Fixtures.java core/tests/Migration.java core/tests/FixturesTest.java core/tests/SearchTest.java
java -ea '-Djava.library.path=core/target/release' -cp "core/target/migration;$cp" app.muna.FixturesTest
java -ea '-Djava.library.path=core/target/release' -cp "core/target/migration;$cp" app.muna.SearchTest
java -ea '-Djava.library.path=core/target/release' -cp "core/target/migration;$cp" app.muna.Migration
```

### Earlier foundation checks

- Documentation complete: [architecture](ARCHITECTURE.md), [security](SECURITY.md), [performance](PERFORMANCE.md) and [acceptance checks](SPEC.md#foundation-acceptance-checks).
- Windows host tests work with the [GNU toolchain](AGENTS.md). All five original tests passed. Default MSVC `cargo check --tests` passed; default `cargo test` still lacks `link.exe`. The debug APK build passed with all four native targets up to date.
- The GNU installation succeeded but rustup's automatic self-update failed. Restored the missing `rustup.exe` hard link to the shared proxy and verified `rustup show`. MSVC remains the default with all four Android targets installed.
- Earlier emulator results below are historical. All new manual device checks belong to the user on their Pixel 8a.

### Rust validation and ordering (2026-12-17)

12 tests passed, GNU `cargo check --tests` and formatting passed. Debug APK built for four ABIs and installed with `adb install -r` on Pixel 8a. The validator rejects unknown fields, malformed records and arrays above 16 MiB or 100,000 records before saving. Encryption and file format unchanged.

Pixel 8a (user-reported): unlock, existing data, date placement, birthday and note edits, contact deletion and persistence after restart all passed. No device timings reported.

Desktop JNI comparison on the baseline host, JDK 17, release GNU Rust, `dd39a5b` plus working changes. Fixed 2024-03-01, synthetic mixed records including 4 KiB notes. 20 warm-ups, 101 samples. All indices and countdowns matched. Median / p95 µs per dataset:

| Records | Per-row | Batch |
| ---: | ---: | ---: |
| 100 | 300 / 485 | 60 / 67 |
| 1,000 | 879 / 1,251 | 626 / 906 |
| 10,000 | 3,990 / 4,854 | 6,961 / 7,115 |

Per-row uses pre-extracted ISO strings. Batch includes UTF-8 copying, validation, sorting and result transfer. Large datasets remain slower even after switching to single-pass object parsing. Results exclude Android UI, storage and Java JSON construction. Peak memory and device timings unavailable.

```powershell
cargo +stable-x86_64-pc-windows-gnu build --locked --release --manifest-path core/Cargo.toml --features host-bench
javac -d core/target/bench app/src/main/java/app/muna/Rules.java app/src/main/java/app/muna/Records.java core/tests/Benchmark.java
java '-Djava.library.path=core/target/release' -cp core/target/bench app.muna.Benchmark
```

### Pixel 8a baseline (user-reported, 2026-12-17)

The user reported that the manual checklist passed on the pre-refactor debug build: authentication, dates, contacts, persistence, relocking and responsiveness. No device timings were collected. Repeat after the Rust migration.

### Rust host baseline

2026-12-17, `dd39a5b` plus `core/tests/legacy.rs`, Ryzen 5 7520U, Windows 11 Pro 26200, GNU Rust 1.100.1. Eight tests passed. Release timing test passed separately:

```powershell
cargo +stable-x86_64-pc-windows-gnu test --manifest-path core/Cargo.toml --release --test legacy -- --ignored --nocapture
```

Warm median / p95 in nanoseconds per dataset. Fixed 2024-03-01 UTC, 10 warm-ups, 101 samples, 100,000 / record count repetitions per sample. Each ten records supply five dates and four birthdays. Each sample checks output after timing.

| Records | Countdown | Birthday recurrence |
| ---: | ---: | ---: |
| 100 | 11 / 11 | 9.4 / 9.4 |
| 1,000 | 94 / 94 | 93 / 94 |
| 10,000 | 890 / 910 | 940 / 940 |

Inputs are precomputed alongside synthetic legacy JSON. This baseline isolates optimized Rust loops. See the separate [JNI comparison](#rust-validation-and-ordering-2026-12-17) and [Pixel steps](PERFORMANCE.md#pixel-8a-timing-checklist-user-run).

## Historical builds before the Rust migration

The following results describe earlier builds. The GNU toolchain now runs host tests on Windows.

### Secure date flow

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

- The debug APK built and installed in place on the Pixel 8a. A cold launch succeeded.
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
