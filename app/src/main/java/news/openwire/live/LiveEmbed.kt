// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import android.content.pm.ActivityInfo
import androidx.compose.ui.platform.LocalContext
import news.openwire.ui.settings.findActivity

/**
 * A broadcaster's 24-hour channel on YouTube, playing inside Editrove's own page.
 *
 * Fourteen of the newsrooms in the catalogue publish no open stream of their own but run a
 * live channel on YouTube. Tapping one used to leave Editrove altogether — the YouTube app
 * took the whole screen and the reader had to find their way back. It now plays where the
 * channel's own picture would play, through YouTube's privacy-enhanced embed, which is the
 * same thing the Video Moments shelf has always used and the only sanctioned way to play
 * their video. (Pulling the stream out of YouTube's manifest to feed it to Editrove's own
 * player would be neither sanctioned nor stable, and it is not done here.)
 *
 * What it is not: Editrove's own player. There is no media session behind a frame, so there
 * is no lock screen, no notification and no sound once the page is left — the frame is torn
 * down with the page, deliberately, because a hidden frame playing a news channel somewhere
 * in the back of the app is worse than silence. YouTube's own controls are left on: a live
 * channel wants a quality picker and a volume slider, and reimplementing those over the frame
 * would be a great deal of surface for no gain.
 *
 * Everything else that can come off the picture does. Subtitles are asked for in a language
 * that has none and the caption module is unloaded outright — repeatedly, because a live
 * bulletin can switch its own subtitles on halfway through. So are annotations. Related
 * videos at the end and YouTube's branding are off by parameter. What cannot come off is
 * YouTube's own furniture: the info cards a broadcaster attaches to its stream, and the
 * notice YouTube puts under a publicly funded newsroom. Those belong to the player, and no
 * embed is allowed to remove them.
 *
 * `embed/live_stream?channel=` is YouTube's own address for "whatever this channel is
 * broadcasting now", so the catalogue carries the channel's id rather than a video's, and the
 * entry never goes stale between one bulletin and the next.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun LiveEmbed(channelId: String, modifier: Modifier = Modifier, onUnavailable: () -> Unit = {}) {
    val said = androidx.compose.runtime.rememberUpdatedState(onUnavailable)
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.domStorageEnabled = true
                webChromeClient = WebChromeClient()
                // The bridge belongs to Editrove's own page, not to YouTube's frame, which is
                // another origin and cannot reach it. All it carries is "there is nothing to
                // play": either YouTube said so, or it never started.
                addJavascriptInterface(
                    object {
                        @android.webkit.JavascriptInterface
                        fun nothingToPlay() = post { said.value() }
                    },
                    "Editrove",
                )
                val html = """
                    <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                    <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{position:fixed;inset:0;width:100%;height:100%;border:0}</style></head>
                    <body><iframe id="p" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen
                    src="https://www.youtube-nocookie.com/embed/live_stream?channel=$channelId&autoplay=1&playsinline=1&rel=0&iv_load_policy=3&fs=0&modestbranding=1&enablejsapi=1&cc_load_policy=0&cc_lang_pref=zz&hl=en&annotations=0"></iframe>
                    <script>
                    var started=false;
                    function send(o){var p=document.getElementById('p');p&&p.contentWindow.postMessage(JSON.stringify(o),'*')}
                    function cmd(f,a){send({event:'command',func:f,args:a||[]})}
                    // Nothing laid over the picture that Editrove can take off: the caption
                    // module is unloaded once the player is up, and again afterwards, because
                    // a live bulletin can switch its own subtitles on halfway through.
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
                      if(d.info&&typeof d.info.playerState==='number'&&d.info.playerState>=0){
                        if(!started)clean();
                        started=true;
                      }
                    }catch(x){}});
                    // Nothing on the air plays nothing and says nothing: after a fair wait with
                    // no player at all, that is an answer too.
                    setTimeout(function(){if(!started)Editrove.nothingToPlay()},11000);
                    </script>
                    </body></html>
                """.trimIndent()
                // A real https origin (Editrove's own page) so YouTube accepts the embed.
                loadDataWithBaseURL("https://mgmourad.github.io/Editrove/", html, "text/html", "utf-8", null)
            }
        },
        // Leaving the page stops the channel: the frame is loaded away before it is destroyed,
        // because a WebView that is merely dropped can go on playing its sound for a while.
        onRelease = { it.stopLoading(); it.loadUrl("about:blank"); it.destroy() },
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
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            LiveEmbed(channelId, Modifier.fillMaxWidth().aspectRatio(16f / 9f).align(androidx.compose.ui.Alignment.Center))
        }
    }
}
