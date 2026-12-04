package com.openlist.player.ui.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.openlist.player.data.model.Account
import com.openlist.player.data.model.FsItem
import com.openlist.player.util.MediaCategory
import com.openlist.player.util.MediaTypeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    accountId: String,
    onNavigateBack: () -> Unit,
    onPlayVideo: (account: Account, path: String, title: String, password: String) -> Unit,
    onOpenImages: (account: Account, currentPath: String, imageItems: List<FsItem>, startIndex: Int, password: String) -> Unit,
    onPlayAudio: (account: Account, currentPath: String, audioItems: List<FsItem>, imageItems: List<FsItem>, startIndex: Int, password: String) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    vm: BrowserViewModel = viewModel(key = accountId)
) {
    val state by vm.uiState.collectAsState()
    val isSwitchingAccount = state.account?.id != accountId
    var showSearch by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(accountId) {
        vm.init(accountId)
    }

    BackHandler {
        if (showSearch) {
            showSearch = false
            vm.setSearchQuery("")
        } else if (!vm.navigateUp()) {
            onNavigateBack()
        }
    }

    val filteredItems = remember(state.items, state.searchQuery) {
        if (state.searchQuery.isBlank()) {
            state.items
        } else {
            state.items.filter { it.name.contains(state.searchQuery, ignoreCase = true) }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            if (!vm.navigateUp()) {
                                onNavigateBack()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = if (isSwitchingAccount) "文件浏览" else (state.account?.name ?: "文件浏览"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isSwitchingAccount) "" else state.currentPath,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            showSearch = !showSearch
                            if (!showSearch) vm.setSearchQuery("")
                        }) {
                            Icon(
                                if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "搜索"
                            )
                        }
                        IconButton(onClick = { vm.toggleGridView() }) {
                            Icon(
                                if (state.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                contentDescription = "切换视图"
                            )
                        }
                        Box {
                            IconButton(onClick = { sortMenuExpanded = true }) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "排序")
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("按名称排序") },
                                    onClick = {
                                        sortMenuExpanded = false
                                        vm.setSortOrder(SortOrder.NAME_ASC)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("按大小降序") },
                                    onClick = {
                                        sortMenuExpanded = false
                                        vm.setSortOrder(SortOrder.SIZE_DESC)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("按修改时间") },
                                    onClick = {
                                        sortMenuExpanded = false
                                        vm.setSortOrder(SortOrder.MODIFIED_DESC)
                                    }
                                )
                            }
                        }
                        IconButton(onClick = { vm.loadDirectory(state.currentPath, refresh = true) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新")
                        }
                    }
                )
                if (showSearch) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { vm.setSearchQuery(it) },
                        placeholder = { Text("搜索当前目录文件...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isSwitchingAccount || state.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                state.errorMessage != null && state.items.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.errorMessage ?: "加载失败",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { vm.loadDirectory(state.currentPath, refresh = true) }) {
                            Text("重试")
                        }
                    }
                }

                filteredItems.isEmpty() -> {
                    Text(
                        text = if (state.searchQuery.isNotBlank()) "没有匹配的文件" else "空目录",
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                state.isGridView -> {
                    val account = state.account
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 8.dp,
                            bottom = 16.dp + bottomPadding.calculateBottomPadding()
                        ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredItems, key = { it.name }) { item ->
                            if (account != null) {
                                GridFileItem(
                                    account = account,
                                    item = item,
                                    onClick = {
                                        handleItemClick(
                                            item = item,
                                            account = account,
                                            state = state,
                                            vm = vm,
                                            onPlayVideo = onPlayVideo,
                                            onOpenImages = onOpenImages,
                                            onPlayAudio = onPlayAudio
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                else -> {
                    val account = state.account
                    LazyColumn(
                        contentPadding = PaddingValues(
                            bottom = 16.dp + bottomPadding.calculateBottomPadding()
                        ),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredItems, key = { it.name }) { item ->
                            if (account != null) {
                                ListFileItem(
                                    account = account,
                                    item = item,
                                    onClick = {
                                        handleItemClick(
                                            item = item,
                                            account = account,
                                            state = state,
                                            vm = vm,
                                            onPlayVideo = onPlayVideo,
                                            onOpenImages = onOpenImages,
                                            onPlayAudio = onPlayAudio
                                        )
                                    }
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    state.needPasswordForPath?.let { lockedPath ->
        FolderPasswordDialog(
            path = lockedPath,
            onDismiss = { vm.dismissPasswordPrompt() },
            onSubmit = { pwd -> vm.submitFolderPassword(lockedPath, pwd) }
        )
    }
}

private fun handleItemClick(
    item: FsItem,
    account: Account,
    state: BrowserUiState,
    vm: BrowserViewModel,
    onPlayVideo: (Account, String, String, String) -> Unit,
    onOpenImages: (Account, String, List<FsItem>, Int, String) -> Unit,
    onPlayAudio: (Account, String, List<FsItem>, List<FsItem>, Int, String) -> Unit
) {
    val fullPath = MediaTypeUtils.joinPath(state.currentPath, item.name)
    val pwd = vm.getCurrentFolderPassword()
    when (MediaTypeUtils.categorize(item)) {
        MediaCategory.FOLDER -> vm.loadDirectory(fullPath)
        MediaCategory.VIDEO -> onPlayVideo(account, fullPath, item.name, pwd)
        MediaCategory.IMAGE -> {
            val images = vm.getImageItemsInCurrentDir()
            val idx = images.indexOfFirst { it.name == item.name }.coerceAtLeast(0)
            onOpenImages(account, state.currentPath, images, idx, pwd)
        }
        MediaCategory.AUDIO -> {
            val audios = vm.getAudioItemsInCurrentDir()
            val images = vm.getImageItemsInCurrentDir()
            val idx = audios.indexOfFirst { it.name == item.name }.coerceAtLeast(0)
            onPlayAudio(account, state.currentPath, audios, images, idx, pwd)
        }
        MediaCategory.OTHER -> {
            // Try opening unknown files with video/audio fallback or ignore
        }
    }
}

@Composable
private fun ListFileItem(
    account: Account,
    item: FsItem,
    onClick: () -> Unit
) {
    val category = MediaTypeUtils.categorize(item)
    val thumbUrl = MediaTypeUtils.resolveUrl(account, item.thumb)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileThumbnailBox(
            account = account,
            thumbUrl = thumbUrl,
            category = category,
            modifier = Modifier.size(48.dp)
        )

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val subtitle = buildString {
                if (category == MediaCategory.FOLDER) {
                    append("文件夹")
                } else {
                    append(MediaTypeUtils.formatSize(item.size))
                }
                if (!item.modified.isNullOrBlank()) {
                    append(" · ")
                    append(item.modified.take(10))
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GridFileItem(
    account: Account,
    item: FsItem,
    onClick: () -> Unit
) {
    val category = MediaTypeUtils.categorize(item)
    val thumbUrl = MediaTypeUtils.resolveUrl(account, item.thumb)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                FileThumbnailBox(
                    account = account,
                    thumbUrl = thumbUrl,
                    category = category,
                    modifier = Modifier.fillMaxSize()
                )
                if (category == MediaCategory.VIDEO && !thumbUrl.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Default.PlayCircleOutline,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(32.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                minLines = 2
            )
        }
    }
}

@Composable
private fun FileThumbnailBox(
    account: Account,
    thumbUrl: String?,
    category: MediaCategory,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (!thumbUrl.isNullOrBlank()) {
            val request = remember(thumbUrl, account.token) {
                ImageRequest.Builder(context)
                    .data(thumbUrl)
                    .apply {
                        if (account.token.isNotBlank()) {
                            addHeader("Authorization", account.token)
                        }
                    }
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = { CategoryIcon(category) },
                loading = { CategoryIcon(category) }
            )
        } else {
            CategoryIcon(category)
        }
    }
}

@Composable
private fun CategoryIcon(category: MediaCategory) {
    val (icon, tint) = when (category) {
        MediaCategory.FOLDER -> Icons.Default.Folder to Color(0xFFF4B400)
        MediaCategory.AUDIO -> Icons.Default.AudioFile to Color(0xFF0F9D58)
        MediaCategory.VIDEO -> Icons.Default.VideoFile to Color(0xFFDB4437)
        MediaCategory.IMAGE -> Icons.Default.Image to Color(0xFF4285F4)
        MediaCategory.OTHER -> Icons.Default.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tint.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun FolderPasswordDialog(
    path: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var pwd by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("需要访问密码") },
        text = {
            Column {
                Text(
                    "目录 $path 受密码保护",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("目录密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(pwd) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
