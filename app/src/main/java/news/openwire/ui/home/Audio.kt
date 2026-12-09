// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import news.openwire.i18n.tr
import news.openwire.R
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import news.openwire.ui.theme.PillShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import news.openwire.ui.theme.Glass

/**
 * The Audio tab's briefing engine. It lives above the feed (not in a list item), so
 * scrolling never tears it down.
 *
 * Sound design: the opening cue starts at full volume and the anchor comes in a few
 * seconds later; from then on the cue sits under the voice (never louder than the
 * narrator) and fades out over the first half-minute. Between stories the transition
 * sting hits, then ducks as the next hand-off begins. Story text for Summaries and
 * Full articles is fetched one or two stories ahead.
 */
class BriefingPlayer(
    context: Context,
    private val prefs: () -> news.openwire.domain.model.BriefingPrefs,
    private val extractor: news.openwire.data.remote.ArticleTextExtractor?,
    private val normalizeDomain: (String) -> String = { it },
    /** Where each story sits in the edition (local / national / international, and its section), by URL. */
    private val storyContext: suspend (List<news.openwire.domain.model.Article>) -> Map<String, Pair<news.openwire.domain.engine.BriefingScript.Scope?, news.openwire.domain.engine.BriefingScript.Category?>> = { emptyMap() },
    /** The edition's country, for finding a story at other outlets. */
    private val country: () -> String = { "US" },
    /**
     * Closes whatever else is on the air. One thing holds it at a time: a live stream, a
     * briefing and a story read aloud each shut the others, and their pills never appear
     * together. The stream already stops a briefing and a story, and a story already stops the
     * stream; this is the fourth side of that, which was missing.
     */
    private val stopOthers: () -> Unit = {},
) {
    private val app = context.applicationContext
    var title by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    /** Preparing: the voice is starting up, or the next story's text is still on its way. */
    var loading by mutableStateOf(false)
        private set
    /** e.g. "Story 3 of 8". */
    var progress by mutableStateOf("")
        private set

    /** The word on the air: what the waveform is drawn from while the briefing reads. */
    private var wordAt = 0L
    private var wordMs = 300L
    private var wordLevel = 0f
    private val reading = WaveLevel.Source { out ->
        if (playing) speechBands(out, wordAt, wordMs, wordLevel, loading) else out.fill(0f)
    }

    /** A briefing is loaded (playing or paused). */
    val active: Boolean get() = title != null

    /** Story being read (-1 = the open, == count = the sign-off). */
    var storyIndex by androidx.compose.runtime.mutableIntStateOf(-1)
        private set
    /** Headline of the story being read, for the lock screen. */
    var storyTitle by mutableStateOf<String?>(null)
        private set
    val storyCount: Int get() = stories.size

    /** Called on the main thread whenever playback state, position or story changes (media session). */
    var onChange: (() -> Unit)? = null
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()
    /** Extra observers (home-screen widgets); called on the main thread like [onChange]. */
    fun addListener(l: () -> Unit) { listeners += l }
    private fun notifyChange() { onChange?.invoke(); listeners.forEach { it() } }

    /** Topic the loaded briefing is for (e.g. "Top Stories"). */
    val topicLabel: String get() = topic
    /** The stories in the loaded briefing, in order. */
    val chapters: List<news.openwire.domain.model.Article> get() = stories

    private sealed interface Seg {
        data class Speech(val segments: List<news.openwire.domain.audio.SpeechSegment>) : Seg
        data object Sting : Seg
        data class Story(val index: Int) : Seg
    }

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    private var segs = mutableListOf<Seg>()
    /** Story index for each segment (open = -1, sign-off = stories.size), kept 1:1 with [segs]. */
    private var segStory = mutableListOf<Int>()
    private var storyStartedAt = 0L
    private var pos = 0
    private var session = 0
    private var stories: MutableList<news.openwire.domain.model.Article> = mutableListOf()
    /** Stories held back to stand in for one that can't be read (or turns out to be a sales piece). */
    private var reserve: MutableList<news.openwire.domain.engine.BriefingPlan.Item> = mutableListOf()
    private var topic = ""
    private var detail = news.openwire.domain.model.BriefingDetail.HEADLINES
    private val content = HashMap<Int, kotlinx.coroutines.Deferred<news.openwire.data.remote.ArticleContent?>>()
    /** Reads stories one after another, ahead of the narrator (one fetch at a time). */
    private var pipeline: kotlinx.coroutines.Job? = null
    private var plan: MutableList<news.openwire.domain.engine.BriefingPlan.Item> = mutableListOf()
    private var breakingFlags: MutableList<Boolean> = mutableListOf()
    private var developingFlags: MutableList<Boolean> = mutableListOf()
    private var meta: Map<String, Pair<news.openwire.domain.engine.BriefingScript.Scope?, news.openwire.domain.engine.BriefingScript.Category?>> = emptyMap()
    private var metaJob: kotlinx.coroutines.Job? = null
    private var presenter = news.openwire.domain.model.Presenter.ANCHOR
    /** The briefing's identity as a number: picks among equivalent phrasings, the same every time for the same stories. */
    private var variant = 0
    /** The topic as the presenter says it (null: none named). */
    private var spokenTopic: String? = null
    /** Editrove's own language, for stories in another script than the briefing's. */
    private var appLang = "en"
    /** Lead-ins into each story, decided together once the stories' sections are known. */
    private var transitions: List<news.openwire.domain.engine.BriefingScript.Transition?>? = null
    /** The words written so far (opening, stories as they're written, sign-off), stored so a replay reads the same. */
    private var script: news.openwire.domain.audio.AudioBriefingScript? = null
    private val scripts = news.openwire.data.local.BriefingScriptStore(context)
    private var outro: android.media.MediaPlayer? = null
    private var outroJob: kotlinx.coroutines.Job? = null
    private var outroLevel = 0f
    private var cue: android.media.MediaPlayer? = null
    private var sting: android.media.MediaPlayer? = null
    private var cueJob: kotlinx.coroutines.Job? = null
    private var stingJob: kotlinx.coroutines.Job? = null
    private var stepJob: kotlinx.coroutines.Job? = null
    private var narrationStarted = false

    /** One utterance: display text, the language it's read in, the silence after it (ms). */
    private data class Line(val text: String, val lang: String, val pauseMs: Long)

    // Position inside the segment being spoken: its lines, the line being read and when it began.
    private var lines: List<Line> = emptyList()
    private var lineIndex = 0
    private var lineStartedAt = 0L
    /** Line to resume from after a pause or seek. */
    private var resumeLine = 0

    private val audio = app.getSystemService(android.media.AudioManager::class.java)
    private val focus = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(MEDIA)
        .setOnAudioFocusChangeListener { change -> if (change == android.media.AudioManager.AUDIOFOCUS_LOSS || change == android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) scope.launch { pause() } }
        .build()

    /** The language the current briefing is read in. */
    private var lang: String = "en"

    // Google's engine when installed: it holds the default narrator and downloadable voices
    // in every language (the phone's default may be another maker's engine).
    /** The engine in use (Google's, Editrove's own voice, or the phone's default); swapped when the language needs another. */
    private var engineName: String? = news.openwire.i18n.VoiceSetup.engine(app)
    private var tts: TextToSpeech = makeTts(engineName)

    /** Picks the engine for [language] before speaking (a Huawei tablet reads Arabic with Editrove's own voice). */
    private fun useEngineFor(language: String) {
        val want = news.openwire.i18n.VoiceSetup.engine(app, language)
        if (want == engineName) return
        runCatching { tts.stop(); tts.shutdown() }
        ready = false
        engineName = want
        tts = makeTts(want)
    }

    private fun makeTts(engine: String?): TextToSpeech = TextToSpeech(app, { status -> ready = status == TextToSpeech.SUCCESS }, engine).apply {
        setAudioAttributes(SPEECH)
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                scope.launch {
                    if (u.session != session) return@launch
                    onSpeechStarted()
                    if (u.pos == pos && !u.silence) { lineIndex = u.line; lineStartedAt = android.os.SystemClock.elapsedRealtime(); notifyChange() }
                }
            }
            // The word being spoken, for the waveform: its length stands for its weight.
            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                val u = parse(utteranceId) ?: return
                if (u.session != session) return
                val letters = (end - start).coerceIn(1, 12)
                wordLevel = 0.35f + 0.65f * (letters / 12f)
                wordMs = ((letters * 62 + 90) / prefs().speed.coerceIn(0.5f, 2.5f)).toLong()
                wordAt = android.os.SystemClock.elapsedRealtime()
            }
            override fun onDone(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                if (u.last) scope.launch { if (u.session == session && u.pos == pos) advance() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                scope.launch { if (u.session == session && u.pos == pos) advance() }
            }
        })
    }

    private data class Utterance(val session: Int, val pos: Int, val line: Int, val silence: Boolean, val last: Boolean)

    /** utteranceId = "b:session:segment:line:kind" (kind: s = speech, p = pause, e = final pause). */
    private fun parse(id: String?): Utterance? = id?.split(':')?.takeIf { it.size == 5 && it[0] == "b" }?.let {
        Utterance(it[1].toIntOrNull() ?: return null, it[2].toIntOrNull() ?: return null, it[3].toIntOrNull() ?: return null, it[4] != "s", it[4] == "e")
    }

    /**
     * Starts a briefing for [topicLabel] from the given (already ordered) stories. [topicId] lets
     * the presenter name a built-in topic in the briefing's own language.
     */
    fun play(topicLabel: String, articles: List<news.openwire.domain.model.Article>, topicId: String? = null) {
        stopOthers()
        WaveLevel.hold(reading)
        stopAudio()
        val p = prefs()
        topic = topicLabel
        detail = p.detail
        // Every story in a briefing is a different story: other outlets' takes are named, not read
        // again; stories on one subject sit together; a story labelled breaking leads.
        val nowMs = System.currentTimeMillis()
        // Deals, shopping guides and sponsored pieces are never read.
        val news0 = articles.filterNot { news.openwire.domain.engine.Promotional.isPromotionalTitle(it.title) }
        val all = news.openwire.domain.engine.BriefingPlan.arrange(news0, p.count, normalizeDomain, breaking = { news.openwire.domain.engine.BriefingPlan.isBreaking(it, nowMs) }, reserve = RESERVE)
        plan = all.take(p.count).toMutableList()
        reserve = all.drop(p.count).toMutableList()
        stories = plan.map { it.article }.toMutableList()
        breakingFlags = stories.map { news.openwire.domain.engine.BriefingPlan.isBreaking(it, nowMs) }.toMutableList()
        developingFlags = stories.map { news.openwire.domain.engine.BriefingPlan.isDeveloping(it) }.toMutableList()
        presenter = p.presenter
        meta = emptyMap()
        transitions = null
        metaJob?.cancel()
        metaJob = scope.launch { meta = runCatching { storyContext(stories) }.getOrDefault(emptyMap()) }
        // The briefing's language: the one chosen in Settings; otherwise Editrove's own, unless most
        // stories are in Arabic script (an Arabic national tab while the app is in English).
        appLang = news.openwire.domain.engine.Languages.effective(null)
        lang = p.language?.takeIf { news.openwire.domain.engine.Languages.of(it) != null } ?: appLang.let { app ->
            if (app != "ar" && stories.count { RX_ARABIC.containsMatchIn(it.title) } * 2 > stories.size) "ar" else app
        }
        useEngineFor(lang)
        title = tr(R.string.briefing_title, topicLabel)
        spokenTopic = news.openwire.domain.engine.BriefingScript.spokenTopic(topicId, topicLabel, lang)
        content.clear()
        // The script: the one already written for these very stories (a replay), or a new one.
        val ids = stories.map { it.id }
        val id = news.openwire.domain.audio.AudioBriefingScript.idFor(ids, lang, presenter, detail)
        variant = id.hashCode()
        val now = java.time.LocalDateTime.now()
        script = scripts.load(nowMs)?.takeIf { it.matches(lang, presenter, detail, ids) && it.stories.size == stories.size }
            ?.also { android.util.Log.i("EditroveBriefing", "replaying script ${it.id}") }
            ?: news.openwire.domain.audio.AudioBriefingScript(
                id = id, createdAt = nowMs, language = lang, presenter = presenter, detail = detail, topic = spokenTopic.orEmpty(),
                voice = p.voiceFor(lang), storyIds = ids,
                opening = news.openwire.domain.engine.BriefingScript.opening(spokenTopic, stories.size, detail, now, lang, presenter, variant),
                stories = List(stories.size) { null },
                signOff = news.openwire.domain.engine.BriefingScript.signOff(spokenTopic, lang, presenter, now, breakingFlags.count { it }, stories.size),
            ).also { s -> scope.launch(kotlinx.coroutines.Dispatchers.IO) { scripts.save(s) } }
        val sc = script!!
        val built = mutableListOf<Pair<Seg, Int>>()
        built += Seg.Speech(sc.opening) to -1
        stories.indices.forEach { i ->
            if (i > 0 && p.stings) built += Seg.Sting to i
            built += (sc.stories.getOrNull(i)?.let { Seg.Speech(it) } ?: Seg.Story(i)) to i
        }
        built += Seg.Speech(sc.signOff) to stories.size
        segs = built.map { it.first }.toMutableList()
        segStory = built.map { it.second }.toMutableList()
        pos = 0
        narrationStarted = false
        startPipeline()
        loading = true
        audio?.requestAudioFocus(focus)
        playing = true
        session++
        markStory(0)
        BriefingService.start(app)
        val cueRes = CUES.getOrNull(p.openingCue - 1)
        if (cueRes != null) {
            cue = android.media.MediaPlayer.create(app, cueRes)?.apply { setVolume(1f, 1f); start() }
            val s = session
            stepJob = scope.launch { kotlinx.coroutines.delay(CUE_LEAD_MS); if (s == session) run() }
        } else run()
    }

    /**
     * Speaks one line outside a briefing (the presenter sample in setup), with the briefing's own
     * engine, voice and speed. Does nothing while a briefing is loaded.
     */
    fun sayLine(text: String, language: String = news.openwire.domain.engine.Languages.effective(null)) {
        if (active || text.isBlank()) return
        lang = language
        useEngineFor(language)
        scope.launch {
            awaitReady()
            if (active) return@launch
            val p = prefs()
            val d = news.openwire.domain.audio.Delivery.of(p.presenter)
            tts.setSpeechRate(d.engineRate(p.speed, lang))
            tts.setPitch(d.pitch)
            applyVoice(lang)
            tts.speak(news.openwire.domain.audio.SpeechText.prepare(text, lang), TextToSpeech.QUEUE_FLUSH, null, "line")
        }
    }

    /** Stops a line started with [sayLine]. */
    fun stopLine() { if (!active) runCatching { tts.stop() } }

    /** Waits (up to [ms]) for the text-to-speech engine after a cold start. */
    suspend fun awaitReady(ms: Long = 6_000) {
        kotlinx.coroutines.withTimeoutOrNull(ms) { androidx.compose.runtime.snapshotFlow { ready }.first { it } }
    }

    fun toggle() = if (playing) pause() else resume()

    fun pause() {
        if (!playing) return
        resumeLine = if (segs.getOrNull(pos) is Seg.Speech) lineIndex else 0
        session++
        tts.stop()
        stepJob?.cancel()
        stingJob?.cancel(); sting?.release(); sting = null
        // The opening cue belongs to the open; it doesn't come back on resume.
        cueJob?.cancel(); cue?.release(); cue = null
        outroJob?.cancel(); runCatching { outro?.pause() }
        playing = false
        notifyChange()
    }

    fun resume() {
        if (segs.isEmpty() || playing) return
        // Picking a paused briefing back up takes the air too, so it closes the others.
        stopOthers()
        audio?.requestAudioFocus(focus)
        playing = true
        session++
        // A sting is only a bridge — resume with the story it introduces.
        if (segs.getOrNull(pos) == Seg.Sting) pos++
        BriefingService.start(app)
        notifyChange()
        outro?.let { mp ->
            runCatching { mp.start() }
            // Paused during the play-out: carry on to the end of the music.
            if (pos >= segs.size) { playOutOutro(); return }
            outroJob = scope.launch { rampCurve(mp, outroLevel, OUTRO_UNDER_VOICE, 600, easeIn = false) }
        }
        run()
    }

    /** Jump to the next story (through its transition sting). Past the last story: the sign-off. */
    fun skipNext() {
        if (segs.isEmpty()) return
        val next = segStory.indexOfFirst { it > storyIndex.coerceAtLeast(-1) }
        if (next < 0) { finish(); return }
        jumpTo(next)
    }

    /**
     * Restart the current story — or, within its first few seconds (or during the
     * open), go back to the previous one. Lands on the story itself, not its sting.
     */
    fun skipPrevious() {
        if (segs.isEmpty()) return
        val restart = storyIndex > 0 && android.os.SystemClock.elapsedRealtime() - storyStartedAt > RESTART_WINDOW_MS
        val target = if (restart || storyIndex <= 0) storyIndex.coerceAtLeast(-1) else storyIndex - 1
        val i = segs.indices.firstOrNull { segStory[it] == target && segs[it] != Seg.Sting } ?: 0
        jumpTo(i)
    }

    private fun jumpTo(i: Int, line: Int = 0) {
        if (segStory.getOrNull(i) != stories.size) { outroJob?.cancel(); outro?.release(); outro = null }
        resumeLine = line
        lineIndex = line
        session++
        tts.stop()
        stepJob?.cancel()
        stingJob?.cancel(); sting?.release(); sting = null
        pos = i
        markStory(i)
        if (playing) run() else notifyChange()
    }

    private fun markStory(i: Int) {
        val k = segStory.getOrNull(i) ?: return
        if (k != storyIndex) storyStartedAt = android.os.SystemClock.elapsedRealtime()
        storyIndex = k
        storyTitle = stories.getOrNull(k)?.title
        progress = when {
            k < 0 -> tr(R.string.briefing_opening)
            k >= stories.size -> tr(R.string.briefing_signoff)
            else -> tr(R.string.briefing_story_of, k + 1, stories.size)
        }
        notifyChange()
    }

    /** Stops and unloads (closes the floating player). */
    fun stop() {
        WaveLevel.release(reading)
        stopAudio()
        title = null
        segs.clear(); segStory.clear()
        progress = ""
        storyTitle = null
        storyIndex = -1
        notifyChange()
    }

    private fun stopAudio() {
        loading = false
        session++
        tts.stop()
        stepJob?.cancel(); cueJob?.cancel(); stingJob?.cancel()
        cue?.release(); cue = null
        sting?.release(); sting = null
        outroJob?.cancel(); outro?.release(); outro = null
        pipeline?.cancel(); metaJob?.cancel()
        content.values.forEach { it.cancel() }
        content.clear()
        audio?.abandonAudioFocusRequest(focus)
        playing = false
    }

    /**
     * The story text for [i]: the publisher's page; for Summaries and Full articles, when that
     * has no usable body (a paywall teaser, a page that won't load), the same story from
     * another outlet, credited by name. Started on demand (a jump ahead) or by [pipeline].
     */
    private fun fetch(i: Int): kotlinx.coroutines.Deferred<news.openwire.data.remote.ArticleContent?>? {
        if (extractor == null || i !in stories.indices) return null
        return content.getOrPut(i) {
            val a = stories[i]
            val wantBody = detail != news.openwire.domain.model.BriefingDetail.HEADLINES
            scope.async(kotlinx.coroutines.Dispatchers.IO) {
                val url = a.originalUrl
                val c = url?.let { runCatching { extractor.extract(it, a.title) }.getOrNull() }
                val usable = c != null && !c.partial && c.text.length >= 600
                if (!wantBody || usable) return@async c
                val other = runCatching { extractor.fromOtherOutlets(a.title, url, country()) }.getOrNull()
                android.util.Log.i("EditroveBriefing", "story ${i + 1}: ${if (other != null) "from ${other.viaName}" else "no other outlet"} (publisher ${c?.text?.length ?: 0}ch partial=${c?.partial})")
                other ?: c
            }
        }
    }

    /** While the narrator reads one story, the next ones are fetched — one at a time, in order. */
    private fun startPipeline() {
        pipeline?.cancel()
        val s = stories
        pipeline = scope.launch {
            for (i in s.indices) {
                if (s !== stories) return@launch
                if (script?.stories?.getOrNull(i) != null) continue
                runCatching { fetch(i)?.await() }
            }
        }
    }

    private fun advance() {
        resumeLine = 0; lineIndex = 0
        pos++
        markStory(pos)
        run()
    }

    private fun run() {
        if (!playing) return
        val seg = segs.getOrNull(pos) ?: run { playOutOutro(); return }
        val s = session
        when (seg) {
            is Seg.Speech -> {
                // The sign-off: the outro music fades in beneath it.
                if (pos == segs.lastIndex && segStory.getOrNull(pos) == stories.size) startOutroBed()
                val from = resumeLine; resumeLine = 0; speak(seg, s, from)
            }
            Seg.Sting -> playSting(s)
            is Seg.Story -> {
                stepJob = scope.launch {
                    val pending = fetch(seg.index)
                    if (pending?.isCompleted == false) loading = true
                    var c = pending?.let { kotlinx.coroutines.withTimeoutOrNull(STORY_WAIT_MS) { it.await() } }
                    if (s != session) return@launch
                    // Summaries and Full articles need the story itself: one that can't be read here
                    // or at another outlet (or turns out to be a sales pitch) gives way to the next.
                    if (detail != news.openwire.domain.model.BriefingDetail.HEADLINES) {
                        while (!readable(c) && reserve.isNotEmpty()) {
                            android.util.Log.i("EditroveBriefing", "story ${seg.index + 1} unreadable (${stories[seg.index].title.take(50)}): replaced")
                            replaceStory(seg.index, reserve.removeAt(0))
                            loading = true
                            c = fetch(seg.index)?.let { kotlinx.coroutines.withTimeoutOrNull(STORY_WAIT_MS) { it.await() } }
                            if (s != session) return@launch
                        }
                        if (!readable(c)) {
                            android.util.Log.i("EditroveBriefing", "story ${seg.index + 1} skipped: nothing readable")
                            advance(); return@launch
                        }
                    }
                    val other = c?.via == news.openwire.data.remote.TextSource.OTHER_OUTLETS
                    val story = scriptStory(seg.index, c).copy(
                        // Read from another outlet: credit that outlet ("As reported by …"), and read its text, not the original's deck.
                        via = if (other) c?.viaName else null,
                        body = c?.text,
                        partial = c?.partial == true,
                        subtitle = if (other) null else c?.description,
                        // The Summary box's own key points when it has them (the summariser runs once per article).
                        keyPoints = if (detail == news.openwire.domain.model.BriefingDetail.SUMMARIES) c?.combinedPoints.orEmpty() else emptyList(),
                    )
                    val lead = leadInto(seg.index)
                    val written = news.openwire.domain.engine.BriefingScript.story(
                        seg.index, stories.size, story, detail, lang, presenter, lead,
                        previousSource = if (seg.index > 0) stories[seg.index - 1].source else null,
                    )
                    if (s != session) return@launch
                    segs[pos] = Seg.Speech(written)
                    remember(seg.index, written)
                    run()
                }
            }
        }
    }

    /** Full text worth reading aloud: not a teaser, not a sales piece. */
    private fun readable(c: news.openwire.data.remote.ArticleContent?): Boolean =
        c != null && !c.partial && c.text.length >= 500 && !news.openwire.domain.engine.Promotional.isPromotionalText(c.text)

    /** Puts [item] in story [i]'s place (its text fetched afresh). */
    private fun replaceStory(i: Int, item: news.openwire.domain.engine.BriefingPlan.Item) {
        val nowMs = System.currentTimeMillis()
        stories[i] = item.article
        plan[i] = item.copy(relatedToPrevious = false)
        breakingFlags[i] = news.openwire.domain.engine.BriefingPlan.isBreaking(item.article, nowMs)
        developingFlags[i] = news.openwire.domain.engine.BriefingPlan.isDeveloping(item.article)
        content.remove(i)?.cancel()
        // The stories around it are now different: lead-ins not yet spoken are decided again.
        transitions = null
        markStory(pos)
    }

    /** Keeps story [i]'s words in the script (and on disk), so a replay reads them as they were. */
    private fun remember(i: Int, written: List<news.openwire.domain.audio.SpeechSegment>) {
        val sc = script ?: return
        if (i !in sc.stories.indices) return
        val updated = sc.copy(stories = sc.stories.toMutableList().also { it[i] = written })
        script = updated
        scope.launch(kotlinx.coroutines.Dispatchers.IO) { scripts.save(updated) }
    }

    /**
     * The lead-in to story [i]. Decided for the whole briefing at once, as soon as the stories'
     * sections are known (they're looked up while the opening plays).
     */
    private suspend fun leadInto(i: Int): news.openwire.domain.engine.BriefingScript.Transition? {
        if (transitions == null) {
            kotlinx.coroutines.withTimeoutOrNull(2_000) { metaJob?.join() }
            transitions = news.openwire.domain.engine.BriefingScript.transitions(stories.indices.map { scriptStory(it, null) }, lang, presenter, variant)
        }
        return transitions?.getOrNull(i)
    }

    /** What the presenter knows about story [i]: its place in the edition, labels, related and merged coverage. */
    private fun scriptStory(i: Int, c: news.openwire.data.remote.ArticleContent?): news.openwire.domain.engine.BriefingScript.Story {
        val a = stories[i]
        val m = meta[a.originalUrl ?: a.id]
        return news.openwire.domain.engine.BriefingScript.Story(
            id = a.id, language = news.openwire.domain.engine.BriefingScript.storyLanguage(a.title, lang, appLang),
            title = a.title, source = a.source, summary = a.summary,
            scope = m?.first, category = m?.second,
            breaking = breakingFlags.getOrElse(i) { false }, developing = developingFlags.getOrElse(i) { false },
            relatedToPrevious = plan.getOrNull(i)?.relatedToPrevious == true,
            alsoReportedBy = plan.getOrNull(i)?.alsoReportedBy.orEmpty(),
        )
    }

    /**
     * Outro, mastered like a broadcast close: the opening music comes back from its middle,
     * fading in under the sign-off (an ease-in, kept below the voice), swells to full level a
     * breath after the last word, and plays out to the end of the clip.
     */
    private fun startOutroBed() {
        if (outro != null) return
        val res = CUES.getOrNull(prefs().openingCue - 1) ?: return
        val mp = android.media.MediaPlayer.create(app, res) ?: return
        val start = minOf(mp.duration / 2, (mp.duration - OUTRO_MIN_TAIL_MS).coerceAtLeast(0))
        mp.seekTo(start)
        android.util.Log.i("EditroveBriefing", "outro bed from ${start / 1000}s of ${mp.duration / 1000}s")
        mp.setVolume(0f, 0f)
        outroLevel = 0f
        mp.start()
        outro = mp
        // The opening music, if it is somehow still under the voice, makes way.
        cue?.let { c -> cueJob?.cancel(); cueJob = scope.launch { ramp(c, CUE_UNDER_VOICE, 0f, 800); c.release(); if (cue === c) cue = null } }
        outroJob?.cancel()
        outroJob = scope.launch { rampCurve(mp, 0f, OUTRO_UNDER_VOICE, OUTRO_FADE_IN_MS, easeIn = true) }
    }

    /** After the sign-off: the music rises and plays out, then the briefing closes. */
    private fun playOutOutro() {
        val mp = outro ?: return finish()
        val s = session
        outroJob?.cancel()
        android.util.Log.i("EditroveBriefing", "outro play-out at level $outroLevel")
        outroJob = scope.launch {
            kotlinx.coroutines.delay(OUTRO_BREATH_MS)
            rampCurve(mp, outroLevel, 1f, OUTRO_SWELL_MS, easeIn = false)
            val left = runCatching { mp.duration - mp.currentPosition }.getOrDefault(0)
            kotlinx.coroutines.delay((left - OUTRO_TAIL_FADE_MS).coerceAtLeast(0).toLong())
            if (s != session) return@launch
            rampCurve(mp, 1f, 0f, minOf(OUTRO_TAIL_FADE_MS, left.coerceAtLeast(0)).toLong().coerceAtLeast(200), easeIn = false)
            if (s == session) finish()
        }
    }

    /** A volume move along a curve (ease-in for fades in under speech, ease-out for swells and fades). */
    private suspend fun rampCurve(player: android.media.MediaPlayer, from: Float, to: Float, ms: Long, easeIn: Boolean) {
        val steps = (ms / 30).coerceAtLeast(1)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val k = if (easeIn) t * t else 1f - (1f - t) * (1f - t)
            val v = from + (to - from) * k
            outroLevel = v
            runCatching { player.setVolume(v, v) }
            kotlinx.coroutines.delay(30)
        }
    }

    private fun speak(seg: Seg.Speech, s: Int, from: Int = 0) {
        // A freshly swapped engine starts up first.
        if (!ready) { scope.launch { awaitReady(); if (s == session) speakNow(seg, s, from) }; return }
        speakNow(seg, s, from)
    }

    /** The voice for [language]: the listener's choice for it, else the best installed one; else the engine's default for it. */
    private fun applyVoice(language: String) {
        val all = runCatching { tts.voices }.getOrNull().orEmpty()
        BriefingVoices.resolve(all, prefs(), language)?.let { tts.voice = it } ?: run { tts.language = Locale(language) }
    }

    /**
     * Speaks a segment list: every line its own utterance (each with the voice for its
     * language and the presenter's delivery), each followed by the silence its kind calls for —
     * a breath inside a story, longer between paragraphs and stories.
     */
    private fun speakNow(seg: Seg.Speech, s: Int, from: Int = 0) {
        val p = prefs()
        val delivery = news.openwire.domain.audio.Delivery.of(presenter)
        val chunks = linesOf(seg)
        lines = chunks
        val start = from.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
        lineIndex = start
        lineStartedAt = android.os.SystemClock.elapsedRealtime()
        var voiceLang: String? = null
        for (k in start until chunks.size) {
            val line = chunks[k]
            // Only when the language changes: setting a voice is a call into the engine.
            if (line.lang != voiceLang) {
                applyVoice(line.lang)
                tts.setSpeechRate(delivery.engineRate(p.speed, line.lang))
                tts.setPitch(delivery.pitch)
                voiceLang = line.lang
            }
            val spoken = news.openwire.domain.audio.SpeechText.prepare(line.text, line.lang)
            android.util.Log.i("EditroveBriefing", "say $pos.$k [${line.lang} +${line.pauseMs}ms] ${spoken.take(140)}")
            tts.speak(spoken, if (k == start) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "b:$s:$pos:$k:s")
            val last = k == chunks.lastIndex
            if (last) tts.playSilentUtterance(line.pauseMs.coerceAtLeast(60), TextToSpeech.QUEUE_ADD, "b:$s:$pos:$k:e")
            else if (line.pauseMs > 0) tts.playSilentUtterance(line.pauseMs, TextToSpeech.QUEUE_ADD, "b:$s:$pos:$k:p")
        }
        if (start >= chunks.size) advance()
    }

    /** A segment list as utterances (shared with the story narrator): short and seekable, with only the silence the engine doesn't leave. */
    private fun linesOf(seg: Seg.Speech): List<Line> =
        news.openwire.domain.audio.Utterances.of(seg.segments, 320).map { Line(it.text, it.language, it.silenceMs) }

    // ---- Timeline (for the widget's scrubber, ±15 s and elapsed / remaining) ---------------

    private fun wordsPerSecond() = 2.55f * prefs().speed.coerceIn(0.5f, 2.5f)
    private fun lineSeconds(line: Line) = line.text.split(' ').count { it.isNotBlank() } / wordsPerSecond() + (line.pauseMs + news.openwire.domain.audio.Utterances.ENGINE_GAP_MS) / 1000f

    /** Estimated length of segment [i] in seconds; stories not written yet use a typical length. */
    private fun segmentSeconds(i: Int): Float = when (val seg = segs.getOrNull(i)) {
        is Seg.Speech -> (if (i == pos && lines.isNotEmpty()) lines else linesOf(seg)).sumOf { lineSeconds(it).toDouble() }.toFloat()
        Seg.Sting -> STING_LEAD_MS / 1000f
        is Seg.Story -> when (detail) {
            news.openwire.domain.model.BriefingDetail.HEADLINES -> 14f
            news.openwire.domain.model.BriefingDetail.SUMMARIES -> 42f
            news.openwire.domain.model.BriefingDetail.FULL -> 210f
        } / prefs().speed.coerceIn(0.5f, 2.5f)
        null -> 0f
    }

    /** Seconds into the current segment. */
    private fun withinSegment(): Float {
        if (segs.getOrNull(pos) !is Seg.Speech || lines.isEmpty()) return 0f
        val k = (if (playing) lineIndex else resumeLine).coerceIn(0, lines.size)
        val before = lines.take(k).sumOf { lineSeconds(it).toDouble() }.toFloat()
        val into = if (playing) ((android.os.SystemClock.elapsedRealtime() - lineStartedAt) / 1000f).coerceIn(0f, lines.getOrNull(k)?.let(::lineSeconds) ?: 0f) else 0f
        return before + into
    }

    /** Estimated (elapsed, total) seconds of the whole briefing. */
    fun timeline(): Pair<Float, Float> {
        if (segs.isEmpty()) return 0f to 0f
        val total = segs.indices.sumOf { segmentSeconds(it).toDouble() }.toFloat()
        val elapsed = (0 until pos).sumOf { segmentSeconds(it).toDouble() }.toFloat() + withinSegment()
        return elapsed.coerceAtMost(total) to total
    }

    /** Moves [seconds] back or forward, by whole sentences, crossing into neighbouring stories as needed. */
    fun seekBy(seconds: Float) {
        if (segs.isEmpty()) return
        val (elapsed, _) = timeline()
        seekTo(elapsed + seconds)
    }

    /** Jumps to a point of the briefing given as a fraction of its estimated length. */
    fun seekToFraction(f: Float) {
        val (_, total) = timeline()
        seekTo(f.coerceIn(0f, 1f) * total)
    }

    private fun seekTo(target: Float) {
        if (segs.isEmpty()) return
        var t = target.coerceAtLeast(0f)
        var i = 0
        while (i < segs.size) {
            val len = segmentSeconds(i)
            if (t < len || i == segs.lastIndex) break
            t -= len; i++
        }
        if (i >= segs.size) { finish(); return }
        // A sting is a bridge: land on the story it introduces.
        if (segs[i] == Seg.Sting) { i++; t = 0f }
        val seg = segs.getOrNull(i) ?: run { finish(); return }
        val segLines = if (seg is Seg.Speech) (if (i == pos && lines.isNotEmpty()) lines else linesOf(seg)) else emptyList()
        var line = 0
        var acc = 0f
        while (line < segLines.size - 1 && acc + lineSeconds(segLines[line]) <= t) { acc += lineSeconds(segLines[line]); line++ }
        if (i != pos) markStory(i)
        jumpTo(i, line)
    }

    /** Starts story [k] of the loaded briefing right away. */
    fun jumpToStory(k: Int) {
        if (segs.isEmpty()) return
        val i = segs.indices.firstOrNull { segStory[it] == k && segs[it] != Seg.Sting } ?: return
        markStory(i)
        jumpTo(i)
        if (!playing) resume()
    }

    /** Re-reads the current sentence so a new speed takes effect immediately. */
    fun applySpeedNow() {
        if (playing && segs.getOrNull(pos) is Seg.Speech) jumpTo(pos, lineIndex) else notifyChange()
    }

    private fun onSpeechStarted() {
        loading = false
        if (!narrationStarted) {
            narrationStarted = true
            // Duck the opening cue under the anchor, then let it fade away.
            cue?.let { player ->
                cueJob?.cancel()
                cueJob = scope.launch {
                    ramp(player, 1f, CUE_UNDER_VOICE, 1200)
                    ramp(player, CUE_UNDER_VOICE, 0f, CUE_FADE_MS)
                    player.release(); if (cue === player) cue = null
                }
            }
        }
        sting?.let { player ->
            stingJob?.cancel()
            stingJob = scope.launch { ramp(player, STING_UNDER_VOICE, 0f, 900); player.release(); if (sting === player) sting = null }
        }
    }

    private fun playSting(s: Int) {
        val player = android.media.MediaPlayer.create(app, R_TRANSITION) ?: return advance()
        sting?.release()
        sting = player
        player.setVolume(STING_VOLUME, STING_VOLUME)
        player.start()
        // Hand off to the next story while the sting is still ringing out.
        stepJob = scope.launch {
            kotlinx.coroutines.delay(STING_LEAD_MS)
            if (s != session) return@launch
            ramp(player, STING_VOLUME, STING_UNDER_VOICE, 300)
            advance()
        }
    }

    private suspend fun ramp(player: android.media.MediaPlayer, from: Float, to: Float, ms: Long) {
        val steps = (ms / 40).coerceAtLeast(1)
        for (i in 1..steps) {
            val v = from + (to - from) * i / steps
            runCatching { player.setVolume(v, v) }
            kotlinx.coroutines.delay(40)
        }
    }

    private fun finish() {
        stopAudio()
        segs.clear(); segStory.clear()
        progress = ""
        title = null
        storyTitle = null
        storyIndex = -1
        notifyChange()
    }

    fun shutdown() { stopAudio(); tts.shutdown() }

    companion object {
        private val MEDIA = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()
        private val SPEECH = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val CUES = listOf(
            news.openwire.R.raw.news_opening_1, news.openwire.R.raw.news_opening_2, news.openwire.R.raw.news_opening_3, news.openwire.R.raw.news_opening_4,
            news.openwire.R.raw.news_opening_5, news.openwire.R.raw.news_opening_6, news.openwire.R.raw.news_opening_7, news.openwire.R.raw.news_opening_8,
            news.openwire.R.raw.news_opening_9, news.openwire.R.raw.news_opening_10, news.openwire.R.raw.news_opening_11,
        )
        private val R_TRANSITION = news.openwire.R.raw.transition
        /** How long the cue plays alone before the anchor comes in. */
        private const val CUE_LEAD_MS = 3800L
        /** Cue level under the narrator (the bundled cues are loudness-normalised below speech). */
        private const val CUE_UNDER_VOICE = 0.22f
        private const val CUE_FADE_MS = 28_000L
        private const val STING_VOLUME = 0.8f
        private const val STING_UNDER_VOICE = 0.25f
        private const val STING_LEAD_MS = 1600L
        /** How long a story may take to arrive (it was usually fetched while the one before was read). */
        private const val STORY_WAIT_MS = 12_000L
        /** Stand-ins kept for stories that can't be read. */
        private const val RESERVE = 6
        /** Outro: level under the sign-off, fade in, the breath after the last word, the swell, the tail. */
        private const val OUTRO_UNDER_VOICE = 0.18f
        private const val OUTRO_FADE_IN_MS = 3_000L
        private const val OUTRO_BREATH_MS = 400L
        private const val OUTRO_SWELL_MS = 1_800L
        private const val OUTRO_TAIL_FADE_MS = 1_500
        private const val OUTRO_MIN_TAIL_MS = 12_000
        private const val RESTART_WINDOW_MS = 4000L
    }
}

