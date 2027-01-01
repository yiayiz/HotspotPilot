# HotspotPilot

[![release](https://img.shields.io/github/v/release/yiayiz/HotspotPilot?label=release)](https://github.com/yiayiz/HotspotPilot/releases) [![license](https://img.shields.io/github/license/yiayiz/HotspotPilot?label=license)](LICENSE) [![downloads](https://img.shields.io/github/downloads/yiayiz/HotspotPilot/total?label=downloads)](https://github.com/yiayiz/HotspotPilot/releases) ![platform](https://img.shields.io/badge/platform-Android-green) ![language](https://img.shields.io/badge/language-Kotlin%2099.8%25-blue) [![code size](https://img.shields.io/github/languages/code-size/yiayiz/HotspotPilot?label=code%20size)](https://github.com/yiayiz/HotspotPilot) [![last commit](https://img.shields.io/github/last-commit/yiayiz/HotspotPilot?label=last%20commit)](https://github.com/yiayiz/HotspotPilot/commits/main)

**English** | [中文](README.zh-CN.md)

An Android app (package `com.fang.hotspotpilot`) that turns your phone's hotspot on or off automatically according to configurable rules. Built and tested on vivo X Fold 5 (V2436A, Android 17 / OriginOS 17.0); not limited to that device.

<img src="icon-final-preview.png" width="240" alt="HotspotPilot icon" />

## Features

- Rule conditions: connected WiFi (picked from the scan list), nearby WiFi (multi-select + signal threshold), Bluetooth device (connected / not connected to a named device, picked from paired devices or typed manually), geofence (multiple places with radius in km), time window (every day / workdays / holidays / weekends / custom weekdays / custom dates, supports crossing midnight).
- All conditions in a rule are ANDed. Only one rule can be active at a time: the rule with the highest priority number (ties broken by list order) whose conditions all hold wins; when no rule matches, the current hotspot state is left untouched. The active rule shows an "Active" badge on its card.
- The hotspot is only toggled when the matching rule changes: a hotspot you (or the system) turned off is never forced back on.
- Each rule has a "post-match evaluation interval" (minutes, 0 = default frequency): while that rule is active, automatic evaluation / scanning / location run once every N minutes (e.g. every 30 minutes after connecting Bluetooth earbuds, every 60 minutes at home on SS.6).
- Event wake-up: even during a long interval, WiFi on/off or connection changes, Bluetooth on/off or device connection changes, and unlocking the phone trigger an immediate evaluation with fresh location and WiFi scan, so rule switches never need a manual "Evaluate now".
- Quiet hours (configurable, e.g. 00:00–07:00, supports crossing midnight): no evaluation, WiFi scan or location fix during the window; resumes when it ends. A manual "Evaluate now" still runs.
- A changed matching rule is executed immediately (no debounce wait); consecutive hotspot toggles are at least 60 seconds apart.
- Foreground service + auto-start on boot + 15-minute watchdog; three frequency modes — Standard / Power saving / Max power saving (30s/60s/300s evaluation, 60s/120s/360s scanning and location).
- Logs keep the latest 200 entries; notifications on hotspot toggles and Shizuku disconnects.
- All rules, geofences, settings and logs stay on the device; nothing is uploaded.

## Download

Get the latest `HotspotPilot-v1.2.0.apk` from [Releases](../../releases/latest) (minSdk 26 / Android 8.0+, targetSdk 35, signed with a debug certificate for direct installation).

- Current version: v1.2.0 (versionCode 7)
- Full history and changes: [CHANGELOG.md](CHANGELOG.md)

## Setup

### 1. Install and activate Shizuku

The hotspot is toggled through a Shizuku UserService (shell identity, UID 2000) calling the hidden system APIs `ITetheringConnector.startTethering/stopTethering` and `IWifiManager.getWifiApEnabledState`. No hotspot name or password needs to be configured; the system hotspot switch is flipped using the saved system hotspot configuration.

1. Install Shizuku (app store or GitHub: Shizuku / `moe.shizuku.privileged.api`; tested with v13.6.0).
2. Start the Shizuku service, either way:
   - Wireless debugging (no PC): enable "Wireless debugging" in Developer options, open Shizuku → "Start via wireless debugging" and pair as prompted.
   - USB from a PC (verified): `adb shell /data/app/~~xxx/moe.shizuku.privileged.api-xxx/lib/arm64/libshizuku.so` (find the path with `adb shell dumpsys package moe.shizuku.privileged.api | grep codePath`; since 13.6.0 the launcher is the native library `libshizuku.so`).
3. Open HotspotPilot → Status tab → tap "Shizuku authorization" and allow; it should show "Connected".
4. Shizuku stops on reboot and must be re-activated (wireless debugging or USB); the app detects this and reminds you in notifications and logs.

### 2. Permissions

Grant each item under "Permission check" on the Status tab:

- Location (foreground): needed for geofences; background location is recommended to be "Allow all the time".
- Notifications: the ongoing service notification and toggle alerts.
- Battery optimization whitelist: tap "Battery optimization whitelist" and allow (once Shizuku connects the app also runs `cmd deviceidle whitelist +com.fang.hotspotpilot` automatically).
- Accessibility fallback (optional, off by default): when enabled, also enable the "HotspotPilot · hotspot toggle fallback" accessibility service in system settings; only used when Shizuku fails to toggle, by tapping the Hotspot quick-settings tile.

### 3. vivo / OriginOS keep-alive tips

1. Settings → Battery → Background power consumption → HotspotPilot: allow high background power usage.
2. Settings → Battery → More settings → Sleep mode: turn off or whitelist this app.
3. Pull down the recent-apps card and lock this app.
4. Settings → Apps & permissions → Permission manager → Auto-start: allow HotspotPilot to auto-start.

## Screens

- **Rules**: rule list (highest priority first; same priority keeps creation order). Cards show the rule name, enable switch, condition tags and action tag; the active rule carries an "Active" badge; rules with a custom interval show a "Evaluate every N min after match" tag. Tap a card to edit, use the switch to enable/disable, long-press or delete inside the editor. A rule can combine: connected WiFi, nearby WiFi, Bluetooth device, geofence, time window; plus the post-match evaluation interval (minutes, 0 = default).
- **Geofences**: create/edit places (name, WGS-84 latitude/longitude, radius in km). "Pick on map" opens a map (Amap tiles by default with automatic WGS-84 ↔ GCJ-02 conversion; OpenStreetMap can be selected in settings); tap to pick, drag/zoom, with a radius circle preview.
- **Status**: run state (service, Shizuku, hotspot, WiFi, Bluetooth, location, matching rule, last toggle, last evaluation, next evaluation, error), quick actions (start/stop monitoring, evaluate now, reset rule state, test hotspot toggle, Shizuku authorization, battery optimization whitelist, accessibility settings, app details; all button labels stay on one line), permission check, recent logs.
- **Logs**: latest 200 entries, can be cleared.
- **Settings**: frequency mode (Standard 30 s evaluation / 60 s scanning & location, Power saving 60 s / 120 s, Max power saving 300 s / 360 s), quiet hours (switch + start/end time, off by default, default 00:00–07:00), map source, accessibility fallback, holiday editor (official 2026/2027 + estimated 2028, editable to override built-in data), usage guide. Every setting applies immediately; changing the frequency mode, quiet hours, a rule or enabling/disabling a rule makes the service re-evaluate at once and reschedule the next run.

## Rule semantics

- **Connected WiFi**: false when WiFi is off or not connected to that SSID.
- **Nearby WiFi**: false when WiFi is off; true when any selected SSID in the scan results has a signal ≥ threshold (default -100 dBm, i.e. no limit); the currently connected SSID counts as present.
- **Bluetooth device**: "connected to device" = some currently connected Bluetooth device's name contains the given name (case-insensitive); "not connected to device" = that device is not connected right now (also true when Bluetooth is off); false when the Nearby devices permission is missing or unsupported. Pick from paired devices or type a name.
- **Geofence**: "inside" = inside any selected fence; "outside" = inside none; false when there is no location fix or the fence was deleted.
- **Time window**: start inclusive, end exclusive; windows crossing midnight (e.g. 22:00–06:00) use the start day for the date type; "all day" supported.
- **Workdays / holidays**: workday = Monday–Friday not on a holiday, or a make-up workday; holiday/rest day = not a workday; weekend = Saturday/Sunday literally (not changed by make-up days).
- **Toggle policy**: each evaluation picks the highest-priority matching rule (only one active at a time) and executes on the first match; action is taken only when the confirmed rule differs from the last executed one; if the hotspot is already in the target state it is only logged; if less than 60 seconds have passed since the last toggle, the toggle is deferred and retried on the next short-interval evaluation instead of waiting for the long interval.
- **Custom interval**: when the active rule's post-match interval is > 0, the next automatic evaluation/scan/location is postponed by that interval (capped at 1440 minutes); with no active rule or an interval of 0 the Settings frequency mode applies.
- **Event wake-up**: the service listens for WiFi on/off and connection changes, Bluetooth on/off and device connect/disconnect, and screen unlock (`USER_PRESENT`); each triggers an immediate evaluation with fresh location and WiFi scan (unlock only forces a refresh when a long-interval rule is active). Quiet hours still skip evaluation.
- **Quiet hours**: automatic evaluation is skipped during the window (no Shizuku call, no scan, no location fix) and the next evaluation is scheduled after the window ends; a manual "Evaluate now" is not restricted.
- **Manual actions**:
  - "Evaluate now": forces execution of the current matching rule once (ignoring cooldown and "rule unchanged") and forces fresh location and scan. Use it to re-open the hotspot after turning it off manually.
  - "Reset rule state": clears the "last matched rule" record and immediately executes the current matching rule.
  - Periodic evaluation still only acts when the matching rule changes, so a hotspot turned off manually or by the system is never forced back on.

## Holiday data

- 2026 and 2027: official State Council holiday arrangements (2027 per 国办发明电〔2026〕10号).
- 2028: the official schedule is usually published around November 2027, so the built-in data is an estimate following current rules (New Year 1/1–1/3, Spring Festival 1/25–2/1, Qingming 4/4, Labour Day 5/1, Dragon Boat 5/28, National Day 10/1–10/7, no make-up workdays). Editable in Settings → Holidays.

## Known limitations and troubleshooting

- Hotspot toggling relies on a Shizuku UserService reflecting into hidden system APIs. Class names/method signatures may differ across OS versions; several candidates are tried (`TetheringManager$TetheringRequest$Builder` / `TetheringRequest$Builder`, `getWifiApEnabledState` / `getWifiApState`, `dumpsys tethering` / `dumpsys wifi` fallbacks). If "Test hotspot toggle" fails, the exact error is logged; the accessibility fallback can be enabled.
- Nearby WiFi scanning uses `cmd wifi start-scan` + `cmd wifi list-scan-results` (shell identity); some systems rate-limit scans or return a different format — the parser is tolerant.
- Amap tiles use GCJ-02 coordinates while the app stores WGS-84 internally; the map picker converts automatically. Amap tiles are public web tiles; switch to OSM in settings if they stop working.
- The OriginOS launcher masks third-party adaptive icons to a circle, so the icon is designed to look good in a circle; if the notification shade icon cache does not refresh, toggle dark mode once or reboot the phone.
- Verified on vivo X Fold 5 (V2436A, Android 17 / OriginOS 17.0): Shizuku 13.6.0 UserService connects; hotspot state is read via `IWifiManager.getWifiApEnabledState()` (11 = off / 13 = on); toggling uses `ITetheringConnector.startTethering/stopTethering` (request disables the carrier activation UI and skips entitlement checks), about 1.5 seconds per toggle; both "Test hotspot toggle" and a "Company: hotspot on" rule were verified.
- The toggle callback (IIntResultListener) never fires on this device, so the app polls the hotspot state after the call to confirm; verified reliable.
- Background keep-alive (OriginOS high background power usage / auto-start / sleep mode whitelist) cannot be set via adb; apply the tips above manually.

## Version history

| Version | Date | Highlights |
| --- | --- | --- |
| [v1.2.0](../../releases/tag/v1.2.0) | 2026-12-30 | Event wake-up for long-interval rules (WiFi/Bluetooth/unlock broadcasts evaluate immediately and reschedule); new "Max power saving" mode (300 s evaluation / 360 s scan & location); removed "Toggle control (debounce/cooldown)" and the "Save settings" button — settings apply instantly, and the "Pending confirmation" row is gone; new "Midnight Neon" icon and notification icon |
| [v1.1.0](../../releases/tag/v1.1.0) | 2026-12-29 | Edge-to-edge layout; Bluetooth device condition (paired-device picker, connected / not connected); per-rule evaluation interval; quiet hours; "Active" badge on rule cards; single-line quick action buttons; rules/settings changes re-evaluate immediately |
| [v1.0.0](../../releases/tag/v1.0.0) | 2026-12-29 | First release: rule engine (connected WiFi / nearby WiFi / geofence / time window & holidays), priorities, debounce and cooldown, Shizuku hotspot toggle, accessibility fallback, foreground service and watchdog, map picker, logs, settings |

See [CHANGELOG.md](CHANGELOG.md) for the full list.

## Build

```bash
./gradlew assembleDebug        # debug build
./gradlew assembleRelease      # release build (signed with the debug key)
./gradlew testDebugUnitTest    # unit tests (36)
```

Toolchain: JDK 17, Android SDK 35, Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21. Set `sdk.dir=<Android SDK path>` in `local.properties`.

## Tech stack & credits

- Language: Kotlin (plus one AIDL interface, `IHotspotService.aidl`)
- [AndroidX](https://developer.android.com/jetpack/androidx) / [Material Components](https://github.com/material-components/material-components-android) (Apache-2.0)
- [osmdroid](https://github.com/osmdroid/osmdroid) (Apache-2.0): map picker
- [Shizuku](https://github.com/RikkaApps/Shizuku-API) (Apache-2.0): hotspot toggling
- [HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) (Apache-2.0)
- Amap map tiles and OpenStreetMap map data

## License

[MIT](LICENSE)
