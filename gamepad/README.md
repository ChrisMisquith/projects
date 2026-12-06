# Tilt Controller

Tilt Controller is a native Android gamepad with a customizable fullscreen layout. The app currently previews controller input locally on Android.

## Controls

- The default layout includes A/B/X/Y, a D-pad, both sticks and stick clicks, LB/RB, analog LT/RT, View, Menu, Guide, and Share.
- Analog triggers respond across their full width and show the current pressure. LT and RT can each switch to a digital hold button.
- **Edit layout** opens a canvas for adding, moving, removing, and resizing controls. The toolbar can dock at either edge. **Done** saves the layout on the device.
- **Add controls → More** includes a tilt steering control and a driving preset. Hold the device steady and tap **Calibrate** to set the steering center.

## Build and run

Open this directory in Android Studio with Android SDK Platform 37 and JDK 25 available. Select an Android device and run the `app` configuration. The minimum supported version is Android 8.0 (API 26).

Build the debug APK and run the local unit tests with the Gradle wrapper:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows, use `gradlew.bat` with the same tasks. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Implementation

The app uses Kotlin and Jetpack Compose. Input processing and layout geometry are unit-tested separately from the UI. Layouts store normalized positions and sizes in local preferences. Android's orientation sensor is active when tilt steering is part of the saved layout.
