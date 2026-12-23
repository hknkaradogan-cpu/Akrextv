package com.akrex.tv.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akrex.tv.R
import com.akrex.tv.data.Catalog
import com.akrex.tv.ui.AppViewModel
import com.akrex.tv.ui.components.AkrexWordmark
import com.akrex.tv.ui.components.CategoryTile
import com.akrex.tv.ui.components.ChannelMiniCard
import com.akrex.tv.ui.components.CountryTile
import com.akrex.tv.ui.components.EmptyState
import com.akrex.tv.ui.components.PlatformShortcuts
import com.akrex.tv.ui.components.SectionHeader
import com.akrex.tv.ui.components.pressable
import com.akrex.tv.ui.openChannel
import com.akrex.tv.ui.theme.AkrexColors
import kotlinx.coroutines.delay

private data class Slide(val title: String, val subtitle: String, val button: String, val action: () -> Unit)

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onCountry: (String) -> Unit,
    onCategory: (String) -> Unit,
    onAllCountries: () -> Unit,
    onAllCategories: () -> Unit,
    onAllChannels: () -> Unit,
    onRecents: () -> Unit,
    onCatchup: () -> Unit,
    onFilms: () -> Unit = {},
) {
    val context = LocalContext.current
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val recentIds by vm.recents.collectAsStateWithLifecycle()
    val catchup by vm.catchup.collectAsStateWithLifecycle()
    val channels = catalog.channels

    val countsByGroup = remember(channels) { channels.groupingBy { it.group }.eachCount() }
    val countsByCategory = remember(channels) { channels.groupingBy { it.category }.eachCount() }
    val popular = remember(channels) {
        val playable = channels.filter { it.playable }
        val featured = playable.filter { it.featured }
        (featured + playable.filter { it.group == "TR" } + playable).distinctBy { it.id }.take(16)
    }
    val recents = remember(channels, recentIds) { recentIds.mapNotNull { catalog.channel(it) }.take(12) }

    if (channels.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (catalog.loading || catalog.refreshing) {
                CircularProgressIndicator(color = AkrexColors.Cyan)
            } else {
                EmptyState("Kanal listesi alınamadı", "İnternet bağlantınızı kontrol edip yenileyin.") {
                    Text(
                        "Yeniden Dene", color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(AkrexColors.ElectricBrush)
                            .pressable { vm.refresh() }.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }
            }
        }
        return
    }

    val slides = remember(popular) {
        listOf(
            Slide("AKREX TV", "Dünyanın TV Kanalları\nArtık Daha Yakın!", "Canlı Yayını İzle") {
                popular.firstOrNull()?.let { openChannel(context, it, popular) }
            },
            Slide("Haber", "Dünyadan son dakika gelişmeleri\n7/24 canlı yayında", "Haber Kanalları") { onCategory("news") },
            Slide("Spor", "Ücretsiz spor kanalları\ntek dokunuşla", "Spor Kanalları") { onCategory("sports") },
            Slide("Belgesel", "Doğa, bilim ve keşif\nkanalları burada", "Belgesel Kanalları") { onCategory("documentary") },
            Slide("Türkiye", "Ulusal kanallar\ncanlı ve ücretsiz", "Türkiye Kanalları") { onCountry("TR") },
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 600.dp
        val countryCols = if (wide) 6 else 5
        val categoryCols = if (wide) 8 else 4
        val shownGroups = Catalog.groups.filter { it.code != "WORLD" }.take(if (wide) 11 else 9)

        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item { BannerPager(slides) }

            item { SectionHeader(Icons.Filled.Public, "Ülkeler", onAllCountries) }
            item {
                val tiles: List<@Composable (Modifier) -> Unit> =
                    shownGroups.map { g ->
                        @Composable { m: Modifier ->
                            CountryTile(g.flag, g.name, countsByGroup[g.code], m) { onCountry(g.code) }
                        }
                    } + listOf(@Composable { m: Modifier ->
                        CountryTile("🌐", "Diğer Ülkeler", countsByGroup["WORLD"], m) { onCountry("WORLD") }
                    })
                TileGrid(tiles, countryCols)
            }

            item { SectionHeader(Icons.Filled.LiveTv, "Kategoriler", onAllCategories) }
            item {
                TileGrid(
                    Catalog.categories.map { c ->
                        @Composable { m: Modifier -> CategoryTile(c.key, c.name, countsByCategory[c.key], m) { onCategory(c.key) } }
                    } + listOf(@Composable { m: Modifier ->
                        CategoryTile("movies", "Ücretsiz Filmler", catchup.films.size.takeIf { it > 0 }, m) { onFilms() }
                    }),
                    categoryCols,
                )
            }

            item { SectionHeader(Icons.Filled.Apps, "Diğer Platformlar") }
            item { PlatformShortcuts() }

            item { SectionHeader(Icons.Filled.Star, "Popüler Kanallar", onAllChannels, iconTint = AkrexColors.Gold) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(popular, key = { it.id }) { ch ->
                        ChannelMiniCard(ch) { openChannel(context, ch, popular) }
                    }
                }
            }

            if (catchup.films.isNotEmpty()) {
                item { SectionHeader(Icons.Filled.Movie, "Ücretsiz Filmler", onFilms, iconTint = AkrexColors.Gold) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(catchup.films, key = { "f_" + it.id }) { f ->
                            com.akrex.tv.ui.screens.FilmMiniCard(f) { com.akrex.tv.ui.screens.openFilm(context, f, catchup.films) }
                        }
                    }
                }
            }

            item { SectionHeader(Icons.Filled.Replay, "Tekrar İzle", onCatchup) }
            item {
                if (catchup.items.isEmpty()) {
                    Text(
                        "Kanalların resmî bölümleri yükleniyor… Tümünü Gör ile açabilirsiniz.",
                        color = AkrexColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(catchup.items.filter { it.full }.take(12), key = { "c_" + it.id }) { ep ->
                            com.akrex.tv.ui.screens.EpisodeCard(ep) { com.akrex.tv.ui.screens.openEpisode(context, ep, catchup.items) }
                        }
                    }
                }
            }

            if (recents.isNotEmpty()) {
                item { SectionHeader(Icons.Filled.History, "Son İzlenenler", onRecents) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recents, key = { "r_" + it.id }) { ch ->
                            ChannelMiniCard(ch) { openChannel(context, ch, recents) }
                        }
                    }
                }
            }

            item {
                Text(
                    "${channels.size} canlı kanal • ${catalog.meta.source.label}",
                    color = AkrexColors.TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun TileGrid(tiles: List<@Composable (Modifier) -> Unit>, columns: Int) {
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BannerPager(slides: List<Slide>) {
    val pager = rememberPagerState { slides.size }
    LaunchedEffect(pager) {
        while (true) {
            delay(5500)
            if (!pager.isScrollInProgress) {
                pager.animateScrollToPage((pager.currentPage + 1) % slides.size)
            }
        }
    }
    Column {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 12.dp),
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth().height(190.dp),
        ) { page -> BannerCard(slides[page]) }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            slides.indices.forEach { i ->
                val w by animateDpAsState(if (pager.currentPage == i) 20.dp else 8.dp, label = "dot")
                Box(
                    Modifier.padding(horizontal = 3.dp).height(8.dp).width(w).clip(CircleShape)
                        .background(if (pager.currentPage == i) AkrexColors.Electric else AkrexColors.TextSecondary.copy(alpha = 0.5f)),
                )
            }
        }
    }
}

@Composable
private fun BannerCard(slide: Slide) {
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))
            .border(1.dp, AkrexColors.Electric.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .background(AkrexColors.Navy),
    ) {
        Image(
            painterResource(R.drawable.globe_art), null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color.Transparent, AkrexColors.Black.copy(alpha = 0.55f), AkrexColors.Black.copy(alpha = 0.8f)))
            ),
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.logo_tv), null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxHeight().weight(0.42f).padding(start = 8.dp, top = 18.dp, bottom = 18.dp),
            )
            Column(
                Modifier.weight(0.58f).padding(end = 14.dp),
                horizontalAlignment = Alignment.End,
            ) {
                if (slide.title == "AKREX TV") {
                    AkrexWordmark(size = 30.sp)
                } else {
                    Text(
                        slide.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    slide.subtitle, color = Color.White, fontSize = 15.sp, fontStyle = FontStyle.Italic,
                    textAlign = TextAlign.End, lineHeight = 19.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(24.dp)).background(AkrexColors.ElectricBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                        .pressable(slide.action).padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(slide.button, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
    }
}
