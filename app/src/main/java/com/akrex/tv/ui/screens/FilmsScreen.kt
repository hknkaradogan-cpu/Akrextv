package com.akrex.tv.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.akrex.tv.data.FilmItem
import com.akrex.tv.player.VideoPlayerActivity
import com.akrex.tv.ui.AppViewModel
import com.akrex.tv.ui.components.EmptyState
import com.akrex.tv.ui.components.akrexCard
import com.akrex.tv.ui.components.pressable
import com.akrex.tv.ui.theme.AkrexColors

private fun minutes(sec: Int) = if (sec >= 3600) "${sec / 3600} sa ${sec % 3600 / 60} dk" else "${sec / 60} dk"

fun openFilm(context: Context, film: FilmItem, all: List<FilmItem>) {
    val list = all.ifEmpty { listOf(film) }
    VideoPlayerActivity.start(
        context,
        list.map { VideoPlayerActivity.Episode(it.id, it.title, "${it.owner} • ${minutes(it.durationSec)}", it.embeddable) },
        list.indexOfFirst { it.id == film.id }.coerceAtLeast(0),
        header = "Ücretsiz Filmler",
    )
}

@Composable
fun FilmsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val state by vm.catchup.collectAsStateWithLifecycle()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(vertical = 4.dp)) {
                Text("Ücretsiz Filmler", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    "${state.films.size} tam film • hak sahibi film şirketlerinin resmî yayınları, uygulama içinde",
                    color = AkrexColors.TextSecondary, fontSize = 12.sp,
                )
            }
        }
        when {
            state.loading && state.films.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AkrexColors.Cyan) }
            }
            state.films.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState("Filmler yükleniyor", "Liste resmî film şirketi kanallarından düzenli olarak güncellenir.", Icons.Filled.Movie)
            }
            else -> items(state.films, key = { it.id }) { f ->
                FilmCard(f) { openFilm(context, f, state.films) }
            }
        }
    }
}

@Composable
fun FilmCard(film: FilmItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.akrexCard().pressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(AkrexColors.NavyLight)) {
            AsyncImage(film.thumbnail, film.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Icon(Icons.Filled.PlayCircle, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Center).size(40.dp))
            Text(
                "FİLM • ${minutes(film.durationSec)}", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp))
                    .background(AkrexColors.Gold).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Column(Modifier.padding(8.dp)) {
            Text(film.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
            Text(film.owner, color = AkrexColors.TextSecondary, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
fun FilmMiniCard(film: FilmItem, onClick: () -> Unit) = FilmCard(film, Modifier.width(200.dp), onClick)
