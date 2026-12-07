package dev.tiltcontroller

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

internal const val MIN_CONTROL_SCALE = 0.40f
internal const val MAX_CONTROL_SCALE = 2.60f
internal const val CONTROL_SCALE_STEP = 0.05f
private const val DPAD_FOOTPRINT = 0.76f

internal data class ControlPosition(val x: Float, val y: Float, val scale: Float = 1f) {
    fun movedBy(dx: Float, dy: Float, horizontalTravel: Float, verticalTravel: Float) = ControlPosition(
        if (horizontalTravel > 0f) (x + dx / horizontalTravel).coerceIn(0f, 1f) else x,
        if (verticalTravel > 0f) (y + dy / verticalTravel).coerceIn(0f, 1f) else y,
        scale,
    )
}

internal data class ControlBounds(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun overlaps(other: ControlBounds): Boolean =
        x < other.x + other.width && x + width > other.x &&
            y < other.y + other.height && y + height > other.y
}

internal data class ControlSize(val width: Float, val height: Float, val canvasWidth: Float, val canvasHeight: Float) {
    private val horizontalTravel get() = (canvasWidth - width).coerceAtLeast(0f)
    private val verticalTravel get() = (canvasHeight - height).coerceAtLeast(0f)

    fun bounds(position: ControlPosition) =
        ControlBounds(position.x * horizontalTravel, position.y * verticalTravel, width, height)

    fun atCenter(x: Float, y: Float) =
        ControlPosition(0f, 0f).movedBy(x - width / 2, y - height / 2, horizontalTravel, verticalTravel)

    fun scaled(scale: Float): ControlSize = copy(
        width = (width * scale).coerceAtMost(canvasWidth),
        height = (height * scale).coerceAtMost(canvasHeight),
    )

    fun default(control: Control): ControlPosition {
        val center = defaultCenter(control)
        return atCenter(center.x * canvasWidth, center.y * canvasHeight)
    }
}

internal typealias ControlLayout = Map<Control, ControlPosition?>

internal val XboxLayout: ControlLayout = listOf(
    Control.LT_ANALOG, Control.RT_ANALOG, Control.LB, Control.RB,
    Control.VIEW, Control.GUIDE, Control.MENU, Control.SHARE,
    Control.LS, Control.DPAD, Control.RS, Control.LS_CLICK, Control.RS_CLICK,
    Control.A, Control.B, Control.X, Control.Y,
).associateWith { null }

internal fun ControlLayout.place(control: Control, position: ControlPosition): ControlLayout {
    val alternate = control.alternate
    return (if (alternate == null) this else this - alternate) + (control to position)
}

private fun defaultCenter(control: Control): ControlPosition = when (control) {
    Control.LT_ANALOG, Control.LT_BUTTON -> ControlPosition(.08f, .15f)
    Control.RT_ANALOG, Control.RT_BUTTON -> ControlPosition(.92f, .15f)
    Control.LB -> ControlPosition(.23f, .15f)
    Control.RB -> ControlPosition(.77f, .15f)
    Control.VIEW -> ControlPosition(.38f, .15f)
    Control.GUIDE -> ControlPosition(.50f, .23f)
    Control.MENU -> ControlPosition(.62f, .15f)
    Control.SHARE -> ControlPosition(.50f, .41f)
    Control.LS -> ControlPosition(.14f, .52f)
    Control.DPAD -> ControlPosition(.34f, .79f)
    Control.RS -> ControlPosition(.68f, .76f)
    Control.LS_CLICK -> ControlPosition(.14f, .88f)
    Control.RS_CLICK -> ControlPosition(.51f, .79f)
    Control.Y -> ControlPosition(.88f, .39f)
    Control.X -> ControlPosition(.80f, .59f)
    Control.B -> ControlPosition(.96f, .59f)
    Control.A -> ControlPosition(.88f, .79f)
    Control.TILT -> ControlPosition(.50f, .60f)
    Control.STEERING -> ControlPosition(.22f, .55f)
    Control.LEFT -> ControlPosition(.08f, .58f)
    Control.RIGHT -> ControlPosition(.22f, .58f)
    Control.BRAKE -> ControlPosition(.88f, .83f)
}

