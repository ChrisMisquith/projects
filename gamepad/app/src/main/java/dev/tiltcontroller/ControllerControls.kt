package dev.tiltcontroller

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private fun Control.accent(): Color = when (this) {
    Control.B -> Color(0xFFFFA39E)
    Control.X -> Color(0xFF99C6FF)
    Control.Y -> Color(0xFFFFD482)
    else -> Mint
}

@Composable
internal fun ControllerControl(
    control: Control,
    state: ControllerState,
    editing: Boolean,
    selected: Boolean,
    blocked: Boolean,
    onCalibrate: () -> Unit,
    onInput: (GamepadInput) -> Unit,
    modifier: Modifier,
) {
    val value = if (editing) Neutral else state[control]
    val accent = control.accent()
    val active = control.kind == InputKind.BUTTON && value != Neutral
    val input = if (editing || control.kind == InputKind.TILT) Modifier else Modifier.playInput(control, value, onInput)

    Surface(
        modifier = modifier.then(input),
        shape = if (control.kind == InputKind.STICK || control in FaceButtons) CircleShape else RoundedCornerShape(26),
        border = when {
            blocked -> BorderStroke(2.dp, Cockpit.error)
            selected -> BorderStroke(2.dp, Mint)
            editing -> BorderStroke(1.dp, Cockpit.outline)
            control.kind == InputKind.TRIGGER || control.kind == InputKind.STEERING ->
                BorderStroke(1.dp, Cockpit.outline.copy(alpha = .58f))
            else -> null
        },
        color = when {
            control.kind == InputKind.DPAD -> Color.Transparent
            active -> accent
            else -> Cockpit.surface
        },
        contentColor = if (active) Cockpit.onPrimary else Cockpit.onSurface,
    ) {
        when (control.kind) {
            InputKind.STICK -> Stick(control, value, accent)
            InputKind.DPAD -> DirectionPad(value)
            InputKind.TRIGGER -> Track(control, value.x, accent, horizontal = false)
            InputKind.STEERING -> Track(control, value.x, accent, horizontal = true)
            InputKind.TILT -> TiltWheel(state, value.x, editing, onCalibrate)
            InputKind.BUTTON -> Box(contentAlignment = Alignment.Center) {
                Text(
                    control.label, maxLines = 1, fontWeight = FontWeight.SemiBold,
                    style = if (control in FaceButtons) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                    color = if (active) Cockpit.onPrimary else accent,
                )
            }
        }
    }
}

private val FaceButtons = setOf(Control.A, Control.B, Control.X, Control.Y)
private const val STICK_TRAVEL = .29f

@Composable
private fun Stick(control: Control, value: GamepadInput, accent: Color) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth, maxHeight)
        Canvas(Modifier.matchParentSize()) {
            val radius = size.minDimension * .465f
            drawCircle(Cockpit.surfaceVariant, radius)
            drawCircle(Cockpit.outline.copy(alpha = .62f), radius, style = Stroke(.65.dp.toPx()))
            val point = center + Offset(value.x, -value.y) * (size.minDimension * STICK_TRAVEL)
            drawCircle(accent.copy(alpha = .22f), size.minDimension * .15f, point)
            drawCircle(accent.copy(alpha = .55f), size.minDimension * .15f, point, style = Stroke(.65.dp.toPx()))
        }
        Text(
            if (control == Control.LS) "LS" else "RS",
            Modifier.absoluteOffset {
                val travel = diameter.toPx() * STICK_TRAVEL
                IntOffset((value.x * travel).roundToInt(), (-value.y * travel).roundToInt())
            },
            color = Cockpit.onSurface.copy(alpha = .69f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun DirectionPad(value: GamepadInput) {
    Canvas(Modifier.fillMaxSize()) {
        val arm = size.minDimension * .22f
        fun segment(x: Int, y: Int, active: Boolean) {
            val spacing = arm * 1.13f
            val point = center + Offset(x * spacing, y * spacing) - Offset(arm / 2, arm / 2)
            drawRoundRect(
                if (active) Mint else Cockpit.surfaceVariant, point, Size(arm, arm),
                androidx.compose.ui.geometry.CornerRadius(arm * .21f),
            )
        }
        segment(0, 0, false)
        segment(0, -1, value.y > 0)
        segment(0, 1, value.y < 0)
        segment(-1, 0, value.x < 0)
        segment(1, 0, value.x > 0)
    }
}

@Composable
private fun Track(control: Control, value: Float, accent: Color, horizontal: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Cockpit.surfaceVariant)
            if (horizontal) {
                val end = center.x + center.x * value
                drawRect(
                    accent.copy(alpha = .27f),
                    Offset(minOf(end, center.x), 0f),
                    Size(kotlin.math.abs(end - center.x), size.height),
                )
                drawLine(accent.copy(alpha = .72f), Offset(end, 0f), Offset(end, size.height), 1.dp.toPx())
            } else if (value > 0f) {
                val top = size.height * (1f - value)
                val fillHeight = size.height - top
                if (fillHeight > 0f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(accent.copy(alpha = .19f), accent.copy(alpha = .49f)),
                            startY = top,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, fillHeight),
                    )
                }
            }
        }
        val label = if (horizontal) "Steering" else control.label
        val amount = "${(value * 100f).roundToInt()}%"
        if (horizontal) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnalogLabel(label, amount)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnalogLabel(label, amount)
            }
        }
    }
}

