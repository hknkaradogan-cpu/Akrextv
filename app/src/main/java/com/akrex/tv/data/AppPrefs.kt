package com.akrex.tv.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Favoriler, son izlenenler ve ayarlar (SharedPreferences tabanlı, reaktif). */
class AppPrefs(context: Context) {
    private val sp = context.getSharedPreferences("akrex_prefs", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(sp.getStringSet(KEY_FAV, emptySet())!!.toSet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _recents = MutableStateFlow(
        sp.getString(KEY_RECENTS, "")!!.split('\n').filter { it.isNotBlank() }
    )
    val recents: StateFlow<List<String>> = _recents.asStateFlow()

    private val _customSourceUrl = MutableStateFlow(sp.getString(KEY_SOURCE, "")!!)
    val customSourceUrl: StateFlow<String> = _customSourceUrl.asStateFlow()

    private val _dataSaver = MutableStateFlow(sp.getBoolean(KEY_SAVER, false))
    val dataSaver: StateFlow<Boolean> = _dataSaver.asStateFlow()

    private val _blockedVideos = MutableStateFlow(sp.getStringSet("blocked_videos", emptySet())!!.toSet())
    /** Uygulama içinde oynatılamadığı görülen (yayıncının gömmeyi kapattığı) videolar */
    val blockedVideos: StateFlow<Set<String>> = _blockedVideos.asStateFlow()

    fun blockVideo(id: String) {
        val next = (_blockedVideos.value + id).toList().takeLast(500).toSet()
        _blockedVideos.value = next
        sp.edit().putStringSet("blocked_videos", next).apply()
    }

    fun toggleFavorite(id: String) {
        val next = _favorites.value.toMutableSet().apply { if (!add(id)) remove(id) }
        _favorites.value = next
        sp.edit().putStringSet(KEY_FAV, next).apply()
    }

    fun clearFavorites() {
        _favorites.value = emptySet()
        sp.edit().remove(KEY_FAV).apply()
    }

    fun addRecent(id: String) {
        val next = (listOf(id) + _recents.value.filter { it != id }).take(40)
        _recents.value = next
        sp.edit().putString(KEY_RECENTS, next.joinToString("\n")).apply()
    }

    fun clearRecents() {
        _recents.value = emptyList()
        sp.edit().remove(KEY_RECENTS).apply()
    }

    fun setCustomSource(url: String) {
        _customSourceUrl.value = url.trim()
        sp.edit().putString(KEY_SOURCE, url.trim()).apply()
    }

    fun setDataSaver(on: Boolean) {
        _dataSaver.value = on
        sp.edit().putBoolean(KEY_SAVER, on).apply()
    }

    private companion object {
        const val KEY_FAV = "favorites"
        const val KEY_RECENTS = "recents"
        const val KEY_SOURCE = "custom_source"
        const val KEY_SAVER = "data_saver"
    }
}
