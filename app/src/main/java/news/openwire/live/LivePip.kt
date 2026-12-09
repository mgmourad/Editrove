// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import news.openwire.R
import news.openwire.i18n.tr
import news.openwire.ui.home.mono
import news.openwire.ui.home.sans

/**
 * Picture-in-Picture: what to put in the small window when the reader leaves the app with a
 * stream running. Live TV is the picture itself, with nothing else over it; radio has no picture,
 * so it gets a plain card — the band's glyph and the station's name — while the sound carries on.
 * Controls stay where they already are, in the notification and on the lock screen.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun LivePipContent(live: LiveController, modifier: Modifier = Modifier) {
    val now by live.now.collectAsState()
    val player by live.player.collectAsState()
    val n = now
    Box(modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        // A YouTube channel is not in the controller — it is a frame, and the frame goes with
        // the page. In the tile it is built again: the picture carries on in the window, which
        // is what the reader asked for by leaving with it playing.
        embeddedChannel?.youtubeId?.takeIf { n == null }?.let { id ->
            LiveEmbedHost(id, Modifier.fillMaxSize())
            return@Box
        }
        if (n == null) return@Box
        if (n.isVideo && player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        setBackgroundColor(android.graphics.Color.BLACK)
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { v -> v.player = player },
                modifier = Modifier.fillMaxSize(),
            )
            return@Box
        }
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                if (n.isVideo) Icons.Outlined.Tv else Icons.Outlined.Radio, null,
                tint = Color.White, modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                tr(if (n.isVideo) R.string.live_tv else R.string.live_radio).uppercase(),
                style = mono(8.5.sp, FontWeight.SemiBold, 0.16.sp), color = Color(0xFFFF6B6B),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                n.title, style = sans(13.sp, FontWeight.SemiBold), color = Color.White,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}

/** Sent by the tile's "Keep Listening" button: put the window away, leave the sound on. */
const val ACTION_PIP_BACKGROUND = "news.openwire.action.PIP_BACKGROUND"

/** Sent by the tile's play/pause button: hold the stream, or take it up again. */
const val ACTION_PIP_TOGGLE = "news.openwire.action.PIP_TOGGLE"

/**
 * The window shape for a stream: 16:9 for a picture, square for radio (which has none). Android
 * only accepts ratios between about 0.42 and 2.39, and both of these sit well inside that.
 *
 * The tile carries two buttons. Play/pause first, because a small window with a picture in it
 * and no way to stop it is the one thing a tile is asked for and the notification shade is a
 * long way to go for it. Then a pair of headphones: it closes the window without closing the
 * stream, which is what most people want from a radio station and from a bulletin they are
 * only half-watching. Closing the tile with the system's own ✕ does the same; the button is
 * there because that is not obvious.
 *
 * [playing] draws the first button as a pause or a play bar, so the caller must set the params
 * again whenever the stream stops or starts.
 */
fun livePipParams(
    context: android.content.Context,
    isVideo: Boolean,
    playing: Boolean,
    /** A channel in a frame: no controller, so none of the tile's buttons would do anything. */
    embedded: Boolean = false,
): PictureInPictureParams? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val b = PictureInPictureParams.Builder()
        .setAspectRatio(if (isVideo) Rational(16, 9) else Rational(1, 1))
    // A channel in a frame has no controller, but it does have a player: the one button that
    // means anything on its tile is hold-and-let-go, and the frame answers it through the
    // same bridge the page uses.
    if (embedded) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val hold = tr(if (playing) R.string.action_pause else R.string.live_play)
            b.setActions(
                listOf(
                    android.app.RemoteAction(
                        android.graphics.drawable.Icon.createWithResource(
                            context, if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                        ),
                        hold, hold,
                        android.app.PendingIntent.getBroadcast(
                            context, 4703,
                            android.content.Intent(ACTION_PIP_TOGGLE).setPackage(context.packageName),
                            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    ),
                ),
            )
        }
        return b.build()
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        fun broadcast(action: String, code: Int) = android.app.PendingIntent.getBroadcast(
            context, code, android.content.Intent(action).setPackage(context.packageName),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val hold = tr(if (playing) R.string.action_pause else R.string.live_play)
        b.setActions(
            listOf(
                android.app.RemoteAction(
                    android.graphics.drawable.Icon.createWithResource(
                        context, if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                    ),
                    hold, hold, broadcast(ACTION_PIP_TOGGLE, 4702),
                ),
                android.app.RemoteAction(
                    android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_pip_background),
                    tr(R.string.pip_background), tr(R.string.pip_background_hint), broadcast(ACTION_PIP_BACKGROUND, 4701),
                ),
            ),
        )
    }
    return b.build()
}
