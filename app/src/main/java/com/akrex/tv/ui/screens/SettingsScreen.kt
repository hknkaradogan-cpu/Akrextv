package com.akrex.tv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akrex.tv.BuildConfig
import com.akrex.tv.R
import com.akrex.tv.ui.AppViewModel
import com.akrex.tv.ui.UpdateState
import com.akrex.tv.ui.components.AkrexWordmark
import com.akrex.tv.ui.components.akrexCard
import com.akrex.tv.ui.theme.AkrexColors

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val custom by vm.customSource.collectAsStateWithLifecycle()
    val saver by vm.dataSaver.collectAsStateWithLifecycle()
    var sourceText by rememberSaveable(custom) { mutableStateOf(custom) }
    var confirm by remember { mutableStateOf<String?>(null) }
    val update by vm.update.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Ayarlar", style = MaterialTheme.typography.headlineMedium, color = Color.White) }

        item {
            SettingCard(Icons.Filled.SystemUpdate, "Uygulama güncellemesi") {
                Text("Yüklü sürüm: ${BuildConfig.VERSION_NAME}", color = AkrexColors.TextSecondary, fontSize = 13.sp)
                val u = update
                Text(
                    when (u) {
                        UpdateState.Checking -> "Denetleniyor…"
                        UpdateState.UpToDate -> "Uygulama güncel ✓"
                        is UpdateState.Available -> "Yeni sürüm hazır: v${u.info.versionName}"
                        is UpdateState.Downloading -> "İndiriliyor… %${(u.progress * 100).toInt()}"
                        is UpdateState.Ready -> "İndirildi: v${u.info.versionName} — kurmak için dokunun"
                        is UpdateState.Failed -> u.message
                        UpdateState.Idle -> "Açılışta otomatik denetlenir"
                    },
                    color = if (u is UpdateState.Failed) AkrexColors.Live else AkrexColors.ElectricLight, fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (u is UpdateState.Available || u is UpdateState.Ready) vm.downloadAndInstall() else vm.checkUpdate(manual = true)
                    },
                    enabled = u !is UpdateState.Checking && u !is UpdateState.Downloading,
                    colors = ButtonDefaults.buttonColors(containerColor = AkrexColors.Electric),
                ) {
                    Text(if (u is UpdateState.Available || u is UpdateState.Ready) "Şimdi güncelle" else "Güncellemeleri denetle")
                }
            }
        }

        item {
            SettingCard(if (online) Icons.Filled.Wifi else Icons.Filled.WifiOff, "İnternet bağlantısı") {
                Text(
                    if (online) "Bağlı — yayınlar oynatılabilir" else "Bağlantı yok — bağlantı gelince yayınlar otomatik açılır",
                    color = if (online) AkrexColors.ElectricLight else AkrexColors.Live, fontSize = 13.sp,
                )
            }
        }

        item {
            SettingCard(Icons.Filled.Refresh, "Kanal listesi") {
                Text("${catalog.channels.size} kanal • ${catalog.meta.source.label}", color = AkrexColors.TextSecondary, fontSize = 13.sp)
                catalog.meta.updated?.let {
                    Text("Son test/güncelleme: ${it.replace('T', ' ').take(16)} (UTC)", color = AkrexColors.TextSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { vm.refresh() }, enabled = !catalog.refreshing,
                    colors = ButtonDefaults.buttonColors(containerColor = AkrexColors.Electric),
                ) {
                    if (catalog.refreshing) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Güncelleniyor…")
                    } else {
                        Text("Kanal listesini yenile")
                    }
                }
            }
        }

        item {
            SettingCard(Icons.Filled.DataSaverOn, "Veri tasarrufu") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Açıkken yayınlar en fazla 480p oynatılır. Kapalıyken kalite internet hızınıza göre otomatik ayarlanır.",
                        color = AkrexColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = saver, onCheckedChange = { vm.setDataSaver(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = AkrexColors.Electric),
                    )
                }
            }
        }

        item {
            SettingCard(Icons.Filled.Link, "Özel kanal listesi (JSON veya M3U)") {
                Text(
                    "Boş bırakırsanız AKREX TV'nin her gün test edilen resmî listesi kullanılır. Kendi yasal M3U/JSON adresinizi ekleyebilirsiniz.",
                    color = AkrexColors.TextSecondary, fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = sourceText, onValueChange = { sourceText = it }, singleLine = true,
                    placeholder = { Text("https://…/liste.m3u") },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AkrexColors.Electric, unfocusedBorderColor = AkrexColors.CardBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row {
                    TextButton(onClick = { vm.setCustomSource(sourceText) }) { Text("Kaydet ve yükle") }
                    if (custom.isNotBlank()) {
                        TextButton(onClick = { sourceText = ""; vm.setCustomSource("") }) { Text("Varsayılana dön") }
                    }
                }
            }
        }

        item {
            SettingCard(Icons.Filled.DeleteSweep, "Veriler") {
                Row {
                    TextButton(onClick = { confirm = "recents" }) {
                        Icon(Icons.Filled.DeleteSweep, null); Spacer(Modifier.width(4.dp)); Text("Geçmişi temizle")
                    }
                    TextButton(onClick = { confirm = "favorites" }) {
                        Icon(Icons.Filled.HeartBroken, null); Spacer(Modifier.width(4.dp)); Text("Favorileri sil")
                    }
                }
            }
        }

        item {
            SettingCard(Icons.Filled.Info, "Hakkında") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.logo_tv), null, modifier = Modifier.height(80.dp))
                    AkrexWordmark(size = 24.sp)
                    Text("Sürüm ${BuildConfig.VERSION_NAME}", color = AkrexColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "AKREX TV, yayıncıların internet üzerinden herkese açık ve ücretsiz sunduğu canlı yayınları listeler. " +
                            "Yayın içerikleri ve hakları ilgili kanallara aittir. Kanal listesi her gün otomatik test edilir; " +
                            "çalışmayan yayınlar listeden kaldırılır. Bazı yayınlar bulunduğunuz ülkeye göre kısıtlanabilir.",
                        color = AkrexColors.TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (what == "recents") "Geçmiş temizlensin mi?" else "Favoriler silinsin mi?") },
            text = { Text("Bu işlem geri alınamaz.") },
            confirmButton = {
                TextButton(onClick = {
                    if (what == "recents") vm.clearRecents() else vm.clearFavorites()
                    confirm = null
                }) { Text("Evet") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Vazgeç") } },
            containerColor = AkrexColors.Navy,
        )
    }
}

@Composable
private fun SettingCard(icon: ImageVector, title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().akrexCard().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = AkrexColors.ElectricLight)
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}
