# Blackout Emergency Communication App

An Android prototype developed during HackUPC 2025. The project explores Bluetooth device discovery as a way to support communication during a blackout.

## Current status

The app currently contains an introductory alert screen and a basic Bluetooth device discovery screen. Bluetooth messaging is not yet a complete working feature: the app does not connect when a device is selected, and the send button has no active connection to send through. Treat this as a prototype rather than an emergency communication service.

## Requirements

- Android Studio with Android SDK Platform 35 and Build-Tools 35.0.0
- JDK 17 (recommended for the Android Gradle Plugin version used here)
- A physical Android device for Bluetooth discovery and communication experiments. An emulator can be used to inspect the screens, but it does not provide a useful test of nearby Bluetooth devices.

The app targets Android 15 (API 35) and supports Android 7.0 (API 24) and later.

## Open and run in Android Studio

1. Clone the repository and open its directory in Android Studio:

   ```bash
   git clone https://github.com/violetatatatatatatata/hackupc2025_Java.git
   cd hackupc2025_Java
   ```

2. Let Android Studio sync the Gradle project and install any requested Android SDK components.
3. Select the `app` run configuration and an emulator or connected Android device, then click **Run**.
4. The app opens on the blackout alert. Tap **UNDERSTOOD** to open the Bluetooth screen.
5. On a physical device, grant the requested Bluetooth permissions and tap **Scan for Devices**. The app lists paired and discovered devices.

## Build and run from the command line

On macOS or Linux, run the wrapper with `bash` (the checked-in script may not have its executable bit set):

```bash
bash gradlew testDebugUnitTest
bash gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To install it on a connected device with Android platform-tools installed:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows, use `gradlew.bat` instead of `bash gradlew`.

## Project layout

- `app/src/main/java/com/example/mirda2/` — Android activities and Bluetooth code
- `app/src/main/res/layout/` — screen layouts
- `app/src/test/` — local JVM unit tests
- `app/src/androidTest/` — Android instrumentation tests

## Feedback and recommended next steps

- **Complete the Bluetooth flow first.** Add a device selection action, initiate and retain one RFCOMM connection, and implement a read loop as well as message sending. The current connection thread has an incorrect recursive startup path, so messaging should not be considered functional.
- **Fix permission handling.** Request the permissions needed for the current Android version, handle partial denial, and check `BLUETOOTH_CONNECT` before requesting Bluetooth to be enabled. The manifest currently repeats Bluetooth declarations and should be simplified with the correct legacy permissions and `neverForLocation` flag if appropriate.
- **Make discovery lifecycle-safe.** Stop scans and unregister the receiver reliably when the screen pauses or closes; handle scan failures and permission revocation in the UI.
- **Add meaningful tests.** The current local test is only a placeholder arithmetic test. Add tests for message framing and connection state, plus device-level checks for permissions, discovery, connection loss, and reconnect behavior.
- **Clarify the product scope.** The current UI and implementation cover a small Bluetooth prototype. Notifications, outage status updates, battery optimization, and resilient emergency communication are not implemented yet; document them as planned work only after defining how they will operate offline.

## Technology

- Java 11 source and target compatibility
- Android Gradle Plugin 8.9.2
- Gradle 8.11.1
- Android SDK, compile SDK 35
