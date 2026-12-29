# Screen Time Widget

See how long your phone has been unlocked today. A resizable Android home-screen widget shows the total and, when there is room, your three most-used apps. An optional ongoing notification puts the total on your lock screen.

**[Download the signed APK](https://github.com/maxihuang123-svg/screen-time-widget/releases/latest/download/screen-time-widget-1.0.0.apk)** · [Release notes and checksum](https://github.com/maxihuang123-svg/screen-time-widget/releases/tag/v1.0.0) · Android 10 or later

## Demo

Resize the widget, switch to dark mode and check the optional lock-screen notification. This animated preview uses the app’s layouts and fictional sample data.

https://github.com/user-attachments/assets/deb9cba9-6a09-4d24-88d9-04d2f4ffbbc8

## Try it without granting access

Open the app and tap **Preview with sample data**. This mode fills the actual Android widget and notification layouts with a fictional day. You can compare the regular and compact versions before deciding whether to turn on usage access.

![Illustration with fictional usage. The expanded and compact widgets show 2 hours and 42 minutes. The lock-screen notification hides application names.](docs/sample.svg)

*Illustration with fictional data. Widget size and notification placement depend on your phone and launcher.*

## Use your own data

1. Tap **Open usage access**, find Screen Time Widget in Android settings and allow access. Return to the app to check today's total.
2. Tap **Add home-screen widget**. If your launcher does not offer a pin dialog, press and hold an empty area of the home screen and choose **Widgets → Screen time**.
3. For an ongoing notification, allow notifications and tap **Show on lock screen**. App names are hidden there by default. Android can hide or group lock-screen notifications.
4. To stop the ongoing display, use **Pause display** in the notification or pause it in the app. Revoke usage access in Android settings to stop the app reading usage events.

The home widget can show app names even when the lock-screen display hides them. Remove the widget before sharing your home screen if you want to keep those names private.

## How it counts

Android records events when a screen turns on, a device unlocks or a foreground activity changes. The [calculator](app/src/main/java/com/screentimedisplay/app/UsageCalculator.java) reconstructs the timeline from local midnight. It looks back two days to recover sessions that crossed midnight.

Unlocked time includes the launcher and system screens. The app attributes a given interval to at most one foreground app. Split-screen use, delayed events and device-specific reporting can make app totals differ from the overall total or Android's Digital Wellbeing. The widget refreshes periodically. The optional foreground service requests more frequent updates while the screen is active.

## Privacy and permissions

There is no account, analytics SDK or Internet permission. Usage calculations stay on the phone. The app stores display preferences and reads the system's usage history when access is enabled. Android can retain a rendered widget or notification until it refreshes.

| Access | Purpose |
| --- | --- |
| Usage access | Read the Android usage timeline on this device |
| Notifications and foreground service | Refresh the optional ongoing display |
| Boot completed | Restore an enabled display when Android permits it |
| Launcher app queries | Display app labels and icons instead of package names |

## Build and test

Use JDK 17 and Android SDK Platform 36 with the Gradle wrapper. On Windows use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew --build-cache testDebugUnitTest lintDebug assembleDebug
```

Debug builds have a separate application ID. To exercise layout inflation and text sizing on an emulator or test phone, run `./gradlew --build-cache connectedDebugAndroidTest`. Unit tests cover midnight rollover, daylight saving time, activity switches, lock and screen-off events, reboots and out-of-order events. The first public APK has been built and signature-checked. Its on-device behavior still needs verification.

The release package is `io.github.maxihuang123.screenwidget`. The signing certificate SHA-256 fingerprint is `a59b932d8f5b374c912b71ee08fd519a560aff7c447a6681f57ecf4048c5377f`. Each release includes a separate checksum for the APK file. Signing credentials are excluded from this repository.

[MIT license](LICENSE) · [Third-party notices](THIRD-PARTY-NOTICES.md)
