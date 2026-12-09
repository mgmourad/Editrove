// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import news.openwire.ui.theme.PillShape
import news.openwire.ui.theme.Corner
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch
import news.openwire.R
import news.openwire.data.remote.RadioBrowserSource
import news.openwire.domain.engine.Languages
import news.openwire.domain.live.Channel
import news.openwire.domain.live.LiveCatalog
import news.openwire.domain.live.Station
import news.openwire.i18n.tr
import news.openwire.ui.home.SourceLogo
import news.openwire.ui.home.mono
import news.openwire.ui.home.sans
import news.openwire.ui.home.serif
import news.openwire.ui.settings.findActivity
import news.openwire.ui.theme.Glass

/**
 * The Live page's own look: a broadcast control room. Night is deep ink with a red on-air
 * light and a cyan signal; day is warm newsprint with the same red and a deep teal. Both
 * keep text at strong contrast.
 */
private data class LivePalette(
    val bg: Color, val surface: Color, val surfaceHi: Color, val text: Color, val dim: Color,
    val red: Color, val signal: Color, val line: Color, val onRed: Color = Color.White,
)

private val Night = LivePalette(
    bg = Color(0xFF070B14), surface = Color(0xFF101828), surfaceHi = Color(0xFF1A2540),
    text = Color(0xFFF2F5FA), dim = Color(0xFF9AA6BC), red = Color(0xFFFF3B3B), signal = Color(0xFF38D6E8),
    line = Color(0x24FFFFFF),
)
private val Day = LivePalette(
    bg = Color(0xFFF4EFE5), surface = Color(0xFFFFFFFF), surfaceHi = Color(0xFFEAE3D5),
    text = Color(0xFF141820), dim = Color(0xFF545C6B), red = Color(0xFFCC1F28), signal = Color(0xFF006F7E),
    line = Color(0x22000000),
)

/**
 * Which of those the page is painted in — or, in the Newspaper theme, neither.
 *
 * The control room is Editrove's own room, and it has no business in a paper: a reader who
 * has set every page in newsprint arrived here to find a cyan signal and a studio-black
 * background. So in that theme the page takes its colours from the theme itself and the room
 * is simply printed, like everything else.
 */
@Composable
private fun livePalette(): LivePalette {
    val g = Glass
    if (!g.paper) return if (g.isDark) Night else Day
    return LivePalette(
        bg = g.canvas, surface = g.glassSurface, surfaceHi = g.chipFill,
        text = g.textPrimary, dim = g.textSecondary,
        red = g.accent, signal = g.accent, line = g.rule, onRed = g.onAccent,
    )
}

private enum class Band { TV, RADIO }

