package dev.nfish.biliaudio.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nfish.biliaudio.data.FavoriteList
import dev.nfish.biliaudio.data.Favorites
import dev.nfish.biliaudio.data.Video
import dev.nfish.biliaudio.playback.QueueState
import dev.nfish.biliaudio.data.formatTime
import dev.nfish.biliaudio.playback.MusicVolume
import dev.nfish.biliaudio.playback.PartPlaybackState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@UnstableApi
@Composable
fun PlayerScreen(vm: PlayerViewModel = viewModel()) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val connected by remember(vm) {
        vm.player.map { it.connected }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val error by vm.playbackError.collectAsStateWithLifecycle()
    val resolving by vm.resolving.collectAsStateWithLifecycle()
    val parts by vm.parts.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val favoriteLists by vm.favoriteLists.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val allFavoriteIds = remember(favoriteLists) { favoriteLists.flatMap { it.videos }.map { it.bvid }.toSet() }
    val activeList = remember(favoriteLists, screen.activeFavoriteListId) {
        favoriteLists.firstOrNull { it.id == screen.activeFavoriteListId } ?: favoriteLists.first()
    }
    val canRetry by vm.canRetry.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var confirmLogout by remember { mutableStateOf(false) }
    var playerExpanded by remember { mutableStateOf(false) }
    var favoritePickerVideo by remember { mutableStateOf<Video?>(null) }
    var showCreateListDialog by remember { mutableStateOf(false) }
    var createListForVideo by remember { mutableStateOf<Video?>(null) }
    var renameTarget by remember { mutableStateOf<FavoriteList?>(null) }
    var deleteTarget by remember { mutableStateOf<FavoriteList?>(null) }
    val onFavoriteClick: (Video) -> Unit = { video ->
        if (favoriteLists.size <= 1) {
            favoriteLists.firstOrNull()?.let { vm.toggleFavorite(video, it.id) }
        } else {
            favoritePickerVideo = video
        }
    }
    val hasActiveItem = parts.part != null || resolving
    LaunchedEffect(hasActiveItem) {
        if (!hasActiveItem) playerExpanded = false
    }
    val dark = isSystemInDarkTheme()
    val colors = if (dark) darkColorScheme(primary = Color(0xFF9CD8C3),
        background = Color(0xFF101614), surface = Color(0xFF18211D), surfaceContainer = Color(0xFF202B25))
    else lightColorScheme(primary = Color(0xFF246B5B), onPrimary = Color.White,
        background = Color(0xFFF7F9F6), surface = Color(0xFFFFFFFF),
        surfaceContainer = Color(0xFFEDF2EC), secondaryContainer = Color(0xFFDCEDE3))
    MaterialTheme(colorScheme = colors) {
        Scaffold(containerColor = colors.background,
            topBar = {
                CompactTopBar(
                    searchOpen = screen.searchOpen,
                    query = screen.query,
                    showFavorites = screen.showFavorites,
                    loggedIn = screen.loggedIn,
                    onOpenSearch = vm::openSearch,
                    onCloseSearch = vm::closeSearch,
                    onQueryChange = vm::query,
                    onClearQuery = vm::clearQuery,
                    onSearch = { vm.search() },
                    onToggleFavorites = { vm.showFavorites(!screen.showFavorites) },
                    onAccountClick = { if (screen.loggedIn) confirmLogout = true else vm.openLogin() }
                )
            },
            bottomBar = {
                BottomPlayerBar(
                    error = error,
                    canRetry = canRetry,
                    resolving = resolving,
                    onRetry = vm::retryPlayback,
                    playerFlow = vm.player,
                    parts = parts,
                    queue = queue,
                    toggle = vm::togglePlay,
                    next = vm::nextPart,
                    onExpand = { playerExpanded = true }
                )
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                if (!connected) Text("正在连接播放器…", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
                if (screen.showFavorites) {
                    FavoritesSection(
                        favoriteLists = favoriteLists,
                        activeList = activeList,
                        allFavoriteIds = allFavoriteIds,
                        queue = queue,
                        connected = connected,
                        onSelectList = vm::selectFavoriteList,
                        onCreateList = { createListForVideo = null; showCreateListDialog = true },
                        onRenameList = { renameTarget = activeList },
                        onDeleteList = { deleteTarget = activeList },
                        onPlayList = { index -> focus.clearFocus(); vm.playFavoriteList(activeList.id, index) },
                        onFavoriteClick = onFavoriteClick,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                if (screen.videos.isEmpty() && !screen.loading && history.isNotEmpty()) {
                    if (screen.searchError != null) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(screen.searchError.orEmpty(), Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall, color = colors.error)
                            TextButton(onClick = { focus.clearFocus(); vm.search() }) { Text("重新搜索") }
                        }
                    } else if (screen.searched.isNotEmpty()) {
                        Text("没有找到相关视频", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Text("最近播放", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(history, key = { it.key }) { entry ->
                            val video = entry.video.copy(duration = "P${entry.part.number} · ${entry.part.title}")
                            VideoRow(video, parts.mediaId == entry.key,
                                screen.detailLoading == entry.video.bvid, connected,
                                favorite = entry.video.bvid in allFavoriteIds, onFavorite = { onFavoriteClick(entry.video) }) {
                                focus.clearFocus(); vm.playHistory(entry)
                            }
                        }
                    }
                } else if (screen.videos.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        when {
                            screen.loading -> CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 3.dp)
                            screen.searchError != null -> Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.CloudOff, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.height(12.dp)); Text(screen.searchError.orEmpty(), color = colors.onSurfaceVariant)
                                TextButton(onClick = { vm.search() }) { Text("重新搜索") }
                            }
                            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.MusicNote, null, tint = colors.primary.copy(alpha = .65f), modifier = Modifier.size(54.dp))
                                Spacer(Modifier.height(16.dp))
                                Text(if (screen.searched.isEmpty()) "找一首，此刻想听的歌" else "没有找到相关视频", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                Text(if (screen.searched.isEmpty()) "点击右上角搜索，或直接粘贴 B站视频链接" else "换一个关键词再试", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("搜索结果", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        Text("${screen.videos.size} 个视频", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(screen.videos, key = { it.bvid }) { video ->
                            VideoRow(video, parts.detail?.video?.bvid == video.bvid, screen.detailLoading == video.bvid,
                                connected, favorite = video.bvid in allFavoriteIds,
                                onFavorite = { onFavoriteClick(video) }) { vm.choose(video) }
                        }
                        item {
                            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (screen.searchError != null) Text(screen.searchError.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodySmall)
                                if (screen.loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                else if (screen.hasMore) TextButton(onClick = { vm.search(more = true) }) { Text("加载更多") }
                                else Text("已显示全部结果", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            }
        }
        if (playerExpanded && hasActiveItem) {
            ExpandedPlayerSheet(
                playerFlow = vm.player,
                parts = parts,
                volumeFlow = vm.volume,
                resolving = resolving,
                queue = queue,
                favorite = parts.detail?.video?.let { it.bvid in allFavoriteIds } == true,
                toggle = vm::togglePlay,
                seek = vm::seek,
                repeat = vm::repeat,
                stop = { vm.stop(); playerExpanded = false },
                previous = vm::previousPart,
                next = vm::nextPart,
                openParts = { playerExpanded = false; vm.openCurrentParts() },
                setVolume = vm::musicVolume,
                toggleMute = vm::toggleMusicMute,
                toggleFavorite = { parts.detail?.video?.let(onFavoriteClick) },
                onDismiss = { playerExpanded = false }
            )
        }
        screen.detail?.let { detail ->
            val currentIndex = if (parts.detail?.video?.bvid == detail.video.bvid) parts.index else -1
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0))
            ModalBottomSheet(onDismissRequest = vm::dismissParts) {
                Text("选择分 P", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge)
                Text(detail.video.title, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).navigationBarsPadding(), state = listState) {
                    items(detail.parts, key = { it.cid }) { part ->
                        val selected = parts.detail?.video?.bvid == detail.video.bvid && parts.part?.cid == part.cid
                        ListItem(headlineContent = { Text("P${part.number}  ${part.title}") },
                            leadingContent = { if (selected) Icon(Icons.Outlined.GraphicEq, "当前 P", tint = colors.primary) },
                            trailingContent = { Text(formatTime(part.durationSeconds * 1000), style = MaterialTheme.typography.labelSmall) },
                            colors = ListItemDefaults.colors(containerColor = if (selected) colors.secondaryContainer else colors.surface),
                            modifier = Modifier.clickable(enabled = connected) { vm.play(detail, part) })
                    }
                }
            }
        }
        if (screen.loginOpen) {
            val bitmap = remember(screen.qr?.url) { screen.qr?.url?.let(::qrBitmap) }
            AlertDialog(onDismissRequest = vm::closeLogin, title = { Text("登录哔哩哔哩") },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        if (bitmap != null) Image(bitmap.asImageBitmap(), "B站登录二维码", Modifier.size(210.dp).clip(RoundedCornerShape(8.dp)))
                        else if (!screen.loginExpired) CircularProgressIndicator(Modifier.padding(30.dp))
                        Spacer(Modifier.height(12.dp)); Text(screen.loginMessage, color = if (screen.loginExpired) colors.error else colors.primary)
                        Spacer(Modifier.height(12.dp))
                        Text("使用哔哩哔哩 App 扫码。只有一部手机时，可先截图，再从扫一扫的相册中识别。", style = MaterialTheme.typography.bodySmall)
                    }
                }, confirmButton = { if (screen.loginExpired) TextButton(onClick = vm::openLogin) { Text("刷新二维码") } },
                dismissButton = { TextButton(onClick = vm::closeLogin) { Text("关闭") } })
        }
        if (confirmLogout) AlertDialog(onDismissRequest = { confirmLogout = false }, title = { Text("退出账号") },
            text = { Text("清除本机的 B站登录凭据。") },
            confirmButton = { TextButton(onClick = { vm.logout(); confirmLogout = false }) { Text("退出登录") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("取消") } })
        favoritePickerVideo?.let { pickerVideo ->
            FavoritePickerSheet(
                video = pickerVideo,
                favoriteLists = favoriteLists,
                onToggleList = { list -> vm.toggleFavorite(pickerVideo, list.id) },
                onCreateList = {
                    createListForVideo = pickerVideo
                    showCreateListDialog = true
                },
                onDismiss = { favoritePickerVideo = null }
            )
        }
        if (showCreateListDialog) {
            FavoriteListNameDialog(
                title = "新建收藏列表",
                confirmLabel = "创建",
                initialName = "",
                onConfirm = { name ->
                    val created = vm.createFavoriteList(name)
                    if (created != null) {
                        val targetVideo = createListForVideo
                        if (targetVideo != null) {
                            vm.toggleFavorite(targetVideo, created.id)
                        } else {
                            vm.selectFavoriteList(created.id)
                        }
                    }
                    createListForVideo = null
                    showCreateListDialog = false
                },
                onDismiss = {
                    createListForVideo = null
                    showCreateListDialog = false
                }
            )
        }
        renameTarget?.let { target ->
            FavoriteListNameDialog(
                title = "重命名收藏列表",
                confirmLabel = "保存",
                initialName = target.name,
                onConfirm = { name ->
                    vm.renameFavoriteList(target.id, name)
                    renameTarget = null
                },
                onDismiss = { renameTarget = null }
            )
        }
        deleteTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text("删除收藏列表") },
                text = { Text("确定删除「${target.name}」吗？其中的收藏记录将被移除。") },
                confirmButton = {
                    TextButton(onClick = {
                        vm.deleteFavoriteList(target.id)
                        deleteTarget = null
                    }) { Text("删除") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteTarget = null }) { Text("取消") }
                }
            )
        }
    }
}

