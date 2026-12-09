// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import news.openwire.R
import news.openwire.domain.model.Article
import news.openwire.i18n.tr
import news.openwire.ui.theme.Glass
import news.openwire.ui.theme.PillShape
import java.util.Locale

/**
 * Reads one story aloud (the Audio page: tap a story to hear it). The publisher's text is read
 * with the briefing's voice and speed; it pauses where it is and picks up from the same
 * sentence. Word by word it reports where it is (the card's progress) and how loud the word
 * is likely to be (the card's waveform), from the speech engine's own word timings: nothing
 * listens to the microphone or the audio output.
 */
class StoryNarrator(
    context: Context,
    private val prefs: () -> news.openwire.domain.model.BriefingPrefs,
    private val extractor: news.openwire.data.remote.ArticleTextExtractor?,
    private val briefing: () -> BriefingPlayer,
    /** The edition's country, for finding a paywalled story at another outlet. */
    private val country: () -> String = { "US" },
    /** Anything else holding the air (a live stream) is closed before a story is read. */
    private val stopOthers: () -> Unit = {},
) {
    private val app = context.applicationContext
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

    /** The story loaded (playing or paused), or null. */
    var current by mutableStateOf<Article?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    /** The story's text is on its way, or the voice hasn't started yet. */
    var loading by mutableStateOf(false)
        private set
    /** How much of the story has been read, 0–1. */
    var progress by mutableFloatStateOf(0f)
        private set
    /** When the word being spoken started (elapsed ms), how strong it is (0–1) and how long it lasts. */
    var wordAt by mutableLongStateOf(0L)
        private set
    var wordLevel by mutableFloatStateOf(0f)
        private set
    var wordMs by mutableLongStateOf(300L)
        private set
    /** Whether the playing story's card is on screen (else the mini player shows). */
    var cardOnScreen by mutableStateOf(false)
        internal set

    val active: Boolean get() = current != null

    /** Called on the main thread when the story, play/pause state or progress changes (the media session). */
    var onChange: (() -> Unit)? = null
    private var lastReported = -1
    private fun changed() { onChange?.invoke() }

    /** The last tap's play / pause flash on the card: when (elapsed ms) and which. */
    var flashAt by mutableLongStateOf(0L)
        private set
    var flashPlay by mutableStateOf(true)
        private set
    private fun flash(play: Boolean) { flashPlay = play; flashAt = SystemClock.elapsedRealtime() }

    private var ready = false
    private var session = 0
    /** What is read: the speaker button's choice of text, or the Reader's (with the text it already shows). */
    private var mode = news.openwire.domain.audio.ArticleNarration.Mode.SPEAKER
    private var preloaded: news.openwire.data.remote.ArticleContent? = null
    /** Utterances as spoken (prepared for the ear), with their language and the silence after each. */
    private var chunks: List<String> = emptyList()
    private var chunkLang: List<String> = emptyList()
    private var chunkPause: List<Long> = emptyList()
    private var offsets: IntArray = IntArray(0)
    private var total = 1
    /** Where to pick up: the chunk and the character the last word started at. */
    private var chunkIndex = 0
    private var charInChunk = 0
    private var job: kotlinx.coroutines.Job? = null

    private val tts: TextToSpeech = TextToSpeech(app, { status -> ready = status == TextToSpeech.SUCCESS }, news.openwire.i18n.VoiceSetup.engine(app)).apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                scope.launch { if (u.session == session) { loading = false; changed() } }
            }
            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                val u = parse(utteranceId) ?: return
                scope.launch {
                    if (u.session != session) return@launch
                    val at = u.base + start
                    chunkIndex = u.chunk; charInChunk = at
                    progress = ((offsets.getOrElse(u.chunk) { 0 } + at).toFloat() / total).coerceIn(0f, 1f)
                    (progress * 100).toInt().let { pct -> if (pct != lastReported) { lastReported = pct; changed() } }
                    val word = chunks.getOrNull(u.chunk)?.let { c -> c.substring(at.coerceAtMost(c.length), (u.base + end).coerceAtMost(c.length)) }.orEmpty()
                    val letters = word.count { it.isLetterOrDigit() }
                    // Longer and stressed words carry more energy; short function words less.
                    wordLevel = (0.35f + 0.65f * (letters.coerceAtMost(10) / 10f)) * (if (word.any { it.isUpperCase() }) 1f else 0.9f)
                    wordMs = ((letters * 62 + 90) / prefs().speed.coerceIn(0.5f, 2.5f)).toLong()
                    wordAt = SystemClock.elapsedRealtime()
                }
            }
            override fun onDone(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                if (u.chunk == chunks.lastIndex) scope.launch { if (u.session == session) finish() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                if (u.chunk == chunks.lastIndex) scope.launch { if (u.session == session) finish() }
            }
        })
    }

    private data class U(val session: Int, val chunk: Int, val base: Int)
    private fun parse(id: String?): U? = id?.split(':')?.takeIf { it.size == 4 && it[0] == "n" }?.let {
        U(it[1].toIntOrNull() ?: return null, it[2].toIntOrNull() ?: return null, it[3].toIntOrNull() ?: return null)
    }

    /** Tap on a story: start it, or pause / resume it when it's the one loaded. */
    fun toggle(a: Article) {
        if (current?.id == a.id) { if (playing) pause() else resume() } else play(a)
        flash(playing)
    }

    /** The Reader's Listen card: reads [content] as the reader shows it (an excerpt is called one). */
    fun toggleReader(a: Article, content: news.openwire.data.remote.ArticleContent?) {
        if (current?.id == a.id && mode == news.openwire.domain.audio.ArticleNarration.Mode.READER) { if (playing) pause() else resume() }
        else play(a, content, news.openwire.domain.audio.ArticleNarration.Mode.READER)
    }

    fun play(a: Article, content: news.openwire.data.remote.ArticleContent? = null, mode: news.openwire.domain.audio.ArticleNarration.Mode = news.openwire.domain.audio.ArticleNarration.Mode.SPEAKER) {
        stop()
        this.mode = mode
        preloaded = content
        briefing().let { if (it.active) it.stop() }
        stopOthers()
        WaveLevel.hold(reading)
        current = a
        playing = true
        loading = true
        progress = 0f
        // Keeps reading with the screen off, with lock-screen and headset controls.
        StoryAudioService.start(app)
        changed()
        val s = session
        job = scope.launch {
            // The Reader's own text; else the publisher's, or behind a paywall (or too short to read), the same story from another outlet.
            val c = content ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val own = a.originalUrl?.let { url -> runCatching { extractor?.extract(url, a.title) }.getOrNull() }
                if (own != null && !own.partial && own.text.length >= 600) own
                else runCatching { extractor?.fromOtherOutlets(a.title, a.originalUrl, country()) }.getOrNull() ?: own
            }
            if (s != session) return@launch
            // Read in the article's language (its headline's script), with "From …" in that language too.
            val app = news.openwire.domain.engine.Languages.effective(null)
            // A shared link may arrive without a headline of its own: the page's is used.
            val title = a.title.takeIf { it.isNotBlank() && !it.startsWith("http") } ?: c?.title.orEmpty()
            val sample = listOf(title, c?.description.orEmpty(), c?.text?.take(400).orEmpty()).joinToString(" ")
            val lang = news.openwire.domain.engine.BriefingScript.storyLanguage(sample, app, app)
            val segments = news.openwire.domain.audio.ArticleNarration.build(
                title = title, source = a.source,
                via = c?.viaName?.takeIf { c.via == news.openwire.data.remote.TextSource.OTHER_OUTLETS },
                deck = c?.description ?: a.summary, body = c?.text, partial = c?.partial == true,
                lang = lang, mode = mode,
            )
            // Utterances as the briefing makes them (the engine caps an utterance's length).
            val max = TextToSpeech.getMaxSpeechInputLength() - 200
            val utterances = news.openwire.domain.audio.Utterances.of(segments, max)
            val texts = utterances.map { news.openwire.domain.audio.SpeechText.prepare(it.text, it.language) }
            val langs = utterances.map { it.language }
            val pauses = utterances.map { it.silenceMs }
            chunks = texts; chunkLang = langs; chunkPause = pauses
            offsets = IntArray(chunks.size).also { o -> var n = 0; chunks.forEachIndexed { i, c -> o[i] = n; n += c.length } }
            total = chunks.sumOf { it.length }.coerceAtLeast(1)
            kotlinx.coroutines.withTimeoutOrNull(6_000) { while (!ready) kotlinx.coroutines.delay(50) }
            if (s != session) return@launch
            speakFrom(0, 0)
        }
    }

    private fun speakFrom(chunk: Int, char: Int) {
        if (chunks.isEmpty()) return
        val s = session
        val p = prefs()
        val all = runCatching { tts.voices }.getOrNull().orEmpty()
        var voiceLang: String? = null
        for (i in chunk until chunks.size) {
            val lang = chunkLang.getOrElse(i) { "en" }
            if (lang != voiceLang) {
                BriefingVoices.resolve(all, p, lang)?.let { tts.voice = it } ?: run { tts.language = Locale(lang) }
                tts.setSpeechRate(news.openwire.domain.audio.Delivery.ARTICLE.engineRate(p.speed, lang))
                tts.setPitch(news.openwire.domain.audio.Delivery.ARTICLE.pitch)
                voiceLang = lang
            }
            val base = if (i == chunk) char.coerceIn(0, chunks[i].length) else 0
            android.util.Log.i("EditroveNarrator", "say $i [$lang +${chunkPause.getOrElse(i) { 0L }}ms] ${chunks[i].substring(base).take(140)}")
            tts.speak(chunks[i].substring(base), if (i == chunk) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "n:$s:$i:$base")
            // A breath between the headline, the credit and each paragraph (no id the progress reads).
            val gap = chunkPause.getOrElse(i) { 0L }
            if (gap > 0 && i < chunks.lastIndex) tts.playSilentUtterance(gap, TextToSpeech.QUEUE_ADD, "q:$s:$i")
        }
    }

    fun pause() {
        if (!playing) return
        playing = false
        session++
        runCatching { tts.stop() }
        changed()
    }

    fun resume() {
        if (playing || current == null) return
        if (chunks.isEmpty()) { current?.let { play(it, preloaded, mode) }; return }
        playing = true
        session++
        speakFrom(chunkIndex, charInChunk)
        StoryAudioService.start(app)
        changed()
    }

    /** What the waveform is drawn from while this story is being read. */
    private val reading = WaveLevel.Source { out ->
        if (playing) speechBands(out, wordAt, wordMs, wordLevel, loading) else out.fill(0f)
    }

    fun stop() {
        WaveLevel.release(reading)
        session++
        job?.cancel()
        runCatching { tts.stop() }
        current = null
        playing = false
        loading = false
        progress = 0f
        chunks = emptyList(); chunkLang = emptyList(); chunkPause = emptyList()
        preloaded = null
        chunkIndex = 0; charInChunk = 0
        changed()
    }

    private fun finish() {
        progress = 1f
        stop()
    }

    fun shutdown() { stop(); tts.shutdown() }

}

