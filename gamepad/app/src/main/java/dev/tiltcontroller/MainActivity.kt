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
import androidx.lifecycle.Lifecycle

class MainActivity : ComponentActivity(), SensorEventListener {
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
    private var controller by mutableStateOf(ControllerState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.dark(transparent), SystemBarStyle.dark(transparent))
        val sensorAvailable = rotationSensor != null
        controller = ControllerState(
            tiltMode = savedInstanceState?.getBoolean("tiltMode", sensorAvailable) ?: sensorAvailable,
            sensorAvailable = sensorAvailable,
        )
        setContent {
            ControllerScreen(
                state = controller,
                onModeChanged = ::changeMode,
                onCalibrate = {
                    steering.calibrate()
                    controller = controller.copy(calibrated = steering.calibrated, tiltSteering = 0f)
                },
                onControlChanged = { control, pressed ->
                    if (!pressed || lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        controller = controller.withControl(control, pressed)
                    }
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (controller.tiltMode) startSensor()
    }

    override fun onPause() {
        stopSensor()
        controller = controller.releaseAll()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("tiltMode", controller.tiltMode)
        super.onSaveInstanceState(outState)
    }

    private fun changeMode(tiltMode: Boolean) {
        if (tiltMode == controller.tiltMode) return
        stopSensor()
        controller = controller.releaseAll().copy(tiltMode = tiltMode)
        if (tiltMode) startSensor()
    }

    private fun startSensor() {
        val sensor = rotationSensor ?: return
        listening = sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        if (!listening) controller = controller.releaseAll().copy(tiltMode = false, sensorAvailable = false)
    }

    private fun stopSensor() {
        if (listening) sensorManager.unregisterListener(this)
        listening = false
        lastDisplayRotation = null
        steering.reset()
        controller = controller.copy(sensorReady = false, calibrated = false, tiltSteering = 0f)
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
        controller = controller.copy(sensorReady = true, calibrated = steering.calibrated, tiltSteering = value)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