@Composable
fun LiveScreen(
    padding: PaddingValues,
    live: LiveController,
    radio: RadioBrowserSource,
    appLanguage: String,
    country: String,
    /** Folded, where a channel's picture opens in the channel's own place in the grid. */
    compact: Boolean = true,
    /** False while the pager is holding this page beside the one being read. */
    onPage: Boolean = true,
) {
    val c = livePalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    LaunchedEffect(Unit) { live.connect() }
    val now by live.now.collectAsState()
    val player by live.player.collectAsState()
    var band by rememberSaveable { mutableStateOf(if (LiveBand.take() == "RADIO") Band.RADIO else Band.TV) }
    var lang by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searched by rememberSaveable { mutableStateOf("") }
    var fullscreen by remember { mutableStateOf(false) }
    // A YouTube channel playing in the page. It is not in [live]: a frame is not a stream we
    // hold, so nothing else in the app knows about it — and it goes when the page does.
    //
    // It is held outside the composition, where Editrove's own player already lives, because
    // going full screen asks for landscape, and landscape on a folded phone is wide enough
    // for Editrove's unfolded layout — a different tree, built from nothing. State remembered
    // in the page, saveable or not, did not survive the switch: the very act of making a
    // channel full screen threw the channel away, and the full-screen window never opened.
    val embedded = embeddedChannel
    val embedFull = LiveEmbedState.fullscreen
    // The page goes, the sound goes — but the channel is remembered, so the pill can offer
    // the way back to it. The frame itself is only built while this is the page in front:
    // the pager keeps its neighbours composed, and a channel playing on the page next to the
    // one being read is exactly the thing that must not happen.
    LaunchedEffect(now?.id) { if (now != null) LiveEmbedState.clear() }

    val channels = remember(appLanguage, lang) {
        LiveCatalog.channels(appLanguage).filter { lang == null || it.language == lang }
    }
    val stations = remember(appLanguage, lang) {
        LiveCatalog.ordered(LiveCatalog.STATIONS, appLanguage) { it.language }.filter { lang == null || it.language == lang }
    }
    val local by produceState(emptyList<Station>(), country) { value = radio.country(country) }
    val results by produceState(emptyList<Station>(), searched) { value = radio.search(searched) }
    val languages = remember { (LiveCatalog.CHANNELS.map { it.language } + LiveCatalog.STATIONS.mapNotNull { it.language }).distinct() }

    // Coming back from the pill, or starting a channel: the page goes to the picture.
    //
    // Unfolded that is the top, where the panel stands above the grid. Folded there is no room
    // for a panel above the grid, so a channel opens in its own tile — and the top of the page
    // is then the masthead, not the channel. Going "back to what is playing" and landing on
    // the band buttons is not going back to it.
    suspend fun toThePicture() {
        val onAir = now?.id ?: LiveEmbedState.channelId
        val row = channels.indexOfFirst { it.id == onAir }
        // Two items stand before the grid: the head and the language strip.
        val target = if (compact && row >= 0) row + 2 else 0
        runCatching { if (grid.firstVisibleItemIndex == target) return else grid.animateScrollToItem(target) }
    }
    LaunchedEffect(LiveFocus.pending) {
        if (!LiveFocus.pending) return@LaunchedEffect
        now?.let { band = if (it.isVideo) Band.TV else Band.RADIO }
        if (now == null && LiveEmbedState.channelId != null) band = Band.TV
        // The page may not be laid out yet — this often arrives with the tab change that
        // builds it, and a grid with no items yet has nowhere to scroll to. Wait for the
        // first frame, then go; and again after a beat, because the band may have changed
        // underneath and laid the list out afresh.
        androidx.compose.runtime.withFrameNanos { }
        toThePicture()
        kotlinx.coroutines.delay(250)
        toThePicture()
        LiveFocus.pending = false
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyVerticalGrid(
            state = grid,
            // Unfolded, two channels to a row rather than four tiles' worth of thumbnails: a
            // logo at this size is a station you recognise across the room, which is what a
            // channel grid is for.
            columns = if (compact) GridCells.Adaptive(168.dp) else GridCells.Fixed(2),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            full("head") { Header(c, band) { band = it } }
            full("langs") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(c, tr(R.string.live_all), lang == null) { lang = null }
                    LiveCatalog.ordered(languages, appLanguage) { it }.forEach { l ->
                        Pill(c, Languages.of(l)?.nativeName ?: l, lang == l) { lang = l }
                    }
                }
            }
            if (band == Band.TV) {
                val current = now?.takeIf { it.isVideo }
                // Unfolded there is room for the picture above the grid. Folded there is not:
                // the grid is two columns and a panel on top pushes every channel off the
                // screen, so the picture opens where the channel's own tile is instead and
                // the reader's place in the list is kept.
                val shown = embedded
                if (!compact) {
                    if (current != null) full("player") {
                        VideoPanel(c, current, if (fullscreen) null else player, onClose = { live.stop() }, onFullscreen = { fullscreen = true })
                    } else if (shown != null) full("embed") {
                        EmbedPanel(c, shown, playing = !embedFull && onPage, onClose = { LiveEmbedState.clear() }, onFullscreen = { LiveEmbedState.fullscreen = true })
                    }
                }
                val open: (Channel) -> Unit = { ch ->
                    when {
                        ch.playsInApp -> {
                            LiveEmbedState.clear()
                            live.play(ch)
                            // The picture opens above the grid: go up to it, rather than
                            // leaving the reader looking at the tile they just tapped.
                            if (!compact) scope.launch { toThePicture() }
                        }
                        // A YouTube channel plays here now, not in another app. Editrove's own
                        // player is stopped first: two channels at once is nobody's intention.
                        ch.embeds -> {
                            live.stop()
                            LiveEmbedState.play(ch.id)
                            if (!compact) scope.launch { toThePicture() }
                        }
                        else -> ch.webUrl?.let { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } }
                    }
                }
                items(
                    channels,
                    key = { it.id },
                    span = { ch ->
                        if (compact && (current?.id == ch.id || shown?.id == ch.id)) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                    },
                ) { ch ->
                    when {
                        compact && current != null && current.id == ch.id ->
                            VideoPanel(c, current, if (fullscreen) null else player, onClose = { live.stop() }, onFullscreen = { fullscreen = true })
                        compact && shown != null && shown.id == ch.id ->
                            EmbedPanel(c, shown, playing = !embedFull && onPage, onClose = { LiveEmbedState.clear() }, onFullscreen = { LiveEmbedState.fullscreen = true })
                        else -> ChannelTile(c, ch, selected = current?.id == ch.id || shown?.id == ch.id) { open(ch) }
                    }
                }
                full("note") { Note(c, tr(R.string.live_tv_note)) }
            } else {
                val current = now?.takeIf { !it.isVideo }
                if (current != null) full("nowradio") { RadioNow(c, current, onToggle = { live.toggle() }, onStop = { live.stop() }) }
                full("newsradio") { Section(c, tr(R.string.live_news_radio)) }
                stationRows(c, "n", stations, current, onToggle = { live.toggle() }) { live.play(it) }
                if (local.isNotEmpty()) {
                    full("local") { Section(c, tr(R.string.live_stations_in, java.util.Locale("", country).getDisplayCountry(java.util.Locale(appLanguage)))) }
                    stationRows(c, "l", local.take(20), current, onToggle = { live.toggle() }) { live.play(it) }
                }
                full("search") {
                    SearchBox(c, query, { query = it }) { searched = query }
                }
                if (searched.isNotBlank()) {
                    if (results.isEmpty()) full("none") { Note(c, tr(R.string.live_no_stations)) }
                    stationRows(c, "s", results, current, onToggle = { live.toggle() }) { live.play(it) }
                }
                full("rbnote") { Note(c, tr(R.string.live_radio_note)) }
            }
        }
    }

    if (fullscreen && player != null) FullscreenVideo(player!!) { fullscreen = false }
    embedded?.youtubeId?.let { id -> if (embedFull) FullscreenEmbed(id) { LiveEmbedState.fullscreen = false } }
}

