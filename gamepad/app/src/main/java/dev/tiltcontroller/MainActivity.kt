package dev.tiltcontroller

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle

class MainActivity : ComponentActivity(), SensorEventListener {
    private val preferences by lazy { ControllerPreferences(this) }
    private val sensorManager by lazy { getSystemService(SensorManager::class.java) }
    private val rotationSensor by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    }
    private val steering = TiltSteering()
    private val deviceMatrix = FloatArray(9)
    private val screenMatrix = FloatArray(9)
    private var lastDisplayRotation: Int? = null
    private var listening = false

    private var state by mutableStateOf(ControllerState())
    private var savedLayout by mutableStateOf(XboxLayout)
    private var draft by mutableStateOf<ControlLayout?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.dark(transparent), SystemBarStyle.dark(transparent))
        enterFullscreen()
        state = ControllerState(sensorAvailable = rotationSensor != null)
        savedLayout = preferences.loadLayout()
        draft = savedInstanceState?.getString("gamepad.draft")?.let(::decodeLayout)
        setContent {
            ControllerScreen(
                state = state,
                layout = draft ?: savedLayout,
                editing = draft != null,
                onEdit = {
                    state = state.releaseAll()
                    draft = savedLayout
                },
                onChangeLayout = { draft = it },
                onDrivingLayout = { draft = preferences.drivingLayout() },
                onCancel = { draft = null },
                onSave = ::saveLayout,
                onCalibrate = {
                    steering.calibrate()
                    state = state.withInput(Control.TILT, Neutral).copy(calibrated = steering.calibrated)
                },
                onInput = { control, input ->
                    if (input == Neutral || (draft == null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))) {
                        state = state.withInput(control, input)
                    }
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        updateSensor()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterFullscreen()
    }

    private fun enterFullscreen() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onPause() {
        stopSensor()
        state = state.releaseAll()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        draft?.let { outState.putString("gamepad.draft", encodeLayout(it)) }
        super.onSaveInstanceState(outState)
    }

    private fun saveLayout() {
        savedLayout = draft ?: return
        preferences.saveLayout(savedLayout)
        draft = null
        updateSensor()
    }

    private fun updateSensor() {
        if (Control.TILT !in savedLayout) {
            if (listening) stopSensor()
        } else if (!listening) {
            val sensor = rotationSensor ?: return
            listening = sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
            if (!listening) state = state.copy(sensorAvailable = false)
        }
    }

    private fun stopSensor() {
        if (listening) sensorManager.unregisterListener(this)
        listening = false
        lastDisplayRotation = null
        steering.reset()
        state = state.withInput(Control.TILT, Neutral).copy(sensorReady = false, calibrated = false)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!listening) return
        val rotation = window.decorView.display?.rotation ?: return
        if (rotation != lastDisplayRotation) {
            steering.reset()
            lastDisplayRotation = rotation
        }

        SensorManager.getRotationMatrixFromVector(deviceMatrix, event.values)
        val (screenX, screenY) = when (rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        if (!SensorManager.remapCoordinateSystem(deviceMatrix, screenX, screenY, screenMatrix)) return
        val value = steering.update(screenMatrix)
        state = state.withInput(Control.TILT, if (draft == null) GamepadInput(value) else Neutral)
            .copy(sensorReady = true, calibrated = steering.calibrated)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
