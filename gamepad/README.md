# Tilt Controller

Tilt Controller is a native Android gamepad with a customizable fullscreen layout. The app currently previews controller input locally on Android.

## Controls

- The default layout includes A/B/X/Y, a D-pad, both sticks and stick clicks, LB/RB, analog LT/RT, View, Menu, Guide, and Share.
- Analog triggers respond across their full width and show the current pressure. LT and RT can each switch to a digital hold button.
- **Edit layout** opens a canvas for adding, moving, removing, and resizing controls. The toolbar can dock at either edge. **Done** saves the layout on the device.
- Select a control and open **Size** for a 40–260% slider and 5% adjustments. Larger sizes depend on the space around the control. Button labels follow the control size. The D-pad keeps diagonal input in its smaller touch area.
- **Add controls → More** includes a compact tilt steering toggle and a driving preset. Tap **Tilt** to turn tilt steering on and set the center angle (long-press to recalibrate, tap again to turn off). Tilt drives the Left Stick (or Right Stick, configurable in **Edit layout**) without conflicting with manual thumbstick input: touching the stick temporarily takes manual control until released.

## Build and run

Open this directory in Android Studio with Android SDK Platform 37 and JDK 25 available. Select an Android device and run the `app` configuration. The minimum supported version is Android 8.0 (API 26).

Build the debug APK and run the local unit tests with the Gradle wrapper:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows, use `gradlew.bat` with the same tasks. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Implementation

The app uses Kotlin and Jetpack Compose. Input processing and layout geometry are unit-tested separately from the UI. Layouts store normalized positions and sizes in local preferences. Android's orientation sensor is active when tilt steering is part of the saved layout.
