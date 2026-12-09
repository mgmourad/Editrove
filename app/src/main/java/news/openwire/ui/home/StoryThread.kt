// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import news.openwire.R
import news.openwire.domain.engine.NewsProcessor
import news.openwire.domain.model.Article
import news.openwire.i18n.tr
import news.openwire.ui.theme.Corner
import news.openwire.ui.theme.Glass

/**
 * What follows a story: who else ran it, where it has gone since, and what sits near it.
 *
 * One line each — the headline, the newsroom, a thumbnail where there is one — because this is
 * a page to glance down at the end of a read, not a second feed. The three answer three
 * different questions, and the shape of each says which: the outlets are a list of newsrooms,
 * the related stories are a list of headlines, and the updates are a line of time with the
 * clock down the left, which is the only one of the three where *when* is the point.
 *
 * Set as a newspaper sets its ends-of-page: a rule, a small-caps standing head, and the items
 * ruled off from one another. In Editrove's own themes the same structure keeps its corners.
 */
@Composable
internal fun ColumnScope.StoryThreadSections(
    thread: news.openwire.data.remote.StoryThread?,
    related: List<Article>,
    loading: Boolean,
    onOpenArticle: (Article) -> Unit,
    onOpenLink: (String, String, String, String?) -> Unit,
    /** Looks a headline's own picture up at its publisher, in the background. */
    findImage: suspend (String) -> String?,
    /** Narrow column (a split pane, a newspaper column): the thumbnails come down with it. */
    narrow: Boolean = false,
) {
    val g = Glass
    val outlets = thread?.outlets.orEmpty()
    val updates = thread?.updates.orEmpty()
    val near = thread?.related.orEmpty()
    val relatedRows = androidx.compose.runtime.remember(related, near) {
        // The reader's own feeds first — those carry pictures and open in the reader — then
        // whatever the search turned up that is near the story without being it.
        (related.map(::rowOf) + near.map(::rowOf)).distinctBy { it.title.lowercase() }.take(6)
    }
    if (loading && thread == null && relatedRows.isEmpty()) {
        Spacer(Modifier.height(20.dp))
        Text(
            tr(R.string.thread_looking),
            style = mono(10.sp, FontWeight.Medium, 0.08.em), color = g.textSecondary,
        )
        Spacer(Modifier.height(8.dp))
        return
    }
    if (outlets.isEmpty() && updates.isEmpty() && relatedRows.isEmpty()) {
        if (thread != null) {
            Spacer(Modifier.height(20.dp))
            Text(tr(R.string.thread_none), style = mono(10.sp, FontWeight.Medium, 0.08.em), color = g.textSecondary)
            Spacer(Modifier.height(8.dp))
        }
        return
    }

    // Only the first few rows go looking for a picture. Each one is a page fetched over the
    // reader's connection while they are reading something else; a dozen of them for a list
    // that reads perfectly well as type would be a poor trade for their battery and data.
    var seeking = 0
    fun seek(): Int = if (seeking < PICTURES_SOUGHT) seeking++ else -1
    if (updates.isNotEmpty()) {
        StandingHead(tr(R.string.thread_updates), updates.size)
        updates.forEachIndexed { i, l ->
            UpdateRow(
                rowOf(l), first = i == 0, last = i == updates.lastIndex,
                // One update is a note with a time on it; two or more are a line the story
                // has travelled along, and the rule down the left is what makes it one.
                tied = updates.size > 1, narrow = narrow,
                image = rememberThreadImage(rowOf(l), seek(), findImage),
            ) { onOpenLink(l.url, l.title, l.outlet, l.domain) }
        }
    }
    if (outlets.isNotEmpty()) {
        StandingHead(tr(R.string.thread_outlets), outlets.size)
        outlets.forEachIndexed { i, l ->
            if (i > 0) RowRule()
            ThreadRow(rowOf(l), narrow, rememberThreadImage(rowOf(l), seek(), findImage)) { onOpenLink(l.url, l.title, l.outlet, l.domain) }
        }
    }
    if (relatedRows.isNotEmpty()) {
        StandingHead(tr(R.string.thread_related), relatedRows.size)
        relatedRows.forEachIndexed { i, r ->
            if (i > 0) RowRule()
            ThreadRow(r, narrow, rememberThreadImage(r, seek(), findImage)) { val a = r.article; if (a != null) onOpenArticle(a) else r.url?.let { onOpenLink(it, r.title, r.outlet, r.domain) } }
        }
    }
    Spacer(Modifier.height(10.dp))
}

