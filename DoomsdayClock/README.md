# Doomsday Clock

Native offline-first Android clock and long-duration countdown with an original synthesized mechanical tick.

## Features
- Landscape-only UI with a centered 16:9 display canvas.
- Clock mode starts at a user-entered HHMMSS value and counts forward on a 24-hour cycle.
- Timer mode supports durations up to 11 calendar months, with pause and resume.
- Original synthesized ticking sound, not extracted from Marvel or any film recording.
- Foreground media-playback service continues ticking when the activity is backgrounded or the display turns off.
- Clock anchor and timer end time are persisted; values are reconstructed after reboot.
- Boot receiver attempts to restart ticking after Android completes boot.
- User-selected image backgrounds through Android's file picker; no broad storage permission.
- No internet permission, analytics, account, ad, or external runtime library.

## Build
GitHub Actions builds a debug APK on pushes to the doomsday-clock branch.
With JDK 17, Android SDK 35, and Gradle 8.9: run `gradle assembleDebug`.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## First launch
Enter six digits as HHMMSS. For example, 235950 begins at 23:59:50, then advances to midnight and continues the 24-hour cycle.

## Background and battery
The sound is a one-second PCM loop in a foreground audio service, rather than a Java timer waking once per second. Android shows an ongoing notification while it runs. Continuous audio output still consumes battery.

Some manufacturers apply additional background restrictions. Disable battery optimization for this app in system settings if ticking stops unexpectedly. Force-stopping the app prevents automatic restart until it is opened again. Stored timestamps allow the display to catch up after a normal restart or shutdown.

The app does not force the display to remain lit; keeping the screen on all day can consume substantial battery and contribute to screen wear.
