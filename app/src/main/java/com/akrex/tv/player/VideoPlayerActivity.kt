package com.akrex.tv.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.akrex.tv.ui.components.akrexCard
import com.akrex.tv.ui.theme.AkrexColors
import com.akrex.tv.ui.theme.AkrexTheme

/**
 * Tekrar İzle bölümlerini uygulama İÇİNDE oynatır.
 * YouTube'un resmî gömülü oynatıcısı (IFrame Player API) kullanılır; yayıncının
 * reklamları ve kuralları geçerlidir. Gömme kapalıysa kullanıcı bilgilendirilir.
 */
class VideoPlayerActivity : ComponentActivity() {

    data class Episode(val id: String, val title: String, val subtitle: String, val embed: Boolean = true)

    private lateinit var web: WebView
    private var status by mutableStateOf("loading")   // loading | playing | error:<kod>
    private var index by mutableIntStateOf(0)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ids = intent.getStringArrayListExtra(EXTRA_IDS).orEmpty()
        val titles = intent.getStringArrayListExtra(EXTRA_TITLES).orEmpty()
        val subs = intent.getStringArrayListExtra(EXTRA_SUBS).orEmpty()
        val embeds = intent.getBooleanArrayExtra(EXTRA_EMBED)
        episodes = ids.indices.map { Episode(ids[it], titles.getOrElse(it) { "" }, subs.getOrElse(it) { "" }, embeds?.getOrNull(it) ?: true) }
        index = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (episodes.size - 1).coerceAtLeast(0))

        web = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: android.view.View?, callback: CustomViewCallback?) {
                    if (view == null) return
                    customView = view; customCallback = callback
                    (window.decorView as ViewGroup).addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                override fun onHideCustomView() { exitCustomView() }
            }
            webViewClient = object : WebViewClient() {
                // Yalnızca YouTube'un kendi sayfaları uygulama içinde açılır; başka bağlantılar engellenir
                override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val host = request?.url?.host.orEmpty()
                    return !(host.endsWith("youtube.com") || host.endsWith("youtu.be") || host.endsWith("google.com") || host.endsWith("gstatic.com"))
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (mobileMode && status == "loading") status = "playing"
                }
            }
            addJavascriptInterface(Bridge(), "Android")
        }
        episodes.getOrNull(index)?.let { load(it.id, first = true) }

        setContent {
            AkrexTheme {
                Screen(episodes, onBack = { finish() })
            }
        }
    }

    private var currentId = ""
    private var mobileMode = false
    private var iframeReady = false
    private var customView: android.view.View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    private fun exitCustomView() {
        customView?.let { (window.decorView as ViewGroup).removeView(it) }
        customView = null
        customCallback?.onCustomViewHidden(); customCallback = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    /** Gömülü oynatıcıya izin verilmeyen bölüm: YouTube'un mobil oynatıcısı uygulama içinde açılır */
    private fun loadMobile(id: String) {
        mobileMode = true
        iframeReady = false
        status = "loading"
        web.loadUrl("https://m.youtube.com/watch?v=$id")
    }
    private var episodes: List<Episode> = emptyList()

    private fun load(id: String, first: Boolean = false) {
        currentId = id
        status = "loading"
        if (episodes.firstOrNull { it.id == id }?.embed == false) { loadMobile(id); return }
        if (first || !iframeReady || mobileMode) {
            mobileMode = false
            iframeReady = true
            web.loadDataWithBaseURL("https://app.akrex.tv/", html(id), "text/html", "utf-8", null)
        } else {
            web.evaluateJavascript("load('$id')", null)
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onState(s: String) = runOnUiThread {
            if (s == "s1") {
                if (status != "playing") android.util.Log.i("AkrexVideo", "YT_PLAYING id=${currentId}")
                status = "playing"   // YT.PlayerState.PLAYING
            }
        }

        @JavascriptInterface
        fun onError(code: String) = runOnUiThread {
            android.util.Log.w("AkrexVideo", "YT_ERROR code=$code id=${currentId}")
            if (code == "100") { status = "error:$code"; return@runOnUiThread }
            // Gömülü oynatıcı kapalı (101/150/152/153): aynı ekranda mobil oynatıcıya geç
            loadMobile(currentId)
        }
    }

    @Composable
    private fun Screen(episodes: List<Episode>, onBack: () -> Unit) {
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (landscape) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        val toggle = {
            requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        val current = episodes.getOrNull(index)

        if (landscape) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                VideoBox(current, Modifier.fillMaxSize())
                IconButton(onClick = toggle, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Filled.FullscreenExit, "Küçült", tint = Color.White)
                }
            }
            return
        }
        Column(Modifier.fillMaxSize().background(AkrexColors.BackgroundBrush).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Color.White) }
                Text(intent.getStringExtra(EXTRA_HEADER) ?: "Tekrar İzle", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = toggle) { Icon(Icons.Filled.Fullscreen, "Tam ekran", tint = Color.White) }
            }
            VideoBox(current, Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black))
            current?.let {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(it.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(it.subtitle, color = AkrexColors.TextSecondary, fontSize = 12.sp)
                }
            }
            if (episodes.size > 1) {
                Text(if (intent.getStringExtra(EXTRA_HEADER) == "Ücretsiz Filmler") "Diğer filmler" else "Diğer bölümler", color = AkrexColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(episodes, key = { _, e -> e.id }) { i, e ->
                        Row(
                            Modifier.fillMaxWidth().akrexCard(radius = 12.dp, highlighted = i == index)
                                .clickable { index = i; load(e.id) }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                "https://i.ytimg.com/vi/${e.id}/mqdefault.jpg", null, contentScale = ContentScale.Crop,
                                modifier = Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.title, color = if (i == index) AkrexColors.ElectricLight else Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(e.subtitle, color = AkrexColors.TextSecondary, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun VideoBox(current: Episode?, modifier: Modifier) {
        Box(modifier) {
            AndroidView(
                factory = { (web.parent as? ViewGroup)?.removeView(web); web },
                modifier = Modifier.fillMaxSize(),
            )
            if (status == "loading") {
                CircularProgressIndicator(color = AkrexColors.Cyan, modifier = Modifier.align(Alignment.Center).size(44.dp))
            }
            if (status.startsWith("error")) {
                Column(
                    Modifier.fillMaxSize().background(Color.Black).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.ErrorOutline, null, tint = AkrexColors.Live, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when (status.removePrefix("error:")) {
                            "101", "150" -> if (index + 1 < episodes.size) "Yayıncı bu bölümü uygulama içinde oynatmaya kapatmış. Sıradaki bölüme geçiliyor…"
                                else "Yayıncı bu bölümü uygulama içinde oynatmaya kapatmış."
                            "100" -> "Bu bölüm kaldırılmış veya gizlenmiş."
                            else -> "Bölüm şu an oynatılamadı (kod ${status.removePrefix("error:")})."
                        },
                        color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                    )
                    current?.let { ep ->
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${ep.id}"))) } },
                            colors = ButtonDefaults.buttonColors(containerColor = AkrexColors.Electric),
                        ) { Text("Resmî kanalında aç") }
                    }
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            customView != null -> exitCustomView()
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        web.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onDestroy() {
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private fun html(id: String) = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
        <style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}#p{position:absolute;top:0;left:0;width:100%;height:100%}</style>
        </head><body><div id="p"></div>
        <script src="https://www.youtube.com/iframe_api"></script>
        <script>
        var player;
        function onYouTubeIframeAPIReady(){
          player=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',
            host:'https://www.youtube.com',
            playerVars:{autoplay:1,playsinline:1,rel:0,fs:0,modestbranding:1,origin:'https://app.akrex.tv',widget_referrer:'https://app.akrex.tv/'},
            events:{
              onReady:function(e){e.target.playVideo();Android.onState('ready');},
              onStateChange:function(e){Android.onState('s'+e.data);},
              onError:function(e){Android.onError(''+e.data);}
            }});
        }
        function load(v){ if(player&&player.loadVideoById){player.loadVideoById(v);} }
        </script></body></html>
    """.trimIndent()

    companion object {
        private const val EXTRA_IDS = "ids"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_SUBS = "subs"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_EMBED = "embed"
        private const val EXTRA_HEADER = "header"

        fun start(context: Context, episodes: List<Episode>, index: Int, header: String = "Tekrar İzle") {
            context.startActivity(
                Intent(context, VideoPlayerActivity::class.java)
                    .putStringArrayListExtra(EXTRA_IDS, ArrayList(episodes.map { it.id }))
                    .putStringArrayListExtra(EXTRA_TITLES, ArrayList(episodes.map { it.title }))
                    .putStringArrayListExtra(EXTRA_SUBS, ArrayList(episodes.map { it.subtitle }))
                    .putExtra(EXTRA_INDEX, index)
                    .putExtra(EXTRA_HEADER, header)
                    .putExtra(EXTRA_EMBED, episodes.map { it.embed }.toBooleanArray())
            )
        }
    }
}