private fun LazyGridScope.full(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.stationRows(
    c: LivePalette, prefix: String, list: List<Station>, current: NowLive?,
    onToggle: () -> Unit, onPlay: (Station) -> Unit,
) {
    items(list, key = { prefix + it.id }, span = { GridItemSpan(maxLineSpan) }) { st ->
        // The station already on the air: its button pauses and resumes it, rather than
        // starting it over (which is what a live stream does when it is set playing again).
        StationRow(c, st, playing = current?.id == st.id && current.playing) {
            if (current?.id == st.id) onToggle() else onPlay(st)
        }
    }
}

@Composable
private fun Header(c: LivePalette, band: Band, onBand: (Band) -> Unit) {
    val pulse by rememberInfiniteTransition(label = "onair").animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "tally")
    Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).alpha(pulse).clip(CircleShape).background(c.red))
            Spacer(Modifier.width(8.dp))
            Text(tr(R.string.live_kicker), style = mono(11.sp, FontWeight.SemiBold, 0.2.em), color = c.red)
        }
        Spacer(Modifier.height(6.dp))
        Text(tr(R.string.tab_live), style = serif(40.sp, FontWeight.Bold, lineHeight = 44.sp), color = c.text)
        Text(tr(R.string.live_sub), style = sans(14.sp, lineHeight = 20.sp), color = c.dim)
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.clip(PillShape).background(c.surface).border(1.dp, c.line, PillShape).padding(4.dp),
        ) {
            BandButton(c, Icons.Outlined.Tv, tr(R.string.live_tv), band == Band.TV) { onBand(Band.TV) }
            BandButton(c, Icons.Outlined.Radio, tr(R.string.live_radio), band == Band.RADIO) { onBand(Band.RADIO) }
        }
    }
}

@Composable
private fun BandButton(c: LivePalette, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(PillShape).background(if (on) c.red else Color.Transparent).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (on) c.onRed else c.dim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = sans(14.sp, FontWeight.SemiBold), color = if (on) c.onRed else c.text)
    }
}

