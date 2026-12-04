package com.openlist.player.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.openlist.player.data.model.Account
import com.openlist.player.data.model.FsItem
import com.openlist.player.util.MediaTypeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AudioTrackInfo(
    val title: String,
    val path: String,
    val size: Long,
    val artworkUrl: String?
)

data class AudioPlayerState(
    val playlist: List<AudioTrackInfo> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val shuffleEnabled: Boolean = false,
    val siteName: String = "",
    val folderPath: String = "",
    val authToken: String = "",
    val embeddedArtwork: ByteArray? = null,
    val errorMessage: String? = null
) {
    val currentTrack: AudioTrackInfo?
        get() = playlist.getOrNull(currentIndex)
}

class AudioPlayerManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlayerState())
    val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updatePlaybackSnapshot()
            if (isPlaying) startProgressPolling() else stopProgressPolling()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            updatePlaybackSnapshot()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            updatePlaybackSnapshot()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            _state.value = _state.value.copy(embeddedArtwork = mediaMetadata.artworkData)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.value = _state.value.copy(repeatMode = repeatMode)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.value = _state.value.copy(shuffleEnabled = shuffleModeEnabled)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                errorMessage = error.localizedMessage ?: "音频播放出错 (${error.errorCodeName})"
            )
        }
    }

    private fun ensureController(onReady: (MediaController) -> Unit) {
        val existing = controller
        if (existing != null) {
            onReady(existing)
            return
        }

        val sessionToken = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        val future = controllerFuture ?: MediaController.Builder(context, sessionToken).buildAsync().also {
            controllerFuture = it
        }
        future.addListener({
            val mc = runCatching { future.get() }.getOrNull() ?: return@addListener
            if (controller == null) {
                controller = mc
                mc.addListener(playerListener)
                mc.repeatMode = _state.value.repeatMode
            }
            onReady(mc)
        }, ContextCompat.getMainExecutor(context))
    }

    fun playDirectoryAudios(
        account: Account,
        currentPath: String,
        audioItems: List<FsItem>,
        startIndex: Int,
        imageItems: List<FsItem> = emptyList(),
        password: String = ""
    ) {
        if (audioItems.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, audioItems.lastIndex)

        val imageByBaseName = imageItems.associateBy {
            it.name.substringBeforeLast('.', it.name).lowercase()
        }

        val tracks = audioItems.map { item ->
            val fullPath = MediaTypeUtils.joinPath(currentPath, item.name)
            val baseName = item.name.substringBeforeLast('.', item.name).lowercase()
            val matchedImage = imageByBaseName[baseName]
            val coverUrl = if (matchedImage != null) {
                MediaTypeUtils.resolvePlayableUrl(
                    account,
                    MediaTypeUtils.joinPath(currentPath, matchedImage.name),
                    null,
                    matchedImage.sign
                )
            } else {
                MediaTypeUtils.resolveUrl(account, item.thumb)
            }
            AudioTrackInfo(
                title = item.name,
                path = fullPath,
                size = item.size,
                artworkUrl = coverUrl
            )
        }

        val mediaItems = audioItems.mapIndexed { idx, item ->
            val track = tracks[idx]
            val uri = OpenListDataSource.buildOpenListUri(
                accountId = account.id,
                path = track.path,
                sign = item.sign,
                password = password
            )
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(item.name)
                .setArtist(account.name)
                .setAlbumTitle(currentPath)
            if (!track.artworkUrl.isNullOrBlank()) {
                metadataBuilder.setArtworkUri(Uri.parse(track.artworkUrl))
            }
            MediaItem.Builder()
                .setMediaId(track.path)
                .setUri(uri)
                .setMediaMetadata(metadataBuilder.build())
                .build()
        }

        _state.value = _state.value.copy(
            playlist = tracks,
            currentIndex = safeStart,
            siteName = account.name,
            folderPath = currentPath,
            authToken = account.token,
            errorMessage = null
        )

        ensureController { mc ->
            mc.setMediaItems(mediaItems, safeStart, 0L)
            mc.prepare()
            mc.play()
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun pauseIfPlaying() {
        controller?.let { if (it.isPlaying) it.pause() }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        _state.value = _state.value.copy(positionMs = positionMs)
    }

    fun skipToNext() {
        controller?.let {
            if (it.hasNextMediaItem()) {
                it.seekToNextMediaItem()
                it.play()
            }
        }
    }

    fun skipToPrevious() {
        controller?.let {
            if (it.hasPreviousMediaItem()) {
                it.seekToPreviousMediaItem()
                it.play()
            } else {
                it.seekTo(0L)
            }
        }
    }

    fun skipToIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.seekToDefaultPosition(index)
            mc.play()
        }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        controller?.repeatMode = next
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun toggleShuffle() {
        val next = !_state.value.shuffleEnabled
        controller?.shuffleModeEnabled = next
        _state.value = _state.value.copy(shuffleEnabled = next)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private fun updatePlaybackSnapshot() {
        val mc = controller ?: return
        _state.value = _state.value.copy(
            currentIndex = mc.currentMediaItemIndex,
            isPlaying = mc.isPlaying,
            isBuffering = mc.playbackState == Player.STATE_BUFFERING,
            positionMs = mc.currentPosition.coerceAtLeast(0L),
            durationMs = mc.duration.coerceAtLeast(0L),
            repeatMode = mc.repeatMode,
            shuffleEnabled = mc.shuffleModeEnabled,
            embeddedArtwork = mc.mediaMetadata.artworkData
        )
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    _state.value = _state.value.copy(
                        positionMs = mc.currentPosition.coerceAtLeast(0L),
                        durationMs = mc.duration.coerceAtLeast(0L)
                    )
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }
}
