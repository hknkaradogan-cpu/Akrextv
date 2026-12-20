package com.akrex.tv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akrex.tv.AkrexApp
import com.akrex.tv.data.CatalogState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val akrex = app as AkrexApp
    val prefs = akrex.prefs
    private val repo = akrex.repository

    val catalog: StateFlow<CatalogState> = repo.state
    val favorites: StateFlow<Set<String>> = prefs.favorites
    val recents: StateFlow<List<String>> = prefs.recents
    val online: StateFlow<Boolean> = akrex.network.online
    val customSource: StateFlow<String> = prefs.customSourceUrl
    val dataSaver: StateFlow<Boolean> = prefs.dataSaver

    init {
        viewModelScope.launch {
            repo.loadInitial()
            repo.refresh()
        }
        // Bağlantı geri geldiğinde ve liste hiç güncellenemediyse tekrar dene
        viewModelScope.launch {
            var wasOffline = !online.value
            online.collect { isOnline ->
                if (isOnline && wasOffline && catalog.value.error != null) repo.refresh()
                wasOffline = !isOnline
            }
        }
    }

    fun refresh() = viewModelScope.launch { repo.refresh() }
    fun clearError() = repo.clearError()
    fun toggleFavorite(id: String) = prefs.toggleFavorite(id)
    fun clearFavorites() = prefs.clearFavorites()
    fun clearRecents() = prefs.clearRecents()
    fun setDataSaver(on: Boolean) = prefs.setDataSaver(on)
    fun setCustomSource(url: String) {
        prefs.setCustomSource(url)
        refresh()
    }
}
