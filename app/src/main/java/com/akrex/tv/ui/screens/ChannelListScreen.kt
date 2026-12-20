package com.akrex.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akrex.tv.data.Catalog
import com.akrex.tv.data.Channel
import com.akrex.tv.ui.AppViewModel
import com.akrex.tv.ui.components.ChannelCard
import com.akrex.tv.ui.components.EmptyState
import com.akrex.tv.ui.components.categoryIcon
import com.akrex.tv.ui.openChannel
import com.akrex.tv.ui.theme.AkrexColors
import java.text.Normalizer
import java.util.Locale

sealed interface ListMode {
    data object All : ListMode
    data object Favorites : ListMode
    data object Recents : ListMode
    data object Search : ListMode
    data class Country(val code: String) : ListMode
    data class Category(val key: String) : ListMode
}

private fun normalize(s: String): String {
    val lower = s.lowercase(Locale("tr")).replace('ı', 'i')
    return Normalizer.normalize(lower, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelListScreen(vm: AppViewModel, mode: ListMode) {
    val context = LocalContext.current
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val recents by vm.recents.collectAsStateWithLifecycle()

    var query by rememberSaveable(mode.toString()) { mutableStateOf("") }
    var categoryFilter by rememberSaveable(mode.toString()) { mutableStateOf<String?>(null) }
    var regionFilter by rememberSaveable(mode.toString()) { mutableStateOf<String?>(null) }

    val base: List<Channel> = remember(catalog.channels, favorites, recents, mode) {
        when (mode) {
            ListMode.All, ListMode.Search -> catalog.channels
            ListMode.Favorites -> catalog.channels.filter { it.id in favorites }
            ListMode.Recents -> recents.mapNotNull { catalog.channel(it) }
            is ListMode.Country -> catalog.channels.filter { it.group == mode.code }
            is ListMode.Category -> catalog.channels.filter { it.category == mode.key }
        }
    }

    // Ülke grubu içinde (Arap / Diğer) gerçek ülkeler, diğer modlarda ülke grupları filtrelenir
    val regionIsCountry = mode is ListMode.Country && (mode.code == "ARAB" || mode.code == "WORLD")
    val regionOptions: List<Pair<String, String>> = remember(base, mode) {
        when {
            regionIsCountry -> base.map { it.country }.distinct()
                .sortedBy { Catalog.countryName(it) }
                .map { it to "${Catalog.flag(it)} ${Catalog.countryName(it)}" }
            mode is ListMode.Country -> emptyList()
            else -> Catalog.groups.filter { g -> base.any { it.group == g.code } }.map { it.code to "${it.flag} ${it.name}" }
        }
    }
    val categoryOptions = remember(base, mode) {
        if (mode is ListMode.Category) emptyList()
        else Catalog.categories.filter { c -> base.any { it.category == c.key } }
    }

    val filtered = remember(base, query, categoryFilter, regionFilter, regionIsCountry) {
        val q = normalize(query.trim())
        base.filter { ch ->
            (categoryFilter == null || ch.category == categoryFilter) &&
                (regionFilter == null || (if (regionIsCountry) ch.country == regionFilter else ch.group == regionFilter)) &&
                (q.isEmpty() || normalize(ch.name).contains(q) || normalize(Catalog.countryName(ch.country)).contains(q))
        }
    }

    val (title, subtitle) = when (mode) {
        ListMode.All -> "Canlı TV" to "Tüm ücretsiz canlı kanallar"
        ListMode.Favorites -> "Favoriler" to "Kalp ile işaretlediğiniz kanallar"
        ListMode.Recents -> "Son İzlenen" to "En son açtığınız kanallar"
        ListMode.Search -> "Kanal Ara" to "Kanal veya ülke adı yazın"
        is ListMode.Country -> Catalog.group(mode.code).let { "${it?.flag ?: ""} ${it?.name ?: mode.code}" to "Ücretsiz canlı yayınlar" }
        is ListMode.Category -> Catalog.category(mode.key).name to "Tüm ülkelerden canlı yayınlar"
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(mode) { if (mode == ListMode.Search) runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (mode is ListMode.Category) {
                Icon(categoryIcon(mode.key), null, tint = AkrexColors.ElectricLight, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text("$subtitle • ${filtered.size} kanal", color = AkrexColors.TextSecondary, fontSize = 12.sp)
            }
            if (mode == ListMode.Recents && recents.isNotEmpty()) {
                IconButton(onClick = { vm.clearRecents() }) { Icon(Icons.Filled.DeleteSweep, "Geçmişi temizle", tint = AkrexColors.TextSecondary) }
            }
        }

        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Kanal ara…") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Temizle") }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AkrexColors.Electric, unfocusedBorderColor = AkrexColors.CardBorder,
                focusedContainerColor = AkrexColors.Card, unfocusedContainerColor = AkrexColors.Card,
                cursorColor = AkrexColors.Cyan,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
        )

        if (categoryOptions.size > 1) {
            ChipRow(
                options = categoryOptions.map { it.key to it.name },
                selected = categoryFilter, onSelect = { categoryFilter = it },
            )
        }
        if (regionOptions.size > 1) {
            ChipRow(options = regionOptions, selected = regionFilter, onSelect = { regionFilter = it })
        }

        PullToRefreshBox(
            isRefreshing = catalog.refreshing,
            onRefresh = { vm.refresh() },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                catalog.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AkrexColors.Cyan)
                }
                filtered.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    when {
                        mode == ListMode.Favorites && base.isEmpty() -> EmptyState(
                            "Henüz favori yok", "Kanal kartlarındaki kalbe dokunarak favorilerinizi oluşturun.", Icons.Filled.FavoriteBorder,
                        )
                        mode == ListMode.Recents && base.isEmpty() -> EmptyState(
                            "Henüz kanal izlemediniz", "İzlediğiniz kanallar burada listelenir.", Icons.Filled.History,
                        )
                        base.isEmpty() -> EmptyState(
                            "Şu an çalışan yayın yok",
                            "Bu bölümdeki kanallar günlük testte erişilemedi. Liste her gün otomatik güncellenir; aşağı çekerek yenileyebilirsiniz.",
                        )
                        else -> EmptyState("Sonuç bulunamadı", "Farklı bir kanal adı veya filtre deneyin.", Icons.Filled.SearchOff)
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(158.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(filtered, key = { it.id }) { ch ->
                        ChannelCard(
                            channel = ch,
                            isFavorite = ch.id in favorites,
                            onClick = { openChannel(context, ch, filtered) },
                            onToggleFavorite = { vm.toggleFavorite(ch.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipRow(options: List<Pair<String, String>>, selected: String?, onSelect: (String?) -> Unit) {
    val colors = FilterChipDefaults.filterChipColors(
        containerColor = AkrexColors.Card, labelColor = AkrexColors.TextPrimary,
        selectedContainerColor = AkrexColors.Electric, selectedLabelColor = Color.White,
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().background(Color.Transparent),
    ) {
        item {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("Tümü") }, colors = colors)
        }
        items(options, key = { it.first }) { (key, label) ->
            FilterChip(
                selected = selected == key,
                onClick = { onSelect(if (selected == key) null else key) },
                label = { Text(label) }, colors = colors,
            )
        }
    }
}
