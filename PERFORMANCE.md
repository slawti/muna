# Muna performance plan

## Current status

The [Pixel 8a benchmark](PROGRESS.md#milestone-7--isolated-benchmark-2026-12-19) recorded two late frames in 7,130 samples with Smooth Display on and one in 3,576 with it off. Save p95 at 10,000 records reached 112.85 ms and 136.04 ms respectively. The results screen produced zero frames over ten idle seconds in both modes. [Battery Saver](PROGRESS.md#battery-saver-2026-12-19) held scrolling near 60 Hz with two late frames in 3,576 samples and a 10,000-record save p95 of 176.02 ms. [Home and Contacts](PROGRESS.md#idle-lists-and-backup-checks-2026-12-19) each produced zero frames over ten idle seconds. Energy use remains unmeasured.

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

## Repeatable measurements

Run the [calendar benchmark](PROGRESS.md#rust-host-baseline) separately from the [JNI benchmark](PROGRESS.md#rust-validation-and-ordering-2026-12-17). The latter checks ordering and measures a version 2 contact edit. [Edit timings](PROGRESS.md#rust-record-edits-2026-12-17) exclude Android encryption, storage and rendering.

1. Generate deterministic synthetic datasets of 100, 1,000 and 10,000+ records. Mix past and upcoming dates, contacts with and without birthdays, repeated names, leap days and long notes. Include workout history once supported. Fix the clock and time zone for comparisons.
2. Automate host checks for correctness and benchmark optimized builds. Measure parsing, validation, sorting, recurrence, serialization and migration separately where available. Compare identical outputs. Keep dataset creation outside timed sections.
3. Measure end-to-end work on the user's Pixel 8a separately: unlock after authentication, scrolling, tab changes, edits and locking during a save. Include JNI conversion, encryption, file sync and rendering. Use synthetic data isolated from the user's vault. Agents must never use an emulator.
4. Record commit, build type, hardware, OS, dataset, operation, warm-up, run count and test command or steps in [PROGRESS.md](PROGRESS.md). Separate cold and warm runs. Report median and p95 with sufficient samples, plus peak memory, bytes written and missed frames where available. Mark unavailable data explicitly.
5. Compare before and after on the same setup. Investigate repeatable regressions. Keep correctness tests deterministic and separate from noisy timing checks. Host timings cannot establish device frame rates or Android Keystore latency.

## Automated Pixel benchmark

Build `./gradlew :app:assembleBenchmark`. Install `app/build/outputs/apk/benchmark/app-benchmark.apk` alongside Muna. Android isolates `app.muna.benchmark` storage and Keystore. Use Android 12+. Force-stop the benchmark before each run to reset process peak RSS. Open Muna Benchmark, authenticate and leave it foregrounded until the report appears. Backgrounding interrupts the run. The `MunaBenchmark` log tag contains aggregate results only.

At 100, 1,000 and 10,000 synthetic records, discard five warmups and time 30 title edits from submission through encrypted save and the UI frame commit callback. Physical presentation may follow later. Each list scrolls for ten seconds. FrameMetrics reports total frame duration and deadline overruns; missing callbacks are counted separately. Peak RSS includes setup and earlier sizes. Use the manual trace below for presentation intervals, cold launch and tab timing.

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