@Composable
private fun Pill(c: LivePalette, label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = sans(13.sp, if (on) FontWeight.SemiBold else FontWeight.Medium),
        color = if (on) c.bg else c.text,
        modifier = Modifier.clip(PillShape).background(if (on) c.text else c.surface).border(1.dp, c.line, PillShape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun Section(c: LivePalette, title: String) {
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(16.dp).height(2.dp).background(c.signal))
        Spacer(Modifier.width(8.dp))
        Text(title.uppercase(), style = mono(11.sp, FontWeight.SemiBold, 0.16.em), color = c.signal)
    }
}

@Composable
private fun Note(c: LivePalette, text: String) =
    Text(text, style = sans(11.sp, lineHeight = 16.sp), color = c.dim, modifier = Modifier.padding(vertical = 8.dp))

@Composable
private fun LiveBadge(c: LivePalette) {
    Row(
        Modifier.clip(Corner(4.dp)).background(c.red).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(c.onRed))
        Spacer(Modifier.width(4.dp))
        Text(tr(R.string.live), style = mono(9.sp, FontWeight.Bold, 0.1.em), color = c.onRed)
    }
}

@Composable
private fun ChannelTile(c: LivePalette, ch: Channel, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(Corner(18.dp)).background(c.surface)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.red else c.line), Corner(18.dp))
            .clickable(onClick = onClick),
    ) {
        ChannelThumbnail(c, ch, selected)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(ch.name, style = sans(14.sp, FontWeight.SemiBold, lineHeight = 18.sp), color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Languages.of(ch.language)?.nativeName ?: ch.language, style = sans(11.sp), color = c.dim)
        }
    }
}

/**
 * A channel's thumbnail: its high-resolution logo filling the frame (over a soft, enlarged copy
 * of itself, so any shape fills 16:9), a half-dark veil for depth that still lets the logo read,
 * the LIVE STREAM sticker top right, and the play mark in the middle on a soft shadow.
 */
@Composable
private fun ChannelThumbnail(c: LivePalette, ch: Channel, selected: Boolean) {
    val logos = news.openwire.ui.home.LocalLogoResolver.current
    val fallback = news.openwire.ui.home.faviconUrl(ch.domain, 256)
    val art = remember(ch.id) { news.openwire.domain.live.ChannelArt.of(ch.id) }
    var artFailed by remember(ch.id) { mutableStateOf(false) }
    val logo by produceState<String?>(art.takeIf { !artFailed }, ch.domain, artFailed) {
        value = art.takeIf { !artFailed } ?: logos?.logo(ch.domain) ?: fallback
    }
    var src by remember(logo) { mutableStateOf(logo) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clipToBounds().background(Brush.verticalGradient(listOf(c.surfaceHi, c.surface))),
        contentAlignment = Alignment.Center,
    ) {
        val w = maxWidth
        val l = src
        if (l == null) {
            news.openwire.ui.home.SourceLogo(ch.domain, ch.name, size = 46.dp)
        } else {
            val onError: (coil.compose.AsyncImagePainter.State.Error) -> Unit = {
                when {
                    src == art && !artFailed -> artFailed = true // curated art gone: look the logo up instead
                    src != fallback -> src = fallback
                    else -> src = null
                }
            }
            // Brand-coloured backdrop: the logo, enlarged and softened.
            coil.compose.AsyncImage(
                model = l, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, onError = onError,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f; alpha = .85f }
                    .blur(36.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle),
            )
            // The logo itself, as large as the frame holds it whole (wide brand cards fill it exactly).
            coil.compose.AsyncImage(
                model = l, contentDescription = ch.name, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Half-dark veil: depth without hiding the logo.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .42f), Color.Black.copy(alpha = .58f)))))
        // LIVE STREAM, top right.
        Image(
            painterResource(R.drawable.live_sticker), contentDescription = tr(R.string.live),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = w * .05f, end = w * .04f).width(w * .32f),
        )
        // Whose player a channel comes through, and whether it leaves Editrove to do it. The
        // arrow is the whole of the difference: a channel that plays in the page does not get
        // one, because nothing is being opened anywhere.
        if (!ch.playsInApp) Row(
            Modifier.align(Alignment.TopStart).padding(10.dp).clip(Corner(4.dp)).background(c.bg.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("YouTube", style = mono(9.sp, FontWeight.SemiBold), color = c.text)
            if (!ch.embeds) {
                Spacer(Modifier.width(3.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = c.text, modifier = Modifier.size(10.dp))
            }
        }
        // The play mark in a dark rounded box, lifted by a soft shadow.
        val play = w * (if (selected) .15f else .13f)
        val box = Corner(play * .42f)
        Box(
            Modifier.width(play * 2.1f).height(play * 1.55f)
                .shadow(14.dp, box, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(box)
                .background(Color.Black.copy(alpha = .62f))
                .border(1.dp, Color.White.copy(alpha = .12f), box),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.live_play), contentDescription = tr(R.string.live_play_channel, ch.name), modifier = Modifier.height(play))
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPanel(c: LivePalette, now: NowLive, player: Player?, onClose: () -> Unit, onFullscreen: () -> Unit) {
    Column(Modifier.clip(Corner(20.dp)).background(Color.Black).border(1.dp, c.line, Corner(20.dp))) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { setShowNextButton(false); setShowPreviousButton(false); setShowRewindButton(false); setShowFastForwardButton(false) } },
                update = { v ->
                    v.player = player
                    v.setFullscreenButtonClickListener { onFullscreen() }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveBadge(c)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(now.title, style = sans(14.sp, FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when { now.error != null -> tr(R.string.live_unavailable); now.buffering -> tr(R.string.live_tuning); else -> tr(R.string.live_on_now) },
                    style = sans(11.sp).copy(shadow = news.openwire.ui.home.WaveShadow), color = if (now.error != null) c.red else c.dim,
                )
            }
            Icon(
                Icons.Filled.Close, tr(R.string.live_stop), tint = c.text,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onClose).padding(8.dp).size(20.dp),
            )
        }
    }
}

