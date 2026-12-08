<div align="center">

<img src="assets/fod_icon.png" width="96" height="96" alt="FakeFod Icon" />

# FakeFod

**One UI Lockscreen Fake FOD (Fingerprint-on-Display) Xposed Module**

[![Release](https://img.shields.io/github/v/release/zekasio/FakeFod?style=for-the-badge&color=2b6cb0)](https://github.com/zekasio/FakeFod/releases/latest)
[![Platform](https://img.shields.io/badge/Android-12--16%20(One%20UI%208)-3ddc84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/zekasio/FakeFod)
[![Xposed](https://img.shields.io/badge/Xposed-LSPosed%20%2F%20Vector-6c5ce7?style=for-the-badge)](https://github.com/zekasio/FakeFod)

*A lightweight Xposed module for rooted Samsung One UI devices without a working physical fingerprint sensor (e.g. aftermarket LCD screen replacements). Adds an interactive FOD unlock button on the lockscreen with native One UI Lottie unlock animations and a custom gallery icon picker.*

</div>

---

## Preview

<div align="center">
<table>
  <tr>
    <th align="center">Lockscreen Unlock Demo</th>
    <th align="center">Settings App</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/demo.gif" width="260" alt="FakeFod Lockscreen Demo" /></td>
    <td align="center"><img src="docs/screenshot_app.png" width="260" alt="FakeFod Settings App" /></td>
  </tr>
</table>
</div>

---

## Features

- **Native One UI & LockStar Lottie Unlock Animations** — Includes 6 Lottie effects (`Ripple`, `Fluid`, `Particle`, `Emoji`, `White Circle`, `Green Circle`) played at `1.0x` native speed.
- **Seamless Home Screen Transition** — Renders the unlock animation in a hardware-accelerated, non-touchable `WindowManager` overlay so the animation continues smoothly over the Home Screen after unlocking without blocking touches.
- **Custom Gallery Icon Picker** — Select any PNG/JPG image directly from your gallery (transparent borders are automatically trimmed and scaled to `256×256`), optionally overlay a fingerprint glyph, or switch to the One UI fingerprint icon.
- **Full Size, Speed & Timing Controls** — Customize hold duration (`0–1000 ms`), icon size (`44–96 dp`), animation size (`200–520 dp`), animation speed (`0.25x–3.00x`), and vertical position (`40–240 dp`) with instant live updates — no reboot required.

## Honest Limitations

- **No-Password / Swipe Lockscreen Only** — FakeFod dismisses the lockscreen via `KeyguardViewMediator.dismiss(null, null)`. It does **not** bypass PIN, pattern, or password security.
- **No LockStar FOD Editor Integration** — This is a standalone overlay inside `com.android.systemui` (`NotificationShadeWindowView`), not a hardware biometric sensor. LockStar's built-in fingerprint customization menu will not control FakeFod (use the **Fake FOD** app instead to customize icons, animations, sizes, and position).

---

## Installation

1. Download the latest `FakeFOD.apk` from [**Releases**](https://github.com/zekasio/FakeFod/releases/latest) and install it.
2. Open **LSPosed / Vector** → enable **Fake FOD** → ensure **`com.android.systemui`** is checked in Scope.
3. Restart `SystemUI` (or reboot once).
4. Open the **Fake FOD** app to pick your animation, custom icon, hold duration, icon/animation size, and height.

## Requirements

- Rooted Samsung device running **One UI** (tested on **One UI 8 / Android 16, SDK 36**)
- **Zygisk** (Zygisk Next / ReZygisk / NeoZygisk) + **LSPosed / Vector**

---

## Building from Source (Termux / Linux)

Place `android.jar`, `lottie.jar`, `okio.jar`, `collection.jar`, and `core.jar` in `libs/`, then run:

```bash
./build.sh
```