val LocalBriefingPlayer = staticCompositionLocalOf<BriefingPlayer?> { null }

/** The app-wide briefing player (outlives screens so it keeps playing in the background). */
@Composable
fun rememberBriefingPlayer(): BriefingPlayer {
    val context = LocalContext.current
    return remember { (context.applicationContext as news.openwire.OpenWireApp).container.briefingPlayer }
}

/**
 * Floating mini-player shown while a briefing is loaded and its card is off
 * screen: play/pause, a live waveform, the briefing title and close.
 */
@Composable
fun FloatingPlayerPill(player: BriefingPlayer, haze: HazeState?, modifier: Modifier = Modifier) {
    val g = Glass
    val haptics = LocalHapticFeedback.current
    WaveBacked(
        player.playing,
        modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .then(
                if (haze != null) Modifier.glassSurface(PillShape, fill = Color.Transparent, elevation = 18.dp).frostedGlass(haze)
                else Modifier.glassSurface(PillShape, fill = g.glassElevated, elevation = 18.dp),
            )
            .goldRim()
            .clip(PillShape),
    ) {
      Row(
        Modifier.padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SkipButton(Icons.Filled.SkipPrevious, tr(R.string.previous_story)) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); player.skipPrevious() }
        Box(
            Modifier.glowShadow(g.accent, 10.dp).size(40.dp).clip(CircleShape).background(g.accent)
                .clickable { haptics.performHapticFeedback(HapticFeedbackType.LongPress); player.toggle() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (player.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = tr(if (player.playing) R.string.cd_pause_briefing else R.string.briefing_play),
                tint = g.onAccent, modifier = Modifier.size(20.dp),
            )
        }
        SkipButton(Icons.Filled.SkipNext, tr(R.string.next_story)) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); player.skipNext() }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text((tr(R.string.audio_briefing_kicker) + "  ·  " + player.progress.uppercase()).trimEnd(' ', '·'), style = mono(9.sp, FontWeight.SemiBold, 0.14.em), color = g.accentSoft, maxLines = 1)
            Text(
                player.storyTitle ?: listOf(player.title.orEmpty(), player.progress).filter { it.isNotBlank() }.joinToString("  ·  "),
                style = sans(13.sp, FontWeight.SemiBold), color = g.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(32.dp).clip(CircleShape).clickable { player.stop() },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Close, contentDescription = tr(R.string.cd_close_player), tint = g.textSecondary, modifier = Modifier.size(18.dp)) }
      }
    }
}


