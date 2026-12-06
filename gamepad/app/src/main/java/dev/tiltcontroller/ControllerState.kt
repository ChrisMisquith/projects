package dev.tiltcontroller

import kotlin.math.sqrt

internal enum class InputKind { BUTTON, TRIGGER, STICK, DPAD, TILT, STEERING }

internal enum class Control(val label: String, val kind: InputKind = InputKind.BUTTON) {
    A("A"), B("B"), X("X"), Y("Y"),
    DPAD("D-pad", InputKind.DPAD),
    LS("Left stick", InputKind.STICK), RS("Right stick", InputKind.STICK),
    LS_CLICK("L3"), RS_CLICK("R3"), LB("LB"), RB("RB"),
    LT_ANALOG("LT", InputKind.TRIGGER), RT_ANALOG("RT", InputKind.TRIGGER),
    LT_BUTTON("LT"), RT_BUTTON("RT"),
    VIEW("View"), MENU("Menu"), GUIDE("Guide"), SHARE("Share"),
    TILT("Tilt steering", InputKind.TILT), STEERING("Steering slider", InputKind.STEERING),
    LEFT("Left"), RIGHT("Right"), BRAKE("Brake");

    val nameInMenu: String
        get() = when (this) {
            LT_ANALOG, RT_ANALOG -> "$label analog"
            LT_BUTTON, RT_BUTTON -> "$label button"
            LS_CLICK -> "L3 · left stick click"
            RS_CLICK -> "R3 · right stick click"
            else -> label
        }

    val alternate: Control?
        get() = when (this) {
            LT_ANALOG -> LT_BUTTON
            RT_ANALOG -> RT_BUTTON
            LT_BUTTON -> LT_ANALOG
            RT_BUTTON -> RT_ANALOG
            else -> null
        }
}

internal data class GamepadInput(val x: Float = 0f, val y: Float = 0f)

internal val Neutral = GamepadInput()

internal fun stickInput(x: Float, y: Float): GamepadInput {
    val length = sqrt(x * x + y * y)
    if (length <= 0.08f) return Neutral
    val magnitude = ((length - 0.08f) / 0.92f).coerceAtMost(1f)
    return GamepadInput(x / length * magnitude, y / length * magnitude)
}

internal fun dpadInput(x: Float, y: Float): GamepadInput {
    fun direction(value: Float) = when {
        value >= 0.27f -> 1f
        value <= -0.27f -> -1f
        else -> 0f
    }
    return GamepadInput(direction(x), direction(y))
}

internal data class ControllerState(
    val sensorAvailable: Boolean = false,
    val sensorReady: Boolean = false,
    val calibrated: Boolean = false,
    val inputs: Map<Control, GamepadInput> = emptyMap(),
) {
    operator fun get(control: Control): GamepadInput = inputs[control] ?: Neutral

    fun withInput(control: Control, input: GamepadInput) =
        copy(inputs = if (input == Neutral) inputs - control else inputs + (control to input))

    fun releaseAll() = copy(inputs = emptyMap())
}

internal fun steeringAt(position: Float) = position.coerceIn(0f, 1f) * 2f - 1f
internal fun pedalAt(position: Float) = 1f - position.coerceIn(0f, 1f)
