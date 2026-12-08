// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import news.openwire.ui.theme.Glass

/**
 * The reading page as a sheet of newsprint: the paper itself, lying on a darker surface, with
 * the light falling off along both of its long edges.
 *
 * Only the sides are shadowed. A page of a newspaper is wider than the hands holding it and
 * longer than the eye follows, so its top and bottom are not edges you see — the two you do
 * see run down the left and the right, and they are what make it read as a sheet rather than
 * as a background colour.
 *
 * The two themes need opposite things of it. On paper the shadow is a shadow: a grey falling
 * away from the page onto the surface under it. In the dark that same grey would be invisible,
 * so the page is edged with light as well — the sheet catching a lamp — against a ground
 * darker than the page. Both read as one object lit from the front.
 */
@Composable
fun PaperSheet(
    modifier: Modifier = Modifier,
    /** How much ground shows either side of the page. */
    margin: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val g = Glass
    val density = LocalDensity.current
    val paper = g.canvas
    val ground = paperGround()
    val edge = paperEdgeShade()
    val lip = paperLip()
    val fall = with(density) { margin.toPx() }
    val hair = with(density) { 1.dp.toPx() }
    Box(
        modifier
            .background(ground)
            .drawBehind {
                val left = fall
                val right = size.width - fall
                if (right <= left) return@drawBehind
                drawRect(paper, topLeft = Offset(left, 0f), size = Size(right - left, size.height))
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, edge), startX = 0f, endX = left),
                    topLeft = Offset(0f, 0f), size = Size(left, size.height),
                )
                drawRect(
                    Brush.horizontalGradient(listOf(edge, Color.Transparent), startX = right, endX = size.width),
                    topLeft = Offset(right, 0f), size = Size(fall, size.height),
                )
                drawRect(lip, topLeft = Offset(left, 0f), size = Size(hair, size.height))
                drawRect(lip, topLeft = Offset(right - hair, 0f), size = Size(hair, size.height))
            }
            .padding(horizontal = margin),
        content = content,
    )
}

/** The surface a page lies on: a shade off the paper, never a colour of its own. */
@Composable
internal fun paperGround(): Color {
    val g = Glass
    return remember(g.canvas, g.isDark) { if (g.isDark) g.canvas.darken(0.45f) else g.canvas.darken(0.10f) }
}

/** The shadow a long edge of the page throws onto that ground. */
@Composable
internal fun paperEdgeShade(): Color {
    val dark = Glass.isDark
    return remember(dark) { if (dark) Color.Black.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.22f) }
}

/**
 * The lit edge of the sheet itself. In the dark it is the whole of what names the page as
 * paper: a black shadow on a black ground says nothing, but a line of light along the cut edge
 * of a sheet is read instantly.
 */
@Composable
internal fun paperLip(): Color {
    val dark = Glass.isDark
    return remember(dark) { if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.55f) }
}

/**
 * One long edge of the page, for a page that scrolls sideways: the sheet stops here, and the
 * ground and its shadow carry on. [start] is the edge the reading begins at.
 */
@Composable
internal fun PaperEdge(start: Boolean, width: Dp = 26.dp) {
    val ground = paperGround()
    val edge = paperEdgeShade()
    val lip = paperLip()
    val density = LocalDensity.current
    val hair = with(density) { 1.dp.toPx() }
    Box(
        Modifier.width(width).fillMaxHeight().drawBehind {
            drawRect(ground)
            drawRect(
                if (start) Brush.horizontalGradient(listOf(Color.Transparent, edge))
                else Brush.horizontalGradient(listOf(edge, Color.Transparent)),
            )
            drawRect(
                lip,
                topLeft = Offset(if (start) size.width - hair else 0f, 0f),
                size = Size(hair, size.height),
            )
        },
    )
}

private fun Color.darken(by: Float): Color = Color(red * (1f - by), green * (1f - by), blue * (1f - by), alpha)

/**
 * Breaks a story's text into newspaper columns.
 *
 * Compose has no column flow: a paragraph is laid out in the box it is given and stops there.
 * So the text is measured once per column against that column's own width and the room left in
 * it, the last line that fits is found, and the rest is carried into the next — which is what
 * a compositor did by hand, and the only way type runs down one column and on into another.
 *
 * [heights] gives each column the room it actually has: a column with a picture at its head
 * has less, and that is how a picture pushes the text along instead of sitting on top of it.
 */
