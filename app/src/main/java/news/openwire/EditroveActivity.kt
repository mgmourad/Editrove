// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.togetherWith
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.ui.semantics.clearAndSetSemantics
import news.openwire.data.local.ThemeMode
import news.openwire.ui.home.HomeScreen
import news.openwire.ui.home.HomeViewModel
import news.openwire.ui.settings.SettingsViewModel
import news.openwire.ui.theme.OpenWireTheme

class EditroveActivity : ComponentActivity() {

    private val container get() = (application as OpenWireApp).container

    private val vm: HomeViewModel by viewModels {
        viewModelFactory {
            initializer {
                HomeViewModel(
                    repository = container.feedRepository,
                    library = container.libraryStore,
                    appearance = container.appearanceStore,
                    settingsRepo = container.settingsRepository,
                    registry = container.domainRegistry,
                    archiveLookup = { container.archiveFor(it) },
                    resolveLink = { container.googleLinks.resolve(it) },
                    loadVideos = { topic ->
                        // Only outlets the reader keeps on: a switched-off source's site brings no videos.
                        val s = container.settingsRepository.settings.value
                        val catalog = container.feedCatalog.catalog
                        val off = catalog.filter { news.openwire.domain.engine.SourceLibrary.sourceKey(it) in s.disabledSources }.map { it.domain }.toSet()
                        val on = catalog.filter { news.openwire.domain.engine.SourceLibrary.sourceKey(it) !in s.disabledSources }.map { it.domain }.toSet()
                        // Each tab's own: its sources' channels, in its language, about its subject.
                        val all = news.openwire.domain.engine.TopicRegistry.defaultTopics(s.edition) + s.customTopics
                        val t = all.firstOrNull { it.id == topic }
                        if (t == null) container.shorts.forTopic(topic, switchedOff = { d -> d in off && d !in on })
                        else {
                            val feeds = news.openwire.domain.engine.SourceLibrary.feedsForTopic(t, catalog, s.customFeeds, s.disabledSources, s.sourceTopics)
                            val lang = if (t.isCustom) news.openwire.domain.engine.TopicRegistry.searchCountryFor(t.keywords + t.label, s.edition).hl.substringBefore('-')
                                else news.openwire.domain.engine.Languages.feedLanguage(t.liveUrl) ?: "en"
                            val q = news.openwire.domain.video.VideoCatalog.Query(t.id, t.isCustom, feeds.map { it.domain }.filter { it.isNotBlank() }.toSet(), lang, t.label, t.keywords)
                            container.shorts.forQuery(q, switchedOff = { d -> d in off && d !in on })
                        }
                    },
                )
            }
        }
    }

    private val settingsVm: SettingsViewModel by viewModels {
        viewModelFactory {
            initializer {
                SettingsViewModel(
                    settingsRepo = container.settingsRepository,
                    registry = container.domainRegistry,
                    repository = container.feedRepository,
                    catalog = { container.feedCatalog.catalog },
                    health = container.serviceHealth,
                    finder = container.sourceFinder,
                )
            }
        }
    }

    private val onboardingVm: news.openwire.onboarding.OnboardingViewModel by viewModels {
        viewModelFactory {
            initializer {
                news.openwire.onboarding.OnboardingViewModel(
                    handle = createSavedStateHandle(),
                    settingsRepo = container.settingsRepository,
                    catalog = { container.feedCatalog.catalog },
                    feeds = container.feedRepository,
                    rerun = news.openwire.onboarding.OnboardingGate.rerun,
                )
            }
        }
    }

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(news.openwire.i18n.AppLocale.wrap(newBase))

    /**
     * Which way round the clock and the system icons are drawn: dark on a light app, light on
     * a dark one.
     *
     * It has to be said at runtime, and said more than once. The window theme carries
     * `windowLightStatusBar`, and that attribute is chosen by the *phone's* night setting
     * (values-night), not the app's theme — so with the phone dark and Editrove set to a
     * light theme the clock came out white on a cream page. Worse, the attribute is applied
     * again every time the theme is: `installSplashScreen` swaps the theme as it hands over,
     * which undid a single call made during the first composition.
     *
     * So: remembered here, and applied wherever the window may have been reset under us.
     */
    @Volatile
    private var barsDark: Boolean = true