/**
 * A YouTube channel in the page: the frame where the picture goes, and under it the same
 * band the app's own player carries — the on-air light, the channel's name, a way to make it
 * full screen, a way out to YouTube itself, and a way to close it.
 *
 * [playing] goes false while the full-screen copy is up, so the channel is not playing in two
 * frames at once.
 */
@Composable
private fun EmbedPanel(
    c: LivePalette,
    channel: Channel,
    playing: Boolean,
    onClose: () -> Unit,
    onFullscreen: () -> Unit,
) {
    val context = LocalContext.current
    val nothing = LiveEmbedState.nothingToPlay
    Column(Modifier.clip(Corner(20.dp)).background(Color.Black).border(1.dp, c.line, Corner(20.dp))) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            // A newsroom that is between bulletins, or one that does not allow its channel to
            // be played anywhere but YouTube, both come back as nothing. Say which it is in
            // Editrove's own words, and leave the door to YouTube open beside it.
            if (nothing) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        tr(R.string.live_embed_nothing, channel.name),
                        style = sans(13.sp, lineHeight = 19.sp), color = Color.White.copy(alpha = 0.85f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    channel.webUrl?.let { url ->
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.clip(PillShape).background(c.red)
                                .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr(R.string.live_open_youtube), style = sans(13.sp, FontWeight.SemiBold), color = c.onRed)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = c.onRed, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            } else if (playing) {
                LiveEmbedHost(channel.youtubeId.orEmpty(), Modifier.fillMaxSize())
            }
        }
        Row(Modifier.fillMaxWidth().background(c.surface).padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveBadge(c)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(channel.name, style = sans(14.sp, FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (nothing) tr(R.string.live_unavailable) else tr(R.string.live_via_youtube),
                    style = sans(11.sp), color = if (nothing) c.red else c.dim, maxLines = 1,
                )
            }
            // Nothing to make full screen while there is nothing playing.
            if (!nothing) Icon(
                Icons.Outlined.Fullscreen, tr(R.string.live_fullscreen), tint = c.text,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onFullscreen).padding(8.dp).size(20.dp),
            )
            channel.webUrl?.let { url ->
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew, tr(R.string.live_open_youtube), tint = c.dim,
                    modifier = Modifier.clip(CircleShape)
                        .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
                        .padding(8.dp).size(19.dp),
                )
            }
            Icon(
                Icons.Filled.Close, tr(R.string.live_stop), tint = c.text,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onClose).padding(8.dp).size(20.dp),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FullscreenVideo(player: Player, onExit: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(Unit) {
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = before ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    Dialog(onDismissRequest = onExit, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { setBackgroundColor(android.graphics.Color.BLACK); setShowNextButton(false); setShowPreviousButton(false) } },
            update = { v -> v.player = player; v.setFullscreenButtonState(true); v.setFullscreenButtonClickListener { onExit() } },
            modifier = Modifier.fillMaxSize().background(Color.Black),
        )
    }
}

