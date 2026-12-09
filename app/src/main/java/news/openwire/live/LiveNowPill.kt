// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import news.openwire.ui.home.waveScrim
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import news.openwire.ui.home.frostedGlass
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import news.openwire.R
import news.openwire.i18n.tr
import news.openwire.ui.home.glassSurface
import news.openwire.ui.home.goldRim
import news.openwire.ui.home.mono
import news.openwire.ui.home.sans
import news.openwire.ui.theme.Glass
import news.openwire.ui.theme.PillShape
import news.openwire.ui.theme.rememberReduceMotion

/**
 * What is on the air, anywhere in the app: a small pill in the bottom corner with the band's
 * glyph (TV or radio) and the station's name over a spectrum of its own.
 *
 * A tap on the pill itself takes the reader back to what is playing — the Live page, at the
 * top, on the right band — and the pill then goes, because the thing it was pointing at is on
 * the screen. The ✕ at its end closes the stream from wherever they are, which is the one
 * thing the way back cannot do for them.
 *
 * A YouTube channel is here too, and it brings its picture with it. A frame may be shown and
 * may not be used to play YouTube's sound with nothing to look at, so leaving the Live page
 * does not stop the channel — it moves it into this pill, where it goes on playing at the
 * size of a postage stamp. That is the whole of what makes it allowed, and it is also, as it
 * turns out, what a mini player has always been.
 *
 * It is the only thing that says a stream is running once the reader has left that page, so it
 * follows them; it sits above the navigation pill and clear of the reader's back-to-top button
 * (see the caller's offset).
 */
@Composable
fun LiveNowPill(
    live: LiveController,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** False where what is playing is already on the screen — the Live page itself. */
    show: Boolean = true,
    /** The page behind, for the frosted backing; without one the pill falls back to a fill. */
    haze: dev.chrisbanes.haze.HazeState? = null,
) {
    val now by live.now.collectAsState()
    val g = Glass
    // What the pill is for, whichever player it came from.
    val channel = if (now == null) embeddedChannel else null
    val frame = channel?.youtubeId
    val title = now?.title ?: channel?.name
    val video = now?.isVideo ?: true
    AnimatedVisibility(
        visible = title != null && show,
        enter = slideInVertically { it / 2 } + fadeIn() + scaleIn(initialScale = 0.85f),
        exit = slideOutVertically { it / 2 } + fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier,
    ) {
        val name = title ?: return@AnimatedVisibility
        val band = tr(if (video) R.string.live_tv else R.string.live_radio)
        Box(
            Modifier.widthIn(max = 260.dp)
                // Outside the clip, so the whole rule shows rather than its inner half.
                .goldRim()
                .clip(PillShape)
                .then(
                    // Frosted over whatever it is sitting on, like every other floating pill;
                    // a flat fill only where there is no page behind to blur.
                    if (haze != null) {
                        Modifier.glassSurface(PillShape, fill = Color.Transparent, elevation = 16.dp)
                            .frostedGlass(haze)
                    } else {
                        Modifier.glassSurface(PillShape, fill = g.glassElevated, elevation = 16.dp)
                    },
                )
                .clickable(onClickLabel = band) { onOpen() }
                .semantics { contentDescription = "$band · $name" },
        ) {
            // The spectrum is the pill's backing, not an ornament beside the words: it fills the
            // pill edge to edge, faint enough to read the name straight over it.
            if (frame == null) news.openwire.ui.home.RibbonWave(now?.playing == true, Modifier.matchParentSize().alpha(0.40f), strands = 5)
            // Over the figure, under the name: the same wash every waveform carries.
            if (frame == null) Box(Modifier.matchParentSize().waveScrim())
            Row(
                Modifier.padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The channel itself, where the glyph would be: still playing, still on screen.
                if (frame != null) {
                    news.openwire.live.LiveEmbedHost(
                        frame,
                        Modifier.width(62.dp).height(35.dp)
                            .clip(news.openwire.ui.theme.Corner(8.dp)),
                    )
                } else {
                    Icon(
                        if (video) Icons.Outlined.Tv else Icons.Outlined.Radio, null,
                        tint = g.accent, modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                androidx.compose.foundation.layout.Column(Modifier.widthIn(max = 158.dp)) {
                    Text(
                        band.uppercase(), style = mono(8.5.sp, FontWeight.SemiBold, 0.16.sp).copy(shadow = news.openwire.ui.home.WaveShadow),
                        color = g.accentSoft, maxLines = 1,
                    )
                    Text(
                        name, style = sans(12.5.sp, FontWeight.SemiBold).copy(shadow = news.openwire.ui.home.WaveShadow), color = g.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.size(30.dp).clip(CircleShape).clickable { live.stop(); LiveEmbedState.clear() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close, tr(R.string.cd_close_player),
                        tint = g.textSecondary, modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
