// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import news.openwire.R
import news.openwire.domain.layout.SplitLayout
import news.openwire.i18n.tr
import news.openwire.ui.theme.Glass
import kotlin.math.roundToInt

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** The phone's hinge: its centre in window pixels and whether it runs top to bottom. */
data class Hinge(val centerX: Float, val centerY: Float, val vertical: Boolean)

@Composable
fun rememberHinge(): Hinge? {
    val activity = LocalContext.current.activity()
    val flow = remember(activity) {
        if (activity == null) emptyFlow()
        else WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).map { info ->
            info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()?.let {
                Hinge(it.bounds.exactCenterX(), it.bounds.exactCenterY(), it.orientation == FoldingFeature.Orientation.VERTICAL)
            }
        }
    }
    val h by flow.collectAsState(initial = null)
    return h
}

/** The divider while it moves: the first pane's share of the split area, and whether a finger holds it. */
@Stable
class SplitDrag(initial: Float) {
    val first: MutableFloatState = mutableFloatStateOf(initial)
    var dragging by mutableStateOf(false)
}

/**
 * A distinct feel for each mark the divider passes: a light tick at a third, a firmer click at
 * half, a soft thud on the hinge, a double knock where letting go opens Full view. Uses the
 * vibrator's primitives where the phone has them, the standard touch feedback otherwise, and
 * stays quiet when touch vibration is off.
 */
class SplitHaptics(private val view: View) {
    private val vibrator: Vibrator? = view.context.let { c ->
        if (Build.VERSION.SDK_INT >= 31) c.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else c.getSystemService(Vibrator::class.java)
    }

