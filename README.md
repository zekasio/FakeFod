# FakeFod

An Xposed / Vector module for **Samsung One UI 8 (Android 16)** that adds a customizable **Fingerprint-on-Display (FOD)** unlock button to the lockscreen for devices without a working physical FOD sensor (e.g. aftermarket LCD replacements).

## Features
- **Original One UI & LockStar Lottie Animations** — Plays native `1.0x` speed Lottie unlock animations (`Ripple`, `Fluid`, `Particle`, `Emoji`, `White Circle`, `Green Circle`), continuing smoothly over the Home Screen via a non-touchable `WindowManager` overlay.
- **Custom Gallery Icon Picker** — Pick any PNG/JPG image directly from your gallery (auto-trims transparent borders and scales to 256×256), with optional fingerprint glyph overlay or the native One UI fingerprint icon.
- **Configurable Hold-to-Unlock** — Smooth scanning progress ring (`0 ms` – `1000 ms`, default `500 ms`) to prevent accidental unlocks.
- **Adjustable Size & Height** — Move the FOD button vertically (`40 dp` – `240 dp`) and resize (`44 dp` – `96 dp`) with instant live preview and broadcast sync (no reboot required).

## Requirements
- Rooted Samsung One UI device (Android 12–16 / tested on One UI 8 SDK 36)
- Zygisk (Zygisk Next / ReZygisk) + LSPosed / Vector
- Scope: `com.android.systemui`

## Building (Termux / Linux)
```bash
./build.sh
```
Requires `openjdk-17+`, `aapt2`, `d8`, `apksigner`, `zip`, and `libs/android.jar`, `libs/lottie.jar`, `libs/okio.jar`, `libs/collection.jar`, `libs/core.jar`.