@Composable
internal fun SkipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    box: androidx.compose.ui.unit.Dp = 34.dp,
    glyph: androidx.compose.ui.unit.Dp = 20.dp,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(box).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { ShadedIcon(icon, description, Glass.textPrimary, Modifier.size(glyph)) }
}

// Compiled once: Android compiles regexes natively (ICU), so building them per call is costly.
private val RX_ARABIC = Regex("[\\u0600-\\u06FF]")

/**
 * The default narrator: "English (United States) · IOM" (Google's en-us-x-iom), on-device
 * first, then its network version, then another installed US English voice; else the
 * phone's own default.
 */
object BriefingVoices {
    const val DEFAULT_TAG = "IOM"

    /**
     * The voice to read [lang] with: the listener's choice for that language when it is still
     * installed, else [preferred]. Never assumes a voice exists: null means "let the engine pick
     * its default for the language".
     */
    fun resolve(voices: Collection<android.speech.tts.Voice>, prefs: news.openwire.domain.model.BriefingPrefs, lang: String): android.speech.tts.Voice? {
        val installed = voices.filter { !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
        return prefs.voiceFor(lang)?.let { name -> installed.firstOrNull { it.name == name && it.locale.language == lang } }
            ?: preferred(voices, lang)
    }

    fun preferred(voices: Collection<android.speech.tts.Voice>, lang: String = "en"): android.speech.tts.Voice? {
        val usable = voices.filter { !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
        if (lang != "en") {
            // Another language: its best installed voice, on-device first.
            val own = usable.filter { it.locale.language == lang }
            return own.filter { !it.isNetworkConnectionRequired }.maxByOrNull { it.quality } ?: own.maxByOrNull { it.quality }
        }
        return usable.firstOrNull { it.name.equals("en-us-x-iom-local", true) }
            ?: usable.firstOrNull { it.name.startsWith("en-us-x-iom", true) }
            ?: usable.filter { it.locale.language == "en" && it.locale.country == "US" && !it.isNetworkConnectionRequired }
                .maxByOrNull { it.quality }
    }
}
