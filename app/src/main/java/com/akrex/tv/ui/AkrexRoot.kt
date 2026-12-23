package com.akrex.tv.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.akrex.tv.R
import com.akrex.tv.data.Channel
import com.akrex.tv.player.PlayerActivity
import com.akrex.tv.ui.components.AkrexWordmark
import com.akrex.tv.ui.screens.CategoriesScreen
import com.akrex.tv.ui.screens.ChannelListScreen
import com.akrex.tv.ui.screens.CountriesScreen
import com.akrex.tv.ui.screens.HomeScreen
import com.akrex.tv.ui.screens.ListMode
import com.akrex.tv.ui.screens.SettingsScreen
import com.akrex.tv.ui.screens.SplashScreen
import com.akrex.tv.ui.theme.AkrexColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val LIVE = "live"
    const val FAVORITES = "favorites"
    const val RECENTS = "recents"
    const val SETTINGS = "settings"
    const val COUNTRIES = "countries"
    const val CATEGORIES = "categories"
    const val SEARCH = "search"
    const val CATCHUP = "catchup"
    const val FILMS = "films"
    const val COUNTRY = "country/{code}"
    const val CATEGORY = "category/{key}"
    fun country(code: String) = "country/$code"
    fun category(key: String) = "category/$key"
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

fun openChannel(context: Context, channel: Channel, playlist: List<Channel>) {
    if (!channel.playable) {
        // Yayın adresi olmayan kanal: ücretli (abonelik platformu) veya resmî web oynatıcısı
        val platforms = channel.platforms.ifEmpty { listOfNotNull(channel.webUrl?.let { "Resmî sayfa" to it }) }
        if (platforms.isEmpty()) return
        val message = buildString {
            channel.description?.let { append(it).append("\n\n") }
            if (channel.paid) append("Bu kanal ücretlidir ve AKREX TV içinde oynatılamaz. Aboneliğiniz varsa resmî platformda izleyebilirsiniz.")
            else append("Bu kanal yalnızca yayıncının resmî web oynatıcısında izlenebilir.")
        }
        val builder = android.app.AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(if (channel.paid) "${channel.name} • Ücretli" else channel.name)
            .setMessage(message)
            .setNegativeButton("Kapat", null)
        builder.setPositiveButton("${platforms[0].first} ile izle") { _, _ -> openUrl(context, platforms[0].second) }
        if (platforms.size > 1) builder.setNeutralButton("${platforms[1].first} ile izle") { _, _ -> openUrl(context, platforms[1].second) }
        builder.show()
        return
    }
    val ids = ArrayList(playlist.filter { it.playable }.map { it.id }.ifEmpty { listOf(channel.id) })
    if (channel.id !in ids) ids.add(0, channel.id)
    PlayerActivity.start(context, channel.id, ids)
}

