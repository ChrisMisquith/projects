package dev.tiltcontroller

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.waterfall
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

internal val Mint = Color(0xFF9CEAC9)
private val EditButtonWidth = 112.dp
private val EditButtonHeight = 48.dp
internal val Cockpit = darkColorScheme(
    background = Color(0xFF101617), surface = Color(0xFF1B2526), surfaceVariant = Color(0xFF2B3939),
    onSurface = Color(0xFFEDF6F2), onSurfaceVariant = Color(0xFFB7CAC3),
    primary = Mint, onPrimary = Color(0xFF10261E), outline = Color(0xFF778D84), error = Color(0xFFFFB4AB),
)

@Composable
internal fun ControllerScreen(
    state: ControllerState,
    layout: ControlLayout,
    tiltTarget: Control,
    editing: Boolean,
    onEdit: () -> Unit,
    onChangeLayout: (ControlLayout) -> Unit,
    onChangeTiltTarget: (Control) -> Unit,
    onDrivingLayout: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onToggleTilt: () -> Unit,
    onCalibrate: () -> Unit,
    onInput: (Control, GamepadInput, Boolean) -> Unit,
) {
    MaterialTheme(colorScheme = Cockpit) {
        val protectedInsets = WindowInsets.displayCutout.union(WindowInsets.waterfall).union(WindowInsets.captionBar)
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Cockpit.background)
                .windowInsetsPadding(protectedInsets).padding(4.dp),
        ) {
            val density = LocalDensity.current
            val playfieldWidthPx = with(density) { maxWidth.toPx() }
            val playfieldHeightPx = with(density) { maxHeight.toPx() }
            val buttonWidthPx = with(density) { minOf(EditButtonWidth, maxWidth).toPx() }
            val buttonHeightPx = with(density) { EditButtonHeight.toPx() }
            val editBounds = remember(layout, editing, playfieldWidthPx, playfieldHeightPx, buttonWidthPx, buttonHeightPx, density) {
                if (editing) return@remember null
                val button = ControlSize(buttonWidthPx, buttonHeightPx, playfieldWidthPx, playfieldHeightPx)
                editButtonBounds(layout, button) { control ->
                    controlSize(control, playfieldWidthPx, playfieldHeightPx, density.density)
                }
            }
            BackHandler(enabled = !editing && editBounds == null, onBack = onEdit)
            ControlCanvas(
                state = state,
                layout = layout,
                tiltTarget = tiltTarget,
                editing = editing,
                onChangeLayout = onChangeLayout,
                onChangeTiltTarget = onChangeTiltTarget,
                onDrivingLayout = onDrivingLayout,
                onCancel = onCancel,
                onSave = onSave,
                onToggleTilt = onToggleTilt,
                onCalibrate = onCalibrate,
                onInput = onInput,
            )
            if (editBounds != null) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.place(editBounds),
                ) {
                    Text("Edit layout", color = Cockpit.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

private data class LayoutDrag(val control: Control, val point: Offset, val fromMenu: Boolean)

@Composable
private fun ControlCanvas(
    state: ControllerState,
    layout: ControlLayout,
    tiltTarget: Control,
    editing: Boolean,
    onChangeLayout: (ControlLayout) -> Unit,
    onChangeTiltTarget: (Control) -> Unit,
    onDrivingLayout: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onToggleTilt: () -> Unit,
    onCalibrate: () -> Unit,
    onInput: (Control, GamepadInput, Boolean) -> Unit,
) {
    var showMenu by remember(editing) { mutableStateOf(false) }
    var selected by remember(editing) { mutableStateOf<Control?>(null) }
    var feedback by remember(editing) { mutableStateOf<String?>(null) }
    var resizing by remember(editing) { mutableStateOf(false) }
    var dockAtTop by remember(editing) { mutableStateOf(false) }
    BackHandler(enabled = editing) {
        when {
            showMenu -> showMenu = false
            resizing -> resizing = false
            else -> onCancel()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val menuWidth = minOf(290.dp, maxWidth * .48f)
        val dockWidth = maxWidth - if (showMenu) menuWidth else 0.dp
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { maxHeight.toPx() }
        val viewport = remember(width, height, density.density) {
            Control.entries.associateWith { controlSize(it, width, height, density.density) }
        }
        val currentLayout by rememberUpdatedState(layout)
        val changeLayout by rememberUpdatedState(onChangeLayout)
        var drag by remember(editing, viewport) { mutableStateOf<LayoutDrag?>(null) }
        var canvasOrigin by remember { mutableStateOf(Offset.Zero) }

        fun select(control: Control) {
            selected = control
            feedback = null
        }

        fun center(control: Control): Offset {
            val position = currentLayout[control]
            val size = viewport.getValue(control).scaled(position?.scale ?: 1f)
            val bounds = size.bounds(position ?: size.default(control))
            return Offset(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2)
        }

        fun finish(active: LayoutDrag): Boolean {
            val scale = currentLayout[active.control]?.scale ?: 1f
            val position = viewport.getValue(active.control).scaled(scale)
                .atCenter(active.point.x, active.point.y).copy(scale = scale)
            val inside = active.point.x in 0f..width && active.point.y in 0f..height
            val valid = (!active.fromMenu || inside) && currentLayout.canPlace(active.control, position, viewport::getValue)
            if (valid) {
                changeLayout(currentLayout.place(active.control, position))
                select(active.control)
            } else {
                feedback = if (inside || !active.fromMenu) "Controls need room" else "Drop on the layout"
            }
            drag = null
            return valid
        }

        fun add(control: Control) {
            if (control in currentLayout) {
                select(control)
                return
            }
            val sizing = viewport.getValue(control)
            val previous = control.alternate?.takeIf { it in currentLayout }
            val start = previous?.let { center(it) }
            val preferred = if (start == null) sizing.default(control) else sizing.atCenter(start.x, start.y)
            val candidate = sequence {
                yield(preferred)
                for (row in 0..10) for (column in 0..16) yield(ControlPosition(column / 16f, row / 10f))
            }.firstOrNull { currentLayout.canPlace(control, it, viewport::getValue) }
            if (candidate == null) {
                feedback = "Move a control to make room"
            } else {
                changeLayout(currentLayout.place(control, candidate))
                select(control)
            }
        }

        Box(Modifier.fillMaxSize().onGloballyPositioned { canvasOrigin = it.positionInRoot() }) {
            if (editing) Canvas(Modifier.matchParentSize()) {
                val step = 18.dp.toPx()
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2
                    while (x < size.width) {
                        drawCircle(Cockpit.outline.copy(alpha = .42f), 1.dp.toPx(), Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }

            for ((control, position) in layout) key(control) {
                val scale = position?.scale ?: 1f
                val sizing = viewport.getValue(control).scaled(scale)
                val active = drag?.takeIf { it.control == control && !it.fromMenu }
                val placed = active?.point?.let { sizing.atCenter(it.x, it.y).copy(scale = scale) }
                    ?: position ?: sizing.default(control)
                val move = if (editing) {
                    Modifier.pointerInput(control) { detectTapGestures(onTap = { select(control) }) }
                        .pointerInput(control, viewport) {
                            detectDragGestures(
                                onDragStart = {
                                    select(control)
                                    drag = LayoutDrag(control, center(control), false)
                                },
                                onDrag = { change, delta ->
                                    change.consume()
                                    drag?.takeIf { it.control == control }?.let { drag = it.copy(point = it.point + delta) }
                                },
                                onDragEnd = { drag?.takeIf { it.control == control }?.let(::finish) },
                                onDragCancel = { drag = null },
                            )
                        }.semantics {
                            contentDescription = "Move ${control.nameInMenu}"
                            onClick("Select") {
                                select(control)
                                true
                            }
                            val step = with(density) { 24.dp.toPx() }
                            customActions = listOf(
                                CustomAccessibilityAction("Move left") {
                                    finish(LayoutDrag(control, center(control) + Offset(-step, 0f), false))
                                },
                                CustomAccessibilityAction("Move right") {
                                    finish(LayoutDrag(control, center(control) + Offset(step, 0f), false))
                                },
                                CustomAccessibilityAction("Move up") {
                                    finish(LayoutDrag(control, center(control) + Offset(0f, -step), false))
                                },
                                CustomAccessibilityAction("Move down") {
                                    finish(LayoutDrag(control, center(control) + Offset(0f, step), false))
                                },
                            )
                        }
                } else Modifier
                val displayState = if (editing) state.copy(tiltTarget = tiltTarget) else state
                ControllerControl(
                    control, displayState, editing, selected == control,
                    active != null && !layout.canPlace(control, placed, viewport::getValue),
                    onToggleTilt, onCalibrate, { input, touching -> onInput(control, input, touching) },
                    Modifier.zIndex(if (active == null) 0f else 3f).place(sizing.bounds(placed)).then(move),
                )
            }
            val menuDrag = drag?.takeIf { it.fromMenu }
            if (showMenu) {
                ControlPalette(
                    layout = layout, sensorAvailable = state.sensorAvailable, origin = canvasOrigin,
                    onPreset = { useDriving ->
                        selected = null
                        resizing = false
                        feedback = null
                        showMenu = false
                        if (useDriving) onDrivingLayout() else changeLayout(XboxLayout)
                    },
                    onAdd = ::add,
                    onStartDrag = { control, point ->
                        feedback = null
                        drag = LayoutDrag(control, point, true)
                    },
                    onDrag = { delta -> drag?.takeIf { it.fromMenu }?.let { drag = it.copy(point = it.point + delta) } },
                    onEndDrag = { drag?.takeIf { it.fromMenu }?.let(::finish) },
                    onCancelDrag = { drag = null },
                    modifier = Modifier.align(Alignment.CenterStart).zIndex(4f).width(menuWidth)
                        .fillMaxHeight().alpha(if (drag == null) 1f else 0f),
                )
            }
            if (menuDrag != null) {
                val sizing = viewport.getValue(menuDrag.control)
                val position = sizing.atCenter(menuDrag.point.x, menuDrag.point.y)
                ControllerControl(
                    menuDrag.control, state.copy(tiltTarget = tiltTarget), true, true,
                    !layout.canPlace(menuDrag.control, position, viewport::getValue),
                    {}, {}, { _, _ -> }, Modifier.zIndex(5f).place(sizing.bounds(position)),
                )
            }
            if (editing && drag == null) {
                val chosen = selected?.takeIf(layout::containsKey)
                val scale = chosen?.let { layout[it]?.scale } ?: 1f
                val alignment = when {
                    dockAtTop && showMenu -> Alignment.TopEnd
                    dockAtTop -> Alignment.TopCenter
                    showMenu -> Alignment.BottomEnd
                    else -> Alignment.BottomCenter
                }
                EditorDock(
                    chosen, scale, tiltTarget, resizing, showMenu, dockAtTop, feedback,
                    onToggleTiltTarget = {
                        onChangeTiltTarget(if (tiltTarget == Control.RS) Control.LS else Control.RS)
                    },
                    onResize = { requestedScale ->
                        chosen?.let { control ->
                            val size = (requestedScale / CONTROL_SCALE_STEP).roundToInt() * CONTROL_SCALE_STEP
                            val updated = currentLayout.resize(control, size, viewport::getValue)
                            feedback = if (updated == null) "Controls need room" else null
                            if (updated != null) changeLayout(updated)
                        }
                    },
                    onToggleSize = { resizing = !resizing },
                    onRemove = {
                        chosen?.let { changeLayout(layout - it) }
                        selected = null
                        resizing = false
                        feedback = null
                    },
                    onToggleMenu = { showMenu = !showMenu },
                    onMoveDock = { dockAtTop = !dockAtTop },
                    onCancel = onCancel,
                    onSave = onSave,
                    modifier = Modifier.align(alignment).zIndex(6f).widthIn(max = dockWidth),
                )
            }
        }
    }
}

@Composable
private fun EditorDock(
    selected: Control?,
    scale: Float,
    tiltTarget: Control,
    resizing: Boolean,
    showMenu: Boolean,
    dockAtTop: Boolean,
    feedback: String?,
    onToggleTiltTarget: () -> Unit,
    onResize: (Float) -> Unit,
    onToggleSize: () -> Unit,
    onRemove: () -> Unit,
    onToggleMenu: () -> Unit,
    onMoveDock: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Cockpit.surfaceVariant,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (feedback != null) {
                Text(
                    feedback, modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = Cockpit.error, style = MaterialTheme.typography.labelSmall,
                )
            }
            if (selected != null && resizing) {
                Text(
                    "${selected.label} · ${(scale * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onResize(scale - CONTROL_SCALE_STEP) },
                        enabled = scale > MIN_CONTROL_SCALE,
                    ) { Text("Smaller") }
                    Slider(
                        value = scale,
                        onValueChange = onResize,
                        valueRange = MIN_CONTROL_SCALE..MAX_CONTROL_SCALE,
                        modifier = Modifier.weight(1f).semantics { contentDescription = "Control size" },
                    )
                    TextButton(
                        onClick = { onResize(scale + CONTROL_SCALE_STEP) },
                        enabled = scale < MAX_CONTROL_SCALE,
                    ) { Text("Larger") }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.Center,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected != null) {
                    if (selected == Control.TILT) {
                        TextButton(onClick = onToggleTiltTarget) { Text("Steers: ${tiltTarget.shortLabel}") }
                    }
                    TextButton(onClick = onToggleSize) { Text(if (resizing) "Close size" else "Size") }
                    TextButton(onClick = onRemove) { Text("Remove") }
                }
                TextButton(onClick = onToggleMenu) { Text(if (showMenu) "Close menu" else "Add controls") }
                TextButton(onClick = onMoveDock) { Text(if (dockAtTop) "Dock bottom" else "Dock top") }
                TextButton(onClick = onCancel) { Text("Cancel") }
                Button(onClick = onSave) { Text("Done") }
            }
        }
    }
}

@Composable
private fun Modifier.place(bounds: ControlBounds): Modifier {
    val density = LocalDensity.current
    return absoluteOffset { IntOffset(bounds.x.roundToInt(), bounds.y.roundToInt()) }
        .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() })
}

