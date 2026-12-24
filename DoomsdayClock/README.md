# Doomsday Clock

An offline-first Android clock and long-duration countdown with a dark, cinematic 16:9 landscape display.

## Features

- First launch asks for a 24-hour clock start value in six digits: `HHMMSS`.
- Clock counts forward on regular wall-clock second boundaries and wraps after 23:59:59.
- Crossing midnight displays `00:00:00` and blinks for three seconds.
- Timer has five fields: `MONTHS : DAYS : HOURS : MINUTES : SECONDS`.
- Maximum timer selection: `11:30:24:59:59`. Months use calendar-month arithmetic; the remaining fields are added to that date.
- Pause and resume for the countdown.
- Black is the default background. Choose a custom picture through Android's document picker; the chosen image URI is persisted locally.
- No account, analytics, ads, internet permission, or network dependency.

## Sound design

The app keeps the project's supplied `clock_tick.mp3` as its source recording. During the GitHub Actions build, FFmpeg derives a local WAV effect from that recording:

1. A low-passed, deep tick lasting 0.5 seconds.
2. After that tick begins, a lower-pitched, quieter echo starts at 0.5 seconds and fades across 0.7 seconds.

The single combined effect is triggered on each whole-second boundary. Its fading echo tail can overlap the next second's tick slightly. The same effect and cadence are used regardless of whether Clock or Timer is selected.

## Background playback and battery

- The screen is silent while the app is visible.
- Once the clock is configured and sound is enabled, the media-playback foreground service is prepared while the app is visible so Android does not have to start a new foreground service after the app is already backgrounded. It stays silent while the clock screen is visible; it plays the tick + echo only after the app becomes hidden, including while the phone screen is off.
- The service holds a partial wake lock only while hidden background playback is active, not while the app is visible. The saved clock/timer values are based on timestamps, so the displayed time can be recalculated accurately when reopened.
- Sound can be disabled from the app.
- Continuous sound plus a wake lock uses battery. Android battery controls and manufacturer-specific process restrictions can still affect uninterrupted operation; no app can guarantee zero lag or 100% uptime on every phone.
- The boot receiver attempts to resume enabled background playback after a device restart. Android may restrict automatic service starts depending on OS version and device policy.

## Build

The GitHub Actions workflow on the `doomsday-clock` branch installs JDK 17, Android SDK 35, Gradle 8.9, and FFmpeg. It generates `clock_tick_effect.wav` from the bundled MP3 and runs:

```bash
gradle assembleDebug
```

The debug APK is uploaded as the `doomsday-clock-debug-apk` workflow artifact and published as a GitHub prerelease asset.