    private fun applySystemBars() {
        val light = !barsDark
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBars()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before anything else: the system splash is ours to hand off from, and it can only be
        // taken over before super.onCreate.
        val system = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        news.openwire.i18n.L10n.init(this)
        androidx.core.content.ContextCompat.registerReceiver(
            this, pipBackground, android.content.IntentFilter(news.openwire.live.ACTION_PIP_BACKGROUND),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        androidx.core.content.ContextCompat.registerReceiver(
            this, pipToggle, android.content.IntentFilter(news.openwire.live.ACTION_PIP_TOGGLE),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // The tile's play/pause button has to say which it is, so the window's buttons are set
        // again every time the stream stops or starts while the tile is up.
        lifecycleScope.launch {
            container.live.now.collect { now ->
                if (!inPip.value || now == null) return@collect
                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return@collect
                news.openwire.live.livePipParams(this@EditroveActivity, now.isVideo, now.playing)
                    ?.let { runCatching { setPictureInPictureParams(it) } }
            }
        }
        // And the same for a channel in a frame, which has no controller to collect from.
        lifecycleScope.launch {
            androidx.compose.runtime.snapshotFlow { news.openwire.live.LiveEmbedState.playing }.collect { on ->
                if (!inPip.value || news.openwire.live.LiveEmbedState.channelId == null) return@collect
                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return@collect
                news.openwire.live.livePipParams(this@EditroveActivity, isVideo = true, playing = on, embedded = true)
                    ?.let { runCatching { setPictureInPictureParams(it) } }
            }
        }
        // A language picked in the phone's own per-app setting becomes Editrove's too.
        news.openwire.i18n.AppLocale.systemChoice(this)?.let { sys ->
            if (sys != container.settingsRepository.settings.value.language) container.settingsRepository.update { it.copy(language = sys) }
        }
        // Editrove in another language: make sure the briefing has a voice in it (fetched once).
        container.settingsRepository.settings.value.let { st ->
            val lang = news.openwire.domain.engine.Languages.effective(st.language)
            // …and select it for the briefing (the standard voice for the language).
            lifecycleScope.launch { news.openwire.i18n.VoiceSetup.adopt(this@EditroveActivity, container.settingsRepository) }
        }
        // Real-time alerts follow their switch (started from here, while the app is in front).
        lifecycleScope.launch {
            container.settingsRepository.settings.collect { st -> news.openwire.realtime.RealtimeAlertService.sync(this@EditroveActivity, st) }
        }
        settingsVm.onImported = { news.openwire.onboarding.OnboardingGate.markDone(this) }
        if (savedInstanceState == null) handleIntent(intent)
        // First run: setup (which replaces the welcome tour). Kept across recreation (a language switch, a fold).
        val gate = news.openwire.onboarding.OnboardingGate
        if (savedInstanceState?.getBoolean(KEY_SETUP) == true) { gate.showing = true; gate.rerun = savedInstanceState.getBoolean(KEY_RERUN) }
        else if (savedInstanceState == null && gate.shouldShow(this, container.settingsRepository.settings.value)) {
            gate.showing = true
            news.openwire.guide.Guide.markWelcomed(this)
        }
        // The feature tour: once per tour version (people updating see it once too), from the launcher.
        if (!gate.showing && savedInstanceState == null && intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
            news.openwire.guide.FeatureTour.due(this)
        ) news.openwire.guide.Guide.showing = true
        // The theme (Editrove / Newspaper) and fonts are fixed for the life of the activity: set
        // before the first frame, and the activity is rebuilt when the reader changes them.
        val look = container.appearanceStore
        fun applied() = Triple(look.style.value, look.primaryFont.value, look.secondaryFont.value)
        val boldNow = look.boldLevel.value
        news.openwire.ui.theme.AppFonts.bold = boldNow
        val current = applied()
        news.openwire.ui.theme.UiStyle.newspaper = current.first == news.openwire.data.local.ThemeStyle.NEWSPAPER
        news.openwire.ui.theme.AppFonts.primary = news.openwire.ui.theme.PrimaryFont.of(current.second)
        news.openwire.ui.theme.AppFonts.secondary = news.openwire.ui.theme.SecondaryFont.of(current.third)
        lifecycleScope.launch {
            kotlinx.coroutines.flow.combine(look.style, look.primaryFont, look.secondaryFont) { a, b, c -> Triple(a, b, c) }
                .collect { if (it != current) { refreshBriefWidget(); recreate() } }
        }
        lifecycleScope.launch { look.boldLevel.collect { if (it != boldNow) { refreshBriefWidget(); recreate() } } }
        // Arabic (right-to-left) fonts: the same, set before the first frame.
        val arabicNow = look.arabicHeadlineFont.value to look.arabicBodyFont.value
        news.openwire.ui.theme.AppFonts.arabicHeadline = news.openwire.ui.theme.ArabicHeadlineFont.of(arabicNow.first)
        news.openwire.ui.theme.AppFonts.arabicBody = news.openwire.ui.theme.ArabicBodyFont.of(arabicNow.second)
        lifecycleScope.launch {
            kotlinx.coroutines.flow.combine(look.arabicHeadlineFont, look.arabicBodyFont) { a, b -> a to b }
                .collect { if (it != arabicNow) { refreshBriefWidget(); recreate() } }
        }

        // Which opening plays is settled here, before a frame is drawn, so the overlay never
        // changes its mind part way through. The first screens of a new install come first.
        val fromLauncher = intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)
        news.openwire.splash.SplashState.decide(
            this,
            fromLauncher = fromLauncher,
            coldStart = savedInstanceState == null,
            otherScreenShowing = gate.showing || news.openwire.guide.Guide.showing,
        )
        // The dateline names the edition this paper is printed for, the same city as the masthead.
        news.openwire.splash.SplashState.city = container.settingsRepository.settings.value.edition.city
        // The exact rectangle the system drew its icon in, so the first frame of ours sits on
        // top of the last frame of theirs rather than near it.
        system.setOnExitAnimationListener { provider ->
            // Asking for the icon can fail — there is not always one, and the library throws
            // rather than returning null. Whatever happens here the splash must come down, so
            // the whole of it is guarded and remove() is in a finally: a throw on this path
            // would otherwise leave the system splash on screen for good.
            try {
                val v = provider.iconView
                val at = IntArray(2).also { v.getLocationInWindow(it) }
                if (v.width > 0 && v.height > 0) {
                    news.openwire.splash.SplashState.iconRect = androidx.compose.ui.geometry.Rect(
                        at[0].toFloat(), at[1].toFloat(),
                        (at[0] + v.width).toFloat(), (at[1] + v.height).toFloat(),
                    )
                }
            } catch (e: Throwable) {
                // No icon to measure: the animation falls back to its own centred frame.
            } finally {
                provider.remove()
                // Handing the splash back re-applies the window theme, and with it the
                // phone's own idea of which way the status bar icons go.
                applySystemBars()
            }
        }
        // What arrived since the last visit, counted off the main thread. If it is not ready
        // by the time the line would show, the splash shows the dateline instead.
        if (news.openwire.splash.SplashState.kind != news.openwire.domain.motion.SplashChoice.Kind.NONE) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val topic = container.settingsRepository.settings.value.let { "TOP" }
                val keys = runCatching {
                    container.database.articleDao().getByTopic(topic)
                        .map { news.openwire.domain.motion.NewSince.key(it.title) }
                }.getOrDefault(emptyList())
                news.openwire.splash.SplashState.measureNew(this@EditroveActivity, keys)
            }
        }
        setContent {
            val mode by vm.themeMode.collectAsState()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            // Content draws edge-to-edge under transparent system bars; the clock and the
            // icons take their contrast from the app's own theme.
            //
            // They have to be told which theme that is. SystemBarStyle.light() decides for
            // itself, from the phone's night setting — so with the phone in dark mode and
            // Editrove set to a light one, the bars kept their white icons and the clock
            // disappeared into a cream page. auto() takes the answer from us instead.
            DisposableEffect(dark) { barsDark = dark; applySystemBars(); onDispose {} }
            LaunchedEffect(Unit) {
                vm.messages.collect { Toast.makeText(this@EditroveActivity, it, Toast.LENGTH_SHORT).show() }
            }
            val pip by inPip.collectAsState()
            if (pip) {
                OpenWireTheme(darkTheme = true) { news.openwire.live.LivePipContent(container.live) }
                return@setContent
            }
            val setup = news.openwire.onboarding.OnboardingGate.showing
            var notice by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
            androidx.compose.animation.AnimatedContent(
                setup,
                transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(500)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(400)) },
                label = "setup",
            ) { onSetup ->
                if (onSetup) {
                    // Setup is always Black Glass.
                    DisposableEffect(Unit) {
                        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
                        onDispose {}
                    }
                    LaunchedEffect(Unit) { if (onboardingVm.state.value.step == news.openwire.domain.onboarding.Step.DONE) onboardingVm.restart(news.openwire.onboarding.OnboardingGate.rerun) }
                    OpenWireTheme(darkTheme = true, newspaper = false) {
                        news.openwire.onboarding.OnboardingScreen(
                            vm = onboardingVm,
                            sayLine = { container.briefingPlayer.sayLine(it) },
                            stopLine = { container.briefingPlayer.stopLine() },
                            onLanguage = { tag -> settingsVm.setLanguage(tag); news.openwire.i18n.AppLocale.apply(this@EditroveActivity, tag) },
                            onFinished = { st -> finishSetup(st)?.let { notice = it } },
                        )
                    }
                } else {
                    OpenWireTheme(darkTheme = dark) {
                        androidx.compose.foundation.layout.Box {
                            // Over the front page, which is laying itself out underneath from
                            // the first frame. It takes itself off the screen when it lands.
                            var opening by androidx.compose.runtime.remember {
                                androidx.compose.runtime.mutableStateOf(news.openwire.splash.SplashState.kind)
                            }
                            val covered = opening != news.openwire.domain.motion.SplashChoice.Kind.NONE
                            // While it plays, the page behind it is not there to be read: a
                            // screen reader should hear "Editrove" once, not the whole front
                            // page through an animation that is about to replace it.
                            androidx.compose.foundation.layout.Box(
                                if (covered) {
                                    androidx.compose.ui.Modifier.clearAndSetSemantics { }
                                } else {
                                    androidx.compose.ui.Modifier
                                },
                            ) {
                                // Newspaper: the whole app is a leaf of newsprint lying on a
                                // darker surface, not only an open story. The splash is not —
                                // it is outside this box, and it has its own ground.
                                if (news.openwire.ui.theme.Glass.paper) {
                                    news.openwire.ui.home.PaperSheet(
                                        androidx.compose.ui.Modifier.fillMaxSize(),
                                        // Narrower than an open story's: the front page has
                                        // chips and a dateline that need every point of the
                                        // width, and the curve does most of the work anyway.
                                        margin = 9.dp,
                                    ) {
                                        HomeScreen(vm, settingsVm)
                                        news.openwire.onboarding.SetupNotice(notice, onPlay = { notice = null; playTopBriefing() }, onDismiss = { notice = null })
                                    }
                                } else {
                                    HomeScreen(vm, settingsVm)
                                    news.openwire.onboarding.SetupNotice(notice, onPlay = { notice = null; playTopBriefing() }, onDismiss = { notice = null })
                                }
                            }
                            news.openwire.splash.SplashOverlay(opening) {
                                news.openwire.splash.SplashState.finished()
                                opening = news.openwire.domain.motion.SplashChoice.Kind.NONE
                            }
                        }
                    }
                }
            }
        }
    }

    /** The Daily Brief widget draws its text in the reader's fonts: redraw it when they change. */
    private fun refreshBriefWidget() { runCatching { news.openwire.widget.BriefWidgets.updateAll(applicationContext) } }

    /** True while the window is a Picture-in-Picture tile: it shows the live stream alone. */
    private val inPip = kotlinx.coroutines.flow.MutableStateFlow(false)

    /**
     * Leaving the app (Home, Recents) with a stream on the air: the window shrinks to a
     * Picture-in-Picture tile instead of going away, so live TV keeps its picture and radio keeps
     * a face. A stream that is only loaded, or paused, is left alone — nothing to watch.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        if (isInPictureInPictureMode || isChangingConfigurations) return
        val now = container.live.now.value
        val embedded = news.openwire.live.LiveEmbedState.channelId != null
        if (now == null && !embedded) return
        if (now != null && !now.playing) return
        val params = news.openwire.live.livePipParams(
            this, isVideo = now?.isVideo ?: true, playing = now?.playing ?: true, embedded = now == null,
        ) ?: return
        runCatching { enterPictureInPictureMode(params) }
    }

    /**
     * The tile's headphones button: the window goes away, the stream plays on. The window has to
     * be closed by finishing — a pinned task ignores moveTaskToBack — and that is safe here: the
     * stream belongs to the playback service, which keeps its notification and carries on. The
     * notification reopens Editrove on the Live page.
     */
    private val pipBackground = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action != news.openwire.live.ACTION_PIP_BACKGROUND) return
            android.util.Log.i("EditrovePip", "keep listening: closing the tile")
            finish()
        }
    }

    /** The tile's play/pause button: hold the stream where it is, or take it up again. */
    private val pipToggle = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action != news.openwire.live.ACTION_PIP_TOGGLE) return
            if (container.live.now.value != null) container.live.toggle() else news.openwire.live.LiveEmbedState.toggle()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
        // Out of the tile and back into the app: to what was in the tile. The app may have
        // been left on another page entirely, and landing there with the picture gone is not
        // what the reader asked for by tapping the expand button.
        if (!isInPictureInPictureMode &&
            (news.openwire.live.LiveEmbedState.channelId != null || container.live.now.value != null)
        ) {
            news.openwire.live.LiveFocus.wanted = true
        }
        // Closing the tile is not a reason to stop the stream: Editrove plays on in the background
        // either way, with its controls in the notification, as radio already did.
    }

    /**
     * The launcher icon (the chosen one, or for Auto the one for the phone's mode) is switched
     * when Editrove goes into the background: launchers close an app whose icon changes, so
     * doing it on the way out never interrupts the reader.
     */
    override fun onStop() {
        super.onStop()
        // A channel playing in a frame has nothing holding it: left running out of sight it
        // would be a news channel talking from inside a closed app, with no way to reach it.
        // In the Picture-in-Picture tile it is still on screen, so it stays.
        if (!isChangingConfigurations && !(android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N && isInPictureInPictureMode)) {
            news.openwire.live.LiveEmbedState.clear()
        }
        if (isChangingConfigurations) return
        val choice = news.openwire.ui.theme.AppIcon.of(container.appearanceStore.appIcon.value)
        val app = applicationContext
        Thread { news.openwire.ui.theme.AppIcon.apply(app, choice) }.start()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SETUP, news.openwire.onboarding.OnboardingGate.showing)
        outState.putBoolean(KEY_RERUN, news.openwire.onboarding.OnboardingGate.rerun)
    }

    /** Setup is done: flags set, and the "briefing is set" line if a time was picked. */
    private fun finishSetup(st: news.openwire.domain.onboarding.OnboardingState): String? {
        val gate = news.openwire.onboarding.OnboardingGate
        gate.markDone(this)
        news.openwire.guide.Guide.markWelcomed(this)
        if (!gate.rerun) container.changelog.markSeen()
        // The delivery check matters only when something will be delivered.
        if (st.choices.slots.isEmpty() && !gate.rerun) news.openwire.delivery.DeliveryCheck.markChecked(this)
        vm.openSettings(false)
        vm.selectTopicId("TOP")
        // Right after first-run setup: the feature tour.
        if (!gate.rerun && news.openwire.guide.FeatureTour.due(this)) news.openwire.guide.Guide.showing = true
        gate.showing = false; gate.rerun = false
        return news.openwire.onboarding.SetupNotice.text(st)
    }

    override fun onStart() {
        super.onStart()
        // Check for a newer release every time the app is opened or returned to (throttled).
        container.updateManager.onForeground()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipBackground) }
        runCatching { unregisterReceiver(pipToggle) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Share target, "Open in Editrove" in the text-selection menu, and notification taps. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> vm.openLink(
                intent.getStringExtra(Intent.EXTRA_TEXT),
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
            )
            Intent.ACTION_PROCESS_TEXT -> vm.openLink(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString())
            Intent.ACTION_VIEW -> intent.dataString?.let { vm.openLink(it) }
            else -> {
                intent.getStringExtra(EXTRA_TAB)?.let { t -> news.openwire.ui.home.NavTab.entries.firstOrNull { it.name == t }?.let(vm::selectTab) }
                // Opinion alerts open the Analysis & Opinion page; topic alerts their topic.
                intent.getStringExtra(EXTRA_TOPIC)?.let { if (it == "OPINION") vm.selectTab(news.openwire.ui.home.NavTab.OPINION) else vm.selectTopicId(it) }
                // Deep links into Settings (also used for the user guide's screenshots).
                intent.getStringExtra(EXTRA_SETTINGS)?.let { page ->
                    intent.getStringExtra(EXTRA_QUERY)?.let { vm.setSettingsQuery(it) }
                    vm.openSettingsAt(page)
                }
                intent.getStringExtra(EXTRA_BAND)?.let { news.openwire.live.LiveBand.requested = it }
                intent.getStringExtra(EXTRA_URL)?.let { vm.openLink(it, title = intent.getStringExtra(EXTRA_TITLE)) }
                if (intent.getBooleanExtra(EXTRA_AUTOPLAY, false)) {
                    intent.removeExtra(EXTRA_AUTOPLAY)
                    playTopBriefing()
                }
            }
        }
    }

    /** Top Stories' briefing: refreshed first, then played (scheduled briefings, setup's notice). */
    private fun playTopBriefing() {
        vm.selectTopicId("TOP")
        vm.selectTab(news.openwire.ui.home.NavTab.AUDIO)
        val player = container.briefingPlayer
        lifecycleScope.launch {
            val top = vm.topics.firstOrNull { it.id == "TOP" } ?: return@launch
            val stories = vm.freshStories(top)
            player.awaitReady()
            if (stories.isNotEmpty()) player.play(top.label, stories, top.id)
        }
    }

    companion object {
        private const val KEY_SETUP = "setup_showing"
        private const val KEY_RERUN = "setup_rerun"
        const val EXTRA_TOPIC = "news.openwire.extra.TOPIC"
        const val EXTRA_TAB = "news.openwire.extra.TAB"
        const val EXTRA_SETTINGS = "news.openwire.extra.SETTINGS"
        const val EXTRA_QUERY = "news.openwire.extra.QUERY"
        const val EXTRA_BAND = "news.openwire.extra.BAND"
        const val EXTRA_URL = "news.openwire.extra.URL"
        const val EXTRA_TITLE = "news.openwire.extra.TITLE"
        /** Open the Audio tab and play the latest Top Stories briefing (scheduled briefings). */
        const val EXTRA_AUTOPLAY = "news.openwire.extra.AUTOPLAY"
    }
}
