<!-- readme-skill:begin intro -->
# Muna

![Muna bookmark on a forest-green calendar, with one day marked](docs/muna-banner.svg)

Unlock Muna to see how many days are left until your next important date. It’s an offline Android app: no account, no calendar sync, just the dates you choose to keep on your phone.

![Android 11 and later](https://img.shields.io/badge/Android-11%2B-344B40?style=flat) [![MIT license](https://img.shields.io/badge/License-MIT-56635C?style=flat)](LICENSE)
<!-- readme-skill:end intro -->

<!-- readme-skill:begin first-date -->
## Try a countdown

1. Install the [debug build](#build-for-android) on an Android phone with a screen lock set up.
2. Open **Muna** and unlock with your device credential or an enrolled strong biometric.
3. Tap **Add a date**, enter **Train to Berlin**, pick tomorrow, and save. Home shows **1 day left**.

Muna counts local calendar days. Even if the train leaves tomorrow and it’s already 11:59 p.m., the countdown still reads **1 day left**. At midnight it becomes **Today**. After that date, the entry moves to **Past**.

Add a contact with a birthday and a note. Home shows the next birthday each year. Notes stay in Contacts. Edit the birthday there to update Home. February 29 birthdays fall on February 28 in non-leap years.
<!-- readme-skill:end first-date -->

<!-- readme-skill:begin privacy -->
## Where your dates go

```mermaid
flowchart TD
    A[Open Muna] --> B{Device authentication}
    B -->|Cancelled| C[Stay locked]
    B -->|Approved| D[Decrypt and validate records]
    D --> E[Show countdowns and contacts]
    E -->|Save| F[Rust validates the edit and orders countdowns]
    F --> G[Android encrypts the vault with AES-GCM]
    G --> H[Verify staged ciphertext and replace the private file]
    H --> E
```

Android Keystore protects the key that unlocks the vault. Muna requests no internet permission and locks when the screen turns off or after a minute in the background.

**Use test data for now.** This development build has no backup or restore. Uninstalling Muna, clearing app storage or losing the device key can permanently erase access to your records.

**Upgrading an existing installation?** First unlock converts nonempty legacy vaults to schema 2. Older builds cannot read the converted file. Keep the same signing key and avoid downgrading. See [vault safeguards](SECURITY.md).
<!-- readme-skill:end privacy -->

<!-- readme-skill:begin build -->
## Build for Android

On Windows, install JDK 17, Rust with `rustup`, and the Android SDK with Platform 36, Platform Tools, and NDK `27.1.12297006`. Set `ANDROID_HOME` to your SDK directory. From the repository root, run:

```powershell
# Windows without the MSVC linker: use GNU Rust in this PowerShell session.
rustup toolchain install stable-x86_64-pc-windows-gnu --profile minimal --no-self-update
$env:RUSTUP_TOOLCHAIN = 'stable-x86_64-pc-windows-gnu'
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
cargo test --locked --manifest-path core/Cargo.toml
.\gradlew.bat :app:assembleDebug
```

Connect one phone with USB debugging enabled. With `adb` on your PATH, install the APK and open **Muna** from the app drawer:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
<!-- readme-skill:end build -->

<!-- readme-skill:begin project -->
## Project notes

- [Build and test guide](AGENTS.md) · [Host and Pixel 8a results](PROGRESS.md) · [Performance measurements](PERFORMANCE.md)
- [Acceptance examples](SPEC.md) · [Planned redesign](DESIGN.md) · [Roadmap](PLAN.md) for workout tracking and portable backups
- [Architecture](ARCHITECTURE.md) · [Android UI and vault](app/src/main/) · [Rust record rules](core/src/records.rs) · [Calendar and workout rules](core/src/lib.rs)
<!-- readme-skill:end project -->
