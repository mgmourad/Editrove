// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import news.openwire.ui.theme.PillShape
import news.openwire.ui.theme.Corner
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import news.openwire.domain.model.Article
import news.openwire.ui.theme.Glass

/**
 * Full view (unfolded): stories open as a dedicated page that pushes in from the
 * right while the photo flies from its card into a wide header — Apple News–style.
 * Predictive back peeks the feed behind it.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.FullReaderHost(
    visible: Boolean,
    article: Article?,
    category: String,
    backLabel: String,
    savedIds: Set<String>,
    likedIds: Set<String>,
    actions: ReaderActions,
    onClose: () -> Unit,
    /**
     * The system's back: one step, to the story this one was opened from. The pill in the
     * corner is [onClose] and leaves the reader altogether, however deep it went — it names
     * the page it goes back to, and a button that names a page and gives you an article
     * instead has told you the wrong thing.
     */
    onBack: () -> Unit = onClose,
    /** Set the story as a page of a newspaper: columns, read sideways. */
    asPaper: Boolean = news.openwire.ui.theme.UiStyle.newspaper,
) {
    val back = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible) { if (visible) back.snapTo(0f) }
    PredictiveBackHandler(enabled = visible) { events ->
        try {
            events.collect { back.snapTo(it.progress) }
            onBack()
        } catch (e: CancellationException) {
            scope.launch { back.animateTo(0f, springTween(300)) }
            throw e
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(springTween(520)) { it / 5 } + fadeIn(springTween(360)) + scaleIn(springTween(520), initialScale = 0.985f),
        // Let go: the page free-falls back into the feed.
        exit = slideOutVertically(tween(560, easing = FreeFall)) { it } + scaleOut(tween(560, easing = FreeFall), targetScale = 0.94f) + fadeOut(tween(160, delayMillis = 400)),
    ) {
        var shown by remember { mutableStateOf(article) }
        LaunchedEffect(article) { if (article != null) shown = article }
        LaunchedEffect(visible) { if (!visible) shown?.let { Landing.mark(it.id) } }
        shown?.let { a ->
            CompositionLocalProvider(LocalImageTransition provides ImageTransition(this@FullReaderHost, this, a.id)) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val p = back.value
                        val s = 1f - 0.06f * p
                        scaleX = s; scaleY = s
                        translationX = 48.dp.toPx() * p
                        shape = Corner((32 * p).dp)
                        clip = p > 0f
                    },
                ) {
                    FullReaderPage(a, category, backLabel, a.id in savedIds, a.id in likedIds, actions, onClose, asPaper)
                }
            }
        }
    }
}

@Composable
private fun FullReaderPage(
    article: Article,
    category: String,
    backLabel: String,
    saved: Boolean,
    liked: Boolean,
    actions: ReaderActions,
    onClose: () -> Unit,
    asPaper: Boolean,
) {
    val g = Glass
    val haze = rememberHazeState()
    val barHeight = 64.dp
    val scroll = rememberScrollState()
    // A story opened from the foot of another arrives at the top of the page, not at the
    // scroll the last one was left at.
    LaunchedEffect(article.id) { scroll.scrollTo(0) }
    var summaryBottom by remember(article.id) { mutableStateOf(Float.MAX_VALUE) }
    // The meta bar (section, source, text size, love, share, save) rides up with the page and,
    // reaching the top bar, stays pinned there beside the back button.
    var metaTop by remember(article.id) { mutableStateOf(Float.MAX_VALUE) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val barBottom = with(density) { (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + barHeight).toPx() }
    val pinned = metaTop < barBottom - with(density) { 46.dp.toPx() }
    // A newspaper is read across, not down: the story is set in columns on a sheet, and the
    // page runs sideways under a fixed masthead bar.
    if (asPaper) {
        PaperFullPage(article, category, backLabel, saved, liked, actions, onClose, barHeight, haze)
        return
    }
    Box(Modifier.fillMaxSize().background(g.deviceBg)) {
        Column(
            Modifier.fillMaxSize().hazeSource(haze).background(g.deviceBg)
                .verticalScroll(scroll)
                .statusBarsPadding()
                // The foot keeps the back-to-top button's corner clear of the story.
                .padding(top = barHeight + 8.dp, bottom = 104.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Wide header photo (the card's photo flies into it), at the sharpest size available.
            var content by remember(article.id) { mutableStateOf<news.openwire.data.remote.ArticleContent?>(null) }
            var loading by remember(article.id) { mutableStateOf(true) }
            HeroPhoto(
                article, content, loading, aspect = 2.1f, radius = 28.dp, captionGap = 20.dp,
                modifier = Modifier.widthIn(max = 1040.dp).padding(horizontal = 32.dp),
            )
            // Comfortable reading measure.
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 32.dp)) {
                ReaderStory(article) { a ->
                    ArticleBody(
                        a, category, showMetaBar = true, saved = saved, liked = liked, actions = actions, showFeatureImage = false,
                        onLoading = { loading = it }, onContent = { content = it },
                        onSummaryBottom = { summaryBottom = it }, onMetaBarTop = { metaTop = it }, metaControlsHidden = pinned,
                    )
                }
            }
        }
        StatusBarGlass(haze, extra = barHeight + 22.dp)
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(barHeight).padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.clip(PillShape).background(g.chipFill).border(1.dp, g.hairline, PillShape)
                    .clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = g.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(backLabel, style = sans(13.sp, FontWeight.SemiBold), color = g.textPrimary)
            }
            // Like/save live in the article's meta bar; scrolled up to here, they pin beside Back.
            Spacer(Modifier.weight(1f))
            androidx.compose.animation.AnimatedVisibility(
                pinned,
                enter = fadeIn(tween(200)) + androidx.compose.animation.slideInVertically(tween(260)) { it / 2 },
                exit = fadeOut(tween(150)) + androidx.compose.animation.slideOutVertically(tween(200)) { it / 2 },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextSizeControl(actions.onTextScale, border = g.hairline)
                    SpringToggle(liked, ToggleKind.LIKE, { actions.onToggleLiked(article) }, background = g.chipFill, border = g.hairline, padding = 8.dp)
                    ShareButton(article, background = g.chipFill, border = g.hairline, padding = 8.dp)
                    SpringToggle(saved, ToggleKind.BOOKMARK, { actions.onToggleSaved(article) }, background = g.chipFill, border = g.hairline, padding = 8.dp)
                }
            }
        }
        BackToTop(scroll, summaryBottom, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 32.dp, bottom = 28.dp))
    }
}