private enum class PaletteTab(val label: String, val controls: List<Control>) {
    BUTTONS("Buttons", listOf(Control.A, Control.B, Control.X, Control.Y, Control.LB, Control.RB, Control.VIEW, Control.MENU, Control.GUIDE, Control.SHARE)),
    STICKS("Sticks", listOf(Control.DPAD, Control.LS, Control.RS, Control.LS_CLICK, Control.RS_CLICK)),
    TRIGGERS("Triggers", listOf(Control.LT_ANALOG, Control.RT_ANALOG, Control.LT_BUTTON, Control.RT_BUTTON)),
    MORE("More", listOf(Control.TILT, Control.STEERING, Control.LEFT, Control.RIGHT, Control.BRAKE)),
}

@Composable
private fun ControlPalette(
    layout: ControlLayout,
    sensorAvailable: Boolean,
    origin: Offset,
    onPreset: (Boolean) -> Unit,
    onAdd: (Control) -> Unit,
    onStartDrag: (Control, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onEndDrag: () -> Unit,
    onCancelDrag: () -> Unit,
    modifier: Modifier,
) {
    var tab by remember { mutableStateOf(PaletteTab.BUTTONS) }
    val dragStart by rememberUpdatedState(onStartDrag)
    val move by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEndDrag)
    val cancel by rememberUpdatedState(onCancelDrag)
    val canvasOrigin by rememberUpdatedState(origin)
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = Cockpit.surfaceVariant, tonalElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (section in PaletteTab.entries) {
                    FilterChip(selected = tab == section, onClick = { tab = section }, label = {
                        Text(section.label, style = MaterialTheme.typography.labelSmall)
                    })
                }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("Drag onto the layout or tap to add", style = MaterialTheme.typography.labelSmall)
                for (line in tab.controls.chunked(2)) {
                    Row(Modifier.fillMaxWidth()) {
                        for (control in line) key(control) {
                            val enabled = control !in layout && (control != Control.TILT || sensorAvailable)
                            var itemOrigin by remember { mutableStateOf(Offset.Zero) }
                            val tile = Modifier.weight(1f).onGloballyPositioned { itemOrigin = it.positionInRoot() }
                            val gesture = if (enabled) Modifier.pointerInput(control) {
                                detectDragGestures(
                                    onDragStart = { touch -> dragStart(control, itemOrigin - canvasOrigin + touch) },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        move(delta)
                                    },
                                    onDragEnd = { end() },
                                    onDragCancel = { cancel() },
                                )
                            } else Modifier
                            TextButton(modifier = tile.then(gesture), enabled = enabled, onClick = { onAdd(control) }) {
                                Text(control.nameInMenu, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                        if (line.size == 1) Box(Modifier.weight(1f))
                    }
                }
                if (tab == PaletteTab.MORE) {
                    Row {
                        TextButton(onClick = { onPreset(false) }) { Text("Xbox default") }
                        TextButton(onClick = { onPreset(true) }) { Text("Driving layout") }
                    }
                }
            }
        }
    }
}
