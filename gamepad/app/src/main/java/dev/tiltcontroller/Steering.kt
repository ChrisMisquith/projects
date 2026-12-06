package dev.tiltcontroller

import kotlin.math.abs
import kotlin.math.atan2

internal const val STEERING_LIMIT_DEGREES = 35f
private const val STEERING_DEAD_ZONE_DEGREES = 2f

internal class TiltSteering {
    private var current: FloatArray? = null
    private var center: FloatArray? = null

    val calibrated: Boolean get() = center != null

    fun update(rotation: FloatArray): Float {
        val latest = current ?: FloatArray(9).also { current = it }
        rotation.copyInto(latest)
        val reference = center ?: return 0f

        // Columns are the screen axes expressed in world coordinates. Projecting the
        // latest axes onto the calibrated axes gives the relative rotation.
        val xx = dotColumns(reference, 0, latest, 0)
        val xy = dotColumns(reference, 0, latest, 1)
        val yx = dotColumns(reference, 1, latest, 0)
        val yy = dotColumns(reference, 1, latest, 1)
        val clockwiseDegrees = -Math.toDegrees(atan2(yx - xy, xx + yy).toDouble()).toFloat()
        return normalizeSteering(clockwiseDegrees)
    }

    fun calibrate() {
        center = current?.copyOf()
    }

    fun reset() {
        current = null
        center = null
    }

    private fun dotColumns(first: FloatArray, a: Int, second: FloatArray, b: Int): Float =
        first[a] * second[b] + first[a + 3] * second[b + 3] + first[a + 6] * second[b + 6]
}

private fun normalizeSteering(degrees: Float): Float {
    val magnitude = ((abs(degrees) - STEERING_DEAD_ZONE_DEGREES) /
        (STEERING_LIMIT_DEGREES - STEERING_DEAD_ZONE_DEGREES)).coerceIn(0f, 1f)
    return if (magnitude == 0f || degrees >= 0f) magnitude else -magnitude
}

internal enum class Control { LEFT, RIGHT, ACCELERATE, BRAKE }

internal data class ControllerState(
    val tiltMode: Boolean = true,
    val sensorAvailable: Boolean = false,
    val sensorReady: Boolean = false,
    val calibrated: Boolean = false,
    val tiltSteering: Float = 0f,
    val left: Boolean = false,
    val right: Boolean = false,
    val throttle: Boolean = false,
    val brake: Boolean = false,
) {
    val steering: Float
        get() = if (tiltMode) tiltSteering else when {
            left == right -> 0f
            left -> -1f
            else -> 1f
        }

    fun withControl(control: Control, pressed: Boolean): ControllerState = when (control) {
        Control.LEFT -> copy(left = pressed)
        Control.RIGHT -> copy(right = pressed)
        Control.ACCELERATE -> copy(throttle = pressed)
        Control.BRAKE -> copy(brake = pressed)
    }

    fun releaseAll(): ControllerState = copy(
        left = false,
        right = false,
        throttle = false,
        brake = false,
    )
}
