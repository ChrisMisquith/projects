# Tilt Controller

An Android controller prototype built with Kotlin and Jetpack Compose. Turn a phone or tablet like a steering wheel, or use touch steering, and see the controller state update locally.

## Run on Android

1. Open this folder in Android Studio. The project uses Gradle 9.5, Android SDK Platform 37, and Java 17 or newer. Android Studio's bundled JDK works if it meets the Gradle requirements.
2. Connect your Nothing Phone (2) or Galaxy Tab S9 with USB debugging enabled. Select the device and run the `app` configuration.
3. Choose **Tilt**, hold the device in your preferred center position, and tap **Calibrate**. Turn it clockwise and verify the wheel moves right. Hold and release **Accelerate** and **Brake**.
4. Switch to **Touch** and try both steering buttons. Hold a pedal while switching apps, then return and verify the pedal is released. Returning to Tilt requires calibration again.

If you build from PowerShell with `JAVA_HOME` and the Android SDK configured, use:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## How input flows

- `MainActivity.kt` registers the Android orientation sensor while Tilt mode is active. It remaps readings to the current display axes and clears controls when the app pauses.
- `Steering.kt` holds the calibrated orientation and converts rotation to a normalized steering value from -1 to +1. It also defines the controller state used by the preview.
- `ControllerScreen.kt` draws the wheel and sends press and release events to that state. Touch steering also works on devices without a rotation sensor.

The next milestone is streaming this controller state to a Python receiver on Windows over local Wi-Fi.