@Composable
internal fun rememberColumnFlow(
    text: String,
    style: TextStyle,
    columnWidth: Dp,
    heights: List<Dp>,
): List<String> {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val density = LocalDensity.current
    return remember(text, style, columnWidth, heights, density.density, density.fontScale) {
        if (text.isBlank() || heights.isEmpty()) return@remember emptyList()
        val wPx = with(density) { columnWidth.roundToPx() }.coerceAtLeast(1)
        val out = mutableListOf<String>()
        var at = 0
        for (h in heights) {
            if (at >= text.length) break
            val hPx = with(density) { h.toPx() }
            if (hPx <= 0f) { out += ""; continue }
            val rest = text.substring(at)
            val laid = measurer.measure(AnnotatedString(rest), style, constraints = Constraints(maxWidth = wPx))
            if (laid.size.height <= hPx) { out += rest; at = text.length; break }
            val last = (0 until laid.lineCount).lastOrNull { laid.getLineBottom(it) <= hPx }
            // Not even one line fits: leave the column empty rather than loop for ever.
            if (last == null) { out += ""; continue }
            val end = laid.getLineEnd(last, visibleEnd = false).coerceIn(0, rest.length)
            if (end <= 0) { out += ""; continue }
            out += rest.substring(0, end)
            at += end
        }
        // Anything still left over goes into the last column rather than off the end of the page.
        if (at < text.length && out.isNotEmpty()) out[out.lastIndex] = out.last() + text.substring(at)
        out
    }
}

/** A rule down the gutter between two columns, as a paper sets them. */
@Composable
internal fun ColumnRule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxHeight().width(1.dp).background(Glass.hairline))
}

/** The space between two columns, with the paper's own rule down the middle of it. */
@Composable
private fun Gutter(gutter: Dp) {
    Spacer(Modifier.width(gutter))
    ColumnRule()
    Spacer(Modifier.width(gutter))
}

/** More columns than any story needs; the empty ones are dropped. */
private const val MAX_COLUMNS = 24

/**
 * The story set as a broadsheet: the page runs sideways, not down.
 *
 * The first column carries the furniture a front page puts above its text — the kicker, the
 * headline, the standfirst, the byline, the summary — and the story then runs down one column
 * and on into the next, the way a column of type does. Pictures take the head of a column and
 * are one or two columns wide, never more: wider than two and a picture stops being part of
 * the page and becomes a poster with words around it.
 *
 * What each column holds is a real measurement of what fits (see [rememberColumnFlow]), and
 * the height a column is given is the page's, less whatever picture stands at its head.
 *
 * An Arabic story runs its columns right to left, like the paper it came from.
 */
@Composable
internal fun PaperColumnsPage(
    columnWidth: Dp,
    columnHeight: Dp,
    bodyText: String,
    style: TextStyle,
    rtl: Boolean,
    /** The lead photograph, across two columns at the head of the page. */
    hero: (@Composable (Dp) -> Unit)?,
    heroHeight: Dp,
    /** The story's other pictures, each one column wide at the head of a later column. */
    pictures: List<@Composable (Dp) -> Unit>,
    pictureHeight: Dp,
    furniture: @Composable ColumnScope.() -> Unit,
    tail: @Composable ColumnScope.() -> Unit,
) {
    val gutter = 18.dp
    val gap = gutter * 2 + 1.dp
    val heroWidth = columnWidth * 2 + gap
    // Which column each later picture heads: spread down the page, never two running, and
    // never the first two, where the lead photograph already stands.
    val picAt = remember(pictures.size) { pictures.indices.associateBy { 2 + it * 3 } }
    val heights = remember(columnHeight, heroHeight, pictureHeight, picAt, hero != null) {
        List(MAX_COLUMNS) { i ->
            when {
                hero != null && i < 2 -> columnHeight - heroHeight
                picAt.containsKey(i) -> columnHeight - pictureHeight
                else -> columnHeight
            }.coerceAtLeast(0.dp)
        }
    }
    val chunks = rememberColumnFlow(bodyText, style, columnWidth, heights)
    val used = (chunks.indexOfLast { it.isNotBlank() } + 1).coerceAtLeast(if (hero != null) 2 else 1)

    CompositionLocalProvider(
        LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        Box(Modifier.fillMaxHeight()) {
            Row(Modifier.fillMaxHeight()) {
                // The furniture and the tail are not measured into the page the way the text
                // is: a long standfirst or a summary of many points can outrun the column it
                // is in, and a clipped byline is worse than a column that scrolls.
                Column(
                    Modifier.width(columnWidth).fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                ) { furniture() }
                Gutter(gutter)
                for (i in 0 until used) {
                    Column(Modifier.width(columnWidth).fillMaxHeight()) {
                        if (hero != null && i < 2) {
                            // The lead photograph's room; it is drawn across both columns below.
                            Spacer(Modifier.height(heroHeight))
                        } else {
                            picAt[i]?.let { n ->
                                Box(Modifier.width(columnWidth).height(pictureHeight).clipToBounds()) {
                                    pictures[n](columnWidth)
                                }
                            }
                        }
                        Text(chunks.getOrElse(i) { "" }, style = style, color = Glass.textPrimary)
                    }
                    Gutter(gutter)
                }
                Column(
                    Modifier.width(columnWidth).fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                ) { tail() }
            }
            if (hero != null) {
                Box(
                    Modifier.align(Alignment.TopStart)
                        .padding(start = columnWidth + gap)
                        .width(heroWidth).height(heroHeight).clipToBounds(),
                ) { hero(heroWidth) }
            }
        }
    }
}

/** Fills whatever it is given with the page colour: the margins of a sheet. */
@Composable
internal fun PaperFill(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(Glass.canvas))
}
