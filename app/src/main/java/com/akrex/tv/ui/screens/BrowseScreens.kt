package com.akrex.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akrex.tv.data.Catalog
import com.akrex.tv.ui.AppViewModel
import com.akrex.tv.ui.components.CategoryTile
import com.akrex.tv.ui.components.CountryTile
import com.akrex.tv.ui.theme.AkrexColors

@Composable
fun CountriesScreen(vm: AppViewModel, onGroup: (String) -> Unit) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val counts = remember(catalog.channels) { catalog.channels.groupingBy { it.group }.eachCount() }
    val worldCountries = remember(catalog.channels) {
        catalog.channels.filter { it.group == "WORLD" || it.group == "ARAB" }
            .map { it.country to it.group }.distinct()
            .sortedBy { Catalog.countryName(it.first) }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Header("Ülkeler", "Bir ülke seçin, canlı kanalları listelensin") }
        items(Catalog.groups, key = { it.code }) { g ->
            CountryTile(g.flag, g.name, counts[g.code] ?: 0) { onGroup(g.code) }
        }
        if (worldCountries.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Header("Tüm Ülkeler", "Arap ülkeleri ve dünyadan diğer ülkeler") }
            items(worldCountries, key = { "c_" + it.first }) { (code, group) ->
                val n = catalog.channels.count { it.country == code }
                CountryTile(Catalog.flag(code), Catalog.countryName(code), n) { onGroup(group) }
            }
        }
    }
}

@Composable
fun CategoriesScreen(vm: AppViewModel, onCategory: (String) -> Unit) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val counts = remember(catalog.channels) { catalog.channels.groupingBy { it.category }.eachCount() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(140.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Header("Kategoriler", "İlginizi çeken türü seçin") }
        items(Catalog.categories, key = { it.key }) { c ->
            CategoryTile(c.key, c.name, counts[c.key] ?: 0) { onCategory(c.key) }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String) {
    androidx.compose.foundation.layout.Column(Modifier.padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
        Text(subtitle, color = AkrexColors.TextSecondary, fontSize = 12.sp)
    }
}