/** On the Audio page: the narrator, and opening a story (a tap plays it instead). */
class StoryAudio(val narrator: StoryNarrator, val open: (Article) -> Unit) {
    /**
     * Where the playing card's buttons are (window px), so its overlay leaves them clear.
     *
     * The buttons' own, unclipped rectangle. Their *visible* bounds would be the wrong thing to
     * keep: as the card scrolls past an edge those shrink towards nothing, and both the hole in
     * the overlay and the room left for the speaker disc are measured off this.
     */
    var buttonsRect by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
}

/**
 * Moves a card's top-left label (section kicker, category pill) clear of the speaker label
 * while that card's story is playing.
 */
fun Modifier.clearOfSpeaker(article: Article): Modifier = composed {
    val audio = LocalStoryAudio.current
    if (audio == null || audio.narrator.current?.id != article.id) return@composed this
    // As wide as the disc the card draws, which is as tall as the buttons' pill.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val w = audio.buttonsRect?.height?.let { with(density) { it.toDp() } } ?: 30.dp
    // Never below zero: a padding that goes negative is thrown out by the layout, and a measured
    // value has no floor of its own.
    this.padding(start = (w - 2.dp).coerceAtLeast(0.dp))
}

/** Inside the playing card's button pill: icons in white. */
val LocalPillTint = androidx.compose.runtime.compositionLocalOf<Color?> { null }