internal fun controlSize(control: Control, width: Float, height: Float, density: Float): ControlSize {
    val dp = when (control.kind) {
        InputKind.STICK, InputKind.DPAD -> minOf(104f * density, width * .15f, height * .35f)
        InputKind.BUTTON, InputKind.TILT -> minOf(54f * density, width * .086f, height * .16f)
        else -> 0f
    }
    val wideButtonWidth = minOf(70f * density, width * .105f)
    val size = when (control.kind) {
        InputKind.TILT -> wideButtonWidth to dp
        InputKind.DPAD -> (dp * DPAD_FOOTPRINT).let { it to it }
        InputKind.STEERING -> minOf(198f * density, width * .30f) to minOf(84f * density, height * .36f)
        InputKind.TRIGGER -> minOf(67f * density, width * .13f) to minOf(105f * density, height * .28f)
        InputKind.BUTTON -> if (control in setOf(Control.MENU, Control.VIEW, Control.SHARE, Control.BRAKE)) {
            wideButtonWidth to dp
        } else dp to dp
        else -> dp to dp
    }
    return ControlSize(size.first, size.second, width, height)
}

internal fun ControlLayout.canPlace(
    control: Control,
    position: ControlPosition,
    sizeOf: (Control) -> ControlSize,
): Boolean {
    val bounds = sizeOf(control).scaled(position.scale).bounds(position)
    return none { (other, position) ->
        val size = sizeOf(other).scaled(position?.scale ?: 1f)
        other != control && other != control.alternate && bounds.overlaps(size.bounds(position ?: size.default(other)))
    }
}

internal fun ControlLayout.resize(
    control: Control,
    scale: Float,
    sizeOf: (Control) -> ControlSize,
): ControlLayout? {
    if (control !in this || !scale.isFinite()) return null
    val base = sizeOf(control)
    val before = this[control] ?: base.default(control)
    val bounds = base.scaled(before.scale).bounds(before)
    val targetScale = scale.coerceIn(MIN_CONTROL_SCALE, MAX_CONTROL_SCALE)
    val position = base.scaled(targetScale)
        .atCenter(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2)
        .copy(scale = targetScale)
    // A smaller control stays within the space it already occupies. This also lets
    // users resolve a collision when a saved layout is opened at a different size.
    return if (targetScale < before.scale || canPlace(control, position, sizeOf)) place(control, position) else null
}

internal fun editButtonBounds(
    layout: ControlLayout,
    button: ControlSize,
    sizeOf: (Control) -> ControlSize,
): ControlBounds? {
    val maxX = button.canvasWidth - button.width
    val maxY = button.canvasHeight - button.height
    if (maxX < 0f || maxY < 0f) return null
    val centerX = maxX / 2f
    val occupied = layout.map { (control, position) ->
        val size = sizeOf(control).scaled(position?.scale ?: 1f)
        size.bounds(position ?: size.default(control))
    }

    // A free rectangle can start at a wall or at the edge of an occupied rectangle.
    val columns = buildSet {
        add(centerX)
        add(0f)
        add(maxX)
        occupied.forEach { bounds ->
            add(floor(bounds.x - button.width))
            add(ceil(bounds.x + bounds.width))
        }
    }.filter { it in 0f..maxX }.sortedBy { abs(it - centerX) }
    val rows = (occupied.map { ceil(it.y + it.height) } + 0f).distinct().filter { it <= maxY }.sorted()
    for (y in rows) {
        for (x in columns) {
            val bounds = ControlBounds(x, y, button.width, button.height)
            if (occupied.none(bounds::overlaps)) return bounds
        }
    }
    return null
}
