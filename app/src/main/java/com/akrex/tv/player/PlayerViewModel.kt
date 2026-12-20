package com.akrex.tv.player

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.akrex.tv.AkrexApp
import com.akrex.tv.data.Channel
import com.akrex.tv.data.StreamSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PlayStatus { LOADING, PLAYING, PAUSED, ERROR }

data class PlayerUiState(
    val channel: Channel? = null,
    val playlist: List<Channel> = emptyList(),
    val index: Int = 0,
    val status: PlayStatus = PlayStatus.LOADING,
    val message: String? = null,
    val sourceIndex: Int = 0,
    val reconnecting: Boolean = false,
    val videoHeight: Int = 0,
)

/**
 * Canlı yayın motoru:
 * - HLS/DASH/progressive, kanal başına Referer/User-Agent desteği
 * - Bağlantı kopunca üstel bekleme ile otomatik yeniden bağlanma
 * - Bir adres çalışmazsa kanalın yedek adreslerine otomatik geçiş
 * - Canlı pencerenin gerisinde kalınca otomatik canlıya dönme
 * - Bağlantı kalitesine göre uyarlamalı (ABR) kalite, isteğe bağlı veri tasarrufu
 */
@OptIn(UnstableApi::class)
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val akrex = app as AkrexApp
    private val prefs = akrex.prefs

    private val trackSelector = DefaultTrackSelector(app)
    val player: ExoPlayer = ExoPlayer.Builder(app)
        .setTrackSelector(trackSelector)
        .setBandwidthMeter(DefaultBandwidthMeter.getSingletonInstance(app))
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(8_000, 30_000, 1_200, 2_500)
                .build()
        )
        .build()
        .apply {
            playWhenReady = true
            setHandleAudioBecomingNoisy(true)
        }

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var networkRetries = 0
    private var retryJob: Job? = null
    private var watchdogJob: Job? = null
    private var initialized = false

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> _state.update {
                        if (it.status == PlayStatus.ERROR) it else it.copy(status = PlayStatus.LOADING)
                    }
                    Player.STATE_READY -> {
                        Log.i(TAG, "READY id=${_state.value.channel?.id} source=${_state.value.sourceIndex}")
                        networkRetries = 0
                        watchdogJob?.cancel()
                        _state.update {
                            it.copy(
                                status = if (player.playWhenReady) PlayStatus.PLAYING else PlayStatus.PAUSED,
                                message = null, reconnecting = false,
                            )
                        }
                    }
                    Player.STATE_ENDED -> {
                        // Canlı yayın bittiyse (kısa kesinti) yeniden bağlan
                        scheduleRetry("Yayın kesildi, yeniden bağlanılıyor…")
                    }
                    else -> Unit
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                _state.update {
                    if (it.status == PlayStatus.PLAYING || it.status == PlayStatus.PAUSED)
                        it.copy(status = if (playWhenReady) PlayStatus.PLAYING else PlayStatus.PAUSED)
                    else it
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) Log.i(TAG, "PLAYING id=${_state.value.channel?.id} pos=${player.currentPosition}")
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.height > 0) Log.i(TAG, "VIDEO id=${_state.value.channel?.id} ${videoSize.width}x${videoSize.height}")
                _state.update { it.copy(videoHeight = videoSize.height) }
            }

            override fun onPlayerError(error: PlaybackException) = handleError(error)
        })

        viewModelScope.launch {
            prefs.dataSaver.collect { applyDataSaver(it) }
        }
        viewModelScope.launch {
            akrex.network.online.collect { online ->
                if (online && (_state.value.status == PlayStatus.ERROR || _state.value.reconnecting)) {
                    retry()
                }
            }
        }
    }

    fun init(channelId: String, ids: List<String>) {
        if (initialized) return
        initialized = true
        viewModelScope.launch {
            akrex.repository.loadInitial()
            val catalog = akrex.repository.state.value
            val playlist = ids.mapNotNull { catalog.channel(it) }.ifEmpty { listOfNotNull(catalog.channel(channelId)) }
            val index = playlist.indexOfFirst { it.id == channelId }.coerceAtLeast(0)
            _state.update { it.copy(playlist = playlist) }
            if (playlist.isEmpty()) {
                _state.update { it.copy(status = PlayStatus.ERROR, message = "Kanal bulunamadı. Kanal listesini güncelleyin.") }
            } else {
                playIndex(index)
            }
        }
    }

    fun playIndex(index: Int) {
        val list = _state.value.playlist
        if (list.isEmpty()) return
        val i = ((index % list.size) + list.size) % list.size
        val ch = list[i]
        prefs.addRecent(ch.id)
        networkRetries = 0
        _state.update {
            it.copy(channel = ch, index = i, sourceIndex = 0, status = PlayStatus.LOADING, message = null, reconnecting = false, videoHeight = 0)
        }
        startSource()
    }

    fun next() = playIndex(_state.value.index + 1)
    fun previous() = playIndex(_state.value.index - 1)

    fun playChannel(channel: Channel) {
        val i = _state.value.playlist.indexOfFirst { it.id == channel.id }
        if (i >= 0) playIndex(i)
    }

    fun retry() {
        networkRetries = 0
        _state.update { it.copy(sourceIndex = 0, status = PlayStatus.LOADING, message = null, reconnecting = false) }
        startSource()
    }

    fun togglePlay() {
        if (_state.value.status == PlayStatus.ERROR) { retry(); return }
        if (player.isPlaying) player.pause() else {
            // Canlı yayına kaldığı yerden değil, canlı noktadan devam et
            if (player.isCurrentMediaItemLive) player.seekToDefaultPosition()
            player.play()
        }
    }

    fun onBackground() { player.pause() }
    fun onForeground() {
        if (_state.value.channel != null && _state.value.status != PlayStatus.ERROR) {
            if (player.isCurrentMediaItemLive) player.seekToDefaultPosition()
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    private fun currentSource(): StreamSource? {
        val s = _state.value
        return s.channel?.streams?.getOrNull(s.sourceIndex)
    }

    private fun startSource() {
        retryJob?.cancel()
        val src = currentSource() ?: run {
            _state.update { it.copy(status = PlayStatus.ERROR, message = "Bu kanal için yayın adresi yok.") }
            return
        }
        val headers = buildMap {
            src.referrer?.let {
                put("Referer", it)
                runCatching { Uri.parse(it) }.getOrNull()?.let { u ->
                    if (u.scheme != null && u.host != null) put("Origin", "${u.scheme}://${u.host}")
                }
            }
        }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(src.userAgent ?: DEFAULT_UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setDefaultRequestProperties(headers)
        val mediaSourceFactory = DefaultMediaSourceFactory(http)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))
        val lower = src.url.lowercase()
        val itemBuilder = MediaItem.Builder().setUri(src.url)
            .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setMaxPlaybackSpeed(1.04f).build())
        when {
            ".m3u8" in lower -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            ".mpd" in lower -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        player.setMediaSource(mediaSourceFactory.createMediaSource(itemBuilder.build()))
        player.prepare()
        player.playWhenReady = true
        startWatchdog()
    }

    /** İlk yükleme 25 sn içinde başlamazsa yedek adrese geç veya hata göster. */
    private fun startWatchdog() {
        watchdogJob?.cancel()
        val channelId = _state.value.channel?.id
        val source = _state.value.sourceIndex
        watchdogJob = viewModelScope.launch {
            delay(25_000)
            val s = _state.value
            if (s.channel?.id == channelId && s.sourceIndex == source && s.status == PlayStatus.LOADING) {
                failover("Yayın zaman aşımına uğradı.")
            }
        }
    }

    private fun handleError(error: PlaybackException) {
        watchdogJob?.cancel()
        Log.w(TAG, "PLAYER_ERROR id=${_state.value.channel?.id} code=${error.errorCodeName} ${error.cause?.message ?: ""}")
        when (error.errorCode) {
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                player.seekToDefaultPosition()
                player.prepare()
            }
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_TIMEOUT -> {
                if (!akrex.network.online.value) {
                    _state.update {
                        it.copy(status = PlayStatus.ERROR, reconnecting = true,
                            message = "İnternet bağlantısı yok. Bağlantı gelince yayın otomatik açılacak.")
                    }
                } else if (networkRetries < MAX_NETWORK_RETRIES) {
                    scheduleRetry("Bağlantı koptu, yeniden bağlanılıyor…")
                } else {
                    failover("Yayına bağlanılamadı.")
                }
            }
            else -> failover(describe(error))
        }
    }

    private fun scheduleRetry(message: String) {
        networkRetries++
        val wait = (1_500L * networkRetries).coerceAtMost(8_000L)
        _state.update { it.copy(status = PlayStatus.LOADING, reconnecting = true, message = message) }
        retryJob?.cancel()
        retryJob = viewModelScope.launch {
            delay(wait)
            if (networkRetries > MAX_NETWORK_RETRIES) {
                failover("Yayına bağlanılamadı.")
            } else {
                startSource()
            }
        }
    }

    /** Sıradaki yedek yayın adresine geçer; kalmadıysa hata ekranı gösterir. */
    private fun failover(reason: String) {
        val s = _state.value
        val count = s.channel?.streams?.size ?: 0
        if (s.sourceIndex + 1 < count) {
            networkRetries = 0
            _state.update { it.copy(sourceIndex = it.sourceIndex + 1, status = PlayStatus.LOADING, message = "Yedek yayına geçiliyor…") }
            startSource()
        } else {
            player.stop()
            Log.w(TAG, "FAILED id=${s.channel?.id} reason=$reason")
            val geo = s.channel?.geo
            _state.update {
                it.copy(status = PlayStatus.ERROR, reconnecting = false,
                    message = if (geo != null)
                        "$reason Bu kanal yayıncı tarafından yalnızca ${com.akrex.tv.data.Catalog.countryName(geo)} içinden izlenebilir."
                    else "$reason Yayıncı yayını geçici olarak durdurmuş veya bölgenizde kısıtlamış olabilir.")
            }
        }
    }

    private fun describe(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Yayın sunucusu yanıt vermedi."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "Yayın adresi artık mevcut değil."
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "Yayına erişim izni yok (bölge kısıtlaması olabilir)."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "Yayın biçimi okunamadı."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Cihazınız bu yayın biçimini desteklemiyor."
        else -> "Yayın açılamadı."
    }

    private fun applyDataSaver(on: Boolean) {
        val builder = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguages("tr", "en")
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        if (on) builder.setMaxVideoSize(854, 480).setMaxVideoBitrate(1_500_000)
        else builder.clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)
        player.trackSelectionParameters = builder.build()
    }

    override fun onCleared() {
        retryJob?.cancel()
        watchdogJob?.cancel()
        player.release()
    }

    companion object {
        private const val MAX_NETWORK_RETRIES = 4
        private const val TAG = "AkrexPlayer"
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36 AkrexTV"
    }
}
