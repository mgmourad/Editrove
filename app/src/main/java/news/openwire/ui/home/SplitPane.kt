// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import news.openwire.R
import news.openwire.domain.layout.SplitLayout
import news.openwire.i18n.tr
import news.openwire.ui.theme.Glass

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** The centre of a vertical hinge, in window pixels from the left (null when the phone reports none). */
@Composable
fun rememberHingeCenterX(): Float? {
    val activity = LocalContext.current.activity()
    val flow = remember(activity) {
        if (activity == null) emptyFlow()
        else WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).map { info ->
            info.displayFeatures.filterIsInstance<FoldingFeature>()
                .firstOrNull { it.orientation == FoldingFeature.Orientation.VERTICAL }
                ?.bounds?.exactCenterX()
        }
    }
    val x by flow.collectAsState(initial = null)
    return x
}

/**
 * The split view's divider: drag to resize (settles at ⅓, ½, ⅔ or the hinge), double-tap for
 * half and half, drag to either edge for Full view. [position] is the feed's share of [areaPx],
 * changed live during a drag (the panes read it at layout); [onSettle] saves where it came to rest.
 */
@Composable
fun SplitHandle(
    position: MutableFloatState,
    areaPx: Float,
    hinge: Float?,
    onSettle: (Float) -> Unit,
    onFullView: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var dragging by remember { mutableStateOf(false) }
    val settle by rememberUpdatedState(onSettle)
    val full by rememberUpdatedState(onFullView)
    val hingeNow by rememberUpdatedState(hinge)

    fun glide(to: Float) = scope.launch {
        animate(position.floatValue, to, animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)) { v, _ -> position.floatValue = v }
    }
    // Saved once it has come to rest (the saved value then matches what is on screen).
    fun moveTo(to: Float) { glide(to).invokeOnCompletion { settle(to) } }

    val dragState = rememberDraggableState { delta ->
        if (areaPx <= 0f) return@rememberDraggableState
        val from = position.floatValue
        val to = SplitLayout.clampDrag(from + delta / areaPx)
        if (SplitLayout.crossed(from, to, hingeNow) != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        position.floatValue = to
    }
    val steps = SplitLayout.snapPoints(hinge)
    val widenFeed = tr(R.string.split_widen_feed)
    val widenReader = tr(R.string.split_widen_reader)
    val reset = tr(R.string.split_reset)
    val fullView = tr(R.string.split_full_view)
    val label = tr(R.string.split_handle)

    Box(
        modifier
            .width(40.dp)
            .fillMaxHeight()
            .draggable(
                dragState, Orientation.Horizontal, reverseDirection = rtl,
                onDragStarted = { dragging = true },
                onDragStopped = {
                    dragging = false
                    when (val r = SplitLayout.release(position.floatValue, hingeNow)) {
                        is SplitLayout.Release.Snap -> moveTo(r.position)
                        SplitLayout.Release.FullView -> {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            full()
                        }
                    }
                },
            )
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); moveTo(SplitLayout.HALF) }) }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(position.floatValue, 0f..1f, steps = 0)
                setProgress { v -> moveTo(SplitLayout.nearest(v, hingeNow)); true }
                customActions = listOf(
                    CustomAccessibilityAction(widenFeed) { steps.firstOrNull { it > position.floatValue + 0.01f }?.let(::moveTo) != null },
                    CustomAccessibilityAction(widenReader) { steps.lastOrNull { it < position.floatValue - 0.01f }?.let(::moveTo) != null },
                    CustomAccessibilityAction(reset) { moveTo(SplitLayout.HALF); true },
                    CustomAccessibilityAction(fullView) { full(); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val grip by animateDpAsState(if (dragging) 72.dp else 44.dp, label = "grip")
        if (Glass.paper) {
            // Newspaper: the double column rule, with a small ruled grip.
            Row {
                Box(Modifier.width(1.dp).fillMaxHeight().background(Glass.rule))
                Box(Modifier.width(2.dp))
                Box(Modifier.width(1.dp).fillMaxHeight().background(Glass.rule))
            }
            Box(Modifier.width(8.dp).height(grip).clip(RectangleShape).background(Glass.textPrimary.copy(alpha = if (dragging) 0.85f else 0.6f)))
        } else {
            // Editrove: a frosted pill on the hairline.
            Box(
                Modifier.width(if (dragging) 8.dp else 6.dp).height(grip).clip(RoundedCornerShape(50))
                    .background(Glass.textPrimary.copy(alpha = if (dragging) 0.7f else 0.38f)),
            )
        }
    }
}

/**
 * In Full view: a thin grip in the gutter at the screen's end edge; tap it or drag it in to go back
 * to the split. Its strip is kept from the system back gesture (well under Android's 200dp limit).
 */
@Composable
fun FullViewGrip(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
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
                    onDragStart = { dx = 0f },
                    onHorizontalDrag = { _, d -> dx += if (rtl) d else -d },
                    onDragEnd = { if (dx > 24.dp.toPx()) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); back() } },
                )
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { back() }) }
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