/** One line of a thread, whichever it came from. */
private data class ThreadRowData(
    val title: String,
    val outlet: String,
    val domain: String?,
    val at: Long?,
    val image: String?,
    val url: String?,
    val article: Article?,
)

private fun rowOf(l: news.openwire.data.remote.StoryLink) =
    ThreadRowData(l.title, l.outlet, l.domain, l.publishedAt, l.imageUrl, l.url, null)

private fun rowOf(a: Article) =
    ThreadRowData(a.title, a.source ?: a.domain.orEmpty(), a.domain, a.publishedAt, a.imageUrl, a.originalUrl, a)

/**
 * A newspaper's standing head: a heavy rule, the name of the department in small capitals, and
 * how many items stand under it.
 */
@Composable
private fun StandingHead(label: String, count: Int) {
    val g = Glass
    Spacer(Modifier.height(if (g.paper) 22.dp else 26.dp))
    Box(Modifier.fillMaxWidth().height(if (g.paper) 2.dp else 1.dp).background(if (g.paper) g.textPrimary else g.hairline))
    Row(
        Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label.uppercase(), style = mono(10.sp, FontWeight.SemiBold, 0.16.em), color = g.accentSoft,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        Text(count.toString(), style = mono(10.sp, FontWeight.SemiBold, 0.1.em), color = g.textMuted)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(g.rule))
}

/** The thin rule between two items of the same department. */
@Composable
private fun RowRule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Glass.hairline))

/** A headline, its newsroom and a thumbnail: the shape every one of these lines takes. */
@Composable
private fun ThreadRow(r: ThreadRowData, narrow: Boolean, image: String?, onClick: () -> Unit) {
    val g = Glass
    val thumb: Dp = if (narrow) 52.dp else 62.dp
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = tr(R.string.thread_open, r.outlet), onClick = onClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                r.title,
                style = serif(if (narrow) 14.sp else 15.sp, FontWeight.SemiBold, lineHeight = if (narrow) 19.sp else 20.sp),
                color = g.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Byline(r)
        }
        if (image != null) {
            Spacer(Modifier.width(12.dp))
            Thumb(image, thumb)
        }
    }
}

/** The newsroom's mark and name, and when it filed. */
@Composable
private fun Byline(r: ThreadRowData, time: Boolean = true) {
    val g = Glass
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(15.dp).clip(CircleShape).background(if (g.isDark) Color.White else Color.White)
                .border(1.dp, g.hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) { SourceLogo(r.domain, r.outlet, size = 11.dp) }
        Spacer(Modifier.width(6.dp))
        Text(
            r.outlet.uppercase(), style = mono(9.sp, FontWeight.SemiBold, 0.1.em), color = g.textSecondary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        if (time) r.at?.let {
            Text("  ·  ", style = mono(9.sp), color = g.textMuted)
            Text(
                NewsProcessor.formatRelativeTime(it), style = mono(9.sp, tracking = 0.04.em),
                color = g.textMuted, maxLines = 1,
            )
        }
    }
}

/** How many of a story's thread rows go looking for a picture of their own. */
private const val PICTURES_SOUGHT = 6

