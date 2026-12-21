# Doomsday Clock

Native offline-first Android clock and long-duration countdown.

## Features
- Landscape-only UI with a centered 16:9 display canvas.
- Clock mode starts at a user-entered HHMMSS value and counts forward on a 24-hour cycle.
- Clock seconds advance on regular wall-clock second boundaries.
- Crossing midnight displays 00:00:00 and blinks the time display for three seconds. The sound does not change at midnight.
- Timer mode supports durations up to 11 calendar months, with pause and resume.
- The timer setup uses four clear duration controls: days, hours, minutes, and seconds.
- The uploaded MP3 recording is stored locally in the app and played once per second. The same recording and playback level are used every second; there is no hourly variation.
- The recording is played by a small SoundPool at full playback level. The phone's media-volume control remains respected.
- Foreground-only audio: sound starts when the activity becomes visible and stops in onPause when the user leaves the app or the screen is covered by another activity.
- The UI update loop stops outside the foreground. Clock and timer values are recalculated from saved timestamps when reopened.
- User-selected image backgrounds through Android's file picker; no broad storage permission.
- No internet permission, analytics, account, ad, or external runtime library.

## Build
GitHub Actions builds a debug APK on pushes to the doomsday-clock branch.
With JDK 17, Android SDK 35, and Gradle 8.9: run `gradle assembleDebug`.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## First launch
Enter six digits as HHMMSS. For example, 235950 begins at 23:59:50, then advances to midnight and continues the 24-hour cycle.

## Power behavior
When the app is in the foreground, a foreground media-playback service plays the bundled recording once per second. The service uses a small in-memory SoundPool and the local MP3 asset. When the activity pauses, the service stops and the UI's periodic update loop is removed. In the background the app does not keep a service, audio pool, timer loop, or wake lock running. On reopening, display values are recalculated from persisted timestamps.

The app does not force the display to remain lit; keeping the display on all day can consume substantial battery and contribute to screen wear. Continuous foreground ticking still uses some power. Android manufacturer restrictions can affect foreground playback, but no background audio is intended.
