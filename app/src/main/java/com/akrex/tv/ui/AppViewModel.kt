package com.akrex.tv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akrex.tv.AkrexApp
import com.akrex.tv.data.CatalogState
import com.akrex.tv.data.AppUpdater
import com.akrex.tv.data.UpdateInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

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
    val catchup: StateFlow<com.akrex.tv.data.CatchupState> = akrex.catchup.state

    fun refreshCatchup() = viewModelScope.launch { akrex.catchup.load() }

    private val _update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val update: StateFlow<UpdateState> = _update.asStateFlow()
    /** Açılışta bulunan güncelleme penceresi kapatıldı mı */
    val updateDismissed = MutableStateFlow(false)

    fun checkUpdate(manual: Boolean = false) = viewModelScope.launch {
        if (_update.value is UpdateState.Downloading) return@launch
        _update.value = UpdateState.Checking
        _update.value = runCatching { AppUpdater.check() }.fold(
            onSuccess = { info -> if (info != null) UpdateState.Available(info) else UpdateState.UpToDate },
            onFailure = { if (manual) UpdateState.Failed("Güncelleme denetlenemedi: ${it.message ?: "bağlantı hatası"}") else UpdateState.Idle },
        )
        if (manual) updateDismissed.value = false
    }

    fun downloadAndInstall() = viewModelScope.launch {
        val info = when (val s = _update.value) {
            is UpdateState.Available -> s.info
            is UpdateState.Ready -> { installReady(s.file); return@launch }
            else -> return@launch
        }
        _update.value = UpdateState.Downloading(info, 0f)
        runCatching {
            AppUpdater.download(getApplication(), info) { p -> _update.value = UpdateState.Downloading(info, p) }
        }.onSuccess { file ->
            _update.value = UpdateState.Ready(info, file)
            installReady(file)
        }.onFailure {
            _update.value = UpdateState.Failed("İndirme başarısız: ${it.message ?: "bağlantı hatası"}")
        }
    }

    private fun installReady(file: File) {
        val ctx = getApplication<Application>()
        if (!AppUpdater.canInstall(ctx)) AppUpdater.openInstallPermission(ctx)
        else AppUpdater.install(ctx, file)
    }

    init {
        viewModelScope.launch {
            repo.loadInitial()
            repo.refresh()
        }
        refreshCatchup()
        checkUpdate()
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
