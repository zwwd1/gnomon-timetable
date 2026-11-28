# Gnomon 1.2.23 Verification Record

This record tracks local compilation, testing, artifact integrity, and Redmi K40 (`92cf2bfc`) real-device verification for release `1.2.23` (`versionCode = 36`, source commit `bb278c4dd728e1d68ae978e2562b21a4ecd3b780`).

## Build & Artifact Checks

- Variant & signing: `:app:assembleGithubRelease` passed with R8 minification, resource shrinking, `:app:lintVitalGithubRelease`, and original `5cab58b4d47d14e66143be594d3a4eebb5624be7e8f6a15354126bdab47343b3` RSA-4096 v2 signature.
- Store compatibility: `:app:compileStoreReleaseKotlin` and `:app:processStoreReleaseMainManifest` passed.
- APK metadata (`aapt2 dump badging`): `cn.scvtc.campus.preview`, `versionCode='36'`, `versionName='1.2.23'`, `minSdkVersion='33'`, `targetSdkVersion='36'`, not debuggable.
- APK size & SHA-256: `10,271,056` bytes, `77364754f84163b44bd864da69a2fdb4bcc509a656a1d5fefcd2d142f096ebe6`.
- Embedded assets & VCI: `META-INF/version-control-info.textproto` matches `bb278c4dd728e1d68ae978e2562b21a4ecd3b780`; `assets/epiphany-donation.png` (`175,382` bytes) and `assets/release-history.json` (`1.2.23`, `2026-11-28`) verified.
- Unit tests (post-final-edit):
  - `:kyant-backdrop:testAndroidHostTest`: `6` completed, `0` failed, `0` errors, `0` skipped.
  - `:app:testGithubReleaseUnitTest` (offline Robolectric): `914` completed, `17` failed (all `17` match the baseline commit `23691b4` failures; `0` new failures), `0` skipped.

## Redmi K40 (`92cf2bfc`, Android 13) Verification

- Cover-installed via `adb install -r` preserving user account `25••••48` and existing timetable (`firstInstallTime = 2026-10-29 12:39:12`, `lastUpdateTime = 2026-11-29 01:06:20`).
- Visual & functional verification via screenshots and UI hierarchy dumps:
  - Launcher & welcome icons: sculpted Cobalt Calendar launcher icon and in-app 7-palette selector rendered cleanly.
  - Crystal bottom dock: translucent bar with zero resting wireframe rings, active mid-drag lens magnification + chromatic edge, rapid tab switch sampling `582` frames (`GPU P50 = 4ms`, `GPU P95 = 10ms`).
  - Top-left `UserActivityChip`: glowing dot pill (`在用 · Lv.1`) rendered inline without bulky progress card.
  - Global icon tinting & category icons: multi-colored category icons verified in Personal Center; custom icon tint `#2C6893` verified at exact pixel RGB `(44, 104, 147)` before restoring `多彩分类`.
  - Feature parity UI: `•••` live shrunk schedule personalization preview, `GitHub / Gitee` repo picker, `Epiphany` QR code + 3-column stepped `#2 | #1 | #3` podium, `4×2 / 2×2` multi-variant widget carousel, Update Settings, OOBE Welcome/Guide, and Light/Dark modes verified.
  - Haptics: `dumpsys vibrator_manager` confirmed hardware `HEAVY_CLICK` and `TICK` `TOUCH` vibrations triggered by `cn.scvtc.campus.preview`.
- Device restored to clean dark mode (`Night mode: yes`, `跟随系统: ON`, `默认壁纸: 无`, `多彩分类`).