/**
 * A card's love / save / stop / open buttons. While its story plays they sit on a dark,
 * semi-transparent pill in front of the card's overlay (like the speaker label), so it's
 * clear they still work.
 */
@Composable
fun AudioButtonsRow(article: Article, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val audio = LocalStoryAudio.current
    val on = audio != null && audio.narrator.current?.id == article.id
    if (!on) { Row(verticalAlignment = Alignment.CenterVertically, content = content); return }
    DisposableEffect(article.id) { onDispose { audio?.buttonsRect = null } }
    androidx.compose.runtime.CompositionLocalProvider(LocalPillTint provides Color.White) {
        Row(
            Modifier.onGloballyPositioned {
                val at = it.positionInWindow()
                audio!!.buttonsRect = androidx.compose.ui.geometry.Rect(
                    at.x, at.y, at.x + it.size.width, at.y + it.size.height,
                )
            }
                .clip(PillShape).background(Color.Black.copy(alpha = 0.50f)).padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}

val LocalStoryAudio = staticCompositionLocalOf<StoryAudio?> { null }

/**
 * The playing story's card: tinted in the theme's accent, a deeper tint filling it from the
 * leading edge as the story is read, a waveform drawn across it that moves with the voice,
 * and a speaker label in its top corner. [outset] reaches past the card's padding (the
 * Newspaper boxes pad their cells), [shape] is the card's own shape.
 */
fun Modifier.storyAudio(article: Article, shape: Shape = RectangleShape, outset: Dp = 0.dp): Modifier = composed {
    val audio = LocalStoryAudio.current ?: return@composed this
    val n = audio.narrator
    val on = n.current?.id == article.id
    if (!on) return@composed this
    val g = Glass
    // The card is on screen while it's composed and inside the window.
    DisposableEffect(article.id) { onDispose { if (n.current?.id == article.id) n.cardOnScreen = false } }
    // One sample every 45 ms, newest at the trailing edge.
    val samples = remember { FloatArray(SAMPLES) }
    val clock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(article.id) {
        var last = 0L
        while (true) {
            withFrameMillis { t ->
                clock.longValue = t
                if (t - last >= 45) {
                    last = t
                    System.arraycopy(samples, 1, samples, 0, SAMPLES - 1)
                    samples[SAMPLES - 1] = if (n.playing) envelope(n) else samples[SAMPLES - 2] * 0.82f
                }
            }
        }
    }
    val speaker = rememberVectorPainter(Icons.AutoMirrored.Filled.VolumeUp)
    val playIcon = rememberVectorPainter(Icons.Filled.PlayArrow)
    val pauseIcon = rememberVectorPainter(Icons.Filled.Pause)
    val square = g.paper
    val cardAt = remember { mutableStateOf(Offset.Zero) }
    this
        .onGloballyPositioned { c -> n.cardOnScreen = c.boundsInWindow().height > 48f; cardAt.value = c.positionInWindow() }
        .drawWithContent {
            drawContent()
            clock.longValue // redraw every frame
            val o = outset.toPx()
            val box = Size(size.width + 2 * o, size.height + 2 * o)
            translate(-o, -o) {
                val outline = shape.createOutline(box, layoutDirection, this)
                val path = Path().apply {
                    when (outline) {
                        is Outline.Rectangle -> addRect(outline.rect)
                        is Outline.Rounded -> addRoundRect(outline.roundRect)
                        is Outline.Generic -> addPath(outline.path)
                    }
                }
                // The card's buttons sit on their own dark pill, clear of the tint and the waveform.
                // The gap left for them is the pill's own shape, not its bounding box: a square
                // hole would show its corners around the pill and read as a box under it.
                val hole = audio.buttonsRect?.translate(-cardAt.value.x + o, -cardAt.value.y + o)
                // No buttons on screen: a zero-size hole, which takes nothing away.
                val holePath = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            hole?.left ?: 0f, hole?.top ?: 0f, hole?.right ?: 0f, hole?.bottom ?: 0f,
                            CornerRadius((hole?.height ?: 0f) / 2f, (hole?.height ?: 0f) / 2f),
                        ),
                    )
                }
                clipPath(path) {
                  clipPath(holePath, clipOp = androidx.compose.ui.graphics.ClipOp.Difference) {
                    // The tint, then the read part a good shade deeper (from the leading edge).
                    drawRect(g.accent.copy(alpha = 0.24f), size = box)
                    val p = n.progress
                    val w = box.width * p
                    if (w > 0f) {
                        if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) drawRect(g.accent.copy(alpha = 0.26f), topLeft = Offset(box.width - w, 0f), size = Size(w, box.height))
                        else drawRect(g.accent.copy(alpha = 0.26f), size = Size(w, box.height))
                    }
                    // The waveform: a smooth, mirrored ribbon across the card that swells with each
                    // word, the newest sound at the trailing edge; a softer, wider echo behind it.
                    val mid = box.height / 2
                    val maxH = box.height * 0.34f
                    val pts = 48
                    val ys = FloatArray(pts + 1) { i ->
                        // Each point averages a few samples, so the line flows instead of stepping.
                        val at = SAMPLES - 1 - ((pts - i) * (SAMPLES - 1) / pts)
                        var sum = 0f; var k = 0
                        for (j in (at - 2).coerceAtLeast(0)..(at + 2).coerceAtMost(SAMPLES - 1)) { sum += samples[j]; k++ }
                        // Tapered at both ends so the ribbon fades in and out of the card's edges.
                        val edge = kotlin.math.sin(Math.PI * i / pts).toFloat()
                        (0.012f + sum / k) * edge
                    }
                    fun ribbon(scale: Float): Path = Path().apply {
                        val dx = box.width / pts
                        moveTo(0f, mid)
                        for (i in 0..pts) {
                            val x = i * dx; val y = mid - ys[i] * maxH * scale
                            if (i == 0) lineTo(x, y) else {
                                val px = (i - 1) * dx; val py = mid - ys[i - 1] * maxH * scale
                                cubicTo(px + dx / 2, py, x - dx / 2, y, x, y)
                            }
                        }
                        for (i in pts downTo 0) {
                            val x = i * dx; val y = mid + ys[i] * maxH * scale
                            if (i == pts) lineTo(x, y) else {
                                val px = (i + 1) * dx; val py = mid + ys[i + 1] * maxH * scale
                                cubicTo(px - dx / 2, py, x + dx / 2, y, x, y)
                            }
                        }
                        close()
                    }
                    drawPath(ribbon(1.45f), g.accent.copy(alpha = 0.14f))
                    drawPath(ribbon(1f), g.accent.copy(alpha = 0.30f))
                    drawPath(ribbon(1f), g.accent.copy(alpha = 0.55f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
                    // In the middle: a spinner while the story loads; a play or pause sign flashed once on a tap.
                    val c = Offset(box.width / 2, box.height / 2)
                    val r = 34.dp.toPx()
                    val since = SystemClock.elapsedRealtime() - n.flashAt
                    // The tap's sign first; then, if the story is still on its way, the spinner.
                    // Square containers (softly rounded in Editrove, sharp in Newspaper).
                    val corner = if (square) CornerRadius.Zero else CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    fun plate(half: Float, alpha: Float) = drawRoundRect(Color.Black.copy(alpha = alpha), topLeft = Offset(c.x - half, c.y - half), size = Size(2 * half, 2 * half), cornerRadius = corner)
                    if (n.loading && since !in 0..FLASH_MS) {
                        plate(r, 0.45f)
                        val t = clock.longValue
                        // A springy spinner: the arc turns and its length breathes in and out.
                        val turn = (t % 900L) / 900f * 360f
                        val breathe = 0.5f + 0.5f * kotlin.math.sin(t / 260.0).toFloat()
                        val sweep = 50f + 200f * breathe
                        val ring = r * 0.55f
                        drawArc(
                            Color.White.copy(alpha = 0.75f), startAngle = turn + (1 - breathe) * 120f, sweepAngle = sweep, useCenter = false,
                            topLeft = Offset(c.x - ring, c.y - ring), size = Size(2 * ring, 2 * ring),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        )
                    }
                    if (since in 0..FLASH_MS) {
                        val f = since / FLASH_MS.toFloat()
                        val fade = if (f < 0.25f) f / 0.25f else 1f - (f - 0.25f) / 0.75f
                        val grow = 0.85f + 0.3f * f
                        plate(r * grow, 0.45f * fade)
                        val icon = 38.dp.toPx() * grow
                        translate(c.x - icon / 2, c.y - icon / 2) {
                            with(if (n.flashPlay) playIcon else pauseIcon) { draw(Size(icon, icon), alpha = 0.8f * fade, colorFilter = ColorFilter.tint(Color.White)) }
                        }
                    }
                    // The speaker label, opposite the card's buttons: the same height and on the
                    // same line as their pill, so the two read as one row. A disc in Editrove; the
                    // Newspaper theme squares it off, as it does every other corner.
                    val pad = 6.dp.toPx()
                    val d = (hole?.height ?: 30.dp.toPx()).coerceAtMost(34.dp.toPx())
                    // Cards that carry their buttons along the top (the hero): the disc sits on
                    // that line. Cards that carry them along the foot keep it in the top corner,
                    // where it belongs — down there it would land on the story's timestamp.
                    val onTop = hole != null && hole.center.y < box.height * 0.4f
                    val cy = if (onTop) hole!!.center.y else pad + d / 2
                    val cx = pad + d / 2
                    if (square) drawRect(Color.Black.copy(alpha = 0.50f), topLeft = Offset(cx - d / 2, cy - d / 2), size = Size(d, d))
                    else drawCircle(Color.Black.copy(alpha = 0.50f), radius = d / 2, center = Offset(cx, cy))
                    val icon = d * 0.46f
                    translate(cx - icon / 2, cy - icon / 2) {
                        with(speaker) { draw(Size(icon, icon), colorFilter = ColorFilter.tint(Color.White)) }
                    }
                  }
                }
            }
        }
}

