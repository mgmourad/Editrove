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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HorizontalSplit
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import news.openwire.R
import news.openwire.domain.layout.SplitDirection
import news.openwire.domain.layout.SplitLayout
import news.openwire.i18n.tr
import news.openwire.ui.theme.Glass
import kotlin.math.abs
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

    /** The pill's give: above 0 it runs longer and thinner (a fast drag, a pull at an edge); below 0 it squashes (the bounce as it lands). */
    val stretch: MutableFloatState = mutableFloatStateOf(0f)

    /** The tray of actions that opens from the pill when it's tapped. */
    var tray by mutableStateOf(false)

    /** Just back from Full view: the divider springs out from the edge to its saved place. */
    var opening = false

    /** On its way to Full view (the divider is gliding to the edge). */
    var leaving = false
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

/** The pill at rest: its length along the divider and its thickness across it. */
private val PILL_LEN = 60.dp
private val PILL_THICK = 14.dp

/** The strip a finger can take the divider by. */
private val TOUCH = 52.dp

private val pillShape @Composable get() = if (Glass.paper) RectangleShape else RoundedCornerShape(50)

/** Where the pill's centre is: on the divider, halfway across the split area. */
private fun Density.pillCentre(vertical: Boolean, at: Float, cross: Int, crossPx: Float): IntOffset {
    val mid = (cross + crossPx / 2f).roundToInt()
    return if (vertical) IntOffset(mid, at.roundToInt()) else IntOffset(at.roundToInt(), mid)
}

/**
 * While the divider moves: both panes go to haze with what they hold on top (the masthead on the
 * news side, the story's headline on the other), and small detents pop in along the pill's track
 * where it can settle. The one it would settle on swells into the accent and names itself; past
 * an edge, the whole split says Full view.
 * [start] is where the split area begins along its axis (after the rail when side by side),
 * [cross] where it begins across it (the rail's width when stacked), [crossPx] its size across.
 */
