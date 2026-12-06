package dev.tiltcontroller

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

private val Mint = Color(0xFF9CEAC9)
private val Apricot = Color(0xFFFFB98D)
private val Cockpit = darkColorScheme(
    background = Color(0xFF101617),
    surface = Color(0xFF1B2526),
    surfaceVariant = Color(0xFF2B3939),
    onSurface = Color(0xFFEDF6F2),
    onSurfaceVariant = Color(0xFFB7CAC3),
    primary = Mint,
    onPrimary = Color(0xFF10261E),
    outline = Color(0xFF778D84),
)

@Composable
internal fun ControllerScreen(
    state: ControllerState,
    onModeChanged: (Boolean) -> Unit,
    onCalibrate: () -> Unit,
    onControlChanged: (Control, Boolean) -> Unit,
) {
    MaterialTheme(colorScheme = Cockpit) {
        Box(
            modifier = Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            BoxWithConstraints(
                modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth().padding(horizontal = 20.dp),
            ) {
                val wide = maxWidth >= 570.dp
                val showHeaderSideBySide = maxWidth >= 360.dp
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (showHeaderSideBySide) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            ControllerTitle()
                            ModePicker(state, onModeChanged)
                        }
                    } else {
                        ControllerTitle()
                        ModePicker(state, onModeChanged)
                    }

                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            SteeringPanel(state, onCalibrate, onControlChanged, Modifier.weight(1.15f))
                            PedalsPanel(state, onControlChanged, Modifier.weight(1f))
                        }
                    } else {
                        SteeringPanel(state, onCalibrate, onControlChanged, Modifier.fillMaxWidth())
                        PedalsPanel(state, onControlChanged, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun ControllerTitle() {
    Column {
        Text("Tilt Controller", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("Local preview", style = MaterialTheme.typography.labelMedium, color = Cockpit.onSurfaceVariant)
    }
}

@Composable
private fun ModePicker(state: ControllerState, onModeChanged: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ModeButton("Tilt", state.tiltMode, state.sensorAvailable) { onModeChanged(true) }
        ModeButton("Touch", !state.tiltMode, enabled = true) { onModeChanged(false) }
    }
}

@Composable
private fun ModeButton(label: String, selectedMode: Boolean, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { selected = selectedMode },
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selectedMode) Cockpit.primary else Color.Transparent,
            contentColor = if (selectedMode) Cockpit.onPrimary else Cockpit.onSurface,
        ),
    ) { Text(label) }
}

@Composable
private fun SteeringPanel(
    state: ControllerState,
    onCalibrate: () -> Unit,
    onControlChanged: (Control, Boolean) -> Unit,
    modifier: Modifier,
) {
    Surface(modifier, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Steering", style = MaterialTheme.typography.titleMedium)
                if (state.tiltMode) {
                    OutlinedButton(onClick = onCalibrate, enabled = state.sensorReady) { Text("Calibrate") }
                }
            }
            val percent = (state.steering * 100f).roundToInt()
            val position = if (percent == 0) "Center" else "${abs(percent)}% ${if (percent < 0) "left" else "right"}"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SteeringWheel(state.steering)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(position, style = MaterialTheme.typography.titleLarge, color = Mint)
                    Text(
                        when {
                            !state.sensorAvailable -> "Tilt sensor unavailable"
                            !state.tiltMode -> "Touch steering"
                            !state.sensorReady -> "Waiting for sensor"
                            !state.calibrated -> "Hold steady and tap Calibrate"
                            else -> "Tilt calibrated"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Cockpit.onSurfaceVariant,
                    )
                }
            }

            if (!state.tiltMode) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HoldControl("Left", state.left, Mint, Modifier.weight(1f)) { onControlChanged(Control.LEFT, it) }
                    HoldControl("Right", state.right, Mint, Modifier.weight(1f)) { onControlChanged(Control.RIGHT, it) }
                }
            }
        }
    }
}

@Composable
private fun SteeringWheel(steering: Float) {
    Canvas(Modifier.size(104.dp)) {
        val radius = size.minDimension * 0.41f
        val line = 4.dp.toPx()
        drawCircle(Cockpit.surfaceVariant, radius = size.minDimension * 0.48f)
        rotate(steering * STEERING_LIMIT_DEGREES) {
            drawCircle(Mint, radius, style = Stroke(line))
            val spokes = listOf(AngleLeft, AngleRight, AngleDown)
            spokes.forEach { point ->
                drawLine(Mint, center, center + point * radius, strokeWidth = line, cap = StrokeCap.Round)
            }
            drawCircle(Mint, line * 1.7f)
        }
    }
}

private val AngleLeft = Offset(-0.97f, -0.24f)
private val AngleRight = Offset(0.97f, -0.24f)
private val AngleDown = Offset(0f, 1f)

@Composable
private fun PedalsPanel(
    state: ControllerState,
    onControlChanged: (Control, Boolean) -> Unit,
    modifier: Modifier,
) {
    Surface(modifier, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Pedals", style = MaterialTheme.typography.titleMedium)
            HoldControl("Accelerate", state.throttle, Mint, Modifier.fillMaxWidth()) { onControlChanged(Control.ACCELERATE, it) }
            HoldControl("Brake", state.brake, Apricot, Modifier.fillMaxWidth()) { onControlChanged(Control.BRAKE, it) }
        }
    }
}

@Composable
private fun HoldControl(
    label: String,
    pressed: Boolean,
    accent: Color,
    modifier: Modifier,
    onPressed: (Boolean) -> Unit,
) {
    val update = rememberUpdatedState(onPressed)
    Surface(
        modifier = modifier.heightIn(min = 56.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    update.value(true)
                    try {
                        waitForUpOrCancellation()?.consume()
                    } finally {
                        update.value(false)
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = if (pressed) "Pressed" else "Released"
                onClick(label = if (pressed) "Release" else "Press") {
                    update.value(!pressed)
                    true
                }
            },
        shape = RoundedCornerShape(15.dp),
        color = if (pressed) accent else Cockpit.surfaceVariant,
        contentColor = if (pressed) Cockpit.onPrimary else Cockpit.onSurface,
    ) {
        Box(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