@Composable
private fun AnalogLabel(label: String, amount: String) {
    Text(label, color = Cockpit.onSurface.copy(alpha = .65f), style = MaterialTheme.typography.labelSmall)
    Text(amount, color = Cockpit.onSurface.copy(alpha = .89f), style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun TiltWheel(state: ControllerState, value: Float, editing: Boolean, onCalibrate: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val radius = size.minDimension * .38f
            val line = 3.dp.toPx()
            rotate(value * STEERING_LIMIT_DEGREES) {
                drawCircle(Mint, radius, style = Stroke(line))
                drawLine(Mint, center, center + Offset(-.97f, -.24f) * radius, line, StrokeCap.Round)
                drawLine(Mint, center, center + Offset(.97f, -.24f) * radius, line, StrokeCap.Round)
                drawLine(Mint, center, center + Offset(0f, 1f) * radius, line, StrokeCap.Round)
            }
        }
        Text(
            if (state.calibrated) "${(value * 100f).roundToInt()}%" else "Tilt steering",
            style = MaterialTheme.typography.labelSmall,
        )
        TextButton(onClick = onCalibrate, enabled = state.sensorReady && !editing) { Text("Calibrate") }
    }
}

@Composable
private fun Modifier.playInput(control: Control, value: GamepadInput, onInput: (GamepadInput) -> Unit): Modifier {
    val update by rememberUpdatedState(onInput)
    return pointerInput(control) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            fun inputAt(point: Offset): GamepadInput {
                val x = point.x / size.width.coerceAtLeast(1)
                val y = point.y / size.height.coerceAtLeast(1)
                return when (control.kind) {
                    InputKind.STICK -> {
                        val travel = minOf(size.width, size.height).coerceAtLeast(1) * STICK_TRAVEL
                        stickInput((point.x - size.width / 2f) / travel, (size.height / 2f - point.y) / travel)
                    }
                    InputKind.DPAD -> dpadInput(x * 2f - 1f, 1f - y * 2f)
                    InputKind.STEERING -> GamepadInput(steeringAt(x))
                    InputKind.TRIGGER -> GamepadInput(pedalAt(y))
                    else -> GamepadInput(1f)
                }
            }
            try {
                var previous = inputAt(down.position)
                update(previous)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.isConsumed) break
                    change.consume()
                    val next = inputAt(change.position)
                    if (next != previous) {
                        update(next)
                        previous = next
                    }
                }
            } finally {
                update(Neutral)
            }
        }
    }.semantics(mergeDescendants = true) {
        contentDescription = control.nameInMenu
        stateDescription = when (control.kind) {
            InputKind.STICK, InputKind.DPAD -> "X ${(value.x * 100).roundToInt()}, Y ${(value.y * 100).roundToInt()}"
            InputKind.TRIGGER, InputKind.STEERING -> "${(value.x * 100).roundToInt()}%"
            else -> if (value == Neutral) "Released" else "Pressed"
        }
        if (control.kind == InputKind.BUTTON) {
            role = Role.Button
            onClick(label = if (value == Neutral) "Press" else "Release") {
                onInput(if (value == Neutral) GamepadInput(1f) else Neutral)
                true
            }
        } else if (control.kind == InputKind.TRIGGER || control.kind == InputKind.STEERING) {
            val range = if (control.kind == InputKind.TRIGGER) 0f..1f else -1f..1f
            progressBarRangeInfo = ProgressBarRangeInfo(value.x, range)
            setProgress {
                onInput(GamepadInput(it.coerceIn(range)))
                true
            }
            customActions = listOf(CustomAccessibilityAction("Release") {
                onInput(Neutral)
                true
            })
        }
    }
}
