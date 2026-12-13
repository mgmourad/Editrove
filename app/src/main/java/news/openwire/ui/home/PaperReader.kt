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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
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
 * What a leaf of paper is painted with, resolved once from the theme.
 *
 * The two themes read the same object by opposite means. In daylight a page is known by the
 * shadow it throws and by the way it darkens as it curves away from you. In a dark room there
 * is no shadow to see — a grey edge on a near-black ground says nothing — and what names it as
 * paper is the **light**: the lamp rakes across the curve and leaves a soft sheen a little way
 * in from the cut edge, with the ground beyond going darker than the page itself.
 *
 * So the light theme darkens towards the edge and the dark theme brightens towards it. Both
 * are the same sheet, lit from the front.
 */
private data class Leaf(
    val dark: Boolean,
    /** The page. */
    val paper: Color,
    /** The surface it lies on. */
    val ground: Color,
    /** What it throws onto that surface, close in against it. */
    val under: Color,
    /** The thin dark gap at the cut edge, between the leaf and what is under it. */
    val seam: Color,
    /** The cut edge catching the light. */
    val lip: Color,
    /** Daylight: the page darkening as it curves away. */
    val bend: Color,
    /** Lamplight: the curve catching it, warm, as paper does. */
    val sheen: Color,
)

@Composable
private fun rememberLeaf(): Leaf {
    val g = Glass
    return remember(g.canvas, g.isDark) {
        if (g.isDark) Leaf(
            dark = true,
            paper = g.canvas,
            ground = g.canvas.darken(0.58f),
            under = Color.Black.copy(alpha = 0.62f),
            seam = Color.Black.copy(alpha = 0.70f),
            lip = Color(0xFFFFF6E6).copy(alpha = 0.16f),
            bend = Color.Transparent,
            // Warm, and quiet: in the dark this sheen along the curve is the whole of what
            // says "paper", and it works by being noticed rather than looked at. Turned up it
            // reads as a stripe down the edge of the screen instead of a page catching a lamp.
            sheen = Color(0xFFFFF1D8).copy(alpha = 0.085f),
        ) else Leaf(
            dark = false,
            paper = g.canvas,
            ground = g.canvas.darken(0.11f),
            under = Color.Black.copy(alpha = 0.22f),
            seam = Color.Black.copy(alpha = 0.16f),
            lip = Color.White.copy(alpha = 0.62f),
            bend = Color.Black.copy(alpha = 0.24f),
            sheen = Color.Transparent,
        )
    }
}

/**
 * Draws both long edges of a leaf across the whole of whatever is being drawn into: the ground
 * beyond it, what it throws onto that ground, the cut edge, and the page curving away.
 *
 * Only the sides. A page of a newspaper is wider than the hands holding it and longer than the
 * eye follows, so its top and bottom are not edges you see; the two you do see run down the
 * left and the right, and they are what make it a sheet rather than a background colour.
 *
 * [fillPage] paints the paper itself as well, for a leaf drawn under its own content. Left out,
 * only the edges are drawn, for a leaf laid over something already on the screen.
 */
private fun DrawScope.drawLeafGround(l: Leaf, margin: Float, fillPage: Boolean) {
    val left = margin
    val right = size.width - margin
    if (right <= left) return
    val h = size.height
    if (fillPage) drawRect(l.paper, topLeft = Offset(left, 0f), size = Size(right - left, h))
    // The surface it lies on, and the dark it gathers against the page.
    drawRect(l.ground, topLeft = Offset(0f, 0f), size = Size(left, h))
    drawRect(l.ground, topLeft = Offset(right, 0f), size = Size(margin, h))
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, l.under), startX = 0f, endX = left),
        topLeft = Offset(0f, 0f), size = Size(left, h),
    )
    drawRect(
        Brush.horizontalGradient(listOf(l.under, Color.Transparent), startX = right, endX = size.width),
        topLeft = Offset(right, 0f), size = Size(margin, h),
    )
}

/**
 * The leaf's own curve and its cut edge — drawn *over* whatever is on the page.
 *
 * It has to be over. The curve is the page bending away from the eye, and everything printed
 * on it bends with it: a shadow laid only behind the words is hidden the moment anything opaque
 * is printed, which is exactly what happened when the front page was first set on a leaf — the
 * ground showed either side and the page stayed obstinately flat.
 */
