# Muna performance plan

## Current status

The [Pixel 8a benchmark](PROGRESS.md#milestone-7--isolated-benchmark-2026-12-19) recorded two late frames in 7,130 samples with Smooth Display on and one in 3,576 with it off. Save p95 at 10,000 records reached 112.85 ms and 136.04 ms respectively. The results screen produced zero frames over ten idle seconds in both modes. [Battery Saver](PROGRESS.md#battery-saver-2026-12-19) held scrolling near 60 Hz with two late frames in 3,576 samples and a 10,000-record save p95 of 176.02 ms. [Home and Contacts](PROGRESS.md#idle-lists-and-backup-checks-2026-12-19) each produced zero frames over ten idle seconds. Energy use remains unmeasured.

## Phase 2 Pixel profiling

The Pixel results above predate the Rust view and background search changes. Establish a new baseline before tuning. Extend the [existing harness](#automated-pixel-benchmark) in `app.muna.benchmark` only. Use synthetic data and aggregate timings. Never log records, queries, passwords or keys. Leave the regular app and its backups untouched.

1. **Launch and unlock.** Prepare each dataset outside timing and reopen it through the normal authenticated path. Measure cold launch to the lock screen separately. From authentication success to the first populated Home frame, split queue wait, key unwrap, file read, decrypt, Rust validation and ordering, JNI transfer, Java decode, layout and frame commit where observable. The user performs system authentication. Report repeated in-session reads separately from real unlocks.
2. **Search.** On both lists measure first character to visible text separately from first matching frame. Split worker wait, index build, filtering and list redraw. Repeat with a warm index, rapid input, clearing, zero matches and edits during search. Check result IDs and order, including birthdays and Past. Flag any stale results.
3. **Writes.** Add, edit and delete dates and contacts, including long notes. Split queue wait, Rust edit, view decode, encryption, staging, sync, verification, replacement and visible update. Verify persistence after reopen.
4. **Interaction and resource use.** Time tab switches, editor and picker opening, theme changes, scrolling, minute refresh and idle periods. Track frame deadlines, missed samples, peak RSS, allocations, GC, CPU and bytes written where available. Compare display modes and Battery Saver separately.
5. **Backup and recovery.** Time synthetic export, open and replacement separately. Check round trips, wrong passwords, corruption and cancellation. Keep system pickers, authentication, screen lock and interruptions user-assisted where required. Preserve the existing security checks.

Use the repeatable measurement rules below. Start with 5 warmups and 30 timed samples per repeatable operation per size. Report cold runs and expensive operations separately with actual sample counts. Record unavailable stages and any timing overhead. Validate outputs before accepting timings. Rank repeatable bottlenecks by visible delay and frequency at realistic sizes, with 10,000 records as a stress case. Compare one change at a time against the same setup.

## Baseline first

The [Rust baseline](PROGRESS.md#rust-host-baseline) covers countdown and recurrence. Vault work runs on a serial worker. Profile queue delays, Rust edits, encryption, staged file verification and list refresh separately to explain save latency.

## Initial targets

Treat these as provisional Pixel 8a targets. Record actual results before setting regression thresholds.

| User action | Measurement | Target |
| --- | --- | --- |
| Cold launch | Process launch to first visible lock screen, excluding authentication | Under 500 ms |
| Warm tab switch | Tap to first frame showing the selected content | Under 100 ms |
| Ordinary edit | Save to durable success and visible update | Under 100 ms |
| Scrolling and motion | Frame interval at the active display rate; count missed frames | 8.33 ms at 120 Hz, 16.67 ms at 60 Hz |
| Idle | CPU and wakeups while settled or backgrounded | Near-zero CPU, no continuous polling |
| Offline operation | Network requests | Zero |

## Optimization phases

Projected effect at 10,000 records against the 2026-12-19 Pixel baseline of 112.85 ms median save and 484 MB peak RSS, plus the 90.69 ms host unlock. These are projections, not results. Each phase runs the same dataset and benchmark before and after, and counts only when the number moves.

| Phase | Save | Unlock | Peak RSS | Format change | Risk |
| --- | ---: | ---: | ---: | --- | --- |
| Baseline | 113 ms | 91 ms | 484 MB | - | - |
| 0 instrument | measured | measured | measured | no | none |
| 1 copies and passes | ~85 ms | ~80 ms | ~400 MB | no | low |
| 2 compression | ~45 ms | ~50 ms | ~250 MB | version bump | medium |
| 3 paged storage | ~10 ms | ~20 ms | under 150 MB | new engine | high |
| 4-6 startup, search, backup | - | -20 ms | - | no | low |

Phase 1 is bounded by the 41.58 ms median desktop edit, which caps what removing the second parse and the copies can return. Phase 2 shrinks every later stage at once by moving fewer bytes. Phase 3 is the only change that makes an edit cost stop growing with record count.

Phase 3 changes durability and failure handling. It needs a journal, interruption tests, a migration path and the approval described in [ARCHITECTURE.md](ARCHITECTURE.md#storage-evolution). Do not weaken Argon2id parameters, staged verification or `sync` to reach these numbers.

## Repeatable measurements

Run the [calendar benchmark](PROGRESS.md#rust-host-baseline) separately from the [JNI benchmark](PROGRESS.md#rust-validation-and-ordering-2026-12-17). The latter checks ordering and measures a version 2 contact edit. [Edit timings](PROGRESS.md#rust-record-edits-2026-12-17) exclude Android encryption, storage and rendering.

1. Generate deterministic synthetic datasets of 100, 1,000 and 10,000+ records. Mix past and upcoming dates, contacts with and without birthdays, repeated names, leap days and long notes. Include workout history once supported. Fix the clock and time zone for comparisons.
2. Automate host checks for correctness and benchmark optimized builds. Measure parsing, validation, sorting, recurrence, serialization and migration separately where available. Compare identical outputs. Keep dataset creation outside timed sections.
3. Measure end-to-end work on the user's Pixel 8a separately: unlock after authentication, scrolling, tab changes, edits and locking during a save. Include JNI conversion, encryption, file sync and rendering. Use synthetic data isolated from the user's vault. Agents must never use an emulator.
4. Record commit, build type, hardware, OS, dataset, operation, warm-up, run count and test command or steps in [PROGRESS.md](PROGRESS.md). Separate cold and warm runs. Report median and p95 with sufficient samples, plus peak memory, bytes written and missed frames where available. Mark unavailable data explicitly.
5. Compare before and after on the same setup. Investigate repeatable regressions. Keep correctness tests deterministic and separate from noisy timing checks. Host timings cannot establish device frame rates or Android Keystore latency.

## Automated Pixel benchmark

Build `./gradlew :app:assembleBenchmark`. Install `app/build/outputs/apk/benchmark/app-benchmark.apk` alongside Muna. Android isolates `app.muna.benchmark` storage and Keystore. Use Android 12+. Force-stop the benchmark before each run to reset process peak RSS. Open Muna Benchmark, authenticate and leave it foregrounded until the report appears. Backgrounding interrupts the run. The `MunaBenchmark` log tag contains aggregate results only.

The first authentication prepares 100 encrypted synthetic records. Tap Unlock and authenticate again whenever a size is ready (100, 1,000 and 10,000). The first three prompts after setup each start a measured reopen. Allow roughly 25 seconds each for the first two sizes and a minute for the last. A fresh launch starts setup again.

Unlock measures from system authentication success to the first Home frame commit callback. Open includes the worker queue, key unwrap, reading, decrypting, Rust/JNI, Java decode and UI dispatch. UI includes screen construction and frame commit. Each list gets one first-character search, a warm extension, a zero-match query and a clear. Text, data and frame are cumulative times from programmatic input to the next frame commit, adapter notification and result frame commit. Data can precede text. This excludes keyboard latency. Home runs first. With a shared index, Contacts measures reuse after Home; a user searching Contacts first still pays for index construction. Repeat complete runs to assess variation; single samples do not establish percentiles.

At each size, discard five warmups and time 30 title edits from submission through encrypted save and the UI frame commit callback. Physical presentation may follow later. Each list scrolls for ten seconds. FrameMetrics reports total frame duration and deadline overruns; missing callbacks are counted separately. Peak RSS includes setup and earlier sizes. Use the manual trace below for presentation intervals, cold launch and tab timing.

The benchmark also reports per-stage save medians. Rust measures `edit_at` internally. JNI is elapsed time around the native call minus Rust time, including copies, allocation, cleanup and draft clearing. Queue ends at worker entry; setup covers local date, minute and draft preparation. Decode includes constructing the next snapshot of rows. Encrypt includes IV packing, write includes opening the staged file, sync includes closing it, verify covers the ciphertext comparison and move includes the revocation check. UI spans replacement completion through publication and frame commit. These independent medians need not sum to the end-to-end median. Only the benchmark requests timings. Compare all three sizes; repeat apparent small-vault regressions before drawing conclusions. Peak RSS includes earlier datasets and cannot establish per-edit allocation costs.

Memory lines follow lock after setup and at the end of the run, unlock, first Home search, the 30 measured saves and each 10,000-record idle window. Java is used/committed `Runtime` heap, native is allocated/reserved `Debug` heap, RSS and peak come from `/proc/self/status`, and PSS is total PSS from `Debug.getMemoryInfo`. Sampled points lie outside timed windows; RSS is point-in-time and peak is cumulative.

The updated benchmark keeps the frame listener active after each 10,000-record scroll. It allows two seconds to settle, then counts frames and missing samples for ten seconds. It also checks a synthetic backup in memory after timing ends. The backup checks do not exercise Android file selection or replacement confirmation.

## Pixel 8a timing checklist (user-run)

1. Use a separate Android test profile with a screen lock and synthetic entries. Keep the personal vault untouched. Record the build, Android version, refresh rate, local date, time zone and actual record count. The host fixtures do not populate Android.
2. Capture an Android System Trace with frame timing. Force-stop Muna, launch it and measure launch to the lock screen. Measure authentication success to the first populated Home frame separately. Repeat cold launches separately from warm runs.
3. Warm up Home → Contacts → Home and a note edit five times. Measure 30 repetitions of each. Time tap to first updated frame. Trace file sync separately where visible. Scroll the same list for ten seconds and count missed frames. Report median and p95 per action, with any unavailable measurements marked.
4. Lock during a save. Check immediate privacy, unlock and verify the last committed state. Background for over one minute and verify authentication is required. Keep traces private and report aggregate results only.

### Adaptive refresh checks

On Android 15 and later, [Motion](app/src/main/java/app/muna/Motion.java) requests Android's high frame rate category on scrolling and animated views. Android controls the actual rate. Earlier versions keep platform defaults.

With Smooth Display enabled and Battery Saver off, trace Home and Contacts flings, Settings scrolling, tab transitions, sheet opening and calendar selection. Include ten seconds at rest. Check FrameTimeline for missed deadlines and actual presentation intervals during motion. The refresh overlay shows display Hz; use frame data to measure app FPS. Repeat with Smooth Display off.

On Pixel 8a, restore Smooth Display before enabling Battery Saver. Battery Saver automatically disables Smooth Display. Run unplugged, confirm Battery Saver stays active through completion, then reconnect. Compare against the manual 60 Hz baseline. USB charging can disable Battery Saver, so record its state before reconnecting. Restore the original settings.

## Decisions from results

- Keep blocking work off the UI thread. Measure queue delay and commit time separately. Never trade authentication, encryption or durable writes for speed.
- Compare per-row JNI calls with one batched operation, including memory and copy costs. Verify identical ordering and countdowns.
- During the redesign, recycle visible rows and update changed IDs. Verify bounded view counts, retained position and smooth scrolling with large collections.
- If whole-vault saves exceed measured budgets or memory limits, compare encrypted transactional storage against the current format. Record the trade-offs in [ARCHITECTURE.md](ARCHITECTURE.md) before selecting a migration.
