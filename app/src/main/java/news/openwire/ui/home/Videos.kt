// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import news.openwire.ui.theme.PillShape
import news.openwire.ui.theme.Corner
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import news.openwire.R
import news.openwire.domain.engine.NewsProcessor
import news.openwire.domain.video.ShortVideo
import news.openwire.i18n.tr
import news.openwire.ui.theme.Glass
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent

/** How far above the title the caption panel takes to come up: a soft band, never an edge. */
private val CaptionFade = 56.dp

/**
 * The caption panel's ramp, as one vertical gradient over the whole card: clear above the band,
 * easing in across it, solid from the title down. Used twice — as the mask that fades the blurred
 * copy in, and in black to darken — so blur and shade come up together with no seam.
 */
private fun DrawScope.captionMask(panelTop: Float, fade: Float, color: Color = Color.Black): Brush {
    val h = size.height.coerceAtLeast(1f)
    val end = (panelTop / h).coerceIn(0.004f, 0.996f)
    val start = ((panelTop - fade) / h).coerceIn(0f, end - 0.003f)
    val clear = color.copy(alpha = 0f)
    val stops = mutableListOf<Pair<Float, Color>>()
    if (start > 0f) stops += 0f to clear
    stops += start to clear
    // An eased middle stop: the ramp has no visible beginning of its own.
    stops += (start + (end - start) * 0.55f) to color.copy(alpha = color.alpha * 0.42f)
    stops += end to color
    stops += 1f to color
    return Brush.verticalGradient(*stops.toTypedArray())
}

/** Opens the video player on a list at a position (provided by the home screen). */
val LocalPlayVideo = compositionLocalOf<(List<ShortVideo>, Int) -> Unit> { { _, _ -> } }

/**
 * "Video moments": tall 9:16 cards of news Shorts for the current tab, the headline set over the
 * picture and the channel at the foot, swiped sideways.
 */
