// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire

import news.openwire.i18n.tr
import android.app.Application
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import news.openwire.data.repository.FeedResult
import news.openwire.di.AppContainer
import news.openwire.domain.engine.FeedOrdering
import news.openwire.domain.engine.TopicRegistry
import news.openwire.domain.engine.BreakingNews
import news.openwire.notifications.BackgroundRefresher
import news.openwire.notifications.BreakingAlert
import news.openwire.notifications.NewHeadline
import news.openwire.notifications.RefreshScheduler
import news.openwire.notifications.TopicUpdate

class OpenWireApp : Application(), BackgroundRefresher.Provider {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        news.openwire.i18n.L10n.init(this)
        container = AppContainer(this)
        // Topics' old source lists become links on the sources themselves (once; idempotent).
        runCatching {
            val st = container.settingsRepository.settings.value
            if (st.customTopics.any { it.sources.isNotEmpty() }) {
                val m = news.openwire.domain.engine.SourceLibrary.migrateTopicSources(st.customTopics, st.customFeeds, container.feedCatalog.catalog, st.sourceTopics)
                container.settingsRepository.update { it.copy(customTopics = m.topics, customFeeds = m.custom, sourceTopics = m.overrides) }
            }
        }
        // Scheduling and widget sync belong to the main process only (WorkManager lives there).
        if (!isMainProcess()) return
        // Alert channels with Editrove's sounds: the bell, and the sting for breaking news.
        runCatching {
            news.openwire.notifications.Notifier.ensureChannel(this)
            news.openwire.notifications.Notifier.ensureBreakingChannel(this)
            news.openwire.briefing.BriefingReminders.ensureChannel(this)
        }
        // Home-screen widgets follow the briefing player and saved stories.
        appScope.launch(Dispatchers.Main) {
            container.libraryStore.saved.collect { news.openwire.widget.WidgetSync.feedsChanged(this@OpenWireApp, delayMs = 300) }
        }
        // Scheduled briefings follow their settings.
        appScope.launch {
            container.settingsRepository.settings.map { it.briefing.slots }.distinctUntilChanged()
                .collect { news.openwire.briefing.BriefingReminders.schedule(this@OpenWireApp, it) }
        }
        // So does the Headlines Brief.
        appScope.launch {
            container.settingsRepository.settings.map { it.headlineBrief }.distinctUntilChanged()
                .collect { news.openwire.brief.HeadlineBrief.schedule(this@OpenWireApp, it) }
        }
        // Keep the periodic refresh in step with the user's preferences.
        appScope.launch {
            container.settingsRepository.settings
                .map {
                    val followsOpinion = it.followedAuthors.isNotEmpty() || it.followedAccounts.isNotEmpty() || it.opinionTabs.isNotEmpty()
                    (it.backgroundRefresh || (it.notificationsEnabled && (it.notifyTopics.isNotEmpty() || it.breakingEnabled || followsOpinion))) to it.refreshMinutes
                }
                .distinctUntilChanged()
                .collect { (on, minutes) -> RefreshScheduler.schedule(this@OpenWireApp, on, minutes.toLong()) }
        }
    }

    private fun isMainProcess(): Boolean {
        val name = if (android.os.Build.VERSION.SDK_INT >= 28) getProcessName()
        else getSystemService(android.app.ActivityManager::class.java)?.runningAppProcesses?.firstOrNull { it.pid == android.os.Process.myPid() }?.processName
        return name == null || name == packageName
    }

    override val backgroundRefresher: BackgroundRefresher by lazy {
        object : BackgroundRefresher {
            override suspend fun refresh(): List<TopicUpdate> {
                val s = container.settingsRepository.settings.value
                val topics = TopicRegistry.buildTopics(s.edition, s.customTopics, s.hiddenTopics, s.topicOrder, s.language)
                    // Breaking alerts read every visible topic, so each is kept fresh while they're on.
                    .filter { it.isVisible && (s.backgroundRefresh || it.id in s.notifyTopics || (s.breakingEnabled && s.notificationsEnabled)) }
                val updates = mutableListOf<TopicUpdate>()
                val readable = news.openwire.domain.alerts.AlertLanguage.of(s)
                val now = System.currentTimeMillis()
                for (topic in topics) {
                    // Already fresh from a recent visit (e.g. the app is open): only notify topics
                    // need checking again.
                    if (topic.id !in s.notifyTopics && now - container.feedState.lastUpdated(topic.id) < 20 * 60_000L) continue
                    val result = runCatching { container.feedRepository.observeTopic(topic, force = true).last() }.getOrNull()
                    val articles = (result as? FeedResult.Success)?.takeIf { !it.fromCache }?.articles ?: continue
                    val seen = container.feedState.seen(topic.id)
                    val fresh = FeedOrdering.newStories(articles, seen)
                    container.feedState.setSeen(topic.id, (articles.map(FeedOrdering::storyKey) + seen.orEmpty()).toSet())
                    // Only stories in a language the reader reads (a topic's sources can write in others).
                    val legible = fresh.filter { news.openwire.domain.alerts.AlertLanguage.readable(it.title, readable) }
                    if (topic.id in s.notifyTopics && legible.isNotEmpty()) {
                        updates += TopicUpdate(topic.id, topic.label, legible.take(8).map { NewHeadline(it.title, it.source, it.originalUrl, FeedOrdering.storyKey(it)) })
                    }
                }
                runCatching { opinionUpdate(s) }.getOrNull()?.let { updates += it }
                return updates
            }

            /**
             * New pieces from followed writers, Bluesky accounts and opinion topics (alerts on by
             * default; a muted one is skipped). The first check only remembers what's there.
             */
            private suspend fun opinionUpdate(s: news.openwire.domain.model.UserSettings): TopicUpdate? {
                if (!s.notificationsEnabled) return null
                val authors = s.followedAuthors.filter { news.openwire.opinion.writerKey(it) !in s.opinionMuted }.toSet()
                val accounts = s.followedAccounts.filter { news.openwire.opinion.accountKey(it) !in s.opinionMuted }.toSet()
                val tabs = s.opinionTabs.filter { news.openwire.opinion.topicKey(it) !in s.opinionMuted }
                if (authors.isEmpty() && accounts.isEmpty() && tabs.isEmpty()) return null
                val lang = news.openwire.domain.engine.Languages.effective(s.language)
                val src = container.opinion
                val found = ArrayList<NewHeadline>()
                if (authors.isNotEmpty()) {
                    val cols = src.columns(lang, force = true).map { it.article }
                    news.openwire.domain.opinion.OpinionCatalog.byAuthors(cols, authors).forEach { a ->
                        found += NewHeadline(a.title, a.author ?: a.source, a.originalUrl, channel = (a.author ?: a.source)?.let { "op:" + news.openwire.opinion.writerKey(it) })
                    }
                }
                if (accounts.isNotEmpty()) {
                    src.following(accounts, force = true).forEach { p -> found += NewHeadline(p.text.take(160), p.authorName, p.url, channel = "op:" + news.openwire.opinion.accountKey(p.authorHandle)) }
                }
                tabs.forEach { t -> src.topicColumns(t, lang, force = true).take(5).forEach { a -> found += NewHeadline(a.title, a.source, a.originalUrl, channel = "op:" + news.openwire.opinion.topicKey(t)) } }
                val keys = found.mapNotNull { it.url }
                val seen = container.feedState.seen(OPINION_ID)
                container.feedState.setSeen(OPINION_ID, (keys + seen.orEmpty()).toSet())
                if (seen == null) return null
                val fresh = found.filter { it.url != null && it.url !in seen }.distinctBy { it.url }
                if (fresh.isEmpty()) return null
                return TopicUpdate(OPINION_ID, tr(R.string.op_title), fresh.take(8))
            }

            override fun notificationsEnabled(): Boolean = container.settingsRepository.settings.value.notificationsEnabled

            override fun alertPrefs() = container.settingsRepository.settings.value.alerts

            override fun pauseAlerts(untilMs: Long) = container.settingsRepository.update { it.copy(alerts = it.alerts.copy(pausedUntil = untilMs)) }

            override suspend fun breaking(): List<BreakingAlert> {
                val s = container.settingsRepository.settings.value
                if (!s.breakingEnabled || !s.notificationsEnabled) return emptyList()
                val country = TopicRegistry.country(s.edition.country)
                // The big newsrooms' own breaking stories, plus every story from the sources the
                // reader follows (built-in, local, custom): a story is breaking wherever it comes from.
                val url = BreakingNews.queryUrl(s.breakingOutlets, hours = 2, country = country.code, language = country.hl.substringBefore('-'))
                val watched = url?.let { u ->
                    runCatching {
                        val feed = news.openwire.data.remote.GoogleNewsRssSource().fetchFeed(u)
                        val normalizer = news.openwire.data.remote.RssNormalizer(container.domainRegistry)
                        feed.items.mapIndexed { i, item -> normalizer.normalize(item, "BREAKING", i) }
                    }.getOrDefault(emptyList())
                }.orEmpty()
                val followed = TopicRegistry.buildTopics(s.edition, s.customTopics, s.hiddenTopics, s.topicOrder, s.language)
                    .filter { it.isVisible }
                    .flatMap { container.feedRepository.cachedArticles(it.id) }
                val items = (watched + followed).distinctBy { it.originalUrl }
                val norm: (String) -> String = { container.domainRegistry.normalizeDomain(it) }
                // A watched newsroom's own "BREAKING" label counts; anyone else's story needs
                // three or more outlets carrying it within half an hour (no clickbait labels).
                val watchedIds = watched.map { it.id }.toSet()
                val now = System.currentTimeMillis()
                val readable = news.openwire.domain.alerts.AlertLanguage.of(s)
                val hits = BreakingNews.detect(items, now, norm, trusted = { it.id in watchedIds })
                    .filter { news.openwire.domain.alerts.AlertLanguage.readable(it.title, readable) }
                val seen = container.feedState.seen(BREAKING_ID).orEmpty()
                val prefs = getSharedPreferences("breaking", MODE_PRIVATE)
                val fresh = BreakingNews.throttle(
                    hits.filter { FeedOrdering.storyKey(it) !in seen }, now, prefs.getLong("last", 0L),
                    isMajor = { a -> (a.id in watchedIds && BreakingNews.reason(a, now) == "labelled breaking") || BreakingNews.outletCount(a, items, norm) >= 5 },
                )
                container.feedState.setSeen(BREAKING_ID, (hits.map(FeedOrdering::storyKey) + seen).toSet())
                if (fresh.isNotEmpty()) prefs.edit().putLong("last", now).apply()
                return fresh.map { BreakingAlert(FeedOrdering.storyKey(it), NewHeadline(BreakingNews.cleanTitle(it.title), it.source, it.originalUrl)) }
            }

            override fun storyIntent(context: Context, headline: NewHeadline, topicId: String?): Intent =
                Intent(context, EditroveActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    topicId?.let { putExtra(EditroveActivity.EXTRA_TOPIC, it) }
                    putExtra(EditroveActivity.EXTRA_URL, headline.url)
                    putExtra(EditroveActivity.EXTRA_TITLE, headline.title)
                }

            override fun launchIntent(context: Context, update: TopicUpdate): Intent =
                Intent(context, EditroveActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EditroveActivity.EXTRA_TOPIC, update.topicId)
                }
        }
    }

    private companion object { const val BREAKING_ID = "BREAKING"; const val OPINION_ID = "OPINION" }
}