/** How loud the voice is now: the current word's swell (with a syllable flutter), quiet between words. */
private fun envelope(n: StoryNarrator): Float {
    if (n.loading) return 0.015f
    val t = SystemClock.elapsedRealtime() - n.wordAt
    val d = n.wordMs.coerceAtLeast(120)
    if (t < 0 || t > d) return 0.01f + 0.02f * Math.random().toFloat()
    val x = t.toFloat() / d
    val swell = kotlin.math.sin(Math.PI * x).toFloat().let { kotlin.math.sqrt(it) }
    val flutter = 0.72f + 0.28f * kotlin.math.abs(kotlin.math.sin(t / 55.0)).toFloat()
    return (n.wordLevel * swell * flutter * (0.85f + 0.3f * Math.random().toFloat())).coerceIn(0f, 1f)
}

private const val SAMPLES = 160
private const val FLASH_MS = 700L

/** Stop and Open, after the save button on an Audio-page card (nothing elsewhere). */
@Composable
fun AudioCardButtons(article: Article, tint: Color = Glass.textPrimary.copy(alpha = 0.7f), background: Color = Color.Transparent, border: Color = Color.Transparent, padding: Dp = 6.dp, iconSize: Dp = 16.dp, gap: Dp = 0.dp) {
    val audio = LocalStoryAudio.current ?: return
    val on = audio.narrator.current?.id == article.id
    // Stop belongs to a story that is actually being read: nothing to stop otherwise.
    if (on) {
        if (gap > 0.dp) Spacer(Modifier.width(gap))
        CardIcon(Icons.Filled.Stop, tr(R.string.audio_stop), Glass.accent, background, border, padding, iconSize) { audio.narrator.stop() }
    }
    if (gap > 0.dp) Spacer(Modifier.width(gap))
    CardIcon(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.audio_open), tint, background, border, padding, iconSize) { audio.open(article) }
}