@Composable
fun SplitDragOverlay(
    drag: SplitDrag,
    haze: HazeState,
    vertical: Boolean,
    start: Float,
    cross: Int,
    crossPx: Float,
    areaPx: Float,
    hinge: Float?,
    newsFirst: Boolean,
    headline: String?,
) {
    val shown by animateFloatAsState(if (drag.dragging) 1f else 0f, tween(if (drag.dragging) 160 else 260), label = "splitHaze")
    val points = remember(hinge) { SplitLayout.snapPoints(hinge) }
    // The detents pop in one after another as the finger takes the divider, and fold away together.
    val pops = remember(points.size) { List(points.size) { Animatable(0f) } }
    LaunchedEffect(drag.dragging, pops) {
        pops.forEachIndexed { i, a ->
            launch {
                if (drag.dragging) { delay(45L * i); a.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f)) }
                else a.animateTo(0f, tween(150))
            }
        }
    }
    if (shown == 0f) return
    // Derived, so the overlay recomposes only when the lit detent or the edge state changes.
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
            Modifier.band(vertical, cross, from, to).hazeEffect(haze, style) { alpha = shown; inputScale = HazeBlurScale },
            contentAlignment = Alignment.Center,
        ) {
            // A pane squeezed narrow (or short) shows just its haze; past an edge, the panes step back for the prompt.
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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

    // Detents: a row of dots above the panes' middle and a mirrored row below it, clear of the
    // masthead and the headline. Each pulses with soft rings; the one it would settle on swells
    // into an accent capsule, and the lower one names itself.
    val paper = Glass.paper
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "detentPulse").animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(1800, easing = androidx.compose.animation.core.LinearEasing)),
        label = "detentRing",
    )
    val ringBase = Glass.textPrimary
    val ringLit = Glass.accent
    val density = LocalDensity.current
    // How far each row sits from the middle: past the panes' content, but on screen.
    val rowPx = with(density) { minOf((if (vertical) 200.dp else 150.dp).toPx(), crossPx / 2f - 36.dp.toPx()).coerceAtLeast(0f) }
    points.forEachIndexed { i, p ->
        val lit = !edge && magnet == p
        val swell by animateFloatAsState(if (lit) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 520f), label = "detent")
        val len = 8.dp + 18.dp * swell
        val thick = 8.dp + 2.dp * swell
        for (side in intArrayOf(-1, 1)) {
            Box(
                Modifier
                    .offset {
                        val c = pillCentre(vertical, at(p), cross, crossPx)
                        val r = 20.dp.roundToPx()
                        val d = (rowPx * side).roundToInt()
                        if (vertical) IntOffset(c.x + d - r, c.y - r) else IntOffset(c.x - r, c.y + d - r)
                    }
                    .size(40.dp)
                    .graphicsLayer { val sc = pops[i].value; scaleX = sc; scaleY = sc; alpha = shown }
                    .drawBehind {
                        // Two rings, half a beat apart, each spreading out and fading; staggered along the row.
                        for (k in 0..1) {
                            val t = (pulse + i * 0.17f + k * 0.5f) % 1f
                            drawCircle(
                                (if (lit) ringLit else ringBase).copy(alpha = (1f - t) * (if (lit) 0.7f else 0.4f)),
                                radius = 4.dp.toPx() + 14.dp.toPx() * t,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(if (vertical) len else thick, if (vertical) thick else len)
                        .clip(if (paper) RectangleShape else RoundedCornerShape(50))
                        .background(if (swell > 0.01f) Glass.accent.copy(alpha = 0.4f + 0.6f * swell) else Glass.textPrimary.copy(alpha = 0.4f))
                        .border(1.dp, if (swell > 0.01f) Glass.accent else Glass.hairline, if (paper) RectangleShape else RoundedCornerShape(50)),
                )
            }
        }
        // Its name, just past the lower dot, while it's lit.
        if (swell > 0.01f) {
            val label = if (hinge != null && p == hinge) tr(R.string.split_hinge) else SHARE_LABELS[p] ?: ""
            Box(
                Modifier
                    .offset {
                        val c = pillCentre(vertical, at(p), cross, crossPx)
                        val past = (rowPx + 30.dp.toPx()).roundToInt()
                        if (vertical) IntOffset(c.x + past, c.y - 14.dp.roundToPx())
                        else IntOffset(c.x - 40.dp.roundToPx(), c.y + past - 14.dp.roundToPx())
                    }
                    .size(80.dp, 28.dp)
                    .graphicsLayer { alpha = swell.coerceIn(0f, 1f) * shown; val sc = 0.7f + 0.3f * swell; scaleX = sc; scaleY = sc },
                contentAlignment = if (vertical) Alignment.CenterStart else Alignment.Center,
            ) {
                Text(
                    label, maxLines = 1, style = mono(11.sp), color = Glass.onAccent,
                    modifier = Modifier.clip(pillShape).background(Glass.accent).padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }

    // Past an edge: letting go opens Full view.
    val full by animateFloatAsState(if (edge && drag.dragging) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "splitFull")
    if (full > 0.01f) {
        Box(
            Modifier.band(vertical, cross, { at(0f) }, { at(1f) }).graphicsLayer { alpha = full.coerceIn(0f, 1f); val s = 0.85f + 0.15f * full; scaleX = s; scaleY = s },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tr(R.string.split_release_full), style = sans(15.sp), color = Glass.onAccent,
                modifier = Modifier.clip(pillShape).background(Glass.accent).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text.uppercase(), style = mono(12.sp), color = Glass.textSecondary, maxLines = 1, softWrap = false)
}

/** What the finger is doing to the divider (kept out of state: it changes every frame and nothing draws it directly). */
private class DragTrack {
    /** Where the finger would put the divider, before the edges resist. */
    var raw = 0f
    var lastNs = 0L
    var glide: Job? = null
    var wobble: Job? = null
}

/**
 * The split view's divider: a floating glass pill, no line. Drag it to resize (it stretches with
 * the speed of the drag, resists past the edge marks, and lands on ⅓, ½, ⅔ or the hinge with a
 * little bounce); drag it to either edge for Full view. Tap it for a tray of glyphs: swap sides,
 * turn the split, half and half, Full view. It moves the first pane's share in [drag] (read by
 * the panes at layout); [onSettle] saves where it came to rest. Placed like [SplitDragOverlay].
 */
@Composable
fun SplitHandle(
    drag: SplitDrag,
    haze: HazeState?,
    vertical: Boolean,
    start: Float,
    cross: Int,
    crossPx: Float,
    areaPx: Float,
    hinge: Float?,
    onSettle: (Float) -> Unit,
    onFullView: () -> Unit,
    onSwap: () -> Unit,
    onDirection: (SplitDirection) -> Unit,
) {
    val haptics = rememberSplitHaptics()
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val pxPerDp = LocalDensity.current.density
    val settle by rememberUpdatedState(onSettle)
    val full by rememberUpdatedState(onFullView)
    val swap by rememberUpdatedState(onSwap)
    val turn by rememberUpdatedState(onDirection)
    val hingeNow by rememberUpdatedState(hinge)
    val area by rememberUpdatedState(areaPx)
    val position = drag.first
    val track = remember { DragTrack() }

    /** The pill wobbles back to its shape: a negative [velocity] squashes it first. */
    fun bounce(velocity: Float) {
        track.wobble?.cancel()
        track.wobble = scope.launch {
            animate(drag.stretch.floatValue, 0f, initialVelocity = velocity, animationSpec = spring(dampingRatio = 0.3f, stiffness = 280f)) { v, _ ->
                drag.stretch.floatValue = v
            }
        }
    }
    // Springs a little past the point and back; saved once it has come to rest (the saved value then matches the screen).
    fun moveTo(to: Float) {
        track.glide?.cancel()
        track.glide = scope.launch {
            animate(position.floatValue, to, animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f)) { v, _ -> position.floatValue = v }
        }.also { job -> job.invokeOnCompletion { if (it == null) { bounce(-2.5f); settle(to) } } }
    }

    // While held, the stretch eases off as the finger slows, but holds while the divider is pulled into an edge.
    LaunchedEffect(drag.dragging) {
        if (!drag.dragging) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            drag.stretch.floatValue = maxOf(drag.stretch.floatValue * 0.86f, SplitLayout.edgePull(position.floatValue))
        }
    }

    val dragState = rememberDraggableState { delta ->
        if (area <= 0f) return@rememberDraggableState
        val now = System.nanoTime()
        val ms = ((now - track.lastNs) / 1_000_000f).coerceIn(4f, 64f)
        track.lastNs = now
        track.raw = (track.raw + delta / area).coerceIn(-0.5f, 1.5f)
        val from = position.floatValue
        val to = SplitLayout.rubber(track.raw)
        SplitLayout.crossed(from, to, hingeNow)?.let { p ->
            val entering = (p == SplitLayout.EDGE && to < from) || (p == 1f - SplitLayout.EDGE && to > from)
            haptics.mark(SplitLayout.markOf(p, hingeNow), entering)
        }
        position.floatValue = to
        // About 2dp a millisecond is a brisk drag: the pill at full stretch.
        val speed = (abs(delta) / pxPerDp / ms / 2f).coerceIn(0f, 1f)
        drag.stretch.floatValue = maxOf(drag.stretch.floatValue, speed, SplitLayout.edgePull(to))
    }
    val steps = SplitLayout.snapPoints(hinge)
    val widenFirst = tr(R.string.split_widen_feed)
    val widenSecond = tr(R.string.split_widen_reader)
    val reset = tr(R.string.split_reset)
    val fullView = tr(R.string.split_full_view)
    val swapLabel = tr(R.string.split_swap)
    val turnLabel = tr(if (vertical) R.string.split_dir_side else R.string.split_dir_stacked)
    val label = tr(R.string.split_handle)
    val options = tr(R.string.split_options)
    // Read through derived state, so the pill redraws when it nears a detent, not every frame.
    val near by remember(hinge) { derivedStateOf { SplitLayout.magnet(position.floatValue, hinge) } }
    val lit = drag.dragging && near != null

    fun toggleTray() { haptics.grab(); drag.tray = !drag.tray }

    Box(
        Modifier
            .offset {
                val at = (start + areaPx * position.floatValue - TOUCH.toPx() / 2f).roundToInt()
                if (vertical) IntOffset(cross, at) else IntOffset(at, cross)
            }
            .layout { m, _ ->
                val t = TOUCH.roundToPx(); val l = crossPx.roundToInt().coerceAtLeast(t)
                val p = m.measure(Constraints.fixed(if (vertical) l else t, if (vertical) t else l))
                layout(p.width, p.height) { p.place(0, 0) }
            }
            .draggable(
                dragState, if (vertical) Orientation.Vertical else Orientation.Horizontal, reverseDirection = rtl && !vertical,
                onDragStarted = {
                    drag.tray = false
                    track.glide?.cancel(); track.wobble?.cancel()
                    track.raw = position.floatValue; track.lastNs = System.nanoTime()
                    drag.dragging = true
                    haptics.grab()
                },
                onDragStopped = {
                    drag.dragging = false
                    when (val r = SplitLayout.release(position.floatValue, hingeNow)) {
                        is SplitLayout.Release.Snap -> { haptics.settle(); bounce(-4f); moveTo(r.position) }
                        SplitLayout.Release.FullView -> { haptics.fullView(); full() }
                    }
                },
            )
            // A tap anywhere on the divider's strip opens the tray. Keyed on [drag]: swapping sides or
            // turning the split gives a new one, and a handler left holding the old one would do nothing.
            .pointerInput(drag) { detectTapGestures(onTap = { haptics.grab(); drag.tray = !drag.tray }) }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(position.floatValue, 0f..1f, steps = 0)
                setProgress { v -> moveTo(SplitLayout.nearest(v, hingeNow)); true }
                onClick(options) { toggleTray(); true }
                customActions = listOf(
                    CustomAccessibilityAction(widenFirst) { steps.firstOrNull { it > position.floatValue + 0.01f }?.let(::moveTo) != null },
                    CustomAccessibilityAction(widenSecond) { steps.lastOrNull { it < position.floatValue - 0.01f }?.let(::moveTo) != null },
                    CustomAccessibilityAction(reset) { moveTo(SplitLayout.nearest(SplitLayout.HALF, hingeNow)); true },
                    CustomAccessibilityAction(swapLabel) { swap(); true },
                    CustomAccessibilityAction(turnLabel) { turn(if (vertical) SplitDirection.SIDE_BY_SIDE else SplitDirection.STACKED); true },
                    CustomAccessibilityAction(fullView) { full(); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Pill(drag, vertical, lit, haze)
    }

    SplitTray(
        drag = drag, vertical = vertical, haze = haze,
        centre = { pillCentre(vertical, start + areaPx * position.floatValue, cross, crossPx) },
        items = listOf(
            TrayItem(swapLabel, if (vertical) Icons.Rounded.SwapVert else Icons.Rounded.SwapHoriz) { swap() },
            TrayItem(turnLabel, if (vertical) Icons.Rounded.VerticalSplit else Icons.Rounded.HorizontalSplit) {
                turn(if (vertical) SplitDirection.SIDE_BY_SIDE else SplitDirection.STACKED)
            },
            TrayItem(reset, text = "½") { moveTo(SplitLayout.nearest(SplitLayout.HALF, hingeNow)) },
            TrayItem(fullView, Icons.Rounded.OpenInFull) { haptics.fullView(); full() },
        ),
        onPick = { haptics.settle() },
    )
}

/**
 * The divider's pill: a small capsule of frosted glass with three grip dots. It grows when held,
 * stretches long and thin with a fast drag or a pull at an edge, squashes as it lands, and fills
 * with the accent when it's about to settle. Its size is read at layout, so none of this recomposes.
 */
@Composable
private fun Pill(drag: SplitDrag, vertical: Boolean, lit: Boolean, haze: HazeState?) {
    val grow by animateFloatAsState(if (drag.dragging || drag.tray) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "pillGrow")
    val fill by animateColorAsState(if (lit) Glass.accent else Color.Transparent, label = "pillFill")
    val dot by animateColorAsState(if (lit) Glass.onAccent else Glass.textPrimary.copy(alpha = if (Glass.paper) 0.7f else 0.55f), label = "pillDot")
    val shape = pillShape
    Box(
        Modifier
            .layout { m, _ ->
                val s = drag.stretch.floatValue
                val len = (PILL_LEN.toPx() * (1f + 0.3f * grow) * (1f + 0.75f * s)).roundToInt().coerceAtLeast(1)
                val th = (PILL_THICK.toPx() * (1f + 0.15f * grow) * (1f - 0.3f * s)).roundToInt().coerceAtLeast(1)
                val w = if (vertical) len else th
                val h = if (vertical) th else len
                val p = m.measure(Constraints.fixed(w, h))
                layout(w, h) { p.place(0, 0) }
            }
            .glassSurface(shape, Color.Transparent, elevation = 10.dp)
            .then(if (haze != null) Modifier.frostedGlass(haze, 18.dp) else Modifier.background(Glass.glassPill))
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        val grip = @Composable { repeat(3) { Box(Modifier.size(3.dp).clip(if (Glass.paper) RectangleShape else CircleShape).background(dot)) } }
        if (vertical) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { grip() }
        else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { grip() }
    }
}

/** One glyph in the tray: an icon or a short text, and what it says to a screen reader. */
private class TrayItem(val label: String, val icon: ImageVector? = null, val text: String? = null, val onClick: () -> Unit)

private val TRAY_ITEM = 48.dp
private val TRAY_THICK = 56.dp

/**
 * The pill's tray: it stretches out of the pill into a column of glyphs (a row when the split is
 * stacked), which pop in one by one. A tap outside it, or Back, folds it away.
 */
@Composable
private fun SplitTray(drag: SplitDrag, vertical: Boolean, haze: HazeState?, centre: Density.() -> IntOffset, items: List<TrayItem>, onPick: () -> Unit) {
    val open = drag.tray
    val k = remember { Animatable(0f) }
    LaunchedEffect(open) {
        k.animateTo(if (open) 1f else 0f, if (open) spring(dampingRatio = 0.55f, stiffness = 360f) else spring(dampingRatio = 1f, stiffness = 900f))
    }
    if (!open && k.value <= 0.001f) return
    BackHandler(enabled = open) { drag.tray = false }
    if (open) Box(Modifier.fillMaxSize().pointerInput(drag) { detectTapGestures { drag.tray = false } })
    val p = k.value
    val len: Dp = lerp(PILL_LEN * 1.3f, TRAY_ITEM * items.size + 12.dp, p)
    val thick: Dp = lerp(PILL_THICK * 1.15f, TRAY_THICK, p.coerceAtMost(1.1f))
    val shape = if (Glass.paper) RectangleShape else RoundedCornerShape(50)
    Box(
        Modifier
            .offset {
                val c = centre()
                val l = len.roundToPx(); val t = thick.roundToPx()
                if (vertical) IntOffset(c.x - l / 2, c.y - t / 2) else IntOffset(c.x - t / 2, c.y - l / 2)
            }
            .size(if (vertical) len else thick, if (vertical) thick else len)
            .glassSurface(shape, Color.Transparent, elevation = 18.dp)
            .then(if (haze != null) Modifier.frostedGlass(haze, 24.dp) else Modifier.background(Glass.glassPill)),
        contentAlignment = Alignment.Center,
    ) {
        val glyphs = @Composable {
            items.forEachIndexed { i, item ->
                val a = ((p - 0.25f - 0.12f * i) / 0.4f).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .size(TRAY_ITEM)
                        .graphicsLayer { alpha = a; val s = 0.5f + 0.5f * a; scaleX = s; scaleY = s }
                        .clip(if (Glass.paper) RectangleShape else CircleShape)
                        .clickable(enabled = open, role = Role.Button, onClickLabel = item.label) {
                            onPick(); drag.tray = false; item.onClick()
                        }
                        .semantics { contentDescription = item.label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.icon != null) Icon(item.icon, contentDescription = null, tint = Glass.textPrimary, modifier = Modifier.size(22.dp))
                    else Text(item.text.orEmpty(), style = serif(22.sp), color = Glass.textPrimary, maxLines = 1)
                }
            }
        }
        // Laid out at full size from the start and clipped by the growing glass, so nothing squeezes.
        if (vertical) Row(Modifier.wrapContentSize(unbounded = true)) { glyphs() }
        else Column(Modifier.wrapContentSize(unbounded = true)) { glyphs() }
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
