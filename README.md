# Ink launcher

A calm, minimalist Android home screen. Every app shows its own logo, **all in solid
black on white** (or white on black in dark mode), so nothing on your phone competes
for your attention with colour.

<p>
  <img src="docs/home.png" width="240" alt="Home screen">
  <img src="docs/drawer_preview.png" width="240" alt="App list with black logos">
  <img src="docs/settings.png" width="240" alt="Settings">
</p>

## Install

1. On your phone, download [`release/Ink-Launcher.apk`](release/Ink-Launcher.apk)
   (open the file on GitHub and tap **View raw**).
2. Open it and allow installing from that source when Android asks.
3. Press Home and choose **Ink**, or tap "Set Ink as your home app" on its screen.

Requires Android 8.0 or newer. The APK is signed with a generic debug key, so Android
or Play Protect may warn you. It's fine for personal use.

## Use

| Gesture | Does |
| --- | --- |
| Swipe up | App list with search. The keyboard opens, and an app launches once it's the only match |
| Swipe down | Notifications |
| Swipe right / left | Phone / camera |
| Tap clock / date | Alarms / calendar |
| Long-press an app | Pin to home, move up/down, rename, hide, app info, uninstall |
| Long-press empty space | Settings: light/dark, logos on/off, hidden apps, gestures |

## How the black logos are made

![Original icons (top) and Ink's logos (bottom)](docs/icons_before_after.png)

1. **Themed icons:** on Android 13+, many apps ship their own one-colour icon, and Ink uses it.
2. **Adaptive icons:** Ink keeps the parts of the foreground that differ from the background,
   so a white "f" on a blue square becomes a black "f". Gradient backgrounds are handled too.
3. **Older icons:** Ink removes a solid plate behind the logo, or otherwise uses the icon's outline.

Every logo is then trimmed and resized so all of them look the same size. Results are
cached on the phone, so the launcher opens instantly.

## Build

Needs JDK 17+ and the Android SDK (platform 35).

```bash
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. `./gradlew testDebugUnitTest` renders
the screens and icon samples into `docs/` using Robolectric.
