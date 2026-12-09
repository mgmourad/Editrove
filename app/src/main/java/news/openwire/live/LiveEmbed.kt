// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import news.openwire.domain.live.Channel
import news.openwire.domain.live.LiveCatalog
import news.openwire.ui.settings.findActivity

/**
 * A broadcaster's 24-hour channel on YouTube, playing inside Editrove.
 *
 * Fourteen of the newsrooms in the catalogue publish no open stream of their own but run a
 * live channel on YouTube. Tapping one used to leave Editrove altogether — the YouTube app
 * took the whole screen and the reader had to find their way back. It now plays where the
 * channel's own picture would play, through YouTube's privacy-enhanced embed, which is the
 * same thing the Video Moments shelf has always used and the only sanctioned way to carry
 * their video. (Pulling the stream out of YouTube's manifest to feed it to Editrove's own
 * player would be neither sanctioned nor stable, and it is not done here.)
 *
 * **There is one frame, and it moves.** It was first built wherever it was needed and torn
 * down when that place went away, which meant the channel reloaded — seconds of black and
 * buffering — every time the reader made it full screen, came back out, sent it to the
 * Picture-in-Picture tile, or left the page. So the frame is held here, outside the
 * composition, and handed from one host to the next: the panel on the Live page, the pill in
 * the corner, the full-screen window, the tile. The picture does not stop, because it is the
 * same picture.
 *
 * **It is always somewhere the reader can see it.** That is not a detail. An embedded player
 * may be shown; it may not be used as a way to play YouTube's sound with nothing to look at.
 * So when the reader leaves the Live page the frame goes into the pill — small, but on the
 * screen and playing — and when there is nowhere on screen for it at all, it stops.
 *
 * YouTube's own controls are left on: a live channel wants a quality picker and a volume
 * slider, and reimplementing those over the frame would be a great deal of surface for no
 * gain. Everything else that can come off the picture does: subtitles are asked for in a
 * language that has none and the caption module is unloaded outright — repeatedly, because a
 * live bulletin can switch its own on halfway through — along with annotations, the related
 * videos at the end and YouTube's branding. What cannot come off is YouTube's own furniture:
 * the info cards a broadcaster attaches to its stream, and the notice YouTube puts under a
 * publicly funded newsroom. Those belong to the player, and no embed may remove them.
 *
 * `embed/live_stream?channel=` is YouTube's own address for "whatever this channel is
 * broadcasting now", so the catalogue carries the channel's id rather than a video's, and the
 * entry never goes stale between one bulletin and the next.
 */
object LiveEmbedState {

    /** The channel the reader chose, or none. */
    var channelId by mutableStateOf<String?>(null)
        private set

    /** Whether it has the screen to itself. */
    var fullscreen by mutableStateOf(false)

    /** What the player last said it was doing, for the tile's button. */
    var playing by mutableStateOf(true)
        private set

    /** True once the channel turns out to have nothing on the air. */
    var nothingToPlay by mutableStateOf(false)
        private set

    private var frame: WebView? = null
    private var loaded: String? = null
    /** Held because there was nowhere on screen for it, rather than because anyone asked. */
    private var waiting = false

    fun play(channel: String) {
        if (channel == channelId) return
        channelId = channel
        nothingToPlay = false
        playing = true
    }

    /** The reader closed it, or Editrove's own player took over. */
    fun clear() {
        channelId = null
        fullscreen = false
        nothingToPlay = false
        release()
    }

    /** Lets the frame go without forgetting the channel — the app is leaving the screen. */
    fun release() {
        frame?.let { w ->
            (w.parent as? ViewGroup)?.removeView(w)
            w.stopLoading()
            w.loadUrl("about:blank")
            w.destroy()
        }
        frame = null
        loaded = null
        waiting = false
    }

    /** The tile's button, and anything else that wants to hold the picture. */
    fun toggle() = hold(!playing)

    /**
     * Hold the picture, or take it up again.
     *
     * The handshake goes with the command every time. YouTube's frame only answers a window
     * that has told it it is listening, and one hello at load is not a promise it still
     * remembers: the frame has been moved between hosts, and the page has been sitting there
     * for an hour. Saying it again costs a message and removes the whole question.
     */
    fun hold(play: Boolean) {
        val w = frame ?: return
        val func = if (play) "playVideo" else "pauseVideo"
        w.evaluateJavascript(
            """
            (function(){
              var p=document.getElementById('p');
              if(!p||!p.contentWindow)return 'no frame';
              p.contentWindow.postMessage(JSON.stringify({event:'listening',id:1,channel:'widget'}),'*');
              p.contentWindow.postMessage(JSON.stringify({event:'command',func:'$func',args:[]}),'*');
              return 'sent';
            })()
            """.trimIndent(),
            null,
        )
        playing = play
    }

