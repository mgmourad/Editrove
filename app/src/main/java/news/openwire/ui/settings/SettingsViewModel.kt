// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.settings

import news.openwire.i18n.tr
import news.openwire.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import news.openwire.data.local.SettingsRepository
import news.openwire.data.repository.FeedCheck
import news.openwire.data.repository.FeedRepository
import news.openwire.domain.engine.DomainRegistry
import news.openwire.domain.engine.SettingsCodec
import news.openwire.domain.engine.SourceLibrary
import news.openwire.domain.engine.TopicRegistry
import news.openwire.domain.model.DomainRule
import news.openwire.domain.model.FeedSource
import news.openwire.domain.model.LocalEdition
import news.openwire.domain.model.Strategy
import news.openwire.domain.model.Topic
import news.openwire.domain.model.UserSettings

/**
 * Personalization (SPEC §5/§6.2–§6.4/§6.7): edition, topics, source library,
 * paywall rules, notifications and settings backup. Everything stays on device.
 */
class SettingsViewModel(
    private val settingsRepo: SettingsRepository,
    private val registry: DomainRegistry,
    private val repository: FeedRepository,
    private val catalog: () -> List<FeedSource>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val health: news.openwire.data.remote.ServiceHealth? = null,
    /** Finds sources by name or website (feed index, Google News, the sites themselves). */
    val finder: news.openwire.data.remote.SourceFinder? = null,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepo.settings

    val allTopics: StateFlow<List<Topic>> = settings.map(::topicsFor)
        .stateIn(viewModelScope, SharingStarted.Eagerly, topicsFor(settings.value))

    private fun topicsFor(s: UserSettings) = TopicRegistry.buildTopics(s.edition, s.customTopics, s.hiddenTopics, s.topicOrder, s.language)

    /** Google News + catalog + user feeds, with enabled state. */
    val library: StateFlow<List<FeedSource>> = settings.map(::libraryFor)
        .stateIn(viewModelScope, SharingStarted.Eagerly, libraryFor(settings.value))

    private fun libraryFor(s: UserSettings) = (listOf(SourceLibrary.GOOGLE_NEWS) + SourceLibrary.allSources(catalog(), s.customFeeds, s.sourceTopics))
        .filter { SourceLibrary.sourceKey(it) !in s.removedSources }
        .map { it.copy(enabled = SourceLibrary.isEnabled(it, s.disabledSources)) }

    /** Takes a source off the list: a reader's own is deleted, a built-in one is switched off and hidden. */
    fun removeSource(src: FeedSource) {
        if (src.isCustom) { deleteSource(src.id); return }
        val key = SourceLibrary.sourceKey(src)
        settingsRepo.update { it.copy(disabledSources = it.disabledSources + key, removedSources = it.removedSources + key) }
        _message.value = tr(R.string.msg_source_removed, src.name)
    }

    /** The topic a source section's new feed joins (News → Top Stories, Business → Business…). */
    fun topicForCategory(category: String): String = when (category.lowercase()) {
        "business" -> "BUSINESS"; "finance" -> "FINANCE"; "politics" -> "POLITICS"; "science" -> "SCIENCE"
        "technology" -> "TECHNOLOGY"; "lifestyle" -> "LIFESTYLE"; "entertainment" -> "ENTERTAINMENT"; "sports" -> "SPORTS"
        else -> "TOP"
    }

    /** Adds a found feed into a given section's topic. */
    fun addFoundTo(f: news.openwire.data.remote.SourceFinder.Found, topic: String) {
        if (settings.value.customFeeds.any { it.url == f.url }) return
        settingsRepo.update { s ->
            s.copy(customFeeds = s.customFeeds + FeedSource(
                id = "found_${f.domain.replace(Regex("[^a-z0-9]"), "_")}_${clock().toString().takeLast(6)}",
                name = f.name, url = f.url, domain = f.domain, topics = listOf(topic), maxArticles = 8, category = "Custom", isCustom = true,
            ))
        }
        _message.value = tr(R.string.msg_added_to, f.name, topicsFor(settings.value).firstOrNull { it.id == topic }?.label ?: topic)
    }

    private val _rules = MutableStateFlow(registry.getAllRules())
    val rules: StateFlow<Map<String, DomainRule>> = _rules.asStateFlow()

    private val _checks = MutableStateFlow<Map<String, FeedCheck?>>(emptyMap())
    /** Source key → result (null while checking). */
    val checks: StateFlow<Map<String, FeedCheck?>> = _checks.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    // ---- Edition ----

    fun setEdition(city: String, region: String, country: String) {
        val c = city.trim()
        val r = region.trim().ifEmpty { c }
        if (c.isEmpty()) { _message.value = tr(R.string.msg_enter_city); return }
        val next = LocalEdition(c, r, TopicRegistry.country(country).code)
        settingsRepo.update { s ->
            if (s.edition == next) s
            else s.copy(edition = next, previousEdition = s.edition, previousLanguage = s.previousLanguage ?: s.language)
        }
        _message.value = tr(R.string.msg_edition_set, next.displayName)
        offerLanguageFor(next.country)
        // Then (after the language question, if any) the country's newsrooms, so they're a
        // deliberate choice rather than a list at the bottom of the page.
        val L = news.openwire.domain.engine.LocalSources
        if (L.forCountry(next.country).isNotEmpty() || L.regionFor(next.country) != null) _sourcesOffer.value = next.country
    }

    private val _sourcesOffer = MutableStateFlow<String?>(null)
    /** A country whose newsrooms to offer after an edition change (survives the language switch). */
    val sourcesOffer: StateFlow<String?> = _sourcesOffer.asStateFlow()
    fun dismissSourcesOffer() { _sourcesOffer.value = null }

    /** Adds every suggested newsroom for the edition (country and region). */
    fun addAllLocalSources(country: String) {
        val L = news.openwire.domain.engine.LocalSources
        L.forCountry(country).forEach { toggleLocalSource(it, true) }
        L.regionFor(country)?.let { r -> L.forRegion(r, country).forEach { toggleLocalSource(it, true, regional = true) } }
    }

    private val _languageOffer = MutableStateFlow<news.openwire.domain.engine.Languages.Language?>(null)
    /** A language worth offering after moving to an edition that reads in it. */
    val languageOffer: StateFlow<news.openwire.domain.engine.Languages.Language?> = _languageOffer.asStateFlow()
    fun dismissLanguageOffer() { _languageOffer.value = null }

    private fun offerLanguageFor(country: String) {
        val lang = news.openwire.domain.engine.Languages.forCountry(country) ?: return
        if (lang.code != news.openwire.domain.engine.Languages.effective(settings.value.language)) _languageOffer.value = lang
    }

    /** Alert sounds, quiet hours and pause (Settings › Notifications). */
    fun updateAlerts(change: (news.openwire.domain.alerts.AlertPrefs) -> news.openwire.domain.alerts.AlertPrefs) =
        settingsRepo.update { it.copy(alerts = change(it.alerts)) }

    /** Records Editrove's language ("" = the phone's); the screen applies it to Android. */
    fun setLanguage(tag: String) {
        _languageOffer.value = null
        settingsRepo.update { s ->
            if (s.language == tag) s else s.copy(language = tag, previousLanguage = s.language, previousEdition = s.previousEdition ?: s.edition)
        }
    }

    /** Back to the edition and language from before the last switch. */
    fun restorePrevious(): String? {
        val s = settings.value
        val lang = s.previousLanguage
        settingsRepo.update { it.copy(edition = s.previousEdition ?: it.edition, language = lang ?: it.language, previousEdition = null, previousLanguage = null) }
        _message.value = tr(R.string.msg_back_to, (s.previousEdition ?: s.edition).displayName)
        return lang
    }

    /** Adds or removes a suggested local newsroom. */
    fun setTextScale(scale: Float) = settingsRepo.update { it.copy(textScale = scale) }

    fun toggleLocalSource(sug: news.openwire.domain.engine.LocalSources.Suggestion, on: Boolean, regional: Boolean = false) = settingsRepo.update { s ->
        if (on) {
            if (s.customFeeds.any { it.url == sug.url }) s
            else s.copy(customFeeds = s.customFeeds + news.openwire.domain.engine.LocalSources.toFeed(sug, s.edition.country, news.openwire.domain.engine.Languages.effective(s.language), clock(), regional))
        } else s.copy(customFeeds = s.customFeeds.filterNot { it.url == sug.url })
    }

    // ---- Topics ----

    /** The whole topic order at once (drag to reorder saves once, on release). */
    fun setTopicOrder(ids: List<String>) = settingsRepo.update { s -> s.copy(topicOrder = ids) }

    fun moveTopic(id: String, up: Boolean) = settingsRepo.update { s ->
        s.copy(topicOrder = TopicRegistry.move(topicsFor(s).map { it.id }, id, up))
    }

    fun setTopicVisible(id: String, visible: Boolean) = settingsRepo.update { s ->
        if (!visible && topicsFor(s).count { it.isVisible } <= 1) {
            _message.value = tr(R.string.msg_one_visible)
            s
        } else s.copy(hiddenTopics = if (visible) s.hiddenTopics - id else s.hiddenTopics + id)
    }

    private val _keywordIdeas = MutableStateFlow<KeywordIdeas>(KeywordIdeas.Idle)
    /** Keywords suggested from live headlines for a topic that isn't a preset. */
    val keywordIdeas: StateFlow<KeywordIdeas> = _keywordIdeas

    /** Reads the latest Google News headlines for [topic] and suggests the names that recur. */
    fun suggestKeywords(topic: String) {
        val q = topic.trim()
        if (q.length < 2) return
        _keywordIdeas.value = KeywordIdeas.Loading(q)
        viewModelScope.launch {
            val ideas = runCatching {
                val url = TopicRegistry.googleNewsSearchUrl(q, TopicRegistry.country(settings.value.edition.country))
                val feed = news.openwire.data.remote.GoogleNewsRssSource().fetchFeed(url)
                news.openwire.domain.engine.KeywordMiner.fromHeadlines(q, feed.items.map { it.title })
            }.getOrNull()
            _keywordIdeas.value = if (ideas.isNullOrEmpty()) KeywordIdeas.Failed(q) else KeywordIdeas.Ready(q, ideas)
        }
    }

    fun clearKeywordIdeas() { _keywordIdeas.value = KeywordIdeas.Idle }

    /** Feeds a topic carries of its own: suggested outlets and found sources added for it. */
    fun topicOwnFeeds(topicId: String): List<FeedSource> = settings.value.customFeeds.filter { it.topics == listOf(topicId) && (it.id.startsWith("topic_") || it.id.startsWith("tfound_")) }

    private fun topicFeeds(
        topicId: String, label: String, words: List<String>,
        outlets: List<news.openwire.domain.engine.TopicGraph.Outlet>, found: List<news.openwire.data.remote.SourceFinder.Found>,
    ): List<FeedSource> {
        val country = TopicRegistry.country(settings.value.edition.country)
        val query = (words.ifEmpty { listOf(label) }).take(6).joinToString(" OR ") { if (' ' in it) "\"$it\"" else it }
        val stamp = clock().toString().takeLast(4)
        return outlets.map { o ->
            FeedSource(
                id = "topic_${o.domain.replace(Regex("[^a-z0-9]"), "_")}_$stamp",
                name = o.name, url = TopicRegistry.googleNewsSearchUrl("site:${o.domain} ($query) when:7d", country),
                domain = o.domain, topics = listOf(topicId), maxArticles = 8, category = "Custom", isCustom = true,
            )
        } + found.map { f ->
            FeedSource(
                id = "tfound_${f.domain.replace(Regex("[^a-z0-9]"), "_")}_$stamp",
                name = f.name, url = f.url, domain = f.domain, topics = listOf(topicId), maxArticles = 8, category = "Custom", isCustom = true,
            )
        }
    }

    fun addTopic(
        label: String, keywords: String, sources: List<String>,
        outlets: List<news.openwire.domain.engine.TopicGraph.Outlet> = emptyList(),
        found: List<news.openwire.data.remote.SourceFinder.Found> = emptyList(),
    ): Boolean = try {
        val words = TopicRegistry.parseCommaKeywords(keywords)
        val topic = TopicRegistry.newCustomTopic(label, words, sources, settings.value.edition, clock())
        val feeds = topicFeeds(topic.id, label, words, outlets, found)
        settingsRepo.update { s -> s.copy(customTopics = s.customTopics + topic, topicOrder = s.topicOrder?.plus(topic.id), customFeeds = s.customFeeds + feeds) }
        _message.value = tr(R.string.msg_added_topic, topic.label)
        true
    } catch (e: IllegalArgumentException) {
        _message.value = e.message
        false
    }

    /** Saves an edited topic in place (same id, so its position, alerts and widgets stay). */
    fun updateTopic(
        id: String, label: String, keywords: String, sources: List<String>,
        outlets: List<news.openwire.domain.engine.TopicGraph.Outlet>, found: List<news.openwire.data.remote.SourceFinder.Found>,
    ): Boolean = try {
        val words = TopicRegistry.parseCommaKeywords(keywords)
        val fresh = TopicRegistry.newCustomTopic(label, words, sources, settings.value.edition, clock()).copy(id = id)
        val keep = topicOwnFeeds(id)
        val keepDomains = (outlets.map { it.domain } + found.map { it.domain }).toSet()
        val stay = keep.filter { it.domain in keepDomains }
        val add = topicFeeds(id, label, words, outlets.filter { o -> stay.none { it.domain == o.domain } }, found.filter { f -> stay.none { it.domain == f.domain } })
        settingsRepo.update { s ->
            s.copy(
                customTopics = s.customTopics.map { if (it.id == id) fresh else it },
                customFeeds = s.customFeeds.filterNot { f -> keep.any { it.id == f.id } && f !in stay } + add,
            )
        }
        _message.value = tr(R.string.msg_saved_topic, fresh.label)
        true
    } catch (e: IllegalArgumentException) {
        _message.value = e.message
        false
    }

    fun renameTopic(id: String, label: String) {
        val clean = label.trim()
        if (clean.isEmpty()) return
        settingsRepo.update { s -> s.copy(customTopics = s.customTopics.map { if (it.id == id) it.copy(label = clean) else it }) }
    }

    /** The topic being edited (Settings › Topics › Edit). */
    val editingTopic = MutableStateFlow<news.openwire.domain.model.Topic?>(null)

    private val _popularNow = MutableStateFlow<List<String>>(emptyList())
    /** Names in today's top headlines for the edition, refreshed each time New topic opens. */
    val popularNow: StateFlow<List<String>> = _popularNow

    private val _nameIdeas = MutableStateFlow<List<String>>(emptyList())
    /** Topic names in today's news that complete what's being typed ("Gal" → "Galaxy S27", "Galatasaray"). */
    val nameIdeas: StateFlow<List<String>> = _nameIdeas
    private var nameJob: kotlinx.coroutines.Job? = null

    fun suggestNames(typed: String) {
        nameJob?.cancel()
        val q = typed.trim()
        if (q.length < 2) { _nameIdeas.value = emptyList(); return }
        nameJob = viewModelScope.launch {
            kotlinx.coroutines.delay(350)
            val c = TopicRegistry.searchCountryFor(listOf(q), settings.value.edition)
            val titles = runCatching {
                news.openwire.data.remote.GoogleNewsRssSource().fetchFeed(TopicRegistry.googleNewsSearchUrl("$q when:7d", c)).items.map { it.title.substringBeforeLast(" - ") }
            }.getOrDefault(emptyList())
            val ql = q.lowercase()
            val counts = HashMap<String, Int>()
            titles.forEach { t -> news.openwire.domain.engine.KeywordMiner.terms(t, emptySet()).forEach { n ->
                if (n.lowercase().split(' ').any { w -> w.startsWith(ql) } || n.lowercase().startsWith(ql)) counts[n] = (counts[n] ?: 0) + 1
            } }
            _nameIdeas.value = counts.entries.sortedByDescending { it.value }.map { it.key }.distinctBy { it.lowercase() }.take(5)
        }
    }

    fun loadPopular() {
        viewModelScope.launch {
            val c = TopicRegistry.country(settings.value.edition.country)
            val names = runCatching {
                val feed = news.openwire.data.remote.GoogleNewsRssSource().fetchFeed("https://news.google.com/rss?${c.query}")
                news.openwire.domain.engine.KeywordMiner.fromHeadlines("", feed.items.map { it.title }, limit = 10)
            }.getOrNull()
            if (!names.isNullOrEmpty()) _popularNow.value = names
        }
    }

    fun deleteTopic(id: String) = settingsRepo.update { s ->
        s.copy(
            customTopics = s.customTopics.filterNot { it.id == id },
            hiddenTopics = s.hiddenTopics - id,
            topicOrder = s.topicOrder?.minus(id),
            notifyTopics = s.notifyTopics - id,
            customFeeds = s.customFeeds.map { f -> f.copy(topics = f.topics - id) },
        )
    }

    fun resetTopics() = settingsRepo.update { it.copy(customTopics = emptyList(), hiddenTopics = emptySet(), topicOrder = null, edition = LocalEdition.DEFAULT) }

    // ---- Sources ----

    fun setSourceEnabled(source: FeedSource, enabled: Boolean) = settingsRepo.update { s ->
        val key = SourceLibrary.sourceKey(source)
        s.copy(
            disabledSources = if (enabled) s.disabledSources - key else s.disabledSources + key,
            customFeeds = s.customFeeds.map { if (it.url == source.url) it.copy(enabled = enabled) else it },
        )
    }

    fun setGroupEnabled(sources: List<FeedSource>, enabled: Boolean) = sources.forEach { setSourceEnabled(it, enabled) }

    /** Verifies the feed with the same fetch path the reader uses, then adds it. */
    fun addSource(name: String, url: String, topics: List<String>, quota: Int, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            var clean = url.trim().let { if (!it.startsWith("http") && news.openwire.domain.engine.FeedDiscovery.looksLikeSite(it)) "https://$it" else it }
            try { SourceLibrary.validateFeedUrl(clean) } catch (e: IllegalArgumentException) { _message.value = e.message; onDone(false); return@launch }
            var check = repository.verifyFeed(clean)
            if (!check.ok) {
                // A website rather than a feed address: find the site's own feed (or its stories via Google News).
                val site = news.openwire.domain.engine.FeedDiscovery.domainOf(clean)
                val s0 = settings.value
                val found = if (site == null || finder == null) null else kotlinx.coroutines.withTimeoutOrNull(30_000) {
                    var last: List<news.openwire.data.remote.SourceFinder.Found> = emptyList()
                    finder.search(site, news.openwire.domain.engine.Languages.effective(s0.language), s0.edition.country).collect { last = it }
                    last.firstOrNull { it.domain == site || it.domain.endsWith(".$site") || site.endsWith(".${it.domain}") }
                }
                if (found == null) { _message.value = tr(R.string.msg_feed_failed, check.error ?: tr(R.string.no_stories)); onDone(false); return@launch }
                clean = found.url
                check = news.openwire.data.repository.FeedCheck(ok = true, count = found.count, title = found.name, newestAt = found.newestAt)
            }
            try {
                settingsRepo.update { s ->
                    s.copy(customFeeds = SourceLibrary.addCustomFeed(s.customFeeds, name.ifBlank { check.title.orEmpty() }, clean, topics, quota, clock()))
                }
                _message.value = tr(R.string.msg_added_feed, name.ifBlank { check.title ?: clean }, check.count)
                onDone(true)
            } catch (e: IllegalArgumentException) {
                _message.value = e.message
                onDone(false)
            }
        }
    }

    /** Adds a found source to the right tabs for its language, in one tap. */
    fun addFound(f: news.openwire.data.remote.SourceFinder.Found) {
        val s0 = settings.value
        if (s0.customFeeds.any { it.url == f.url }) return
        val app = news.openwire.domain.engine.Languages.effective(s0.language)
        val topics = news.openwire.domain.engine.FeedDiscovery.topicsFor(f.language, app, s0.edition.country)
        settingsRepo.update { s ->
            s.copy(customFeeds = s.customFeeds + FeedSource(
                id = "found_${f.domain.replace(Regex("[^a-z0-9]"), "_")}_${clock().toString().takeLast(5)}",
                name = f.name, url = f.url, domain = f.domain, topics = topics, maxArticles = 8, category = "Custom", isCustom = true,
            ))
        }
        val where = topicsFor(s0).filter { it.id in topics }.joinToString(" · ") { it.label }
        _message.value = tr(R.string.msg_added_to, f.name, where)
    }

    // ---- Sources by country ----

    /** Outlets of a country (or, for "Global", the main countries in Editrove's language), by section. */
    sealed interface Directory {
        data object Idle : Directory
        data object Loading : Directory
        data class Ready(val sections: Map<news.openwire.data.remote.SourceDirectory.Section, List<news.openwire.data.remote.SourceDirectory.Outlet>>) : Directory
        data object Failed : Directory
    }

    private val directory = news.openwire.data.remote.SourceDirectory()
    private val _directoryState = MutableStateFlow<Directory>(Directory.Idle)
    val directoryState: StateFlow<Directory> = _directoryState
    private var directoryJob: kotlinx.coroutines.Job? = null

    /** [country] null = Global; [section] null = all sections. */
    fun loadDirectory(country: String?, section: news.openwire.data.remote.SourceDirectory.Section?) {
        directoryJob?.cancel()
        _directoryState.value = Directory.Loading
        directoryJob = viewModelScope.launch {
            val app = news.openwire.domain.engine.Languages.effective(settings.value.language)
            val countries = if (country != null) listOf(TopicRegistry.country(country))
            else TopicRegistry.COUNTRIES.filter { it.language == app }.take(3).ifEmpty { TopicRegistry.COUNTRIES.take(3) }
            val sections = section?.let(::listOf) ?: news.openwire.data.remote.SourceDirectory.Section.entries
            val found = runCatching { directory.outlets(countries, sections) }.getOrDefault(emptyMap())
            _directoryState.value = if (found.isEmpty()) Directory.Failed else Directory.Ready(found)
        }
    }

    /** True when an outlet's site is already one of the reader's sources. */
    fun hasOutlet(domain: String): Boolean {
        val s = settings.value
        return s.customFeeds.any { it.domain.equals(domain, true) || it.url.contains("site:$domain") || it.url.contains("site%3A$domain") }
    }

    /** Adds the chosen outlets, each to the tab for its section (general news: the national tab, or International). */
    fun addDirectoryOutlets(outlets: List<news.openwire.data.remote.SourceDirectory.Outlet>, into: List<String> = emptyList()) {
        if (outlets.isEmpty()) return
        val s0 = settings.value
        val app = news.openwire.domain.engine.Languages.effective(s0.language)
        settingsRepo.update { s ->
            val add = outlets.filter { o -> s.customFeeds.none { it.url == directory.feedUrl(o) } }.map { o ->
                val lang = TopicRegistry.country(o.country).hl.substringBefore('-')
                // Topics picked under "Weave into topics" win; otherwise the outlet's own section.
                val topics = if (into.isNotEmpty()) into else when (o.section) {
                    news.openwire.data.remote.SourceDirectory.Section.GENERAL ->
                        if (o.country == s.edition.country) news.openwire.domain.engine.FeedDiscovery.topicsFor(lang, app, o.country)
                        else listOfNotNull("INTERNATIONAL", "TOP".takeIf { lang == app })
                    else -> listOf(o.section.topicId)
                }
                FeedSource(
                    id = "dir_${o.section.name.lowercase()}_${o.domain.replace(Regex("[^a-z0-9]"), "_")}_${clock().toString().takeLast(4)}",
                    name = o.name, url = directory.feedUrl(o), domain = o.domain, topics = topics, maxArticles = 8, category = "Custom", isCustom = true,
                )
            }
            s.copy(customFeeds = s.customFeeds + add)
        }
        _message.value = tr(R.string.msg_added_sources, outlets.size)
    }

    // ---- Topics own their sources (one link: a source's topics) ----

    /** A source not yet in the library, to be added with a topic when it's saved. */
    data class NewSource(val name: String, val domain: String, val lang: String, val country: String?, val url: String? = null)

    /** The library's sources that feed [topicId]. */
    fun sourcesOf(topicId: String): List<FeedSource> = library.value.filter { s -> !s.isPrimary && s.topics.any { it.equals(topicId, true) } }

    /** Sets the topics a source feeds: a custom feed's own list, or a built-in source's override. */
    fun setSourceTopics(src: FeedSource, topics: List<String>) = settingsRepo.update { s -> withTopics(s, src, topics.distinct()) }

    private fun withTopics(s: UserSettings, src: FeedSource, topics: List<String>): UserSettings {
        val own = s.customFeeds.indexOfFirst { it.url == src.url }
        return if (own >= 0) s.copy(customFeeds = s.customFeeds.toMutableList().also { it[own] = it[own].copy(topics = topics) })
        else {
            val key = SourceLibrary.sourceKey(src)
            val original = catalog().firstOrNull { SourceLibrary.sourceKey(it) == key }?.topics.orEmpty()
            s.copy(sourceTopics = if (topics == original) s.sourceTopics - key else s.sourceTopics + (key to topics))
        }
    }

    /**
     * Creates or saves a topic and its sources in one go. [linked] are library source ids that
     * should feed it (every other library source stops feeding it); [added] are new outlets
     * and feeds, added to the library for it. In BOTH mode an outlet's feed keeps to the
     * keywords; in SOURCES mode it carries everything the outlet publishes.
     */
    fun saveTopic(
        editingId: String?, label: String, keywords: List<String>, mode: TopicRegistry.TopicMode,
        linked: Set<String>, added: List<NewSource>,
    ): Boolean = try {
        val words = if (mode == TopicRegistry.TopicMode.SOURCES) emptyList() else keywords
        val base = TopicRegistry.newCustomTopic(label, words, emptyList(), settings.value.edition, clock(), mode)
        val topic = if (editingId != null) base.copy(id = editingId) else base
        val id = topic.id
        val useSources = mode != TopicRegistry.TopicMode.KEYWORDS
        val outletWords = if (mode == TopicRegistry.TopicMode.BOTH) words else emptyList()
        settingsRepo.update { s0 ->
            var s = s0
            // Topics list.
            s = if (editingId != null) s.copy(customTopics = s.customTopics.map { if (it.id == id) topic else it })
            else s.copy(customTopics = s.customTopics + topic, topicOrder = s.topicOrder?.plus(id))
            // Links of library sources.
            val lib = SourceLibrary.allSources(catalog(), s.customFeeds, s.sourceTopics).filter { !it.isPrimary }
            lib.forEach { src ->
                val want = useSources && src.id in linked
                val has = src.topics.any { it.equals(id, true) }
                if (want != has) s = withTopics(s, src, if (want) src.topics + id else src.topics.filterNot { it.equals(id, true) })
            }
            // Outlet feeds made for this topic follow its keywords and mode.
            s = s.copy(customFeeds = s.customFeeds.map { f ->
                if (f.id.startsWith("topic_") && f.topics == listOf(id) && "news.google.com" in f.url) {
                    val lang = news.openwire.domain.engine.Languages.feedLanguage(f.url) ?: "en"
                    f.copy(url = directory.siteFeed(f.domain, lang, null, outletWords))
                } else f
            })
            // New sources.
            if (useSources) {
                val stamp = clock().toString().takeLast(4)
                added.forEach { n ->
                    val url = n.url ?: directory.siteFeed(n.domain, n.lang, n.country, outletWords)
                    val existing = SourceLibrary.allSources(catalog(), s.customFeeds, s.sourceTopics).firstOrNull { it.url == url || (n.url == null && it.domain.equals(n.domain, true) && it.topics.contains(id)) }
                    s = if (existing != null) withTopics(s, existing, (existing.topics + id).distinct())
                    else s.copy(customFeeds = s.customFeeds + FeedSource(
                        id = "topic_${n.domain.lowercase().replace(Regex("[^a-z0-9]"), "_")}_$stamp", name = n.name, url = url, domain = n.domain,
                        topics = listOf(id), maxArticles = 8, category = "Custom", isCustom = true,
                    ))
                }
            }
            s
        }
        _message.value = tr(if (editingId != null) R.string.msg_saved_topic else R.string.msg_added_topic, topic.label)
        true
    } catch (e: IllegalArgumentException) {
        _message.value = e.message
        false
    }

    /** Topics chosen in advance when Add Source is opened from a topic on the Sources page. */
    val presetTopics = MutableStateFlow<List<String>>(emptyList())

    /**
     * Adds outlets picked by country: into the chosen topics (everything they publish), or, with
     * none chosen, each into the topic for the first section it appeared in (the national tab for
     * general news).
     */
    fun addListedOutlets(outlets: List<news.openwire.data.remote.SourceDirectory.Listed>, into: List<String>) {
        if (outlets.isEmpty()) return
        val stamp = clock().toString().takeLast(4)
        settingsRepo.update { s ->
            val have = SourceLibrary.allSources(catalog(), s.customFeeds, s.sourceTopics)
            var out = s
            outlets.forEach { o ->
                val topics = into.ifEmpty { listOf(o.sections.firstOrNull()?.topicId ?: TopicRegistry.NATIONAL_ID) }
                val url = directory.siteFeed(o.domain, o.lang, o.country)
                val existing = have.firstOrNull { it.url == url }
                out = if (existing != null) withTopics(out, existing, (existing.topics + topics).distinct())
                else out.copy(customFeeds = out.customFeeds + FeedSource(
                    id = "dir_${o.domain.lowercase().replace(Regex("[^a-z0-9]"), "_")}_$stamp", name = o.name, url = url, domain = o.domain,
                    topics = topics, maxArticles = 8, category = "Custom", isCustom = true,
                ))
            }
            out
        }
        _message.value = tr(R.string.msg_added_sources, outlets.size)
    }

    /** One row per outlet for "Browse by country" (the bundled main media plus today's Google News). */
    sealed interface Outlets {
        data object Loading : Outlets
        data class Ready(val list: List<news.openwire.data.remote.SourceDirectory.Listed>) : Outlets
        data object Failed : Outlets
    }
    private val _outlets = MutableStateFlow<Outlets>(Outlets.Loading)
    val outlets: StateFlow<Outlets> = _outlets
    private var outletsJob: kotlinx.coroutines.Job? = null

    fun loadOutlets(code: String) {
        outletsJob?.cancel()
        _outlets.value = Outlets.Loading
        outletsJob = viewModelScope.launch {
            val list = runCatching { directory.listed(code) }.getOrDefault(emptyList())
            _outlets.value = if (list.isEmpty()) Outlets.Failed else Outlets.Ready(list)
        }
    }

    /** A few live headlines from what a topic is set up to read, before it's saved. */
    data class PreviewItem(val source: String, val title: String)
    private val _preview = MutableStateFlow<List<PreviewItem>?>(null)
    val preview: StateFlow<List<PreviewItem>?> = _preview
    private var previewJob: kotlinx.coroutines.Job? = null

    fun previewTopic(label: String, keywords: List<String>, mode: TopicRegistry.TopicMode, linked: Set<String>, added: List<NewSource>) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            kotlinx.coroutines.delay(700)
            _preview.value = null
            val urls = buildList {
                if (mode != TopicRegistry.TopicMode.SOURCES && label.isNotBlank()) {
                    TopicRegistry.newCustomTopic(label, keywords, emptyList(), settings.value.edition, 0L, mode).liveUrl?.let { add(it to "Google News") }
                }
                if (mode != TopicRegistry.TopicMode.KEYWORDS) {
                    val words = if (mode == TopicRegistry.TopicMode.BOTH) keywords else emptyList()
                    library.value.filter { it.id in linked }.take(4).forEach { add(it.url to it.name) }
                    added.take(4).forEach { n -> add((n.url ?: directory.siteFeed(n.domain, n.lang, n.country, words)) to n.name) }
                }
            }
            if (urls.isEmpty()) { _preview.value = emptyList(); return@launch }
            val rss = news.openwire.data.remote.GoogleNewsRssSource()
            val items = urls.map { (u, name) ->
                async { runCatching { rss.fetchFeed(u).items.take(4).map { PreviewItem(it.sourceName ?: name, it.title.substringBeforeLast(" - ")) } }.getOrDefault(emptyList()) }
            }.awaitAll()
            // Interleaved, so every source shows.
            val out = mutableListOf<PreviewItem>()
            for (i in 0 until 4) items.forEach { l -> l.getOrNull(i)?.let(out::add) }
            _preview.value = out.distinctBy { it.title }.take(8)
        }
    }

    // ---- Topic suggestions (keywords and outlets, from live headlines) ----

    data class TopicSuggest(val keywords: List<String> = emptyList(), val outlets: List<news.openwire.domain.engine.TopicGraph.Outlet> = emptyList(), val loading: Boolean = false)

    private val _topicSuggest = MutableStateFlow(TopicSuggest())
    val topicSuggest: StateFlow<TopicSuggest> = _topicSuggest
    private val seedCache = java.util.concurrent.ConcurrentHashMap<String, List<news.openwire.domain.engine.TopicGraph.Headline>>()
    private var suggestJob: kotlinx.coroutines.Job? = null

    /**
     * Re-reads the topic's seeds (its name and keywords): each new seed's live headlines are
     * fetched once, and keywords and outlets are scored across all of them.
     */
    fun updateTopicSeeds(name: String, keywords: List<String>) {
        val seeds = (listOf(name) + keywords).map { it.trim() }.filter { it.length >= 2 }.distinctBy { it.lowercase() }.take(10)
        suggestJob?.cancel()
        if (seeds.isEmpty()) { _topicSuggest.value = TopicSuggest(); return }
        suggestJob = viewModelScope.launch {
            val missing = seeds.filter { !seedCache.containsKey(it.lowercase()) }
            if (missing.isNotEmpty()) _topicSuggest.value = _topicSuggest.value.copy(loading = true)
            // In the topic's own language: Arabic seeds search an Arabic edition, not the reader's English one.
            val country = TopicRegistry.searchCountryFor(seeds, settings.value.edition)
            kotlinx.coroutines.coroutineScope {
                missing.map { k ->
                    async {
                        val heads = runCatching {
                            news.openwire.data.remote.GoogleNewsRssSource().fetchFeed(TopicRegistry.googleNewsSearchUrl("$k when:7d", country)).items.map { item ->
                                news.openwire.domain.engine.TopicGraph.Headline(
                                    item.title.substringBeforeLast(" - "), item.sourceName,
                                    item.source?.let { news.openwire.domain.engine.FeedDiscovery.domainOf(it) },
                                )
                            }
                        }.getOrDefault(emptyList())
                        seedCache[k.lowercase()] = heads
                    }
                }.forEach { it.await() }
            }
            val map = seeds.associateWith { seedCache[it.lowercase()].orEmpty() }
            val sug = news.openwire.domain.engine.TopicGraph.suggest(map, keywords + name)
            _topicSuggest.value = TopicSuggest(sug.keywords, sug.outlets, loading = false)
        }
    }

    fun removeFound(url: String) = settingsRepo.update { s -> s.copy(customFeeds = s.customFeeds.filterNot { it.url == url }) }

    fun deleteSource(id: String) = settingsRepo.update { s -> s.copy(customFeeds = s.customFeeds.filterNot { it.id == id }) }

    fun resetSources() = settingsRepo.update { it.copy(customFeeds = emptyList(), disabledSources = emptySet(), removedSources = emptySet()) }

    /** "Check enabled feeds" audit: fetches every enabled direct source, four at a time. */
    fun checkEnabledFeeds() {
        val targets = library.value.filter { it.enabled && !it.isPrimary }
        _checks.value = targets.associate { SourceLibrary.sourceKey(it) to null }
        val gate = Semaphore(4)
        viewModelScope.launch {
            targets.map { src ->
                async {
                    val r = gate.withPermit { repository.verifyFeed(src.url) }
                    _checks.update { it + (SourceLibrary.sourceKey(src) to r) }
                }
            }.awaitAll()
            val failed = _checks.value.values.count { it?.ok == false }
            _message.value = if (failed == 0) tr(R.string.msg_feeds_ok, targets.size) else tr(R.string.msg_feeds_failed, failed, targets.size)
        }
    }

    // ---- Paywall rules ----

    fun setRule(domain: String, strategy: Strategy, label: String = "") {
        val d = registry.normalizeDomain(domain.trim())
        if (d.isEmpty()) { _message.value = tr(R.string.msg_enter_domain); return }
        registry.setDomainRule(d, strategy, "custom", label.ifBlank { registry.getRule(d).label.orEmpty() })
        _rules.value = registry.getAllRules()
    }

    fun resetRule(domain: String) {
        registry.deleteDomainRule(domain)
        _rules.value = registry.getAllRules()
    }

    fun resetAllRules() {
        registry.resetToDefaults()
        _rules.value = registry.getAllRules()
    }

    // ---- Reader services (fallback chain) ----

    private val _serviceStatus = MutableStateFlow<Map<Strategy, news.openwire.data.remote.ServiceHealth.Status?>>(emptyMap())
    /** Strategy → last check (null while checking). */
    val serviceStatus: StateFlow<Map<Strategy, news.openwire.data.remote.ServiceHealth.Status?>> = _serviceStatus.asStateFlow()

    fun checkServices() {
        val h = health ?: return
        val all = news.openwire.domain.engine.BypassServices.ALL
        _serviceStatus.value = all.associate { it.strategy to null }
        all.forEach { svc ->
            viewModelScope.launch { _serviceStatus.update { it + (svc.strategy to h.check(svc.strategy, force = true)) } }
        }
    }

    fun setServiceEnabled(strategy: Strategy, enabled: Boolean) = settingsRepo.update { s ->
        s.copy(disabledServices = if (enabled) s.disabledServices - strategy else s.disabledServices + strategy)
    }

    // ---- Notifications / preferences ----

    fun setNotificationsEnabled(on: Boolean) = settingsRepo.update { it.copy(notificationsEnabled = on) }
    fun setNotifyTopic(id: String, on: Boolean) = settingsRepo.update { s -> s.copy(notifyTopics = if (on) s.notifyTopics + id else s.notifyTopics - id) }
    fun setSortMode(mode: news.openwire.domain.model.SortMode) = settingsRepo.update { it.copy(sortMode = mode) }
    fun setUnfoldedLayout(layout: news.openwire.domain.model.UnfoldedLayout) = settingsRepo.update { it.copy(unfoldedLayout = layout) }
    fun setSplitDirection(d: news.openwire.domain.layout.SplitDirection) = settingsRepo.update { it.copy(split = it.split.copy(direction = d)) }
    fun setBriefing(transform: (news.openwire.domain.model.BriefingPrefs) -> news.openwire.domain.model.BriefingPrefs) =
        settingsRepo.update { it.copy(briefing = transform(it.briefing)) }
    fun setAutoCheckUpdates(on: Boolean) = settingsRepo.update { it.copy(autoCheckUpdates = on) }
    fun setAutoInstallUpdates(on: Boolean) = settingsRepo.update { it.copy(autoInstallUpdates = on) }
    fun setPersonalize(on: Boolean) = settingsRepo.update { it.copy(personalize = on) }
    fun setRefreshMinutes(m: Int) = settingsRepo.update { it.copy(refreshMinutes = news.openwire.domain.engine.validRefresh(m)) }
    fun setBreakingEnabled(on: Boolean) = settingsRepo.update { it.copy(breakingEnabled = on) }

    /** The Headlines Brief: the digest notification on a clock. */
    fun setHeadlineBrief(transform: (news.openwire.domain.model.HeadlineBriefPrefs) -> news.openwire.domain.model.HeadlineBriefPrefs) =
        settingsRepo.update { it.copy(headlineBrief = transform(it.headlineBrief)) }

    fun setRealtimeAlerts(on: Boolean) = settingsRepo.update { it.copy(realtimeAlerts = on) }

    /** Alerts from one followed writer, account or opinion topic, on or off (Notification Hub). */
    fun setOpinionMuted(key: String, muted: Boolean) = settingsRepo.update { s -> s.copy(opinionMuted = if (muted) s.opinionMuted + key else s.opinionMuted - key) }
    fun toggleBreakingOutlet(key: String) = settingsRepo.update { s ->
        s.copy(breakingOutlets = if (key in s.breakingOutlets) s.breakingOutlets - key else s.breakingOutlets + key)
    }
    fun setBackgroundRefresh(on: Boolean) = settingsRepo.update { it.copy(backgroundRefresh = on) }

    // ---- Backup ----

    fun exportJson(): String = SettingsCodec.export(
        settings.value,
        registry.getAllRules().filterValues { it.isCustom },
        allTopics.value,
        Instant.ofEpochMilli(clock()).toString(),
    )

    /** Called after a successful import (an imported setup counts as onboarded). */
    var onImported: () -> Unit = {}

    fun importJson(text: String) {
        try {
            val r = SettingsCodec.import(text, settings.value)
            settingsRepo.replace(r.settings)
            r.paywallRules.forEach { (d, rule) -> registry.setDomainRule(d, rule.strategy, rule.paywall ?: "custom", rule.label.orEmpty()) }
            _rules.value = registry.getAllRules()
            onImported()
            _message.value = (listOf(tr(R.string.msg_imported)) + r.notes).joinToString(" ")
        } catch (e: IllegalArgumentException) {
            _message.value = e.message
        }
    }

    fun resetEverything() {
        settingsRepo.replace(UserSettings())
        resetAllRules()
        _message.value = tr(R.string.msg_reset_all)
    }
}

sealed interface KeywordIdeas {
    data object Idle : KeywordIdeas
    data class Loading(val topic: String) : KeywordIdeas
    data class Ready(val topic: String, val keywords: List<String>) : KeywordIdeas
    data class Failed(val topic: String) : KeywordIdeas
}