private fun DrawScope.drawLeafCurve(l: Leaf, margin: Float, curl: Float, hair: Float) {
    val left = margin
    val right = size.width - margin
    if (right <= left) return
    val h = size.height
    if (l.dark) {
        // Lamplight: the curve catches it a little way in from the cut edge.
        drawRect(
            Brush.horizontalGradient(
                0f to l.sheen.copy(alpha = 0f),
                0.20f to l.sheen,
                1f to l.sheen.copy(alpha = 0f),
                startX = left, endX = left + curl,
            ),
            topLeft = Offset(left, 0f), size = Size(curl, h),
        )
        drawRect(
            Brush.horizontalGradient(
                0f to l.sheen.copy(alpha = 0f),
                0.80f to l.sheen,
                1f to l.sheen.copy(alpha = 0f),
                startX = right - curl, endX = right,
            ),
            topLeft = Offset(right - curl, 0f), size = Size(curl, h),
        )
        // And under the sheen, the page still turning away from the light.
        drawRect(
            Brush.horizontalGradient(listOf(l.under.copy(alpha = 0.35f), Color.Transparent), startX = left, endX = left + curl * 0.45f),
            topLeft = Offset(left, 0f), size = Size(curl * 0.45f, h),
        )
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, l.under.copy(alpha = 0.35f)), startX = right - curl * 0.45f, endX = right),
            topLeft = Offset(right - curl * 0.45f, 0f), size = Size(curl * 0.45f, h),
        )
    } else {
        drawRect(
            Brush.horizontalGradient(listOf(l.bend, Color.Transparent), startX = left, endX = left + curl),
            topLeft = Offset(left, 0f), size = Size(curl, h),
        )
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, l.bend), startX = right - curl, endX = right),
            topLeft = Offset(right - curl, 0f), size = Size(curl, h),
        )
    }
    // The gap under the cut edge, and the edge itself above it.
    drawRect(l.seam, topLeft = Offset(left, 0f), size = Size(hair, h))
    drawRect(l.seam, topLeft = Offset(right - hair, 0f), size = Size(hair, h))
    drawRect(l.lip, topLeft = Offset(left + hair, 0f), size = Size(hair, h))
    drawRect(l.lip, topLeft = Offset(right - hair * 2, 0f), size = Size(hair, h))
}

private fun Color.darken(by: Float): Color = Color(red * (1f - by), green * (1f - by), blue * (1f - by), alpha)

/** The surface a page lies on, for anything that has to match it. */
@Composable
internal fun paperGround(): Color = rememberLeaf().ground

/** How far the leaf curves before it lies flat, and how much ground shows beside it. */
private val LEAF_MARGIN = 13.dp
private val LEAF_CURL = 30.dp

/**
 * Lays the content on a leaf of paper: the page, inset from both sides, with the ground and
 * the light down its long edges. Everything inside is on the sheet.
 */
@Composable
fun PaperSheet(
    modifier: Modifier = Modifier,
    margin: Dp = LEAF_MARGIN,
    content: @Composable BoxScope.() -> Unit,
) {
    val leaf = rememberLeaf()
    val density = LocalDensity.current
    val m = with(density) { margin.toPx() }
    val curl = with(density) { LEAF_CURL.toPx() }
    val hair = with(density) { 1.dp.toPx() }
    Box(
        modifier
            .drawBehind { drawLeafGround(leaf, m, fillPage = true) }
            .drawWithContent { drawContent(); drawLeafCurve(leaf, m, curl, hair) }
            .padding(horizontal = margin),
        content = content,
    )
}

/**
 * The leaf's edges laid *over* whatever is already drawn — for a page that scrolls sideways
 * under them, or anywhere the content must keep its own full width.
 */
@Composable
fun Modifier.leafEdges(margin: Dp = LEAF_MARGIN): Modifier {
    val leaf = rememberLeaf()
    val density = LocalDensity.current
    val m = with(density) { margin.toPx() }
    val curl = with(density) { LEAF_CURL.toPx() }
    val hair = with(density) { 1.dp.toPx() }
    return this.drawWithContent {
        drawContent()
        drawLeafGround(leaf, m, fillPage = false)
        drawLeafCurve(leaf, m, curl, hair)
    }
}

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
 * How far down a column a picture is set: a little above the middle, which is where the eye
 * is when it meets one and far enough from both ends that the column still reads as a column.
 */
