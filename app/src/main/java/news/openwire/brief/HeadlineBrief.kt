// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.brief

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import news.openwire.EditroveActivity
import news.openwire.OpenWireApp
import news.openwire.R
import news.openwire.domain.model.BriefDelivery
import news.openwire.domain.model.HeadlineBriefPrefs
import news.openwire.i18n.tr
import news.openwire.widget.WidgetData

/**
 * The Headlines Brief: one notification carrying the day's headlines, at the times the reader
 * set.
 *
 * It is a digest, not an alert. Topic alerts fire when a particular story turns up; this one
 * waits for the clock, gathers four, eight or twelve headlines and sends them together, so a
 * reader can have the news at breakfast and at six and nothing in between.
 *
 * The card is drawn by the app rather than by Android's own notification templates: the
 * masthead, a rule, and the headlines numbered down the page. Every piece of its text is drawn
 * here into a glyph mask and tinted by the layout, because the shade runs in another process
 * and cannot load the app's fonts — which is the only way the headlines can appear in the face
 * the reader chose in Settings › Appearance. It is the same method the home-screen widget uses.
 */
object HeadlineBrief {

    /**
     * The channel carries the brief's own sound. A channel keeps whatever sound it was made
     * with for as long as it exists — Android will not let an app change it afterwards — so a
     * new tone means a new channel and the old one deleted.
     */
    const val CHANNEL = "headline_brief_v3"
    private val OLD_CHANNELS = listOf("headline_brief_v1", "headline_brief_v2")
    private const val ACTION = "news.editrove.HEADLINE_BRIEF"
    private const val EXTRA_SLOT = "slot"
    private const val NOTIFICATION_ID = 4500
    private const val GROUP = "editrove_headline_brief"
    /**
     * Headlines to a card. Three, not four: a headline given as many lines as it needs can run
     * to three of them, and four such rows with the newsroom under each overrun the height
     * Android allows an expanded notification — the last row is then simply not drawn.
     */
    private const val PAGE = 3
    /** Twelve headlines at three to a card, and the room to clear a longer brief's leftovers. */
    private const val MAX_PAGES = 4

    /** (Re)books every delivery that is on, and cancels the rest. */
    fun schedule(context: Context, prefs: HeadlineBriefPrefs) {
        // Here as well as at the post, so a new tone reaches the phone when the app next runs
        // rather than waiting for the first brief of the day to be sent with the old channel.
        ensureChannel(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        for (slot in prefs.slots) {
            val pi = alarmIntent(context, slot.index)
            am.cancel(pi)
            if (!prefs.enabled || !slot.enabled) continue
            val at = nextTime(slot, System.currentTimeMillis())
            // Exact where Android allows it, and within ten minutes where it does not: a digest
            // is worth waking the phone for, but not worth demanding a permission to do it.
            if (news.openwire.briefing.BriefingReminders.canExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, pi)
            }
        }
    }