@Composable
fun AkrexRoot(vm: AppViewModel = viewModel()) {
    var showSplash by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        // En az 1.8 sn göster; liste yüklenince (en fazla 4 sn) ana ekrana geç
        while (System.currentTimeMillis() - start < 4000) {
            val elapsed = System.currentTimeMillis() - start
            if (elapsed > 1800 && !vm.catalog.value.loading) break
            delay(100)
        }
        showSplash = false
    }

    AnimatedContent(
        targetState = showSplash,
        transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(500)) },
        label = "splash",
    ) { splash ->
        if (splash) SplashScreen() else MainScaffold(vm)
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Ana Sayfa", Icons.Filled.Home),
    Tab(Routes.LIVE, "Canlı TV", Icons.Filled.LiveTv),
    Tab(Routes.FAVORITES, "Favoriler", Icons.Filled.Favorite),
    Tab(Routes.RECENTS, "Son İzlenen", Icons.Filled.History),
    Tab(Routes.SETTINGS, "Ayarlar", Icons.Filled.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(vm: AppViewModel) {
    val nav = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: Routes.HOME
    val online by vm.online.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    UpdatePrompt(vm)

    LaunchedEffect(catalog.error) {
        catalog.error?.let {
            snackbar.showSnackbar(it)
            vm.clearError()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AkrexDrawer(currentRoute = route, onNavigate = { r ->
                scope.launch { drawerState.close() }
                navigateTab(nav, r)
            }, onRefresh = {
                scope.launch { drawerState.close() }
                vm.refresh()
            })
        },
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            modifier = Modifier.background(AkrexColors.BackgroundBrush),
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                val isTopLevel = tabs.any { it.route == route }
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        if (isTopLevel) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, "Menü", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        } else {
                            IconButton(onClick = { nav.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Color.White)
                            }
                        }
                    },
                    title = { AkrexWordmark(size = 26.sp) },
                    actions = {
                        if (route != Routes.SEARCH) {
                            IconButton(onClick = { nav.navigate(Routes.SEARCH) { launchSingleTop = true } }) {
                                Icon(Icons.Filled.Search, "Kanal ara", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar(containerColor = AkrexColors.Black.copy(alpha = 0.96f), tonalElevation = 0.dp) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { navigateTab(nav, tab.route) },
                            icon = { Icon(tab.icon, tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AkrexColors.ElectricLight,
                                selectedTextColor = AkrexColors.ElectricLight,
                                indicatorColor = AkrexColors.Electric.copy(alpha = 0.18f),
                                unselectedIconColor = AkrexColors.TextSecondary,
                                unselectedTextColor = AkrexColors.TextSecondary,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                AnimatedVisibility(!online, enter = expandVertically(), exit = shrinkVertically()) {
                    Row(
                        Modifier.fillMaxWidth().background(AkrexColors.Live.copy(alpha = 0.9f)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.WifiOff, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("İnternet bağlantısı yok. Bağlantı gelince yayınlar otomatik açılır.", color = Color.White, fontSize = 12.sp)
                    }
                }
                AkrexNavHost(nav, vm)
            }
        }
    }
}

private fun navigateTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AkrexNavHost(nav: NavHostController, vm: AppViewModel) {
    NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {
        composable(Routes.HOME) {
            HomeScreen(
                vm = vm,
                onCountry = { nav.navigate(Routes.country(it)) },
                onCategory = { nav.navigate(Routes.category(it)) },
                onAllCountries = { nav.navigate(Routes.COUNTRIES) },
                onAllCategories = { nav.navigate(Routes.CATEGORIES) },
                onAllChannels = { navigateTab(nav, Routes.LIVE) },
                onRecents = { navigateTab(nav, Routes.RECENTS) },
                onCatchup = { nav.navigate(Routes.CATCHUP) { launchSingleTop = true } },
                onFilms = { nav.navigate(Routes.FILMS) { launchSingleTop = true } },
            )
        }
        composable(Routes.LIVE) { ChannelListScreen(vm, ListMode.All) }
        composable(Routes.FAVORITES) { ChannelListScreen(vm, ListMode.Favorites) }
        composable(Routes.RECENTS) { ChannelListScreen(vm, ListMode.Recents) }
        composable(Routes.SEARCH) { ChannelListScreen(vm, ListMode.Search) }
        composable(Routes.SETTINGS) { SettingsScreen(vm) }
        composable(Routes.CATCHUP) { com.akrex.tv.ui.screens.CatchupScreen(vm) }
        composable(Routes.FILMS) { com.akrex.tv.ui.screens.FilmsScreen(vm) }
        composable(Routes.COUNTRIES) { CountriesScreen(vm) { nav.navigate(Routes.country(it)) } }
        composable(Routes.CATEGORIES) { CategoriesScreen(vm) { nav.navigate(Routes.category(it)) } }
        composable(Routes.COUNTRY, arguments = listOf(navArgument("code") { type = NavType.StringType })) {
            ChannelListScreen(vm, ListMode.Country(it.arguments?.getString("code") ?: "TR"))
        }
        composable(Routes.CATEGORY, arguments = listOf(navArgument("key") { type = NavType.StringType })) {
            ChannelListScreen(vm, ListMode.Category(it.arguments?.getString("key") ?: "general"))
        }
    }
}

@Composable
private fun AkrexDrawer(currentRoute: String, onNavigate: (String) -> Unit, onRefresh: () -> Unit) {
    ModalDrawerSheet(drawerContainerColor = AkrexColors.Navy) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.logo_tv), null, modifier = Modifier.height(96.dp))
            AkrexWordmark(size = 28.sp)
            Text("GLOBAL LIVE TELEVISION", color = AkrexColors.TextSecondary, fontSize = 11.sp, letterSpacing = 3.sp)
        }
        HorizontalDivider(color = AkrexColors.CardBorder)
        Spacer(Modifier.height(8.dp))
        val items = listOf(
            Triple(Routes.HOME, "Ana Sayfa", Icons.Filled.Home),
            Triple(Routes.COUNTRIES, "Ülkeler", Icons.Filled.Public),
            Triple(Routes.CATEGORIES, "Kategoriler", Icons.Filled.Category),
            Triple(Routes.LIVE, "Tüm Canlı Kanallar", Icons.Filled.LiveTv),
            Triple(Routes.CATCHUP, "Tekrar İzle", Icons.Filled.History),
            Triple(Routes.FILMS, "Ücretsiz Filmler", Icons.Filled.Movie),
            Triple(Routes.FAVORITES, "Favoriler", Icons.Filled.Favorite),
            Triple(Routes.RECENTS, "Son İzlenen", Icons.Filled.History),
            Triple(Routes.SEARCH, "Kanal Ara", Icons.Filled.Search),
            Triple(Routes.SETTINGS, "Ayarlar", Icons.Filled.Settings),
        )
        val colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = AkrexColors.Electric.copy(alpha = 0.2f),
            unselectedContainerColor = Color.Transparent,
            selectedTextColor = Color.White, unselectedTextColor = AkrexColors.TextPrimary,
            selectedIconColor = AkrexColors.ElectricLight, unselectedIconColor = AkrexColors.TextSecondary,
        )
        items.forEach { (r, label, icon) ->
            NavigationDrawerItem(
                label = { Text(label) }, selected = currentRoute == r,
                icon = { Icon(icon, null) }, onClick = { onNavigate(r) },
                colors = colors, modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        NavigationDrawerItem(
            label = { Text("Kanal listesini güncelle") }, selected = false,
            icon = { Icon(Icons.Filled.Refresh, null) }, onClick = onRefresh,
            colors = colors, modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun UpdatePrompt(vm: AppViewModel) {
    val update by vm.update.collectAsStateWithLifecycle()
    val dismissed by vm.updateDismissed.collectAsStateWithLifecycle()
    val info = when (val u = update) {
        is UpdateState.Available -> u.info
        is UpdateState.Downloading -> u.info
        is UpdateState.Ready -> u.info
        else -> null
    } ?: return
    if (dismissed) return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (update !is UpdateState.Downloading) vm.updateDismissed.value = true },
        containerColor = AkrexColors.Navy,
        title = { Text("Yeni sürüm: v${info.versionName}", color = Color.White) },
        text = {
            Column {
                Text(
                    "AKREX TV'nin yeni sürümü hazır. Uygulamayı silmenize gerek yok; mevcut uygulamanın üzerine kurulur, favorileriniz korunur.",
                    color = AkrexColors.TextSecondary, fontSize = 14.sp,
                )
                val u = update
                if (u is UpdateState.Downloading) {
                    Spacer(Modifier.height(14.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { u.progress }, color = AkrexColors.Cyan, modifier = Modifier.fillMaxWidth(),
                    )
                    Text("İndiriliyor… %${(u.progress * 100).toInt()}", color = Color.White, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                enabled = update !is UpdateState.Downloading,
                onClick = { vm.downloadAndInstall() },
            ) { Text(if (update is UpdateState.Ready) "Kur" else "Şimdi Güncelle") }
        },
        dismissButton = {
            if (update !is UpdateState.Downloading) {
                androidx.compose.material3.TextButton(onClick = { vm.updateDismissed.value = true }) { Text("Sonra") }
            }
        },
    )
}