private const val PICTURE_SET_AT = 0.45f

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
    /** The lead photograph, at the head of the page. */
    hero: (@Composable (Dp) -> Unit)?,
    heroHeight: Dp,
    /** How many columns it is given: one or two, never more (see the page's own note). */
    heroColumns: Int = 2,
    /** The story's other pictures, each one column wide, set into a later column. */
    pictures: List<@Composable (Dp) -> Unit>,
    pictureHeight: Dp,
    furniture: @Composable ColumnScope.() -> Unit,
    tail: @Composable ColumnScope.() -> Unit,
) {
    val gutter = 18.dp
    val gap = gutter * 2 + 1.dp
    val lead = heroColumns.coerceIn(1, 2)
    val heroWidth = if (lead == 2) columnWidth * 2 + gap else columnWidth
    // Which column each later picture is set into: spread down the page, never two running,
    // and never under the lead photograph, which already stands at the head of its own.
    val picAt = remember(pictures.size, lead) { pictures.indices.associateBy { lead + it * 3 } }

    // The page as a list of places type can go.
    //
    // A column is one such place, unless a picture is set into it, and then it is two: the
    // type above the picture and the type below it. That is the difference between a picture
    // in a column and a picture on top of one — only the lead photograph belongs at the head
    // of the page, and a paper sets the rest *into* the text, where they fall.
    val slots = remember(columnHeight, heroHeight, pictureHeight, picAt, hero != null, lead) {
        buildList {
            for (i in 0 until MAX_COLUMNS) {
                when {
                    hero != null && i < lead -> add(i to (columnHeight - heroHeight).coerceAtLeast(0.dp))
                    picAt.containsKey(i) -> {
                        val room = (columnHeight - pictureHeight).coerceAtLeast(0.dp)
                        add(i to room * PICTURE_SET_AT)
                        add(i to room * (1f - PICTURE_SET_AT))
                    }
                    else -> add(i to columnHeight)
                }
            }
        }
    }
    val chunks = rememberColumnFlow(bodyText, style, columnWidth, slots.map { it.second })
    // The text of each column, in the order it is laid: one piece, or two with a picture
    // between them.
    val byColumn = remember(chunks, slots) {
        buildMap<Int, MutableList<String>> {
            slots.forEachIndexed { k, (col, _) -> getOrPut(col) { mutableListOf() } += chunks.getOrElse(k) { "" } }
        }
    }
    val lastWritten = slots.indices.lastOrNull { chunks.getOrElse(it) { "" }.isNotBlank() }?.let { slots[it].first } ?: 0
    val used = (lastWritten + 1).coerceAtLeast(if (hero != null) lead else 1)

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
                    val pieces = byColumn[i].orEmpty()
                    Column(Modifier.width(columnWidth).fillMaxHeight()) {
                        if (hero != null && i < lead) {
                            // The lead photograph's room; it is drawn across both columns below.
                            Spacer(Modifier.height(heroHeight))
                            Text(pieces.firstOrNull().orEmpty(), style = style, color = Glass.textPrimary)
                        } else {
                            val picture = picAt[i]
                            Text(pieces.firstOrNull().orEmpty(), style = style, color = Glass.textPrimary)
                            if (picture != null) {
                                Box(Modifier.width(columnWidth).height(pictureHeight).clipToBounds()) {
                                    pictures[picture](columnWidth)
                                }
                                Text(pieces.getOrElse(1) { "" }, style = style, color = Glass.textPrimary)
                            }
                        }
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

/**
 * Newspaper: the pages change as sheets in a pile, not as one long strip.
 *
 * A pager slides everything together — both pages move, and the whole app reads as one wide
 * sheet being dragged sideways past a window. A newspaper is not one sheet. It is a stack, and
 * turning to the next page means the next sheet coming across the one you were reading, which
 * stays exactly where it is until it is covered.
 *
 * So the page on the left is held still, the page on the right is let slide over it, and the
 * one on top is the one with the higher number. The sheet coming across lays a line of shadow
 * along its leading edge, which is the whole of what says one is above the other.
 *
 * Each sheet is given the paper's own colour. A page of this app paints no background of its
 * own — the leaf is laid once under the whole app — which was fine while the pages travelled
 * together and nothing was ever behind another. Held still and slid over, two transparent
 * pages simply showed through one another: the nameplate of one across the nameplate of the
 * next, both sets of headlines at once. A sheet you can see through is not a sheet.
 *
 * All of it is read in the layer and draw phases, so turning a page costs no recomposition.
 */
@Composable
fun Modifier.stackSlide(state: androidx.compose.foundation.pager.PagerState, page: Int): Modifier {
    if (!Glass.paper) return this
    val dark = Glass.isDark
    val shade = remember(dark) {
        if (dark) Color.Black.copy(alpha = 0.60f) else Color.Black.copy(alpha = 0.32f)
    }
    val density = LocalDensity.current
    val edge = with(density) { 26.dp.toPx() }
    fun offsetOf() = (page - state.currentPage) - state.currentPageOffsetFraction
    return this
        // The higher-numbered sheet lies on top of the lower one, going either way.
        .zIndex(page.toFloat())
        .graphicsLayer {
            val off = offsetOf()
            // Underneath: pinned where it is while the sheet above travels over it.
            if (off < 0f) translationX = -off.coerceAtLeast(-1f) * size.width
        }
        .drawWithContent {
            drawContent()
            val off = offsetOf()
            if (off > 0f && off < 1f) {
                drawRect(
                    Brush.horizontalGradient(
                        listOf(shade.copy(alpha = shade.alpha * (1f - off)), Color.Transparent),
                        startX = 0f, endX = edge,
                    ),
                    size = Size(edge, size.height),
                )
            }
        }
        // Innermost, so it is part of what drawContent draws: the sheet's own newsprint.
        .background(Glass.canvas)
}