    /**
     * Hands the frame to [host], building it the first time and moving it from wherever it
     * was the rest of the time. The host is an empty box; the frame is a guest in it.
     */
    internal fun attach(host: FrameLayout, channel: String) {
        val kept = frame?.takeIf { loaded == channel }
        val w = kept ?: run {
            release()
            build(host.context, channel).also { frame = it; loaded = channel }
        }
        if (w.parent !== host) {
            (w.parent as? ViewGroup)?.removeView(w)
            host.removeAllViews()
            host.addView(
                w,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        // Somewhere to be again: take it up where it was held.
        if (waiting) {
            waiting = false
            hold(true)
        }
    }

    /**
     * The host is going. The frame may already have moved to the next one — that is the usual
     * case and nothing happens here — but if it has not, there is nowhere on screen for it,
     * and a frame with nowhere to be must not go on playing. A beat's grace first, because
     * moving house means a moment with no roof.
     */
    internal fun detach(host: FrameLayout) {
        val w = frame ?: return
        if (w.parent === host) host.removeView(w)
        w.postDelayed({
            val still = frame ?: return@postDelayed
            if (still.parent == null && !waiting) {
                waiting = true
                hold(false)
            }
        }, 450)
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun build(context: Context, channel: String): WebView =
        WebView(context.applicationContext).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.domStorageEnabled = true
            webChromeClient = WebChromeClient()
            // The bridge belongs to Editrove's own page, not to YouTube's frame, which is
            // another origin and cannot reach it. All it carries is what the player is doing.
            addJavascriptInterface(
                object {
                    @android.webkit.JavascriptInterface
                    fun nothingToPlay() = post { LiveEmbedState.nothingToPlay = true }

                    @android.webkit.JavascriptInterface
                    fun state(code: Int) = post { if (code == 1 || code == 2) LiveEmbedState.playing = code == 1 }
                },
                "Editrove",
            )
            val html = """
                <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{position:fixed;inset:0;width:100%;height:100%;border:0}</style></head>
                <body><iframe id="p" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen
                src="https://www.youtube-nocookie.com/embed/live_stream?channel=$channel&autoplay=1&playsinline=1&rel=0&iv_load_policy=3&fs=0&modestbranding=1&enablejsapi=1&cc_load_policy=0&cc_lang_pref=zz&hl=en&annotations=0"></iframe>
                <script>
                var started=false;
                function send(o){var p=document.getElementById('p');p&&p.contentWindow.postMessage(JSON.stringify(o),'*')}
                function cmd(f,a){send({event:'command',func:f,args:a||[]})}
                // Nothing laid over the picture that Editrove can take off: the caption module
                // is unloaded once the player is up, and again afterwards, because a live
                // bulletin can switch its own subtitles on halfway through.
                function clean(){
                  send({event:'listening',id:1,channel:'widget'});
                  cmd('unloadModule',['captions']);
                  cmd('unloadModule',['cc']);
                  cmd('unloadModule',['annotations_module']);
                  cmd('setOption',['captions','track',{}]);
                }
                document.getElementById('p').addEventListener('load',function(){
                  [0,300,1200,2500,5000,10000,20000].forEach(function(t){setTimeout(clean,t)});
                });
                window.addEventListener('message',function(e){try{
                  var d=JSON.parse(e.data);
                  if(d.event==='onError'){Editrove.nothingToPlay();return}
                  if(d.event==='onReady'){started=true;clean();return}
                  if(d.info&&typeof d.info.playerState==='number'){
                    if(!started)clean();
                    started=true;
                    Editrove.state(d.info.playerState);
                  }
                }catch(x){}});
                // Nothing on the air plays nothing and says nothing: after a fair wait with no
                // player at all, that is an answer too.
                setTimeout(function(){if(!started)Editrove.nothingToPlay()},11000);
                </script>
                </body></html>
            """.trimIndent()
            // A real https origin (Editrove's own page) so YouTube accepts the embed.
            loadDataWithBaseURL("https://mgmourad.github.io/Editrove/", html, "text/html", "utf-8", null)
        }
}

/**
 * A place for the one frame to be. Wherever this is composed, that is where the picture is;
 * composed somewhere else, the picture goes there, still playing.
 */
@Composable
fun LiveEmbedHost(channelId: String, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx -> FrameLayout(ctx).apply { setBackgroundColor(android.graphics.Color.BLACK) } },
        update = { host -> LiveEmbedState.attach(host, channelId) },
        onRelease = { host -> LiveEmbedState.detach(host) },
        modifier = modifier,
    )
}

/** The same channel, filling the screen in landscape, until the reader comes back out. */
@Composable
fun FullscreenEmbed(channelId: String, onExit: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(Unit) {
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = before ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    Dialog(onDismissRequest = onExit, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            LiveEmbedHost(channelId, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
    }
}

/** The channel the reader chose, when there is one. */
val embeddedChannel: Channel?
    get() = LiveEmbedState.channelId?.let { id -> LiveCatalog.CHANNELS.firstOrNull { it.id == id } }