@Composable
fun VideoMoments(videos: List<ShortVideo>, compact: Boolean) {
    if (videos.isEmpty()) return
    val play = LocalPlayVideo.current
    val g = Glass
    HighlightSection(VideoGlow) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(tr(R.string.video_moments), style = serif(24.sp, FontWeight.Bold), color = g.textPrimary)
                Text(tr(R.string.video_moments_sub), style = sans(12.sp), color = g.textSecondary)
            }
            Text(tr(R.string.video_via_youtube), style = mono(9.sp, tracking = 0.08.em), color = g.textSecondary)
        }
        Spacer(Modifier.height(10.dp))
        val w = if (compact) 156.dp else 184.dp
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            itemsIndexed(videos, key = { _, v -> v.id }) { i, v ->
                Box(
                    Modifier.width(w).aspectRatio(9f / 16f).clip(Corner(20.dp))
                        .background(g.chipFill).border(1.dp, Color.White.copy(alpha = .10f), Corner(20.dp))
                        .clickable { play(videos, i) },
                ) {
                    AsyncImage(v.thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    // A frosted caption panel behind the title: the same picture, blurred and darkened
                    // from just above the title down, so subtitles burned into the video can't tangle
                    // with Editrove's title. It fades in over a short band, never a hard edge.
                    var panelTop by remember { androidx.compose.runtime.mutableFloatStateOf(Float.MAX_VALUE) }
                    if (android.os.Build.VERSION.SDK_INT >= 31) AsyncImage(
                        v.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            // Its own layer, so the mask below eats the blur alone and not the picture.
                            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                            .drawWithContent {
                                if (panelTop >= size.height) return@drawWithContent
                                drawContent()
                                // The blur arrives through a soft ramp: masked out above the band,
                                // fading in across it, full below. A clip here would cut a line.
                                drawRect(captionMask(panelTop, CaptionFade.toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                            }
                            .blur(18.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle),
                    )
                    Box(
                        Modifier.fillMaxSize().drawBehind {
                            if (panelTop >= size.height) return@drawBehind
                            val dark = Color.Black.copy(alpha = if (android.os.Build.VERSION.SDK_INT >= 31) .58f else .78f)
                            // The same ramp, in black: one gradient over the whole card, so the
                            // darkening and the blur come up together with no seam between them.
                            drawRect(captionMask(panelTop, CaptionFade.toPx(), dark))
                        },
                    )
                    // An Arabic video reads from the right: its title, and the channel row under it.
                    ArabicAware(v.title) {
                    Column(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .onGloballyPositioned { panelTop = (it.positionInParent().y).coerceAtLeast(0f) }
                            .padding(12.dp),
                    ) {
                        Text(
                            v.title, maxLines = 4, overflow = TextOverflow.Ellipsis,
                            style = sans(14.sp, FontWeight.Bold, lineHeight = 18.sp).reading().copy(shadow = Shadow(Color.Black.copy(alpha = .75f), blurRadius = 4f)),
                            color = Color.White, modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(v.channelAvatar, contentDescription = null, modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.White))
                            Spacer(Modifier.width(6.dp))
                            Text(v.channel, style = sans(11.5.sp, FontWeight.Medium).reading(), color = Color.White.copy(alpha = .9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    }
                }
            }
        }
    }
    }
}

/**
 * Full-screen vertical player: one Short per screen, swipe up for the next. Plays through
 * YouTube's privacy-enhanced embed (youtube-nocookie.com); Editrove's own controls on the right
 * (sound, love, save, share). Only the Short on screen holds a player.
 */
@Composable
fun ShortsPlayer(
    videos: List<ShortVideo>,
    start: Int,
    liked: Set<String>,
    saved: Set<String>,
    onToggleLiked: (ShortVideo) -> Unit,
    onToggleSaved: (ShortVideo) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = onClose)
        var muted by rememberSaveable { mutableStateOf(false) }
        val pager = rememberPagerState(initialPage = start) { videos.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VerticalPager(state = pager, beyondViewportPageCount = 0, key = { videos[it].id }) { page ->
                val v = videos[page]
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    // Where the 9:16 picture goes. Folded: the full width, right under the back arrow.
                    // Unfolded: as tall as the screen allows, starting just under the status bar when
                    // the picture is narrow enough to leave the back arrow and label clear beside it.
                    val fullH = maxHeight - statusTop - 8.dp
                    val clearsHeader = (maxWidth - fullH * (9f / 16f)) / 2 >= 150.dp
                    val top = if (clearsHeader) statusTop + 8.dp else statusTop + HEADER_H
                    val vh = if (clearsHeader) fullH else minOf(maxHeight - top, maxWidth * (16f / 9f))
                    val vw = vh * (9f / 16f)
                    // Around the picture: a haze of the video itself (its frame, blurred and dimmed)
                    // instead of black bars.
                    VideoHaze(v.thumbnail)
                    // YouTube's own buttons only appear when the video is touched: Editrove takes every tap
                    // (play / pause through the player API) so they never show.
                    var paused by remember(v.id) { mutableStateOf(false) }
                    Box(Modifier.align(Alignment.TopCenter).padding(top = top).width(vw).height(vh)) {
                        AsyncImage(v.thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (pager.settledPage == page) ShortEmbed(v.id, muted, paused, Modifier.fillMaxSize())
                    }
                    Box(
                        Modifier.fillMaxSize().clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                        ) { paused = !paused },
                    ) {
                        if (paused) Box(
                            Modifier.align(Alignment.TopCenter).padding(top = (top + vh / 2 - 38.dp).coerceAtLeast(0.dp)).size(76.dp).clip(CircleShape).background(Color.Black.copy(alpha = .45f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.PlayArrow, tr(R.string.reader_play_video), tint = Color.White, modifier = Modifier.size(44.dp)) }
                    }
                    // The story line and channel, bottom left.
                    Box(Modifier.fillMaxWidth().height(260.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .75f)))))
                    Column(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 16.dp, end = 88.dp, bottom = 24.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(v.channelAvatar, contentDescription = null, modifier = Modifier.size(34.dp).clip(CircleShape).background(Color.White))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(v.channel, style = sans(15.sp, FontWeight.SemiBold), color = Color.White)
                                Text(NewsProcessor.formatRelativeTime(v.publishedAt), style = sans(11.sp), color = Color.White.copy(alpha = .7f))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(v.title, style = sans(16.sp, FontWeight.Medium, lineHeight = 22.sp).reading(), color = Color.White, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                    }
                    // Editrove's controls, right side.
                    Column(
                        Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 12.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val context = LocalContext.current
                        val a = remember(v.id) { v.asArticle() }
                        RailButton(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, tr(if (muted) R.string.video_unmute else R.string.video_mute), false) { muted = !muted }
                        RailButton(if (a.id in liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, tr(R.string.video_love), a.id in liked) { onToggleLiked(v) }
                        RailButton(if (a.id in saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, tr(R.string.video_save), a.id in saved) { onToggleSaved(v) }
                        RailButton(Icons.Outlined.Share, tr(R.string.video_share), false) {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(android.content.Intent.EXTRA_SUBJECT, v.title).putExtra(android.content.Intent.EXTRA_TEXT, "${v.title}\n${v.url}")
                            context.startActivity(android.content.Intent.createChooser(send, null))
                        }
                    }
                }
            }
            // Back, top left; the source of the stream, top right — over a soft shade, so they read
            // on the haze or the picture.
            Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .45f), Color.Transparent))).statusBarsPadding().height(HEADER_H).padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = .35f)).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.reader_back), tint = Color.White) }
                Spacer(Modifier.weight(1f))
                Text(tr(R.string.video_via_youtube), style = mono(10.sp, tracking = 0.08.em), color = Color.White.copy(alpha = .7f))
            }
        }
    }
}

