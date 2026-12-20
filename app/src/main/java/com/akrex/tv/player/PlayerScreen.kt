package com.akrex.tv.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.akrex.tv.AkrexApp
import com.akrex.tv.data.Catalog
import com.akrex.tv.data.Channel
import com.akrex.tv.ui.components.ChannelLogo
import com.akrex.tv.ui.components.LiveBadge
import com.akrex.tv.ui.components.akrexCard
import com.akrex.tv.ui.theme.AkrexColors
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val prefs = (context.applicationContext as AkrexApp).prefs
    val favorites by prefs.favorites.collectAsStateWithLifecycle()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val view = LocalView.current

    // Yatayda tam ekran (sistem çubukları gizli), dikeyde normal
    DisposableEffect(landscape) {
        val window = (context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (landscape) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }

    val isFav = state.channel?.id?.let { it in favorites } == true
    val toggleFullscreen: () -> Unit = {
        (context as Activity).requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    if (landscape) {
        VideoArea(
            vm, state, isFav, fullscreen = true,
            onBack = onBack, onFav = { state.channel?.let { prefs.toggleFavorite(it.id) } },
            onToggleFullscreen = toggleFullscreen,
            modifier = Modifier.fillMaxSize().background(Color.Black),
        )
    } else {
        Column(Modifier.fillMaxSize().background(AkrexColors.BackgroundBrush)) {
            Box(Modifier.background(Color.Black).statusBarsPadding())
            VideoArea(
                vm, state, isFav, fullscreen = false,
                onBack = onBack, onFav = { state.channel?.let { prefs.toggleFavorite(it.id) } },
                onToggleFullscreen = toggleFullscreen,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
            )
            ChannelInfo(state.channel, isFav) { state.channel?.let { prefs.toggleFavorite(it.id) } }
            Text(
                "Kanal listesi • ${state.playlist.size}",
                color = AkrexColors.TextSecondary, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            val listState = rememberLazyListState()
            LaunchedEffect(state.index) {
                if (state.playlist.isNotEmpty()) listState.animateScrollToItem((state.index - 2).coerceAtLeast(0))
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(state.playlist, key = { _, c -> c.id }) { i, ch ->
                    PlaylistRow(ch, selected = i == state.index) { vm.playIndex(i) }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoArea(
    vm: PlayerViewModel,
    state: PlayerUiState,
    isFav: Boolean,
    fullscreen: Boolean,
    onBack: () -> Unit,
    onFav: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableStateOf(false) }

    LaunchedEffect(controlsVisible, interaction, state.status) {
        if (controlsVisible && state.status == PlayStatus.PLAYING) {
            delay(4000)
            controlsVisible = false
        }
    }

    Box(
        modifier
            .pointerInput(Unit) {
                detectTapGestures(onTap = { controlsVisible = !controlsVisible; interaction++ })
            }
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -120f) vm.next() else if (total > 120f) vm.previous()
                    },
                ) { _, dy -> total += dy }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(false)
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    player = vm.player
                }
            },
            update = {
                it.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )

        // Yükleniyor göstergesi
        if (state.status == PlayStatus.LOADING) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = AkrexColors.Cyan, strokeWidth = 3.dp, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    state.message ?: "Yayın yükleniyor…",
                    color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // Hata ekranı
        if (state.status == PlayStatus.ERROR) {
            Column(
                Modifier.align(Alignment.Center).padding(20.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.ErrorOutline, null, tint = AkrexColors.Live, modifier = Modifier.size(42.dp))
                Spacer(Modifier.height(6.dp))
                Text(
                    state.message ?: "Yayın açılamadı.", color = Color.White, fontSize = 13.sp,
                    textAlign = TextAlign.Center, maxLines = 4,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { vm.retry() }, colors = ButtonDefaults.buttonColors(containerColor = AkrexColors.Electric)) {
                        Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Tekrar Dene")
                    }
                    if (state.playlist.size > 1) {
                        OutlinedButton(onClick = { vm.next() }) {
                            Text("Sonraki Kanal", color = Color.White)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && state.status != PlayStatus.ERROR,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent, Color.Black.copy(alpha = 0.75f)))
                ),
            ) {
                // Üst çubuk
                Row(
                    Modifier.fillMaxWidth().align(Alignment.TopStart).padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.channel?.name ?: "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LiveBadge()
                            if (state.videoHeight > 0) {
                                Spacer(Modifier.width(6.dp))
                                Text("${state.videoHeight}p", color = AkrexColors.TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                    if (fullscreen) {
                        IconButton(onClick = { onFav(); interaction++ }) {
                            Icon(if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favori",
                                tint = if (isFav) AkrexColors.Live else Color.White)
                        }
                    }
                }

                // Orta kontroller
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (fullscreen) 48.dp else 28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(Icons.Filled.SkipPrevious, "Önceki kanal", 44) { vm.previous(); interaction++ }
                    if (state.status != PlayStatus.LOADING) {
                        RoundButton(
                            if (state.status == PlayStatus.PLAYING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            "Oynat/Duraklat", 60,
                        ) { vm.togglePlay(); interaction++ }
                    } else {
                        Spacer(Modifier.size(60.dp))
                    }
                    RoundButton(Icons.Filled.SkipNext, "Sonraki kanal", 44) { vm.next(); interaction++ }
                }

                // Alt çubuk: ses, görüntü oranı, tam ekran
                Row(
                    Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VolumeControl(Modifier.weight(1f)) { interaction++ }
                    IconButton(onClick = { zoom = !zoom; interaction++ }) {
                        Icon(Icons.Filled.AspectRatio, if (zoom) "Sığdır" else "Ekranı doldur", tint = Color.White)
                    }
                    IconButton(onClick = { onToggleFullscreen(); interaction++ }) {
                        Icon(if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, "Tam ekran", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size((size * 0.6f).dp))
    }
}

@Composable
private fun VolumeControl(modifier: Modifier, onInteract: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    var lastNonZero by remember { mutableFloatStateOf(if (volume > 0) volume else max / 2f) }

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            val target = if (volume > 0f) { lastNonZero = volume; 0f } else lastNonZero
            volume = target
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target.toInt(), 0)
            onInteract()
        }) {
            Icon(
                if (volume > 0f) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                "Ses", tint = Color.White,
            )
        }
        Slider(
            value = volume, onValueChange = {
                volume = it
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0)
                onInteract()
            },
            valueRange = 0f..max.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = AkrexColors.Cyan, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
            modifier = Modifier.width(140.dp),
        )
    }
}

@Composable
private fun ChannelInfo(channel: Channel?, isFav: Boolean, onFav: () -> Unit) {
    if (channel == null) return
    Row(
        Modifier.fillMaxWidth().padding(12.dp).akrexCard().padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelLogo(channel, Modifier.size(width = 72.dp, height = 48.dp).clip(RoundedCornerShape(8.dp)).background(AkrexColors.NavyLight))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${Catalog.flag(channel.country)} ${Catalog.countryName(channel.country)} • ${Catalog.category(channel.category).name}",
                color = AkrexColors.TextSecondary, fontSize = 12.sp,
            )
        }
        IconButton(onClick = onFav) {
            Icon(if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favori",
                tint = if (isFav) AkrexColors.Live else Color.White)
        }
    }
}

@Composable
private fun PlaylistRow(channel: Channel, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().akrexCard(radius = 12.dp, highlighted = selected).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelLogo(channel, Modifier.size(width = 60.dp, height = 40.dp).clip(RoundedCornerShape(6.dp)).background(AkrexColors.NavyLight))
        Spacer(Modifier.width(10.dp))
        Text(
            channel.name, color = if (selected) AkrexColors.ElectricLight else Color.White,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(Catalog.flag(channel.country), fontSize = 16.sp)
        if (selected) {
            Spacer(Modifier.width(6.dp))
            LiveBadge()
        }
    }
}
