// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import news.openwire.ui.theme.rememberReduceMotion

/** How fast a cut headline crawls: a reading pace, neither a jump nor a drift. */
private val CrawlSpeed = 26.dp

/** Time to read the top before it moves, and to take in the last line before it goes back. */
private const val DwellTop = 2_200L
private const val DwellEnd = 1_400L

/** A headline found to be cut: the width that was true at, and the height its lines take. */
private data class CutAt(val width: Int, val height: Int)

/**
 * A headline that can be read in full. While it fits [maxLines] this is an ordinary [Text], at
 * no extra cost: whether it is cut comes from the layout that [Text] does anyway, never from a
 * measuring pass of our own (one of those per card is enough to stall a feed).
 *
 * Once it is found to be cut, the box keeps exactly the height those lines took — so cards stay
 * level — and the headline crawls up inside it: a pause on the opening, a slow climb to the last
 * line, a pause there, then back to the top. Nothing is lost to an ellipsis. The whole text is
 * there and only clipped, so screen readers still read all of it; when the system animation
 * scale is off the headline sits still and is cut with an ellipsis, as before.
 */
@Composable
fun ScrollingHeadline(
    text: String,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    val still = rememberReduceMotion()
    val density = LocalDensity.current
    var cut by remember(text) { mutableStateOf<CutAt?>(null) }
    val at = cut

    if (at == null || still) {
        Text(
            text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
            onTextLayout = { r -> if (!still && r.hasVisualOverflow) cut = CutAt(r.size.width, r.size.height) },
            modifier = modifier.fillMaxWidth(),
        )
        return
    }

    var over by remember(text) { mutableIntStateOf(0) }
    val shift = headlineCrawl(text, over)
    Box(modifier.fillMaxWidth().height(with(density) { at.height.toDp() }).clipToBounds()) {
        Text(
            text, style = style, color = color,
            // The same text unclipped: its height says how far there is to crawl, and a width
            // that no longer matches (the screen folded open) means the question is open again.
            onTextLayout = { r ->
                if (r.size.width != at.width) cut = null
                else over = (r.size.height - at.height).coerceAtLeast(0)
            },
            modifier = Modifier.fillMaxWidth()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = shift.value },
        )
    }
}

/**
 * A single line that will not fit, read in full the only way one line can be: it slides
 * sideways, holds at the end, and glides back.
 *
 * This is the other half of the app's rule. Text given several lines and cut crawls upwards
 * ([ScrollingHeadline]); text given one line and cut crawls sideways. An ellipsis is a promise
 * that something was there and a refusal to say what — fair enough on a headline you can open,
 * useless on a status line, a station's name or a brief's own title, where the line is all
 * there is.
 *
 * Nothing is measured for its own sake: whether the line is cut comes out of the layout the
 * [Text] does anyway. Until it is cut this is an ordinary [Text], and with the system's
 * animations off it stays one, ellipsis and all.
 */
@Composable
fun ScrollingLine(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val still = rememberReduceMotion()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 8)
    BoxWithConstraints(modifier.clipToBounds()) {
        val room = constraints.maxWidth
        // Measured against no width at all: how long the line would be if it were let run.
        val full = remember(text, style, density.density, density.fontScale) {
            measurer.measure(AnnotatedString(text), style, softWrap = false, maxLines = 1).size.width
        }
        val over = (full - room).coerceAtLeast(0)
        if (still || over == 0 || room <= 0) {
            Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            return@BoxWithConstraints
        }
        val shift = headlineCrawl(text to room, over)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Text(
            text, style = style, color = color, maxLines = 1, softWrap = false,
            // Given exactly the width it asked for, and moved inside a box that is narrower.
            modifier = Modifier.width(with(density) { full.toDp() })
                .graphicsLayer { translationX = if (rtl) -shift.value else shift.value },
        )
    }
}

/**
 * The crawl itself, shared by the cards that size their own headline: a shift that holds at the
 * top, climbs [over] pixels at reading pace, holds on the last line and glides back, for as long
 * as the headline is on screen. Zero while there is nothing to climb.
 */
@Composable
internal fun headlineCrawl(key: Any?, over: Int): State<Float> {
    val density = LocalDensity.current
    val shift = remember(key) { Animatable(0f) }
    val climb = remember(over, density) {
        with(density) { (over / CrawlSpeed.toPx() * 1_000f).toInt().coerceIn(700, 9_000) }
    }
    LaunchedEffect(key, over) {
        shift.snapTo(0f)
        if (over <= 0) return@LaunchedEffect
        while (true) {
            delay(DwellTop)
            shift.animateTo(-over.toFloat(), tween(climb, easing = LinearEasing))
            delay(DwellEnd)
            shift.animateTo(0f, tween((climb * 2 / 3).coerceAtLeast(400), easing = FastOutSlowInEasing))
        }
    }
    return shift.asState()
}