    private fun on() = Settings.System.getInt(view.context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0

    /** Primitives (id, strength, delay before it in ms) where the phone plays them all; [fallback] otherwise. */
    // Every id passed in is one of VibrationEffect.Composition's PRIMITIVE_ constants (lint can't follow them through the Triple).
    @android.annotation.SuppressLint("WrongConstant")
    private fun play(fallback: Int, vararg prims: Triple<Int, Float, Int>) {
        if (!on()) return
        val v = vibrator
        if (Build.VERSION.SDK_INT >= 31 && v != null && v.hasVibrator() && v.areAllPrimitivesSupported(*prims.map { it.first }.toIntArray())) {
            val c = VibrationEffect.startComposition()
            prims.forEach { (id, scale, delay) -> c.addPrimitive(id, scale, delay) }
            runCatching { v.vibrate(c.compose()) }.onFailure { view.performHapticFeedback(fallback) }
        } else view.performHapticFeedback(fallback)
    }

    /** A finger takes the divider. */
    fun grab() {
        if (Build.VERSION.SDK_INT >= 31) play(HapticFeedbackConstants.CLOCK_TICK, Triple(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.6f, 0))
        else view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun mark(m: SplitLayout.Mark, entering: Boolean) {
        if (Build.VERSION.SDK_INT < 31) {
            view.performHapticFeedback(
                when (m) {
                    SplitLayout.Mark.THIRD -> HapticFeedbackConstants.CLOCK_TICK
                    SplitLayout.Mark.HALF -> HapticFeedbackConstants.CONTEXT_CLICK
                    SplitLayout.Mark.HINGE -> HapticFeedbackConstants.LONG_PRESS
                    SplitLayout.Mark.EDGE -> if (entering) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK
                },
            )
            return
        }
        when (m) {
            SplitLayout.Mark.THIRD -> play(HapticFeedbackConstants.CLOCK_TICK, Triple(VibrationEffect.Composition.PRIMITIVE_TICK, 0.9f, 0))
            SplitLayout.Mark.HALF -> play(HapticFeedbackConstants.CONTEXT_CLICK, Triple(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f, 0))
            SplitLayout.Mark.HINGE -> play(HapticFeedbackConstants.LONG_PRESS, Triple(VibrationEffect.Composition.PRIMITIVE_THUD, 0.9f, 0))
            SplitLayout.Mark.EDGE ->
                if (entering) play(
                    if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.LONG_PRESS,
                    Triple(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 0), Triple(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 70),
                )
                else play(
                    if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE else HapticFeedbackConstants.CLOCK_TICK,
                    Triple(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.8f, 0),
                )
        }
    }

    /** Settled on a snap point. */
    fun settle() {
        if (Build.VERSION.SDK_INT >= 31) play(HapticFeedbackConstants.CLOCK_TICK, Triple(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.5f, 0))
        else view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Let go past an edge: Full view opens. */
    fun fullView() {
        if (Build.VERSION.SDK_INT >= 31) play(
            HapticFeedbackConstants.CONFIRM,
            Triple(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.7f, 0), Triple(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 40),
        )
        else view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}

@Composable
fun rememberSplitHaptics(): SplitHaptics {
    val view = LocalView.current
    return remember(view) { SplitHaptics(view) }
}

/** A band along the split's axis, from [from] to [to] pixels, across the rest of the screen from [cross]. */
private fun Modifier.band(vertical: Boolean, cross: Int, from: () -> Float, to: () -> Float) = this
    .offset { if (vertical) IntOffset(cross, from().roundToInt()) else IntOffset(from().roundToInt(), 0) }
    .layout { m, c ->
        val len = (to() - from()).roundToInt().coerceAtLeast(0)
        val w = if (vertical) (c.maxWidth - cross).coerceAtLeast(0) else len
        val h = if (vertical) len else c.maxHeight
        val p = m.measure(Constraints.fixed(w, h))
        layout(w, h) { p.place(0, 0) }
    }

private val SHARE_LABELS = mapOf(SplitLayout.THIRD to "⅓", SplitLayout.HALF to "½", SplitLayout.TWO_THIRDS to "⅔")

/**
 * While the divider moves: both panes go to haze with what they hold on top (the masthead on the
 * news side, the story's headline on the other), and thin guides mark where it can settle. The
 * guide it would settle on lights up; past an edge, the whole split says Full view.
 * [start] is where the split area begins along its axis (after the rail when side by side),
 * [cross] where it begins across it (the rail's width when stacked).
 */
@Composable
fun SplitDragOverlay(
    drag: SplitDrag,
    haze: HazeState,
    vertical: Boolean,
    start: Float,
    cross: Int,
    areaPx: Float,
    hinge: Float?,
    newsFirst: Boolean,
    headline: String?,
) {
    val shown by animateFloatAsState(if (drag.dragging) 1f else 0f, tween(if (drag.dragging) 160 else 260), label = "splitHaze")
    if (shown == 0f) return
    // Derived, so the overlay recomposes only when the lit guide or the edge state changes.
    val magnet by remember(hinge) { derivedStateOf { SplitLayout.magnet(drag.first.floatValue, hinge) } }
    val edge by remember { derivedStateOf { SplitLayout.inEdge(drag.first.floatValue) } }
    val at = { p: Float -> start + areaPx * p }
    val style = HazeStyle(
        backgroundColor = Glass.deviceBg,
        tint = HazeTint(Glass.deviceBg.copy(alpha = if (Glass.paper) 0.72f else 0.5f)),
        blurRadius = 26.dp, noiseFactor = 0.04f,
    )

    @Composable
    fun Pane(from: () -> Float, to: () -> Float, news: Boolean) {
        Box(
            Modifier.band(vertical, cross, from, to).hazeEffect(haze, style) { alpha = shown },
            contentAlignment = Alignment.Center,
        ) {
            // A pane squeezed narrow (or short) shows just its haze; past an edge, the panes step back for the prompt.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (maxWidth >= 150.dp && (!vertical || maxHeight >= 110.dp)) Column(
                Modifier.graphicsLayer { alpha = shown * (if (edge) 0.25f else 1f); val s = 0.94f + 0.06f * shown; scaleX = s; scaleY = s }.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (news) {
                    BrandLogo(Modifier.widthIn(max = 180.dp).fillMaxWidth(0.6f))
                    Caption(tr(R.string.split_news))
                } else {
                    Caption(tr(R.string.split_story))
                    headline?.let {
                        Text(
                            it, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            style = serif(19.sp, lineHeight = 24.sp), color = Glass.textPrimary,
                            modifier = Modifier.widthIn(max = 320.dp),
                        )
                    }
                }
            }
            }
        }
    }
    Pane({ at(0f) }, { at(drag.first.floatValue) }, news = newsFirst)
    Pane({ at(drag.first.floatValue) }, { at(1f) }, news = !newsFirst)

    // Guides at each snap point; the one it would settle on lights up.
    val shape = if (Glass.paper) RectangleShape else RoundedCornerShape(50)
    SplitLayout.snapPoints(hinge).forEach { p ->
        val lit = !edge && magnet == p
        val line = if (lit) Glass.accent else Glass.textPrimary.copy(alpha = 0.22f)
        val thick = if (lit) 2.dp else 1.dp
        Box(
            Modifier.band(vertical, cross, { at(p) - 1f }, { at(p) + 1f }).graphicsLayer { alpha = shown },
            contentAlignment = Alignment.Center,
        ) {
            Box(if (vertical) Modifier.fillMaxWidth().height(thick).background(line) else Modifier.fillMaxHeight().width(thick).background(line))
        }
        val label = if (hinge != null && p == hinge) tr(R.string.split_hinge) else SHARE_LABELS[p] ?: ""
        Box(
            Modifier
                .offset {
                    val c = at(p).roundToInt()
                    if (vertical) IntOffset(cross + 16.dp.roundToPx(), c - 14.dp.roundToPx())
                    else IntOffset(c - 40.dp.roundToPx(), 64.dp.roundToPx())
                }
                .width(80.dp)
                .graphicsLayer { alpha = shown },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label, maxLines = 1, style = mono(11.sp), color = if (lit) Glass.onAccent else Glass.textPrimary,
                modifier = Modifier
                    .clip(shape)
                    .background(if (lit) Glass.accent else Glass.glassPill)
                    .border(1.dp, if (lit) Glass.accent else Glass.hairline, shape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }

    // Past an edge: letting go opens Full view.
    val full by animateFloatAsState(if (edge && drag.dragging) 1f else 0f, tween(180), label = "splitFull")
    if (full > 0f) {
        Box(Modifier.band(vertical, cross, { at(0f) }, { at(1f) }).graphicsLayer { alpha = full }, contentAlignment = Alignment.Center) {
            Text(
                tr(R.string.split_release_full), style = sans(15.sp), color = Glass.onAccent,
                modifier = Modifier.clip(shape).background(Glass.accent).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text.uppercase(), style = mono(12.sp), color = Glass.textSecondary, maxLines = 1, softWrap = false)
}

/**
 * The split view's divider: drag to resize (settles at ⅓, ½, ⅔ or the hinge), double-tap for
 * half and half, long-press for more, drag to either edge for Full view. It moves the first
 * pane's share in [drag] (read by the panes at layout); [onSettle] saves where it came to rest.
 */
@Composable
fun SplitHandle(
    drag: SplitDrag,
    vertical: Boolean,
    areaPx: Float,
    hinge: Float?,
    onSettle: (Float) -> Unit,
    onFullView: () -> Unit,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberSplitHaptics()
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val settle by rememberUpdatedState(onSettle)
    val full by rememberUpdatedState(onFullView)
    val swap by rememberUpdatedState(onSwap)
    val hingeNow by rememberUpdatedState(hinge)
    val area by rememberUpdatedState(areaPx)
    var menu by remember { mutableStateOf(false) }
    val position = drag.first

    fun glide(to: Float) = scope.launch {
        animate(position.floatValue, to, animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)) { v, _ -> position.floatValue = v }
    }
    // Saved once it has come to rest (the saved value then matches what is on screen).
    fun moveTo(to: Float) { glide(to).invokeOnCompletion { settle(to) } }

    val dragState = rememberDraggableState { delta ->
        if (area <= 0f) return@rememberDraggableState
        val from = position.floatValue
        val to = SplitLayout.clampDrag(from + delta / area)
        SplitLayout.crossed(from, to, hingeNow)?.let { p ->
            val entering = (p == SplitLayout.EDGE && to < from) || (p == 1f - SplitLayout.EDGE && to > from)
            haptics.mark(SplitLayout.markOf(p, hingeNow), entering)
        }
        position.floatValue = to
    }
    val steps = SplitLayout.snapPoints(hinge)
    val widenFirst = tr(R.string.split_widen_feed)
    val widenSecond = tr(R.string.split_widen_reader)
    val reset = tr(R.string.split_reset)
    val fullView = tr(R.string.split_full_view)
    val swapLabel = tr(R.string.split_swap)
    val label = tr(R.string.split_handle)
    // Read through derived state, so the handle redraws when the lit guide changes, not every frame.
    val near by remember(hinge) { derivedStateOf { SplitLayout.magnet(position.floatValue, hinge) } }
    val magnet = if (drag.dragging) near else null

    Box(
        modifier
            .then(if (vertical) Modifier.fillMaxWidth().height(40.dp) else Modifier.width(40.dp).fillMaxHeight())
            .draggable(
                dragState, if (vertical) Orientation.Vertical else Orientation.Horizontal, reverseDirection = rtl && !vertical,
                onDragStarted = { drag.dragging = true; haptics.grab() },
                onDragStopped = {
                    drag.dragging = false
                    when (val r = SplitLayout.release(position.floatValue, hingeNow)) {
                        is SplitLayout.Release.Snap -> { haptics.settle(); moveTo(r.position) }
                        SplitLayout.Release.FullView -> { haptics.fullView(); full() }
                    }
                },
            )
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { haptics.mark(SplitLayout.Mark.HALF, false); moveTo(SplitLayout.nearest(SplitLayout.HALF, hingeNow)) })
            }
            // Long-press and let go without moving: the menu. (Pressing, pausing, then dragging
            // just drags; the menu never takes the finger away from the divider.)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (!c.pressed) {
                            if (!moved && c.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) { haptics.grab(); menu = true }
                            break
                        }
                    }
                }
            }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(position.floatValue, 0f..1f, steps = 0)
                setProgress { v -> moveTo(SplitLayout.nearest(v, hingeNow)); true }
                customActions = listOf(
                    CustomAccessibilityAction(widenFirst) { steps.firstOrNull { it > position.floatValue + 0.01f }?.let(::moveTo) != null },
                    CustomAccessibilityAction(widenSecond) { steps.lastOrNull { it < position.floatValue - 0.01f }?.let(::moveTo) != null },
                    CustomAccessibilityAction(reset) { moveTo(SplitLayout.nearest(SplitLayout.HALF, hingeNow)); true },
                    CustomAccessibilityAction(swapLabel) { swap(); true },
                    CustomAccessibilityAction(fullView) { full(); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val grip by animateDpAsState(if (drag.dragging) 72.dp else 44.dp, label = "grip")
        val thick = if (drag.dragging) 8.dp else 6.dp
        val gripColor = when {
            magnet != null -> Glass.accent
            drag.dragging -> Glass.textPrimary.copy(alpha = 0.8f)
            else -> Glass.textPrimary.copy(alpha = if (Glass.paper) 0.6f else 0.38f)
        }
        if (Glass.paper) {
            // Newspaper: the double column rule, with a small square grip.
            if (vertical) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Glass.rule))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Glass.rule))
            } else Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(Glass.rule))
                Box(Modifier.width(1.dp).fillMaxHeight().background(Glass.rule))
            }
            Box((if (vertical) Modifier.width(grip).height(8.dp) else Modifier.width(8.dp).height(grip)).background(gripColor))
        } else {
            // Editrove: the hairline, with a frosted pill on it.
            Box(if (vertical) Modifier.fillMaxWidth().height(1.dp).background(Glass.hairline) else Modifier.width(1.dp).fillMaxHeight().background(Glass.hairline))
            Box(
                (if (vertical) Modifier.width(grip).height(thick) else Modifier.width(thick).height(grip))
                    .clip(RoundedCornerShape(50)).background(gripColor),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(swapLabel) }, onClick = { menu = false; swap() })
            DropdownMenuItem(text = { Text(reset) }, onClick = { menu = false; moveTo(SplitLayout.nearest(SplitLayout.HALF, hingeNow)) })
            DropdownMenuItem(text = { Text(fullView) }, onClick = { menu = false; full() })
        }
    }
}

/**
 * In Full view: a thin grip in the gutter at the screen's end edge; tap it or drag it in to go back
 * to the split. Its strip is kept from the system back gesture (well under Android's 200dp limit).
 */
@Composable
fun FullViewGrip(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberSplitHaptics()
    val back by rememberUpdatedState(onBack)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val label = tr(R.string.split_back)
    Box(
        modifier
            .width(26.dp).height(120.dp)
            .systemGestureExclusion()
            .pointerInput(rtl) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f; haptics.grab() },
                    onHorizontalDrag = { _, d -> dx += if (rtl) d else -d },
                    onDragEnd = { if (dx > 24.dp.toPx()) { haptics.settle(); back() } },
                )
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { haptics.settle(); back() }) }
            .semantics { contentDescription = label; onClick(label) { back(); true } },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.width(if (Glass.paper) 4.dp else 5.dp).height(52.dp)
                .clip(if (Glass.paper) RectangleShape else RoundedCornerShape(50))
                .background(Glass.textPrimary.copy(alpha = 0.42f)),
        )
    }
}
