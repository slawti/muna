# Muna performance plan

## Baseline first

No baseline has been measured. Current risks include copying and encrypting the entire JSON array on each write, synchronous disk work on the UI thread, per-row JNI calls and rebuilding every view. Measure each cost before choosing optimizations.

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

1. Generate deterministic synthetic datasets of 100, 1,000 and 10,000+ records. Mix past and upcoming dates, contacts with and without birthdays, repeated names, leap days and long notes. Include workout history once supported. Fix the clock and time zone for comparisons.
2. Automate host checks for correctness and benchmark optimized builds. Measure parsing, validation, sorting, recurrence, serialization and migration separately where available. Compare identical outputs. Keep dataset creation outside timed sections.
3. Measure end-to-end work on the user's Pixel 8a separately: unlock after authentication, scrolling, tab changes, edits and locking during a save. Include JNI conversion, encryption, file sync and rendering. Use synthetic data isolated from the user's vault. Agents must never use an emulator.
4. Record commit, build type, hardware, OS, dataset, operation, warm-up, run count and test command or steps in [PROGRESS.md](PROGRESS.md). Separate cold and warm runs. Report median and p95 with sufficient samples, plus peak memory, bytes written and missed frames where available. Mark unavailable data explicitly.
5. Compare before and after on the same setup. Investigate repeatable regressions. Keep correctness tests deterministic and separate from noisy timing checks. Host timings cannot establish device frame rates or Android Keystore latency.

## Decisions from results

- Keep blocking work off the UI thread. Measure queue delay and commit time separately. Never trade authentication, encryption or durable writes for speed.
- Compare per-row JNI calls with one batched operation, including memory and copy costs. Verify identical ordering and countdowns.
- During the redesign, recycle visible rows and update changed IDs. Verify bounded view counts, retained position and smooth scrolling with large collections.
- If whole-vault saves exceed measured budgets or memory limits, compare encrypted transactional storage against the current format. Record the trade-offs in [ARCHITECTURE.md](ARCHITECTURE.md) before selecting a migration.