@Composable
private fun FavoritesSection(
    favoriteLists: List<FavoriteList>,
    activeList: FavoriteList,
    allFavoriteIds: Set<String>,
    queue: QueueState,
    connected: Boolean,
    onSelectList: (String) -> Unit,
    onCreateList: () -> Unit,
    onRenameList: () -> Unit,
    onDeleteList: () -> Unit,
    onPlayList: (Int) -> Unit,
    onFavoriteClick: (Video) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(favoriteLists, key = { it.id }) { list ->
                FilterChip(
                    selected = list.id == activeList.id,
                    onClick = { onSelectList(list.id) },
                    label = { Text("${list.name} (${list.videos.size})") }
                )
            }
            item(key = "create-favorite-list") {
                AssistChip(
                    onClick = onCreateList,
                    label = { Text("+ 新建") }
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${activeList.name} · ${activeList.videos.size}",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onRenameList) {
                Icon(Icons.Outlined.Edit, "重命名列表", tint = colors.onSurfaceVariant)
            }
            if (activeList.id != Favorites.DEFAULT_LIST_ID) {
                IconButton(onClick = onDeleteList) {
                    Icon(Icons.Outlined.DeleteOutline, "删除列表", tint = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(4.dp))
            FilledTonalButton(
                onClick = { onPlayList(0) },
                enabled = activeList.videos.isNotEmpty() && connected
            ) {
                Icon(Icons.AutoMirrored.Outlined.PlaylistPlay, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("顺序播放")
            }
        }
        if (activeList.videos.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("还没有收藏，点击视频右侧的 ♡ 添加", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(activeList.videos, key = { _, v -> v.bvid }) { i, video ->
                    VideoRow(
                        video = video,
                        selected = queue.active && queue.bvids.getOrNull(queue.index) == video.bvid,
                        loading = false,
                        enabled = connected,
                        favorite = video.bvid in allFavoriteIds,
                        onFavorite = { onFavoriteClick(video) }
                    ) { onPlayList(i) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritePickerSheet(
    video: Video,
    favoriteLists: List<FavoriteList>,
    onToggleList: (FavoriteList) -> Unit,
    onCreateList: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                "添加到收藏列表",
                Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                video.title,
                Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(favoriteLists, key = { it.id }) { list ->
                    val checked = list.videos.any { it.bvid == video.bvid }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggleList(list) }
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleList(list) })
                        Spacer(Modifier.width(8.dp))
                        Text(
                            list.name,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${list.videos.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onCreateList,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Text("+ 新建收藏列表")
            }
        }
    }
}

@Composable
private fun FavoriteListNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("列表名称") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank()
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun CompactTopBar(
    searchOpen: Boolean,
    query: String,
    showFavorites: Boolean,
    loggedIn: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSearch: () -> Unit,
    onToggleFavorites: () -> Unit,
    onAccountClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    if (searchOpen) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { focus.clearFocus(); onCloseSearch() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surfaceContainer,
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Search, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "搜索歌曲、歌手或 BV 号",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSearch() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onClearQuery(); focusRequester.requestFocus() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, "清空", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (query.isNotBlank()) {
                        IconButton(onClick = { focus.clearFocus(); onSearch() }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, "搜索", tint = colors.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
        }
    } else {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(colors.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Headphones, null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("听见", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Outlined.Search, "搜索", tint = colors.onSurfaceVariant)
            }
            IconButton(onClick = onToggleFavorites) {
                Icon(
                    if (showFavorites) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    if (showFavorites) "返回" else "我的收藏",
                    tint = colors.primary
                )
            }
            TextButton(
                onClick = onAccountClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Outlined.AccountCircle, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (loggedIn) "已登录" else "登录")
            }
        }
    }
}

@Composable
private fun VideoRow(video: Video, selected: Boolean, loading: Boolean, enabled: Boolean,
    favorite: Boolean = false, onFavorite: (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(12.dp), color = if (selected) colors.secondaryContainer else colors.surface,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(model = video.cover, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainer))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(video.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("${video.author} · ${video.duration}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onFavorite != null) IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) {
                Icon(if (favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    if (favorite) "取消收藏" else "收藏", tint = colors.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(2.dp))
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(if (selected) Icons.Outlined.GraphicEq else Icons.Outlined.PlayCircleOutline,
                if (selected) "当前播放" else "播放", tint = colors.primary, modifier = Modifier.size(22.dp))
        }
    }
}

private data class PlaybackDisplay(
    val hasItem: Boolean,
    val title: String,
    val author: String,
    val cover: String,
    val position: Long,
    val duration: Long
)

private fun playbackDisplay(state: PlayerState, parts: PartPlaybackState, resolving: Boolean): PlaybackDisplay {
    val currentVideo = parts.detail?.video
    val hasItem = parts.part != null
    val title = if (hasItem && currentVideo != null) {
        if ((parts.detail?.parts?.size ?: 0) > 1) "${currentVideo.title} · ${parts.part?.title}" else currentVideo.title
    } else state.title
    val matchesMedia = state.mediaId == parts.mediaId && !resolving
    return PlaybackDisplay(
        hasItem = hasItem,
        title = title,
        author = currentVideo?.author ?: state.author,
        cover = currentVideo?.cover ?: state.cover,
        position = if (matchesMedia) state.position else 0L,
        duration = if (matchesMedia) state.duration else 0L
    )
}

@Composable
private fun BottomPlayerBar(
    error: String?,
    canRetry: Boolean,
    resolving: Boolean,
    onRetry: () -> Unit,
    playerFlow: StateFlow<PlayerState>,
    parts: PartPlaybackState,
    queue: QueueState,
    toggle: () -> Unit,
    next: () -> Unit,
    onExpand: () -> Unit
) {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val imeVisible by remember(ime, density) {
        derivedStateOf { ime.getBottom(density) > 0 }
    }
    if (imeVisible) return
    val colors = MaterialTheme.colorScheme
    Column(Modifier.navigationBarsPadding()) {
        if (error != null) {
            Surface(color = colors.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), color = colors.onErrorContainer)
                    if (canRetry) TextButton(onClick = onRetry, enabled = !resolving) { Text("重试") }
                }
            }
        }
        MiniPlayerBar(
            playerFlow = playerFlow,
            parts = parts,
            resolving = resolving,
            queue = queue,
            toggle = toggle,
            next = next,
            onExpand = onExpand
        )
    }
}

@Composable
private fun MiniPlayerBar(
    playerFlow: StateFlow<PlayerState>,
    parts: PartPlaybackState,
    resolving: Boolean,
    queue: QueueState,
    toggle: () -> Unit,
    next: () -> Unit,
    onExpand: () -> Unit
) {
    val state by playerFlow.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val display = playbackDisplay(state, parts, resolving)
    Surface(color = colors.surface, tonalElevation = 2.dp, shadowElevation = 8.dp) {
        Column(Modifier.fillMaxWidth()) {
            if (!display.hasItem && !resolving) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Headphones, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("点击搜索结果开始播放", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                if (resolving || state.buffering) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                } else {
                    val progress = if (display.duration > 0) {
                        (display.position.toFloat() / display.duration.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.dp))
                }
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onExpand).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = display.cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainer)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            display.title.ifEmpty { "正在加载音频…" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            resolving -> "正在获取音频…"
                            state.buffering -> "正在缓冲…"
                            else -> {
                                val partCount = parts.detail?.parts?.size ?: 0
                                val partLabel = if (partCount > 1) "P${parts.part?.number ?: 1}/$partCount" else null
                                listOfNotNull(display.author.takeIf { it.isNotBlank() }, partLabel).joinToString(" · ")
                            }
                        }
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = toggle, enabled = display.hasItem && !resolving) {
                        Icon(
                            if (state.playing || state.buffering) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            if (state.playing || state.buffering) "暂停" else "播放"
                        )
                    }
                    IconButton(onClick = next, enabled = (parts.hasNext || queue.hasNext) && state.connected) {
                        Icon(Icons.Outlined.SkipNext, "下一 P")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpandedPlayerSheet(
    playerFlow: StateFlow<PlayerState>,
    parts: PartPlaybackState,
    volumeFlow: StateFlow<MusicVolume>,
    resolving: Boolean,
    queue: QueueState,
    favorite: Boolean,
    toggle: () -> Unit,
    seek: (Long) -> Unit,
    repeat: () -> Unit,
    stop: () -> Unit,
    previous: () -> Unit,
    next: () -> Unit,
    openParts: () -> Unit,
    setVolume: (Float) -> Unit,
    toggleMute: () -> Unit,
    toggleFavorite: () -> Unit,
    onDismiss: () -> Unit
) {
    val state by playerFlow.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val display = playbackDisplay(state, parts, resolving)
    var dragged by remember(parts.mediaId) { mutableStateOf<Float?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = display.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(colors.surfaceContainer)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).clickable(enabled = display.hasItem && state.connected, onClick = openParts)) {
                    Text(
                        display.title.ifEmpty { "正在加载音频…" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (resolving) "正在获取音频…" else if (state.buffering) "正在缓冲…" else display.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (display.hasItem) {
                    IconButton(onClick = toggleFavorite, modifier = Modifier.size(36.dp)) {
                        Icon(
                            if (favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            if (favorite) "取消收藏" else "收藏",
                            tint = colors.primary
                        )
                    }
                }
                if (queue.active) {
                    Text(
                        "${queue.index + 1}/${queue.bvids.size} ",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(
                    "P${parts.part?.number ?: 1} / ${parts.detail?.parts?.size ?: 1}",
                    modifier = Modifier.padding(start = 8.dp).clickable(enabled = display.hasItem && state.connected, onClick = openParts),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                value = dragged ?: display.position.toFloat().coerceIn(0f, display.duration.toFloat().coerceAtLeast(1f)),
                onValueChange = { dragged = it },
                onValueChangeFinished = { dragged?.let { seek(it.toLong()) }; dragged = null },
                valueRange = 0f..display.duration.toFloat().coerceAtLeast(1f),
                enabled = display.duration > 0 && !resolving,
                modifier = Modifier.fillMaxWidth().height(30.dp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(dragged?.toLong() ?: display.position), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(formatTime(display.duration), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            MusicVolumeRow(volumeFlow, state.connected, setVolume, toggleMute)
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = repeat, enabled = display.hasItem && state.connected) {
                    Icon(Icons.Outlined.RepeatOne, "单曲循环", tint = if (state.repeat) colors.primary else colors.onSurfaceVariant.copy(alpha = .5f))
                }
                IconButton(onClick = previous, enabled = (parts.hasPrevious || queue.hasPrevious) && state.connected) {
                    Icon(Icons.Outlined.SkipPrevious, "上一 P")
                }
                FilledIconButton(onClick = toggle, enabled = display.hasItem && !resolving, modifier = Modifier.size(52.dp)) {
                    Icon(
                        if (state.playing || state.buffering) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        if (state.playing || state.buffering) "暂停" else "播放",
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(onClick = next, enabled = (parts.hasNext || queue.hasNext) && state.connected) {
                    Icon(Icons.Outlined.SkipNext, "下一 P")
                }
                IconButton(onClick = stop, enabled = display.hasItem && state.connected) {
                    Icon(Icons.Outlined.Close, "停止播放")
                }
            }
        }
    }
}

@Composable
private fun MusicVolumeRow(volumeFlow: StateFlow<MusicVolume>, enabled: Boolean,
    setVolume: (Float) -> Unit, toggleMute: () -> Unit) {
    val volume by volumeFlow.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var dragging by remember { mutableStateOf(false) }
    var requested by remember { mutableFloatStateOf(volume.decibels) }
    val db = if (dragging) requested else volume.decibels
    val label = if (volume.muted && !dragging) "−∞ dB"
        else String.format(Locale.US, if (db % 1f == 0f) "%.0f dB" else "%.1f dB", db)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = toggleMute, enabled = enabled) {
            Icon(if (volume.muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeDown,
                if (volume.muted) "恢复音乐音量" else "静音音乐", tint = colors.onSurfaceVariant)
        }
        Slider(value = db, onValueChange = {
            dragging = true; requested = it; setVolume(it)
        }, onValueChangeFinished = { setVolume(requested); dragging = false },
            valueRange = MusicVolume.MIN_DB..0f, enabled = enabled,
            modifier = Modifier.weight(1f).semantics {
                contentDescription = "音乐音量"
                stateDescription = if (volume.muted && !dragging) "静音" else label
            })
        Text(label, Modifier.width(70.dp).padding(start = 10.dp),
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

private fun qrBitmap(value: String): Bitmap {
    val size = 480
    val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size) { index -> if (matrix[index % size, index / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}
