// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import news.openwire.R
import news.openwire.i18n.tr
import news.openwire.ui.home.glassSurface
import news.openwire.ui.home.mono
import news.openwire.ui.home.sans
import news.openwire.ui.theme.Glass
import news.openwire.ui.theme.PillShape
import news.openwire.ui.theme.rememberReduceMotion

/**
 * What is on the air, anywhere in the app: a small pill in the bottom corner with the band's
 * glyph (TV or radio), the station's name over a spectrum of its own, and an ✕ that closes the
 * stream. A tap goes back to the Live page. It is the only thing that says a stream is running
 * once the reader has left that page, so it follows them; it sits above the navigation pill and
 * clear of the reader's back-to-top button (see the caller's offset).
 */
@Composable
fun LiveNowPill(live: LiveController, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val now by live.now.collectAsState()
    val g = Glass
    AnimatedVisibility(
        visible = now != null,
        enter = slideInVertically { it / 2 } + fadeIn() + scaleIn(initialScale = 0.85f),
        exit = slideOutVertically { it / 2 } + fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier,
    ) {
        val n = now ?: return@AnimatedVisibility
        val band = tr(if (n.isVideo) R.string.live_tv else R.string.live_radio)
        Box(
            Modifier.widthIn(max = 260.dp).clip(PillShape)
                .glassSurface(PillShape, fill = g.glassElevated, elevation = 16.dp)
                .clickable(onClickLabel = band) { onOpen() }
                .semantics { contentDescription = "$band · ${n.title}" },
        ) {
            // The spectrum is the pill's backing, not an ornament beside the words: it fills the
            // pill edge to edge, faint enough to read the name straight over it.
            LiveSpectrum(n.playing, g.accent, Modifier.matchParentSize().alpha(0.20f))
            Row(
                Modifier.padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (n.isVideo) Icons.Outlined.Tv else Icons.Outlined.Radio, null,
                    tint = g.accent, modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(8.dp))
                androidx.compose.foundation.layout.Column(Modifier.widthIn(max = 158.dp)) {
                    Text(
                        band.uppercase(), style = mono(8.5.sp, FontWeight.SemiBold, 0.16.sp),
                        color = g.accentSoft, maxLines = 1,
                    )
                    Text(
                        n.title, style = sans(12.5.sp, FontWeight.SemiBold), color = g.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.size(30.dp).clip(CircleShape).clickable { live.stop() },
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

/** Bar heights (percent) that read as a spectrum rather than a pattern. */
private val SpectrumHeights = intArrayOf(34, 58, 42, 76, 50, 92, 46, 68, 38, 84, 54, 72, 40, 62, 48, 80)

/** An audio spectrum that fills its box: bars from the foot, breathing while the stream plays. */
@Composable
private fun LiveSpectrum(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val still = rememberReduceMotion()
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "liveWave")
    BoxWithConstraints(modifier) {
        val count = ((maxWidth.value + 2f) / 6f).toInt().coerceIn(10, 56)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(count) { i ->
                val base = SpectrumHeights[(i * 5 + i / SpectrumHeights.size) % SpectrumHeights.size] / 100f
                val pulse by t.animateFloat(
                    0.30f, 1f,
                    infiniteRepeatable(tween(520), RepeatMode.Reverse, StartOffset((i * 90) % 1_040)),
                    label = "bar$i",
                )
                Box(
                    Modifier.width(3.dp).fillMaxHeight(base)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            scaleY = if (playing && !still) pulse else 0.55f
                        }
                        .clip(PillShape).background(color),
                )
            }
        }
    }
}