    /** The next time (epoch ms) this delivery's clock time comes round. */
    fun nextTime(slot: BriefDelivery, now: Long): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, slot.hour); set(Calendar.MINUTE, slot.minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now + 5_000) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    private fun alarmIntent(context: Context, index: Int): PendingIntent = PendingIntent.getBroadcast(
        context, 4500 + index,
        Intent(context, HeadlineBriefReceiver::class.java).setAction(ACTION).putExtra(EXTRA_SLOT, index),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun slotOf(intent: Intent) = intent.getIntExtra(EXTRA_SLOT, -1)

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        OLD_CHANNELS.forEach { if (nm.getNotificationChannel(it) != null) nm.deleteNotificationChannel(it) }
        nm.createNotificationChannel(
            // Default importance: a digest the reader asked for at a time they chose should
            // arrive in the shade, not interrupt whatever they are doing.
            NotificationChannel(CHANNEL, tr(R.string.brief_notice_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = tr(R.string.brief_notice_channel_desc)
                // The brief's own sting, not the bell the topic alerts use: a digest that
                // arrives on a schedule should not sound like a story breaking.
                setSound(
                    news.openwire.notifications.Notifier.sound(context, R.raw.brief_headlines),
                    news.openwire.notifications.Notifier.SOUND_ATTRS,
                )
            },
        )
    }

    /** Gathers the headlines and posts the card. Called on the alarm, and from Settings to preview. */
    suspend fun post(context: Context, prefs: HeadlineBriefPrefs) {
        if (!news.openwire.notifications.Notifier.canPost(context)) return
        ensureChannel(context)
        // Freshen the topic if what is cached has gone stale, then take what is there: a brief
        // that is a few minutes old is worth far more than one that never arrives.
        runCatching { WidgetData.refreshIfStale(context, prefs.topicId, 10 * 60_000L) }
        val articles = runCatching { WidgetData.articles(context, prefs.topicId) }.getOrDefault(emptyList())
            .take(prefs.count)
        if (articles.isEmpty()) return

        val clock = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date())
        val d = context.resources.displayMetrics.density
        val rowPad = (6f * d).toInt()
        val row = rowLayout(context)

        fun header(v: RemoteViews) {
            v.setImageViewResource(R.id.notice_logo, if (isNight(context)) R.drawable.logo_cream else R.drawable.logo_ink)
            v.setTextViewText(R.id.notice_when, clock.uppercase())
        }

        // Every headline is given as many lines as it needs and is never cut short. The cost
        // is height, and the height of an expanded notification is Android's to decide, not
        // ours — past its limit a row simply is not drawn. So rather than shrink the type
        // until twelve headlines fit one card, the brief is delivered as several cards of
        // [PAGE] and grouped, which the shade stacks as one block. Eight headlines arrive as
        // two, twelve as three, and every one of them whole.
        val pages = articles.chunked(PAGE)

        fun card(page: List<news.openwire.domain.model.Article>, from: Int): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.notif_brief)
            header(v)
            v.removeAllViews(R.id.notice_items)
            page.forEachIndexed { i, a ->
                val r = RemoteViews(context.packageName, row)
                r.setViewPadding(R.id.row_root, 0, rowPad, 0, rowPad)
                // The numbering runs on across the cards, so the set reads as one brief.
                r.setTextViewText(R.id.row_num, "%02d".format(from + i + 1))
                r.setTextViewText(R.id.row_title, a.title)
                val src = (a.source ?: a.domain ?: "").uppercase()
                if (src.isBlank()) r.setViewVisibility(R.id.row_source, android.view.View.GONE)
                else r.setTextViewText(R.id.row_source, src)
                v.addView(R.id.notice_items, r)
            }
            return v
        }

        val open = PendingIntent.getActivity(
            context, 4530,
            Intent(context, EditroveActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EditroveActivity.EXTRA_TAB, "TODAY"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val nm = NotificationManagerCompat.from(context)
        val at = System.currentTimeMillis()
        try {
            // Posted last page first, and stamped so the first page is the newest. The shade
            // orders a group by when each card arrived and pays no attention to a sort key, so
            // posting in reading order puts the brief in the shade upside down — headline one
            // at the bottom.
            pages.indices.reversed().forEach { p ->
                val page = pages[p]
                val small = RemoteViews(context.packageName, R.layout.notif_brief_small)
                header(small)
                small.setTextViewText(R.id.notice_lead, page.first().title)
                val n = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(news.openwire.notifications.R.drawable.ic_stat_openwire)
                    .setCustomContentView(small)
                    .setCustomBigContentView(card(page, p * PAGE))
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setContentTitle(tr(R.string.brief_notice_title, articles.size))
                    .setContentText(page.first().title)
                    .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setGroup(GROUP)
                    // One sting for the set, sounded by the summary, not one per card.
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
                    .setSortKey("%02d".format(p))
                    .setWhen(at - p * 1_000L)
                    .setShowWhen(false)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                nm.notify(NOTIFICATION_ID + p, n)
            }
            // The header the shade stacks the cards under.
            val summary = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(news.openwire.notifications.R.drawable.ic_stat_openwire)
                .setContentTitle(tr(R.string.brief_notice_title, articles.size))
                .setContentText(articles.first().title)
                .setGroup(GROUP).setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID - 1, summary)
            // A brief that used to run to three cards and now runs to one leaves the other two
            // sitting in the shade; they are taken down here.
            for (p in pages.size until MAX_PAGES) nm.cancel(NOTIFICATION_ID + p)
        } catch (e: SecurityException) {
            // Notification permission revoked between the check and the post.
        }
    }

    /**
     * The row layout set in the reader's own headline font.
     *
     * A RemoteViews is handed to the system's process to inflate, and a typeface cannot travel
     * with it: a span carrying one is flattened to a family name on the way across. The font
     * has to be named in the layout, where the system resolves it against this app's own
     * resources — so there is one layout per headline font the reader can choose.
     */
    private fun rowLayout(context: Context): Int {
        val prefs = context.getSharedPreferences("openwire_appearance", Context.MODE_PRIVATE)
        return when (news.openwire.ui.theme.PrimaryFont.of(prefs.getString("font_primary", null))) {
            news.openwire.ui.theme.PrimaryFont.ANTON -> R.layout.notif_brief_row_anton
            news.openwire.ui.theme.PrimaryFont.NEWSREADER -> R.layout.notif_brief_row_newsreader
            news.openwire.ui.theme.PrimaryFont.ZILLA_SLAB -> R.layout.notif_brief_row_zilla
            news.openwire.ui.theme.PrimaryFont.LIBRE_FRANKLIN -> R.layout.notif_brief_row_franklin
            news.openwire.ui.theme.PrimaryFont.BEBAS_NEUE -> R.layout.notif_brief_row_bebas
            news.openwire.ui.theme.PrimaryFont.INSTRUMENT_SERIF -> R.layout.notif_brief_row_instrument
            news.openwire.ui.theme.PrimaryFont.FRAUNCES -> R.layout.notif_brief_row_fraunces
            news.openwire.ui.theme.PrimaryFont.PLAYFAIR -> R.layout.notif_brief_row_playfair
            news.openwire.ui.theme.PrimaryFont.EB_GARAMOND -> R.layout.notif_brief_row_garamond
        }
    }

    private fun isNight(context: Context): Boolean =
        context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
}

/** Fires at a delivery's time: gathers the headlines, posts the card, and books tomorrow's. */
class HeadlineBriefReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as OpenWireApp
        val prefs = app.container.settingsRepository.settings.value.headlineBrief
        val slot = HeadlineBrief.slotOf(intent)
        if (prefs.enabled && prefs.slots.any { it.index == slot && it.enabled }) {
            // The alarm's own window is short, so the fetch is handed a lifeline and the
            // broadcast returns at once rather than being killed mid-request.
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try { HeadlineBrief.post(context, prefs) } finally { pending.finish() }
            }
        }
        HeadlineBrief.schedule(context, prefs)
    }
}
