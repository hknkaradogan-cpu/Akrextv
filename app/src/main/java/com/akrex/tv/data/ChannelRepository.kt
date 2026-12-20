package com.akrex.tv.data

import android.content.Context
import android.util.Log
import com.akrex.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class CatalogState(
    val channels: List<Channel> = emptyList(),
    val meta: CatalogMeta = CatalogMeta(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
) {
    private val byId: Map<String, Channel> by lazy { channels.associateBy { it.id } }
    fun channel(id: String): Channel? = byId[id]
}

/**
 * Kanal listesini yönetir:
 * 1) Önbellek (veya uygulama içi liste) anında yüklenir -> uygulama asla boş açılmaz.
 * 2) Uzak JSON/M3U kaynağı arka planda indirilir; geçerliyse önbelleğe yazılır.
 * 3) Uzak kaynağa ulaşılamazsa uygulama çökmeden mevcut listeyle devam eder.
 */
class ChannelRepository(
    private val context: Context,
    private val prefs: AppPrefs,
) {
    private val _state = MutableStateFlow(CatalogState())
    val state: StateFlow<CatalogState> = _state.asStateFlow()
    private val mutex = Mutex()
    private val cacheFile get() = File(context.filesDir, "channels_cache.txt")

    suspend fun loadInitial() = withContext(Dispatchers.IO) {
        if (_state.value.channels.isNotEmpty()) return@withContext
        val cached = runCatching {
            if (cacheFile.exists()) ChannelParser.parse(cacheFile.readText()) else null
        }.getOrNull()?.takeIf { it.channels.isNotEmpty() }
        val parsed = cached ?: runCatching {
            context.assets.open("channels.json").bufferedReader().use { ChannelParser.parse(it.readText()) }
        }.getOrNull()
        val source = if (cached != null) CatalogSource.CACHE else CatalogSource.BUNDLED
        _state.update {
            it.copy(
                channels = parsed?.channels.orEmpty(),
                meta = CatalogMeta(parsed?.updated, source, parsed?.channels?.size ?: 0),
                loading = false,
            )
        }
    }

    /** Uzak listeyi indirir. Başarısız olursa mevcut liste korunur. */
    suspend fun refresh(): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            _state.update { it.copy(refreshing = true, error = null) }
            val url = prefs.customSourceUrl.value.ifBlank { BuildConfig.CHANNELS_URL }
            val result = runCatching {
                val text = download(url)
                val parsed = ChannelParser.parse(text)
                require(parsed.channels.isNotEmpty()) { "Liste boş" }
                cacheFile.writeText(text)
                parsed
            }
            result.onSuccess { parsed ->
                _state.update {
                    it.copy(
                        channels = parsed.channels,
                        meta = CatalogMeta(parsed.updated, CatalogSource.REMOTE, parsed.channels.size),
                        loading = false,
                        refreshing = false,
                        error = null,
                    )
                }
            }.onFailure { e ->
                Log.w("AkrexRepo", "Uzak liste alınamadı: $url", e)
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = "Kanal listesi güncellenemedi (${e.message ?: "bağlantı hatası"}). Kayıtlı liste kullanılıyor.",
                    )
                }
            }
            result.isSuccess
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    private fun download(url: String): String {
        var current = url
        repeat(5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AkrexTV/${BuildConfig.VERSION_NAME} (Android)")
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    current = conn.getHeaderField("Location") ?: error("Yönlendirme hatası")
                    return@repeat
                }
                if (code != 200) error("HTTP $code")
                return conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        error("Çok fazla yönlendirme")
    }
}