/**
 * One story at a time on a page that stays put: the new one arrives over the old, so a
 * headline tapped at the foot of a story opens as a page rather than as words swapped under
 * the scroll the reader had left behind.
 */
@Composable
private fun ReaderStory(article: Article, content: @Composable (Article) -> Unit) {
    androidx.compose.animation.AnimatedContent(
        targetState = article,
        contentKey = { it.id },
        transitionSpec = {
            (fadeIn(springTween(320)) + slideInHorizontally(springTween(420)) { it / 7 })
                .togetherWith(fadeOut(tween(130)))
                .using(androidx.compose.animation.SizeTransform(clip = false))
        },
        label = "readerStory",
    ) { a -> content(a) }
}

/**
 * The unfolded reading page as a broadsheet: a sheet of newsprint lying on a darker surface,
 * the story set in columns across it, and the whole page turned sideways rather than scrolled
 * down. The masthead bar stays put above it, as the head of a page does.
 *
 * The columns are a real measurement of what fits, not a guess — see
 * [news.openwire.ui.home.PaperColumnsPage].
 */
@Composable
private fun PaperFullPage(
    article: Article,
    category: String,
    backLabel: String,
    saved: Boolean,
    liked: Boolean,
    actions: ReaderActions,
    onClose: () -> Unit,
    barHeight: androidx.compose.ui.unit.Dp,
    haze: dev.chrisbanes.haze.HazeState,
) {
    val g = Glass
    val density = androidx.compose.ui.platform.LocalDensity.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + barHeight + 10.dp
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 18.dp
    // No leaf of its own: in the Newspaper theme the app is already one, and the page simply
    // runs on underneath its edges.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(g.canvas)) {
        // Columns of about three hundred points: narrow enough that the eye finds the next
        // line without hunting for it, which is why a paper sets them that way.
        val columnWidth = 300.dp
        val columnHeight = (maxHeight - top - bottom).coerceAtLeast(120.dp)
        val across = rememberScrollState()
        // Which way the page runs. An Arabic story opens at its right edge and is read
        // leftwards; the story's own words say which, so the page starts the way the app
        // reads and turns when the text arrives.
        var storyRtl by remember(article.id) { mutableStateOf(false) }
        // The broadsheet is read across, so "back to the top" is back to the first column —
        // whichever edge that is.
        LaunchedEffect(article.id, storyRtl) { across.scrollTo(0) }
        CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides
                if (storyRtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
        ) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxSize().hazeSource(haze).horizontalScroll(across),
        ) {
            Box(
                Modifier.fillMaxHeight().background(g.canvas)
                    .padding(start = 26.dp, end = 26.dp, top = top, bottom = bottom),
            ) {
                ReaderStory(article) { a ->
                    ArticleBody(
                        // The page's tools are up in the masthead bar, not at the head of the
                        // first column: a broadsheet does not print its own furniture twice,
                        // and the column wants the room for the headline.
                        a, category, showMetaBar = false, saved = saved, liked = liked, actions = actions,
                        paperColumns = 2, paperColumnWidth = columnWidth, paperColumnHeight = columnHeight,
                        asPaper = true,
                        onDirection = { storyRtl = it },
                    )
                }
            }
        }
        }
        StatusBarGlass(haze, extra = barHeight + 22.dp)
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(barHeight).padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.clip(PillShape).background(g.chipFill).border(1.dp, g.hairline, PillShape)
                    .clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = g.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(backLabel, style = sans(13.sp, FontWeight.SemiBold), color = g.textPrimary)
            }
            // The section and the page's tools, across the head of the sheet from the way back.
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.clip(PillShape).background(g.accent.copy(alpha = 0.15f))
                        .border(1.dp, g.accent.copy(alpha = 0.30f), PillShape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) { Text(category.uppercase(), style = mono(10.sp, FontWeight.SemiBold, 0.1.em), color = g.accentSoft) }
                TextSizeControl(actions.onTextScale, border = g.hairline)
                SpringToggle(liked, ToggleKind.LIKE, { actions.onToggleLiked(article) }, background = g.chipFill, border = g.hairline, padding = 8.dp)
                ShareButton(article, background = g.chipFill, border = g.hairline, padding = 8.dp)
                SpringToggle(saved, ToggleKind.BOOKMARK, { actions.onToggleSaved(article) }, background = g.chipFill, border = g.hairline, padding = 8.dp)
            }
        }
    }
}
