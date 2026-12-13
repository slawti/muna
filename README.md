<!-- readme-skill:begin intro -->
# Muna

![Muna bookmark on a forest-green calendar, with one day marked](docs/muna-banner.svg)

Unlock Muna to see how many days are left until your next important date. It’s an offline Android app: no account, no calendar sync, just the dates you choose to keep on your phone.

![Android 11 and later](https://img.shields.io/badge/Android-11%2B-344B40?style=flat) [![MIT license](https://img.shields.io/badge/License-MIT-56635C?style=flat)](LICENSE)
<!-- readme-skill:end intro -->

<!-- readme-skill:begin first-date -->
## Try a countdown

1. Install the [debug build](#build-for-android) on a phone or emulator with a screen lock set up.
2. Open **Muna** and unlock with your device credential or an enrolled strong biometric.
3. Tap **Add a date**, enter **Train to Berlin**, pick tomorrow, and save. Home shows **1 day left**.

Muna counts local calendar days. Even if the train leaves tomorrow and it’s already 11:59 p.m., the countdown still reads **1 day left**. At midnight it becomes **Today**. After that date, the entry moves to **Past**.
<!-- readme-skill:end first-date -->

<!-- readme-skill:begin privacy -->
## Where your dates go

```mermaid
flowchart TD
    A[Open Muna] --> B{Device authentication}
    B -->|Cancelled| C[Stay locked]
    B -->|Approved| D[Open the vault and show countdowns]
    D --> E[Save a date]
    E --> F[Encrypt the updated vault with AES-GCM]
    F --> G[Write to private storage on this device]
```

Android Keystore protects the key that unlocks the vault. Muna requests no internet permission and locks when the screen turns off or after a minute in the background.

**Use test dates for now.** This is a development build. There’s no backup or restore yet: uninstalling Muna or losing the device key means losing access to the dates.
<!-- readme-skill:end privacy -->

<!-- readme-skill:begin build -->
## Build for Android

On Windows, install JDK 17, Rust with `rustup`, and the Android SDK with Platform 36, Platform Tools, and NDK `27.1.12297006`. Set `ANDROID_HOME` to your SDK directory. From the repository root, run:

```powershell
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
.\gradlew.bat :app:assembleDebug
```

Connect one USB-debugging-enabled phone or start an emulator. With `adb` on your PATH, install the APK and open **Muna** from the app drawer:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
<!-- readme-skill:end build -->

<!-- readme-skill:begin project -->
## Project notes

- [Build and test guide](AGENTS.md) · [Emulator and Pixel 8a test results](PROGRESS.md)
- [Behavior and acceptance examples](SPEC.md) · [Roadmap](PLAN.md), including contact birthdays, workout splits, and portable backups
- [Android UI and vault](app/src/main/) · [Rust calendar and workout rules](core/src/lib.rs)
<!-- readme-skill:end project -->
