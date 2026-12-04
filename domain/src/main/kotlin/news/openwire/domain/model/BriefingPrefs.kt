// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.model

/** How much of each story the audio briefing reads. */
enum class BriefingDetail(val label: String) { HEADLINES("Headlines"), SUMMARIES("Summaries"), FULL("Full articles") }

/** Audio briefing preferences (Settings › Audio briefing). */
data class BriefingPrefs(
    /** On-device TTS voice name; null = the system default voice. */
    val voice: String? = null,
    /** Speech rate multiplier (1.0 = normal). */
    val speed: Float = 1.0f,
    /** Number of stories in a briefing. */
    val count: Int = 8,
    val detail: BriefingDetail = BriefingDetail.HEADLINES,
    /** Opening cue 1–4, or 0 for none. */
    val openingCue: Int = 1,
    /** Play the transition sting between stories. */
    val stings: Boolean = true,
    /** Scheduled briefings (Morning / Afternoon / Evening), each off until the reader turns it on. */
    val slots: List<BriefingSlot> = BriefingSlot.DEFAULTS,
    /** Speech engine package to read with; null = automatic (Google's, else Editrove's voice, else the phone's). */
    val engine: String? = null,
    /** How the narrator presents the briefing (its words, not its voice). */
    val presenter: Presenter = Presenter.ANCHOR,
    /**
     * The voice chosen for each language ("en" → "en-us-x-iom-local", "ar" → …), so an English
     * and an Arabic voice can both be kept. [voice] is the last one chosen (older settings had only it).
     */
    val voices: Map<String, String> = emptyMap(),
    /** The language briefings are read in; null = automatic (Editrove's, or Arabic when most stories are). */
    val language: String? = null,
) {
    /** The voice chosen for [lang], if any: its own choice, else the older single choice (used only if it is a voice in [lang]). */
    fun voiceFor(lang: String): String? = voices[lang] ?: voice


    companion object {
        val SPEEDS = listOf(0.8f, 0.9f, 1.0f, 1.1f, 1.25f, 1.5f, 1.75f, 2.0f)
        val COUNTS = listOf(3, 5, 8, 10, 12, 15, 20)
        /** Opening cues bundled with the app. */
        const val CUE_COUNT = 11
    }
}

/** A scheduled briefing: a notification at [minuteOfDay] that plays the latest briefing. */
data class BriefingSlot(val kind: Kind, val enabled: Boolean, val minuteOfDay: Int) {
    enum class Kind(val label: String) { MORNING("Morning Briefing"), AFTERNOON("Afternoon Briefing"), EVENING("Evening Briefing") }

    val hour: Int get() = minuteOfDay / 60
    val minute: Int get() = minuteOfDay % 60

    companion object {
        val DEFAULTS = listOf(
            BriefingSlot(Kind.MORNING, false, 7 * 60),
            BriefingSlot(Kind.AFTERNOON, false, 12 * 60 + 30),
            BriefingSlot(Kind.EVENING, false, 18 * 60),
        )

        /** "MORNING:1:420,AFTERNOON:0:750,…" — compact storage form. */
        fun encode(slots: List<BriefingSlot>) = slots.joinToString(",") { "${it.kind.name}:${if (it.enabled) 1 else 0}:${it.minuteOfDay}" }

        fun decode(raw: String?): List<BriefingSlot> {
            val parsed = raw.orEmpty().split(',').mapNotNull { part ->
                val f = part.split(':')
                val kind = Kind.entries.firstOrNull { it.name == f.getOrNull(0) } ?: return@mapNotNull null
                BriefingSlot(kind, f.getOrNull(1) == "1", f.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 24 * 60 - 1) ?: return@mapNotNull null)
            }
            return DEFAULTS.map { d -> parsed.firstOrNull { it.kind == d.kind } ?: d }
        }
    }
}

/** The narrator's editorial style: which openings, hand-offs and sign-offs it uses. */
enum class Presenter {
    /** A traditional broadcast anchor: greeting, date, measured hand-offs. */
    ANCHOR,
    /** A contemporary digital-news presenter: brisk and current. */
    MODERN,
    /** A professional correspondent: concise and information-first. */
    CORRESPONDENT,
    /** A friendly host speaking directly to the listener. */
    CONVERSATIONAL,
}