private val HEADER_H = 60.dp

/**
 * The video's own colours, spread behind it: its frame blurred (a tiny copy scaled up, plus a
 * real blur where the system has one) and dimmed so the picture stands out.
 */
@Composable
private fun VideoHaze(thumbnail: String?) {
    val context = LocalContext.current
    val request = remember(thumbnail) {
        coil.request.ImageRequest.Builder(context).data(thumbnail).size(36, 64).crossfade(300).build()
    }
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            request, contentDescription = null, contentScale = ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.15f; scaleY = 1.15f }
                .then(if (android.os.Build.VERSION.SDK_INT >= 31) Modifier.blur(40.dp) else Modifier),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .42f)))
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).shadow(10.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(PillShape).background(Color.Black.copy(alpha = .38f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (on) Glass.accent else Color.White, modifier = Modifier.size(26.dp)) }
}

/**
 * One Short through YouTube's privacy-enhanced embed (no cookies until played). Autoplays,
 * loops, no YouTube controls (Editrove's are on top); sound follows [muted].
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ShortEmbed(id: String, muted: Boolean, paused: Boolean, modifier: Modifier) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.domStorageEnabled = true
                webChromeClient = WebChromeClient()
                val html = """
                    <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                    <style>html,body{margin:0;height:100%;background:transparent;overflow:hidden}iframe{position:fixed;inset:0;width:100%;height:100%;border:0}</style></head>
                    <body><iframe id="p" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen
                    src="https://www.youtube-nocookie.com/embed/$id?autoplay=1&playsinline=1&controls=0&loop=1&playlist=$id&rel=0&iv_load_policy=3&cc_load_policy=0&cc_lang_pref=zz&hl=en&disablekb=1&fs=0&enablejsapi=1&mute=${if (muted) 1 else 0}"></iframe>
                    <script>
                    function send(o){var p=document.getElementById('p');p&&p.contentWindow.postMessage(JSON.stringify(o),'*')}
                    function cmd(f,a){send({event:'command',func:f,args:a||[]})}
                    // Captions off: the caption module is unloaded once the player is up (and again in case it loads late).
                    function noCaptions(){send({event:'listening',id:1,channel:'widget'});cmd('unloadModule',['captions']);cmd('unloadModule',['cc']);cmd('setOption',['captions','track',{}])}
                    document.getElementById('p').addEventListener('load',function(){[300,1200,2500,5000].forEach(function(t){setTimeout(noCaptions,t)})});
                    window.addEventListener('message',function(e){try{var d=JSON.parse(e.data);if(d.event==='onReady'||(d.info&&d.info.playerState===1))noCaptions()}catch(x){}});
                    </script>
                    </body></html>
                """.trimIndent()
                // A real https origin (Editrove's own page) so YouTube accepts the embed.
                loadDataWithBaseURL("https://mgmourad.github.io/Editrove/", html, "text/html", "utf-8", null)
                tag = muted to false
                // The page never receives touches (Editrove's layer above takes them).
                isClickable = false; isFocusable = false
                setOnTouchListener { _, _ -> true }
            }
        },
        update = { w ->
            val (m, p) = w.tag as? Pair<*, *> ?: (null to null)
            if (m != muted) w.evaluateJavascript("cmd('${if (muted) "mute" else "unMute"}')", null)
            if (p != paused) w.evaluateJavascript("cmd('${if (paused) "pauseVideo" else "playVideo"}')", null)
            w.tag = muted to paused
        },
        onRelease = { it.stopLoading(); it.loadUrl("about:blank"); it.destroy() },
        modifier = modifier,
    )
}

/** Lays [content] out right to left when [text] is Arabic, whatever the app's language. */
@Composable
private fun ArabicAware(text: String, content: @Composable () -> Unit) {
    if (news.openwire.domain.engine.TopicRegistry.isArabic(text)) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl, content = content,
        )
    } else content()
}
