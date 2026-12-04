package com.openlist.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.openlist.player.OpenListApplication
import com.openlist.player.R
import com.openlist.player.player.OpenListDataSource
import com.openlist.player.util.MediaTypeUtils
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class VideoGestureMode {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME
}

private data class GestureHudState(
    val icon: ImageVector,
    val label: String,
    val progress: Float? = null
)

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    accountId: String,
    path: String,
    title: String,
    password: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var playbackError by remember { mutableStateOf<String?>(null) }
    var currentSpeed by remember { mutableFloatStateOf(1.0f) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var decoderLabel by remember { mutableStateOf("硬件解码") }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var unlockButtonVisible by remember { mutableStateOf(false) }
    var gestureHud by remember { mutableStateOf<GestureHudState?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // Pause audio player if it's currently playing
    DisposableEffect(Unit) {
        OpenListApplication.instance.audioPlayerManager.pauseIfPlaying()

        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                val lp = window.attributes
                lp.screenBrightness = -1f
                window.attributes = lp
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val exoPlayer = remember(accountId, path) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            .setEnableDecoderFallback(true)

        val mediaSourceFactory = DefaultMediaSourceFactory(OpenListDataSource.createFactory())

        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(OpenListDataSource.createLoadControl())
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                val uri = OpenListDataSource.buildOpenListUri(
                    accountId = accountId,
                    path = path,
                    password = password
                )
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (exoPlayer.duration > 0) {
                    durationMs = exoPlayer.duration
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.localizedMessage ?: "视频播放失败 (${error.errorCodeName})"
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    decoderLabel = "硬解 ${videoSize.width}×${videoSize.height}"
                    if (videoSize.width > videoSize.height && !isLandscape) {
                        isLandscape = true
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Poll playback progress
    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            delay(400L)
        }
    }

    // Auto-hide controls
    LaunchedEffect(controlsVisible, isPlaying, speedMenuExpanded) {
        if (controlsVisible && isPlaying && !speedMenuExpanded) {
            delay(4000L)
            controlsVisible = false
        }
    }

    // Auto-hide unlock button when locked
    LaunchedEffect(unlockButtonVisible, isLocked) {
        if (isLocked && unlockButtonVisible) {
            delay(3000L)
            unlockButtonVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
    ) {
        AndroidView(
            factory = { ctx ->
                val view = LayoutInflater.from(ctx).inflate(R.layout.video_player_view, null, false) as PlayerView
                view.player = exoPlayer
                view
            },
            modifier = Modifier.fillMaxSize()
        )

        // Gesture overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked) {
                    detectTapGestures(
                        onTap = {
                            if (isLocked) {
                                unlockButtonVisible = !unlockButtonVisible
                            } else {
                                controlsVisible = !controlsVisible
                            }
                        },
                        onDoubleTap = {
                            if (!isLocked) {
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                    gestureHud = GestureHudState(Icons.Default.Pause, "已暂停")
                                } else {
                                    exoPlayer.play()
                                    gestureHud = GestureHudState(Icons.Default.PlayArrow, "继续播放")
                                }
                            }
                        }
                    )
                }
                .pointerInput(isLocked, containerSize) {
                    if (isLocked) return@pointerInput

                    var mode = VideoGestureMode.NONE
                    var startX = 0f
                    var totalDx = 0f
                    var totalDy = 0f
                    var initialPositionMs = 0L
                    var pendingSeekMs = 0L
                    var initialBrightness = 0.5f
                    var initialVolumeFloat = 0f
                    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

                    detectDragGestures(
                        onDragStart = { offset ->
                            mode = VideoGestureMode.NONE
                            startX = offset.x
                            totalDx = 0f
                            totalDy = 0f
                            initialPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            pendingSeekMs = initialPositionMs

                            val currentWinBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
                            initialBrightness = if (currentWinBrightness >= 0f) {
                                currentWinBrightness
                            } else {
                                runCatching {
                                    Settings.System.getInt(
                                        context.contentResolver,
                                        Settings.System.SCREEN_BRIGHTNESS
                                    ) / 255f
                                }.getOrDefault(0.5f)
                            }.coerceIn(0.01f, 1f)

                            initialVolumeFloat = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalDx += dragAmount.x
                            totalDy += dragAmount.y

                            if (mode == VideoGestureMode.NONE && (abs(totalDx) > 12f || abs(totalDy) > 12f)) {
                                mode = when {
                                    abs(totalDx) > abs(totalDy) -> VideoGestureMode.SEEK
                                    startX < (containerSize.width.coerceAtLeast(1) / 2f) -> VideoGestureMode.BRIGHTNESS
                                    else -> VideoGestureMode.VOLUME
                                }
                            }

                            val widthPx = containerSize.width.coerceAtLeast(1).toFloat()
                            val heightPx = containerSize.height.coerceAtLeast(1).toFloat()

                            when (mode) {
                                VideoGestureMode.SEEK -> {
                                    val totalDur = exoPlayer.duration.coerceAtLeast(0L)
                                    val deltaMs = ((totalDx / widthPx) * 90_000L).toLong()
                                    pendingSeekMs = if (totalDur > 0L) {
                                        (initialPositionMs + deltaMs).coerceIn(0L, totalDur)
                                    } else {
                                        (initialPositionMs + deltaMs).coerceAtLeast(0L)
                                    }
                                    val diffSec = ((pendingSeekMs - initialPositionMs) / 1000L)
                                    val prefix = if (diffSec >= 0) "+${diffSec}s" else "${diffSec}s"
                                    val icon = if (diffSec >= 0) Icons.Default.FastForward else Icons.Default.FastRewind
                                    val durStr = if (totalDur > 0L) " / ${MediaTypeUtils.formatDuration(totalDur)}" else ""
                                    gestureHud = GestureHudState(
                                        icon = icon,
                                        label = "${MediaTypeUtils.formatDuration(pendingSeekMs)}$durStr ($prefix)"
                                    )
                                }

                                VideoGestureMode.BRIGHTNESS -> {
                                    val delta = -totalDy / (heightPx * 0.7f)
                                    val newBrightness = (initialBrightness + delta).coerceIn(0.01f, 1.0f)
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = newBrightness
                                        win.attributes = lp
                                    }
                                    val pct = (newBrightness * 100).roundToInt()
                                    gestureHud = GestureHudState(
                                        icon = Icons.Default.Brightness6,
                                        label = "亮度 $pct%",
                                        progress = newBrightness
                                    )
                                }

                                VideoGestureMode.VOLUME -> {
                                    val delta = (-totalDy / (heightPx * 0.7f)) * maxVolume
                                    val newVolFloat = (initialVolumeFloat + delta).coerceIn(0f, maxVolume.toFloat())
                                    val newVol = newVolFloat.roundToInt()
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                                    val fraction = newVol.toFloat() / maxVolume.toFloat()
                                    val pct = (fraction * 100).roundToInt()
                                    gestureHud = GestureHudState(
                                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                                        label = "音量 $pct%",
                                        progress = fraction
                                    )
                                }

                                VideoGestureMode.NONE -> Unit
                            }
                        },
                        onDragEnd = {
                            if (mode == VideoGestureMode.SEEK) {
                                exoPlayer.seekTo(pendingSeekMs)
                                positionMs = pendingSeekMs
                            }
                            mode = VideoGestureMode.NONE
                            gestureHud = null
                        },
                        onDragCancel = {
                            mode = VideoGestureMode.NONE
                            gestureHud = null
                        }
                    )
                }
        )

        // Auto-clear tap HUD (like double-tap Play/Pause)
        LaunchedEffect(gestureHud) {
            val hud = gestureHud
            if (hud != null && (hud.icon == Icons.Default.PlayArrow || hud.icon == Icons.Default.Pause)) {
                delay(700L)
                if (gestureHud == hud) gestureHud = null
            }
        }

        // Top overlay bar
        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
                }
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = decoderLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Box {
                    IconButton(onClick = { speedMenuExpanded = true }) {
                        Icon(Icons.Default.Speed, contentDescription = "倍速", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = speedMenuExpanded,
                        onDismissRequest = { speedMenuExpanded = false }
                    ) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x" + if (speed == currentSpeed) " ✓" else "") },
                                onClick = {
                                    currentSpeed = speed
                                    exoPlayer.setPlaybackSpeed(speed)
                                    speedMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    isLandscape = !isLandscape
                    activity?.requestedOrientation = if (isLandscape) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                }) {
                    Icon(Icons.Default.ScreenRotation, contentDescription = "旋转屏幕", tint = Color.White)
                }
                IconButton(onClick = {
                    isLocked = true
                    controlsVisible = false
                    unlockButtonVisible = true
                }) {
                    Icon(Icons.Default.LockOpen, contentDescription = "锁定手势", tint = Color.White)
                }
            }
        }

        // Bottom control bar
        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            var isSeeking by remember { mutableStateOf(false) }
            var sliderPos by remember { mutableFloatStateOf(0f) }
            val safeDuration = durationMs.coerceAtLeast(1L)
            val fraction = if (isSeeking) {
                sliderPos
            } else {
                (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                }) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "播放/暂停",
                        tint = Color.White
                    )
                }
                Text(
                    text = MediaTypeUtils.formatDuration(if (isSeeking) (sliderPos * safeDuration).toLong() else positionMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
                Slider(
                    value = fraction,
                    onValueChange = {
                        isSeeking = true
                        sliderPos = it
                    },
                    onValueChangeFinished = {
                        val target = (sliderPos * safeDuration).toLong()
                        exoPlayer.seekTo(target)
                        positionMs = target
                        isSeeking = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color(0xFF8AB4F8),
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                Text(
                    text = MediaTypeUtils.formatDuration(durationMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }

        // Floating Lock/Unlock button when locked
        AnimatedVisibility(
            visible = isLocked && unlockButtonVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 20.dp)
        ) {
            Surface(
                onClick = {
                    isLocked = false
                    unlockButtonVisible = false
                    controlsVisible = true
                },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "解锁手势",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(14.dp)
                        .size(24.dp)
                )
            }
        }

        // Center buffering indicator
        if (isBuffering && gestureHud == null && playbackError == null) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Center gesture HUD
        gestureHud?.let { hud ->
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = hud.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = hud.label,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    hud.progress?.let { p ->
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { p.coerceIn(0f, 1f) },
                            color = Color(0xFF8AB4F8),
                            trackColor = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier
                                .width(120.dp)
                                .height(4.dp)
                        )
                    }
                }
            }
        }

        playbackError?.let { msg ->
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Text(
                    text = msg,
                    color = Color(0xFFFF8A80),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}
