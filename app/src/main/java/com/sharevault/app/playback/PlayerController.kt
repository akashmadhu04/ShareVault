package com.sharevault.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.sharevault.app.data.model.VaultItemEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PlayerUiState(
    val currentItem: VaultItemEntity? = null,
    val queue: List<VaultItemEntity> = emptyList(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val sleepTimerRemainingMin: Int? = null,
)

class PlayerController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var sleepJob: Job? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val itemsById = mutableMapOf<String, VaultItemEntity>()

    private fun withController(action: (MediaController) -> Unit) {
        val existing = controller
        if (existing != null) {
            action(existing)
            return
        }
        val token = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }.getOrNull()?.let { mc ->
                    controller = mc
                    mc.addListener(listener)
                    startProgressLoop()
                    action(mc)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val item = mediaItem?.mediaId?.let { itemsById[it] }
            _state.value = _state.value.copy(
                currentItem = item ?: _state.value.currentItem,
                durationMs = controller?.duration?.coerceAtLeast(0L) ?: 0L,
            )
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.value = _state.value.copy(shuffleEnabled = shuffleModeEnabled)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.value = _state.value.copy(repeatMode = repeatMode)
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val mc = controller
                if (mc != null && mc.playbackState != Player.STATE_IDLE) {
                    _state.value = _state.value.copy(
                        positionMs = mc.currentPosition.coerceAtLeast(0L),
                        durationMs = mc.duration.coerceAtLeast(0L),
                    )
                }
                delay(400L)
            }
        }
    }

    fun playItem(item: VaultItemEntity, queue: List<VaultItemEntity> = listOf(item)) {
        val validQueue = queue.filter { !it.mediaLocalPath.isNullOrBlank() && File(it.mediaLocalPath).exists() }
        if (validQueue.isEmpty()) return
        val startIndex = validQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        itemsById.clear()
        val mediaItems = validQueue.map { entry ->
            itemsById[entry.id.toString()] = entry
            val thumbUri = entry.thumbnailPath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)) }
            MediaItem.Builder()
                .setMediaId(entry.id.toString())
                .setUri(Uri.fromFile(File(entry.mediaLocalPath!!)))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(entry.title)
                        .setArtist(entry.uploader?.takeIf { it.isNotBlank() } ?: entry.platform ?: "ShareVault")
                        .setArtworkUri(thumbUri)
                        .build()
                )
                .build()
        }

        _state.value = _state.value.copy(queue = validQueue, currentItem = validQueue[startIndex])
        withController { mc ->
            mc.setMediaItems(mediaItems, startIndex, 0L)
            mc.prepare()
            mc.play()
        }
    }

    fun togglePlayPause() = withController { mc ->
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun seekTo(posMs: Long) = withController { mc -> mc.seekTo(posMs.coerceAtLeast(0L)) }

    fun next() = withController { mc -> if (mc.hasNextMediaItem()) mc.seekToNextMediaItem() }

    fun previous() = withController { mc ->
        if (mc.currentPosition > 3000L) mc.seekTo(0L) else if (mc.hasPreviousMediaItem()) mc.seekToPreviousMediaItem()
    }

    fun toggleShuffle() = withController { mc -> mc.shuffleModeEnabled = !mc.shuffleModeEnabled }

    fun cycleRepeat() = withController { mc ->
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSpeed(speed: Float) = withController { mc ->
        mc.setPlaybackSpeed(speed)
        _state.value = _state.value.copy(playbackSpeed = speed)
    }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerRemainingMin = null)
            return
        }
        _state.value = _state.value.copy(sleepTimerRemainingMin = minutes)
        sleepJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                _state.value = _state.value.copy(sleepTimerRemainingMin = remaining.takeIf { it > 0 })
            }
            controller?.pause()
        }
    }

    fun stopAndClear() {
        controller?.stop()
        controller?.clearMediaItems()
        sleepJob?.cancel()
        _state.value = PlayerUiState()
    }
}