/**
 * The picture for one row: the one the feed already gave, or — for a headline that came from
 * a search, which is most of them — the publisher's own, looked up in the background while
 * the reader is still reading the page above.
 *
 * [place] is where this row stands in the queue; −1 means it is past the few that look. They
 * are staggered so a page of headlines does not open a handful of connections at once.
 */
@Composable
private fun rememberThreadImage(r: ThreadRowData, place: Int, find: suspend (String) -> String?): String? {
    if (r.image != null) return r.image
    val url = r.url
    if (url == null || place < 0) return null
    return androidx.compose.runtime.produceState<String?>(null, url, place) {
        kotlinx.coroutines.delay(250L + place * 180L)
        value = runCatching { find(url) }.getOrNull()
    }.value
}

/** The picture, cut square on paper and rounded in Editrove's own themes. */
@Composable
private fun Thumb(url: String, size: Dp) {
    val g = Glass
    // A picture that turns up a second after the row does should arrive, not snap in.
    val shown = androidx.compose.runtime.remember(url) { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(url) { shown.animateTo(1f, androidx.compose.animation.core.tween(320)) }
    coil.compose.AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).graphicsLayer { alpha = shown.value }
            .clip(Corner(10.dp)).background(g.chipFill).border(1.dp, g.hairline, Corner(10.dp)),
    )
}

/**
 * One step in a story's line.
 *
 * With more than one step the rule down the left ties them together: it leaves the first mark,
 * runs behind the ones between, and stops at the last. That rule is the whole of what says
 * these are one story moving rather than three headlines that happen to be near each other —
 * so it is drawn in the accent, not as another divider, and each mark sits on a disc of the
 * page so the line appears to pass behind it.
 *
 * The newest step is marked, because the last line of a developing story is the one the reader
 * came for. A single update needs no line: there is nothing to tie it to.
 */
@Composable
private fun UpdateRow(
    r: ThreadRowData,
    first: Boolean,
    last: Boolean,
    tied: Boolean,
    narrow: Boolean,
    image: String?,
    onClick: () -> Unit,
) {
    val g = Glass
    val gutter = 30.dp
    val line = g.accent.copy(alpha = if (g.isDark) 0.45f else 0.35f)
    val dot = if (last) 10.dp else 8.dp
    Row(
        Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .clickable(onClickLabel = tr(R.string.thread_open, r.outlet), onClick = onClick),
        verticalAlignment = Alignment.Top,
    ) {
        // The line of time, and this step's mark on it.
        Column(Modifier.width(gutter).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.width(1.5.dp).height(15.dp)
                    .background(if (tied && !first) line else Color.Transparent),
            )
            Box(
                Modifier.size(dot + 6.dp).clip(CircleShape).background(g.canvas),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(dot).clip(CircleShape)
                        .background(if (last) g.accent else g.textMuted)
                        .then(if (last) Modifier.border(2.dp, g.canvas, CircleShape) else Modifier),
                )
            }
            if (tied && !last) Box(Modifier.width(1.5.dp).weight(1f).background(line))
        }
        Column(Modifier.weight(1f).padding(start = 6.dp, top = 10.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.at?.let { NewsProcessor.formatRelativeTime(it) }.orEmpty().uppercase(),
                    style = mono(9.5.sp, FontWeight.SemiBold, 0.12.em), color = if (last) g.accent else g.textMuted,
                )
                if (last) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr(R.string.thread_latest).uppercase(),
                        style = mono(8.5.sp, FontWeight.Bold, 0.14.em), color = g.onAccent,
                        modifier = Modifier.clip(Corner(3.dp)).background(g.accent).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        r.title,
                        style = serif(if (narrow) 13.5.sp else 14.5.sp, FontWeight.SemiBold, lineHeight = if (narrow) 18.sp else 19.sp),
                        color = g.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Byline(r, time = false)
                }
                if (image != null) {
                    Spacer(Modifier.width(12.dp))
                    Thumb(image, if (narrow) 46.dp else 54.dp)
                }
            }
        }
    }
}