@Composable
private fun RadioNow(c: LivePalette, now: NowLive, onToggle: () -> Unit, onStop: () -> Unit) {
    news.openwire.ui.home.WaveBacked(
        now.playing && !now.buffering,
        Modifier.fillMaxWidth().clip(Corner(20.dp))
            .background(Brush.horizontalGradient(listOf(c.surfaceHi, c.surface)))
            .border(1.dp, c.line, Corner(20.dp)),
        colors = listOf(c.signal, c.red, c.signal),
    ) {
      Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(2.dp))
        Column(Modifier.weight(1f)) {
            Text(tr(R.string.live_now_playing).uppercase(), style = mono(10.sp, FontWeight.SemiBold, 0.16.em).copy(shadow = news.openwire.ui.home.WaveShadow), color = c.red)
            Text(now.title, style = serif(20.sp, FontWeight.Bold).copy(shadow = news.openwire.ui.home.WaveShadow), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (now.error != null || now.buffering) Text(
                if (now.error != null) tr(R.string.live_unavailable) else tr(R.string.live_tuning),
                style = sans(11.sp).copy(shadow = news.openwire.ui.home.WaveShadow), color = if (now.error != null) c.red else c.dim,
            )
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(c.red).clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) { Icon(if (now.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, tr(if (now.playing) R.string.action_pause else R.string.live_play), tint = c.onRed) }
        Spacer(Modifier.width(6.dp))
        news.openwire.ui.home.ShadedIcon(Icons.Filled.Close, tr(R.string.live_stop), c.dim, Modifier.clip(CircleShape).clickable(onClick = onStop).padding(10.dp).size(20.dp))
      }
    }
}


@Composable
private fun StationRow(c: LivePalette, st: Station, playing: Boolean, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Corner(14.dp)).background(c.surface)
            .border(1.dp, if (playing) c.red else c.line, Corner(14.dp))
            .clickable(onClick = onPlay).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationLogo(c, st)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(st.name, style = sans(14.sp, FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(st.language?.let { Languages.of(it)?.nativeName }, st.tags.take(2).joinToString(" · ").ifBlank { null }).joinToString(" · ")
            if (sub.isNotBlank()) Text(sub, style = sans(11.sp), color = c.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (playing) c.red else c.surfaceHi),
            contentAlignment = Alignment.Center,
        ) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = if (playing) c.onRed else c.text, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun SearchBox(c: LivePalette, value: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(PillShape).background(c.surface).border(1.dp, c.line, PillShape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = c.dim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(tr(R.string.live_search_hint), style = sans(14.sp), color = c.dim)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 14.sp),
                cursorBrush = SolidColor(c.red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The station's own icon (from the directory), its site's logo, or a lettered badge. */
@Composable
private fun StationLogo(c: LivePalette, st: Station) {
    val size = 34.dp
    when {
        st.favicon != null -> coil.compose.SubcomposeAsyncImage(
            model = st.favicon, contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape).background(c.surfaceHi),
            error = { Monogram(c, st.name, size) },
        )
        st.domain != null && st.id.startsWith("rb_").not() -> SourceLogo(st.domain, st.name, size = size)
        else -> Monogram(c, st.name, size)
    }
}

@Composable
private fun Monogram(c: LivePalette, name: String, size: Dp) {
    val letter = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
    Box(
        Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(c.red, c.signal))),
        contentAlignment = Alignment.Center,
    ) { Text(letter, style = sans(15.sp, FontWeight.Bold), color = Color.White) }
}

/**
 * A request to show what is on the air: the Live page goes to the top and switches to the
 * band the stream is on. Set by the now-playing pill, which exists for exactly this.
 */
object LiveFocus {
    var pending by androidx.compose.runtime.mutableStateOf(false)

    /**
     * Not just "scroll to it" but "go there": set from outside the app's own navigation —
     * coming back out of the Picture-in-Picture tile, where the reader expects to land on
     * what they were watching and not on whatever page the app happened to be left on.
     */
    var wanted by androidx.compose.runtime.mutableStateOf(false)
}

/** A band to open the Live page on (from a deep link), used once. */
object LiveBand {
    @Volatile var requested: String? = null
    fun take(): String? = requested.also { requested = null }
}
