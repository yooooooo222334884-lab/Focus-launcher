# Doomsday Clock

Native offline-first Android clock and long-duration countdown with locally synthesized sound.

## Features
- Landscape-only UI with a centered 16:9 display canvas.
- Clock mode starts at a user-entered HHMMSS value and counts forward on a 24-hour cycle.
- Timer mode supports durations up to 11 calendar months, with pause and resume.
- Original **dark cinematic clock impact**: one identical, deep low-pitched, hollow mechanical impact each second, with a restrained medium resonance and silence between impacts.
- **Hourly echo marker:** every full hour on the clock, or each full-hour countdown boundary while the timer runs, gets the same impact with a slightly longer, deeper echo. It does not become progressively louder.
- The sound is synthesized locally. It is not extracted from Marvel or any film recording.
- **Fixed app-side sound level:** the mix uses a constant level and does not increase as time passes. The phone's normal media-volume control remains respected.
- **Foreground-only audio:** sound starts when the activity becomes visible and stops in onPause when the user leaves the app or the screen is covered by another activity.
- The one-second UI update loop also pauses outside the foreground. Clock and timer values are calculated from saved timestamps when reopened, rather than running a background timer.
- No boot receiver starts background audio.
- User-selected image backgrounds through Android's file picker; no broad storage permission.
- No internet permission, analytics, account, ad, or external runtime library.

## Build
GitHub Actions builds a debug APK on pushes to the doomsday-clock branch.
With JDK 17, Android SDK 35, and Gradle 8.9: run `gradle assembleDebug`.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## First launch
Enter six digits as HHMMSS. For example, 235950 begins at 23:59:50, then advances to midnight and continues the 24-hour cycle.

## Power behavior
When the app is in the foreground, a foreground media-playback service plays a synthesized one-shot impact once per second. The impact is a short, low-frequency sample with a quiet hollow resonance; the hourly variant adds a subtle extra reflection. There is no music or continuous background rumble. When the activity pauses, the service stops and the UI's periodic update loop is removed. In the background the app does not keep a service, audio track, timer loop, or wake lock running. On reopening, display values are recalculated from persisted timestamps.

The sound starts automatically on returning to the app unless the user has manually muted it with the SOUND button. The app does not force the display to remain lit; keeping the display on all day can consume substantial battery and contribute to screen wear.

Continuous foreground ticking still uses some power. The service uses two small in-memory mono samples and no downloaded audio files. Android manufacturer restrictions can affect foreground playback, but no background audio is intended.
