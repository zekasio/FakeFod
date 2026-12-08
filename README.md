# FakeFod

An Xposed / Vector module for **Samsung One UI 8 (Android 16)** that adds a customizable **Fingerprint-on-Display (FOD)** unlock button to the lockscreen for devices without a working physical FOD sensor (e.g. aftermarket LCD replacements).

## Features
- **One UI & LockStar Lottie Animations** — Plays real One UI / LockStar Lottie unlock animations (`Ripple`, `Fluid`, `Particle`, `Emoji`, `White Circle`, `Green Circle`) at native `1.0x` speed, continuing smoothly over the Home Screen via a non-touchable `WindowManager` overlay.
- **0.5s Hold-to-Unlock (Configurable)** — Smooth scanning progress ring while holding (`0 ms` – `1000 ms`) to prevent accidental unlocks.
- **Custom Icon Styles** — Supports custom transparent PNG icon (`assets/fod_icon.png`), PNG + fingerprint glyph, or the native One UI fingerprint icon.
- **LockStar Compatible** — Hooks `LockStarViewContainer` and keeps the touch hitbox strictly on the FOD circle so LockStar widgets and shortcuts remain untouched.
- **Live Settings App** — Built-in `Fake FOD` app with live interactive preview and instant broadcast sync (no reboot or SystemUI restart required).

## Requirements
- Rooted Samsung One UI device (Android 12–16 / tested on One UI 8 SDK 36)
- Zygisk (Zygisk Next / ReZygisk) + LSPosed / Vector
- Scope: `com.android.systemui`

## Building (Termux / Linux)
```bash
./build.sh
```
Requires `openjdk-17+`, `aapt2`, `d8`, `apksigner`, `zip`, and `libs/android.jar`, `libs/lottie.jar`, `libs/okio.jar`, `libs/collection.jar`, `libs/core.jar`.
