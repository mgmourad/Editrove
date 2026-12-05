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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

/**
 * An audio spectrum behind the pill: bands from low to high, each a bar from the foot, each
 * moving at its own rate. Loudness falls away toward the high end as it does in real sound, and
 * a slow sweep travels across the bands, so it reads as an analyser rather than a picket fence.
 */
@Composable
private fun LiveSpectrum(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val still = rememberReduceMotion()
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, still) {
        if (!playing || still) return@LaunchedEffect
        val t0 = withFrameMillis { it }
        while (true) withFrameMillis { clock.floatValue = (it - t0) / 1_000f }
    }
    Canvas(modifier) {
        val gap = 2.dp.toPx()
        val bw = 5.dp.toPx()
        val n = ((size.width + gap) / (bw + gap)).toInt().coerceIn(6, 40)
        val step = (size.width + gap) / n
        val t = clock.floatValue.toDouble()
        val radius = CornerRadius(bw / 2, bw / 2)
        for (i in 0 until n) {
            val f = (i / (n - 1.0).coerceAtLeast(1.0))
            // The band's own resting loudness: a low shelf that rolls off toward the top end.
            val shelf = 0.30 + 0.62 * kotlin.math.exp(-2.1 * f) + 0.10 * kotlin.math.sin(f * 11.0)
            val level = if (!playing || still) {
                (shelf * 0.5).toFloat()
            } else {
                // Two detunings per band plus a sweep across them: never a repeating pattern.
                val a = kotlin.math.sin(t * (3.1 + i * 0.47) + i * 1.7)
                val b = kotlin.math.sin(t * (1.3 + i * 0.19) + i * 0.6)
                val sweep = 0.5 + 0.5 * kotlin.math.sin(t * 0.9 - f * 3.4)
                (shelf * (0.42 + 0.38 * sweep) * (0.72 + 0.2 * a + 0.16 * b)).coerceIn(0.06, 1.0).toFloat()
            }
            val h = (size.height * level).coerceAtLeast(bw)
            drawRoundRect(
                color,
                topLeft = Offset(i * step, size.height - h),
                size = Size(bw, h),
                cornerRadius = radius,
            )
        }
    }
}
