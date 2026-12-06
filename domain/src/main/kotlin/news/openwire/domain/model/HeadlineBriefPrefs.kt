// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.model

/**
 * The Headlines Brief: one notification carrying the day's headlines, delivered at times the
 * reader sets.
 *
 * It is not the topic alert, which fires when a particular story appears. This is a digest on a
 * clock: a fixed number of headlines, gathered and sent together, up to four times a day. A
 * reader who wants the news at breakfast and at six, and nothing in between, is asking for
 * this rather than for alerts.
 */
data class HeadlineBriefPrefs(
    /** Off until the reader turns it on, like every other notification in the app. */
    val enabled: Boolean = false,
    /** How many headlines go in it: 4, 8 or 12. */
    val count: Int = COUNTS[1],
    /** Which topic it draws from; "TOP" is Top Stories. */
    val topicId: String = "TOP",
    /** Up to four deliveries a day, each with its own time and its own switch. */
    val slots: List<BriefDelivery> = BriefDelivery.DEFAULTS,
) {
    val times: List<BriefDelivery> get() = slots.filter { it.enabled }

    companion object {
        val COUNTS = listOf(4, 8, 12)
        const val MAX_SLOTS = 4
    }
}

/** One delivery of the Headlines Brief: a time of day, and whether it is on. */
data class BriefDelivery(val index: Int, val enabled: Boolean, val minuteOfDay: Int) {
    val hour: Int get() = minuteOfDay / 60
    val minute: Int get() = minuteOfDay % 60

    companion object {
        /** Morning, midday, early evening, night — the first one on when the brief is switched on. */
        val DEFAULTS = listOf(
            BriefDelivery(0, true, 7 * 60 + 30),
            BriefDelivery(1, false, 12 * 60 + 30),
            BriefDelivery(2, false, 17 * 60 + 30),
            BriefDelivery(3, false, 21 * 60),
        )

        /** "0:1:450,1:0:750,…" — compact storage form, as the briefing slots use. */
        fun encode(slots: List<BriefDelivery>) =
            slots.joinToString(",") { "${it.index}:${if (it.enabled) 1 else 0}:${it.minuteOfDay}" }

        fun decode(raw: String?): List<BriefDelivery> {
            val parsed = raw.orEmpty().split(',').mapNotNull { part ->
                val f = part.split(':')
                val i = f.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                if (i !in 0 until HeadlineBriefPrefs.MAX_SLOTS) return@mapNotNull null
                BriefDelivery(i, f.getOrNull(1) == "1", f.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 24 * 60 - 1) ?: return@mapNotNull null)
            }
            return DEFAULTS.map { d -> parsed.firstOrNull { it.index == d.index } ?: d }
        }
    }
}