@Composable
private fun CardIcon(icon: ImageVector, label: String, tint0: Color, background0: Color, border0: Color, padding: Dp, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    val pill = LocalPillTint.current
    val tint = pill ?: tint0
    val background = if (pill != null) Color.Transparent else background0
    val border = if (pill != null) Color.Transparent else border0
    Box(
        Modifier.clip(PillShape).background(background).border(1.dp, border, PillShape).clickable(enabled = enabled, onClick = onClick).padding(padding),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(size)) }
}

/** The app-wide story narrator. */
@Composable
fun rememberStoryNarrator(): StoryNarrator {
    val context = LocalContext.current
    return remember { (context.applicationContext as news.openwire.OpenWireApp).container.storyNarrator }
}

/** While a story plays and its card is off screen: the story, play/pause, its progress, stop. */
@Composable
fun StoryMiniPlayer(n: StoryNarrator, modifier: Modifier = Modifier, bottom: Dp = 16.dp, haze: dev.chrisbanes.haze.HazeState? = null) {
    val a = n.current
    AnimatedVisibility(
        a != null && !n.cardOnScreen,
        enter = slideInVertically(springTween(420)) { it / 2 } + fadeIn(springTween(300)),
        exit = slideOutVertically(springTween(320)) { it / 2 } + fadeOut(),
        modifier = modifier,
    ) {
        val g = Glass
        val story = a ?: n.current ?: return@AnimatedVisibility
        Column(
            Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = bottom).widthIn(max = 420.dp).fillMaxWidth()
                // Frosted like the briefing's player: the page behind blurs instead of showing through.
                .then(
                    if (haze != null) Modifier.glassSurface(PillShape, fill = Color.Transparent, elevation = 18.dp).frostedGlass(haze)
                    else Modifier.glassSurface(PillShape, fill = g.deviceBg.copy(alpha = 0.96f), elevation = 18.dp),
                ).goldRim().clip(PillShape),
        ) {
          WaveBacked(n.playing, Modifier.fillMaxWidth()) {
            Column {
            Row(Modifier.padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.glowShadow(g.accent, 10.dp).size(40.dp).clip(CircleShape).background(g.accent).clickable { n.toggle(story) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (n.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        tr(if (n.playing) R.string.cd_pause_briefing else R.string.briefing_play), tint = g.onAccent, modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr(R.string.audio_now_reading).uppercase() + "  ·  " + (story.source ?: story.domain).orEmpty().uppercase(),
                        style = mono(9.sp, FontWeight.SemiBold, 0.14.em), color = g.accentSoft, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(story.title, style = sans(13.sp, FontWeight.SemiBold), color = g.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                // Close: stops the story and puts the player away.
                CardIcon(Icons.Filled.Close, tr(R.string.cd_close_player), g.textSecondary, Color.Transparent, Color.Transparent, 7.dp, 18.dp) { n.stop() }
            }
            // How far through the story.
            Box(Modifier.padding(horizontal = 22.dp).padding(bottom = 6.dp).fillMaxWidth().height(2.dp).background(g.hairline)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(n.progress).background(g.accent))
            }
            }
          }
        }
    }
}
