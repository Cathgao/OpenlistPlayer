package com.openlist.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.openlist.player.data.model.Account
import com.openlist.player.data.model.FsItem
import com.openlist.player.ui.browser.BrowserScreen
import com.openlist.player.ui.home.HomeScreen
import com.openlist.player.ui.player.FullAudioPlayerScreen
import com.openlist.player.ui.player.ImageViewerScreen
import com.openlist.player.ui.player.MiniAudioPlayerBar
import com.openlist.player.ui.player.VideoPlayerScreen
import com.openlist.player.ui.theme.OpenListPlayerTheme

sealed class Screen {
    data object Home : Screen()
    data class Browser(val accountId: String) : Screen()
    data class VideoPlayer(
        val accountId: String,
        val path: String,
        val title: String,
        val password: String
    ) : Screen()
    data class ImageViewer(
        val account: Account,
        val currentPath: String,
        val imageItems: List<FsItem>,
        val startIndex: Int,
        val password: String
    ) : Screen()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OpenListPlayerTheme {
                OpenListAppRoot()
            }
        }
    }
}

@Composable
private fun OpenListAppRoot() {
    val context = LocalContext.current
    val audioManager = OpenListApplication.instance.audioPlayerManager
    val audioState by audioManager.state.collectAsState()

    var backStack by remember { mutableStateOf<List<Screen>>(listOf(Screen.Home)) }
    var isAudioPlayerExpanded by remember { mutableStateOf(false) }

    // Request notification permission on Android 13+ for audio playback controls
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val currentScreen = backStack.last()
    val showMiniPlayer = audioState.playlist.isNotEmpty() &&
        (currentScreen is Screen.Home || currentScreen is Screen.Browser)
    val miniBarBottomPadding = if (showMiniPlayer) PaddingValues(bottom = 72.dp) else PaddingValues(0.dp)

    fun push(screen: Screen) {
        backStack = backStack + screen
    }

    fun pop() {
        if (backStack.size > 1) {
            backStack = backStack.dropLast(1)
        }
    }

    if (isAudioPlayerExpanded) {
        BackHandler { isAudioPlayerExpanded = false }
    } else if (backStack.size > 1 && currentScreen !is Screen.Browser) {
        BackHandler { pop() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val screen = currentScreen) {
            is Screen.Home -> {
                HomeScreen(
                    onOpenAccount = { account -> push(Screen.Browser(account.id)) },
                    bottomPadding = miniBarBottomPadding
                )
            }

            is Screen.Browser -> {
                BrowserScreen(
                    accountId = screen.accountId,
                    onNavigateBack = { pop() },
                    onPlayVideo = { account, path, title, pwd ->
                        push(Screen.VideoPlayer(account.id, path, title, pwd))
                    },
                    onOpenImages = { account, dirPath, images, startIdx, pwd ->
                        push(Screen.ImageViewer(account, dirPath, images, startIdx, pwd))
                    },
                    onPlayAudio = { account, dirPath, audios, images, startIdx, pwd ->
                        audioManager.playDirectoryAudios(account, dirPath, audios, startIdx, images, pwd)
                    },
                    bottomPadding = miniBarBottomPadding
                )
            }

            is Screen.VideoPlayer -> {
                VideoPlayerScreen(
                    accountId = screen.accountId,
                    path = screen.path,
                    title = screen.title,
                    password = screen.password,
                    onBack = { pop() }
                )
            }

            is Screen.ImageViewer -> {
                ImageViewerScreen(
                    account = screen.account,
                    currentPath = screen.currentPath,
                    imageItems = screen.imageItems,
                    startIndex = screen.startIndex,
                    password = screen.password,
                    onBack = { pop() }
                )
            }
        }

        if (showMiniPlayer) {
            MiniAudioPlayerBar(
                state = audioState,
                manager = audioManager,
                onExpand = { isAudioPlayerExpanded = true },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        AnimatedVisibility(
            visible = isAudioPlayerExpanded,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            FullAudioPlayerScreen(
                state = audioState,
                manager = audioManager,
                onCollapse = { isAudioPlayerExpanded = false }
            )
        }
    }
}
