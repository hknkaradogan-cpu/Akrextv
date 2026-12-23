package com.akrex.tv.data

import android.content.Context
import com.akrex.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Kanalın resmî YouTube hesabında yayınlanmış bir bölüm/kesit. */
data class CatchupItem(
    val id: String,
    val title: String,
    val series: String,
    val episode: Int,
    val channel: String,
    val channelId: String,
    val durationSec: Int,
    val full: Boolean,
    val publishedMs: Long,
    val thumbnail: String,
    val url: String,
    /** false: yayıncı gömülü oynatıcıyı kapatmış, uygulama içi mobil oynatıcıyla açılır */
    val embeddable: Boolean = true,
)

/** Hak sahibi film şirketinin resmî kanalında ücretsiz yayınlanan tam film. */
data class FilmItem(
    val id: String,
    val title: String,
    val owner: String,
    val durationSec: Int,
    val thumbnail: String,
    val embeddable: Boolean,
)

data class CatchupArchive(val name: String, val channelId: String, val url: String)

data class CatchupState(
    val items: List<CatchupItem> = emptyList(),
    val archives: List<CatchupArchive> = emptyList(),
    val days: Int = 30,
    val films: List<FilmItem> = emptyList(),
    val updated: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

/** "Tekrar İzle" verisi: önbellekten anında, sonra GitHub'daki güncel listeden. */
class CatchupRepository(private val context: Context) {
    private val _state = MutableStateFlow(CatchupState())
    val state: StateFlow<CatchupState> = _state.asStateFlow()
    private val cache get() = File(context.filesDir, "catchup_cache.json")

    suspend fun load() = withContext(Dispatchers.IO) {
        if (_state.value.items.isEmpty()) {
            runCatching { parse(cache.readText()) }.getOrNull()?.let { _state.value = it.copy(loading = true) }
        }
        val remote = runCatching {
            val text = download(BuildConfig.CHANNELS_URL.replace("channels.json", "catchup.json"))
            val parsed = parse(text)
            cache.writeText(text)
            parsed
        }
        _state.value = remote.getOrNull()?.copy(loading = false)
            ?: _state.value.copy(loading = false, error = "Tekrar İzle listesi güncellenemedi.")
    }

    private fun parse(text: String): CatchupState {
        val root = JSONObject(text)
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val items = root.optJSONArray("items")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").ifBlank { return@mapNotNull null }
                CatchupItem(
                    id = id,
                    title = o.optString("title"),
                    series = o.optString("series").ifBlank { o.optString("channel") },
                    episode = o.optInt("episode", 0),
                    channel = o.optString("channel"),
                    channelId = o.optString("channel_id"),
                    durationSec = o.optInt("duration", 0),
                    full = o.optBoolean("full", false),
                    publishedMs = runCatching { fmt.parse(o.optString("published").take(19))!!.time }.getOrDefault(0L),
                    thumbnail = o.optString("thumbnail"),
                    url = o.optString("url").ifBlank { "https://www.youtube.com/watch?v=$id" },
                    embeddable = o.optBoolean("embeddable", true),
                )
            }
        }.orEmpty()
        val archives = root.optJSONArray("platforms")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { CatchupArchive(it.optString("name"), it.optString("channel_id"), it.optString("url")) }
            }
        }.orEmpty()
        val films = root.optJSONArray("films")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").ifBlank { return@mapNotNull null }
                FilmItem(
                    id, o.optString("title"), o.optString("owner"), o.optInt("duration", 0),
                    o.optString("thumbnail").ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" },
                    o.optBoolean("embeddable", true),
                )
            }
        }.orEmpty()
        return CatchupState(items, archives, root.optInt("days", 30), films, root.optString("updated").ifBlank { null })
    }

    private fun download(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 20_000
            setRequestProperty("User-Agent", "AkrexTV/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }
}
