# Working on Muna

Keep Android UI in `app/`, palette and typography in resources, and calendar and workout rules in `core/`. Pass local calendar dates to rules, never elapsed-hour approximations. Do not use plaintext placeholder storage or a bypass unlock. Track device evidence separately from build results.

Verified PowerShell commands from this directory:

```powershell
$env:ANDROID_HOME = "$home/dev/android-sdk" # Contains Android NDK 27.1.12297006
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
.\gradlew.bat :app:assembleDebug
cargo check --tests --manifest-path core/Cargo.toml
```

Run `cargo test --manifest-path core/Cargo.toml` on a host with a working Rust linker. For device checks follow `SPEC.md`; record observed results in `PROGRESS.md`.
