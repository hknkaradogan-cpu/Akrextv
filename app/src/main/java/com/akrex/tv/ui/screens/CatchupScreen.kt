package com.akrex.tv.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.akrex.tv.data.CatchupItem
import com.akrex.tv.ui.AppViewModel
import com.akrex.tv.ui.components.EmptyState
import com.akrex.tv.ui.components.akrexCard
import com.akrex.tv.ui.components.pressable
import com.akrex.tv.ui.theme.AkrexColors

fun openVideo(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/** Bölümü uygulama içinde oynatır; aynı dizinin diğer bölümleri listede gelir. */
fun openEpisode(context: Context, ep: CatchupItem, all: List<CatchupItem>) {
    val same = all.filter { it.channel == ep.channel && it.series == ep.series }
        .sortedWith(compareByDescending<CatchupItem> { it.episode }.thenByDescending { it.publishedMs })
        .ifEmpty { listOf(ep) }
    val list = same.map {
        com.akrex.tv.player.VideoPlayerActivity.Episode(
            it.id, it.title, listOfNotNull(if (it.episode > 0) "${it.episode}. Bölüm" else null, it.series, it.channel, ago(it.publishedMs).ifBlank { null }).joinToString(" • "),
        )
    }
    com.akrex.tv.player.VideoPlayerActivity.start(context, list, same.indexOfFirst { it.id == ep.id }.coerceAtLeast(0))
}

fun ago(ms: Long): String {
    if (ms <= 0) return ""
    val min = (System.currentTimeMillis() - ms) / 60_000
    return when {
        min < 60 -> "${min.coerceAtLeast(1)} dk önce"
        min < 60 * 24 -> "${min / 60} saat önce"
        min < 60 * 24 * 2 -> "Dün"
        else -> "${min / (60 * 24)} gün önce"
    }
}

private fun duration(sec: Int): String = when {
    sec <= 0 -> ""
    sec >= 3600 -> "%d:%02d:%02d".format(sec / 3600, sec % 3600 / 60, sec % 60)
    else -> "%d:%02d".format(sec / 60, sec % 60)
}

@Composable
fun CatchupScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val rawState by vm.catchup.collectAsStateWithLifecycle()
    val blocked by vm.prefs.blockedVideos.collectAsStateWithLifecycle()
    val state = remember(rawState, blocked) { rawState.copy(items = rawState.items.filter { it.id !in blocked }) }
    var channel by rememberSaveable { mutableStateOf<String?>(null) }


    val channels = remember(state.items) { state.items.map { it.channel }.distinct() }
    val filtered = remember(state.items, channel) {
        state.items.filter { (channel == null || it.channel == channel) && it.full }
    }
    val bySeries = remember(filtered) {
        filtered.groupBy { it.channel to it.series }.entries
            .sortedByDescending { e -> e.value.maxOf { it.publishedMs } }
    }
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = AkrexColors.Card, labelColor = AkrexColors.TextPrimary,
        selectedContainerColor = AkrexColors.Electric, selectedLabelColor = Color.White,
    )

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text("Tekrar İzle", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    "Son ${state.days} gün • ${filtered.size} tam bölüm • kanalların resmî hesaplarından, uygulama içinde",
                    color = AkrexColors.TextSecondary, fontSize = 12.sp,
                )
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(channel == null, { channel = null }, { Text("Tümü") }, colors = chipColors) }
                items(channels) { c -> FilterChip(channel == c, { channel = if (channel == c) null else c }, { Text(c) }, colors = chipColors) }

            }
        }
        when {
            state.loading && state.items.isEmpty() -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AkrexColors.Cyan) }
            }
            bySeries.isEmpty() -> item {
                EmptyState("Henüz tam bölüm yok", "Liste 3 saatte bir kanalların resmî hesaplarından güncellenir.", Icons.Filled.History)
            }
            else -> bySeries.forEach { (key, eps) ->
                item(key = "h_${key.first}_${key.second}") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(key.second, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(key.first, color = AkrexColors.ElectricLight, fontSize = 12.sp)
                    }
                }
                item(key = "r_${key.first}_${key.second}") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(eps.sortedWith(compareByDescending<CatchupItem> { it.episode }.thenByDescending { it.publishedMs }), key = { it.id }) { ep ->
                            EpisodeCard(ep) { openEpisode(context, ep, state.items) }
                        }
                    }
                }
            }
        }
        if (state.archives.isNotEmpty()) {
            item {
                Text(
                    "Tüm bölümler için resmî arşivler", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 4.dp),
                )
                Text(
                    "Tam bölümlerin tamamı kanalların kendi sitelerinde/uygulamalarında ücretsiz yayınlanır.",
                    color = AkrexColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                LazyRow(contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.archives) { a ->
                        Text(
                            a.name, color = Color.White, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.akrexCard(radius = 20.dp).pressable { openVideo(context, a.url) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EpisodeCard(ep: CatchupItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.width(220.dp).akrexCard().pressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(AkrexColors.NavyLight)) {
            AsyncImage(ep.thumbnail, ep.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Icon(Icons.Filled.PlayCircle, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Center).size(42.dp))
            if (ep.durationSec > 0) {
                Text(
                    duration(ep.durationSec), color = Color.White, fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.75f)).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            Text(
                if (ep.full) "TAM BÖLÜM" else "KESİT", color = if (ep.full) Color.Black else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (ep.full) AkrexColors.Gold else Color.Black.copy(alpha = 0.6f)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Column(Modifier.padding(8.dp)) {
            Text(ep.title, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull(if (ep.episode > 0) "${ep.episode}. Bölüm" else null, ep.channel, ago(ep.publishedMs).ifBlank { null }).joinToString(" • "),
                color = AkrexColors.TextSecondary, fontSize = 11.sp, maxLines = 1,
            )
        }
    }
}
