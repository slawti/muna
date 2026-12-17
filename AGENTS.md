# Working on Muna

Keep Android UI in `app/`, palette and typography in resources, and calendar and workout rules in `core/`. Pass local calendar dates to rules, never elapsed-hour approximations. Do not use plaintext placeholder storage or a bypass unlock. Track device evidence separately from build results.

Start with [PLAN.md](PLAN.md) and [PROGRESS.md](PROGRESS.md). Read [ARCHITECTURE.md](ARCHITECTURE.md) and [SECURITY.md](SECURITY.md) before implementation. Default to Rust for new business rules. Keep native Android UI, authentication and Keystore integration. Preserve existing vaults through incremental, tested changes.

Use [PERFORMANCE.md](PERFORMANCE.md) for reproducible measurements and [DESIGN.md](DESIGN.md) for shared UI controls. Keep these guides current as decisions change. Record acceptance checks in [SPEC.md](SPEC.md) and measured results in [PROGRESS.md](PROGRESS.md). Keep targets distinct from verified results.

Verified PowerShell commands from this directory:

```powershell
$env:ANDROID_HOME = "$home/dev/android-sdk" # Contains Android NDK 27.1.12297006
# Windows without link.exe: use GNU for host build scripts and tests in this shell.
rustup toolchain install stable-x86_64-pc-windows-gnu --profile minimal --no-self-update
$env:RUSTUP_TOOLCHAIN = 'stable-x86_64-pc-windows-gnu'
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
.\gradlew.bat :app:assembleDebug
cargo check --locked --tests --manifest-path core/Cargo.toml
cargo test --locked --manifest-path core/Cargo.toml
```

For changes to vault persistence or JNI, run the [encrypted JVM checks](PROGRESS.md#stable-record-ids-2026-12-17). For timing comparisons, use the [JNI benchmark](PROGRESS.md#rust-validation-and-ordering-2026-12-17). Keep `host-bench` disabled in Android builds.

## Testing rule for all agents

- Never start or use an emulator for testing. The user handles all manual testing on their Pixel 8a.
- For code changes, write or update automated tests, run local checks, and build the debug APK. Run `cargo test --manifest-path core/Cargo.toml` on a host with a working Rust linker. Report any blocked tests.
- After each app change, provide a short Pixel 8a checklist based on `SPEC.md`. Record device results in `PROGRESS.md` only after the user reports them.

## Goal-driven development

Give Build a goal in plain language. Build is the user's point of contact and owns the result.

1. **Agree on the outcome.** Inspect the repo read-only, then propose tasks, owners, and observable acceptance checks. Wait for the user's approval before making edits or assigning implementation.
2. **Route by difficulty and risk.** Use Explore for read-only searches and test discovery. Use General for well-defined implementation and tests. Build handles ambiguous decisions, authentication, vault changes, and work that could lose user data. Use each role's configured model. For a tiny task, Build can do it directly.
3. **Carry out the approved plan.** Give each worker its scope, relevant paths, and expected result. Parallelize independent tasks with one writer per file. Workers return findings or changes to Build without committing or pushing. Ask the user again if scope changes or a product decision is needed.
4. **Verify and report.** Build inspects the combined diff and runs the agreed local checks itself. Report what passed, failed, or remains untested; distinguish local results from the user's Pixel 8a observations. Commit only after relevant tests pass and the user approves the commit. Obtain explicit permission to push.
