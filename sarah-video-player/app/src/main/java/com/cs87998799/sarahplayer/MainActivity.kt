package com.cs87998799.sarahplayer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.ContentUris
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import android.view.ViewGroup
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val Ink = Color(0xFF00866B)
private val Panel = Color(0xFF079B7B)
private val Accent = Color(0xFFFFC928)
private val Muted = Color(0xFFB9E2D7)

data class LocalVideo(val uri: Uri, val name: String, val folder: String, val duration: Long, val size: Long, val date: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(0,116,91)
        window.navigationBarColor = android.graphics.Color.rgb(0,116,91)
        setContent { SarahApp() }
    }
}

@Composable
fun SarahApp() {
    val context = LocalContext.current
    var videos by remember { mutableStateOf<List<LocalVideo>>(emptyList()) }
    var tab by remember { mutableStateOf("Videos") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<LocalVideo?>(null) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var hasPermission by remember { mutableStateOf(hasVideoPermission(context)) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var sortBy by remember { mutableStateOf("Date") }
    var sortMenu by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }

    fun requestPermission(): Array<String> = if (Build.VERSION.SDK_INT >= 34)
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    else if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
    else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = hasVideoPermission(context)
    }

    suspend fun refreshVideos() {
        if (!hasVideoPermission(context)) return
        loading = true
        videos = withContext(Dispatchers.IO) {
            val result = mutableListOf<LocalVideo>()
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME, MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE, MediaStore.Video.Media.DATE_ADDED)
            context.contentResolver.query(collection, projection, null, null, MediaStore.Video.Media.DATE_ADDED + " DESC")?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val folderCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    result.add(LocalVideo(ContentUris.withAppendedId(collection, id),
                        cursor.getString(nameCol) ?: "Video", cursor.getString(folderCol) ?: "Other",
                        cursor.getLong(durationCol), cursor.getLong(sizeCol), cursor.getLong(dateCol)))
                }
            }
            result
        }
        loading = false
    }

    LaunchedEffect(hasPermission, refreshTick) {
        if (hasPermission) refreshVideos() else permissionLauncher.launch(requestPermission())
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Panel, onBackground = Color.White, onSurface = Color.White)) {
        when {
            playing != null -> {
                val playlist = videos.sortedByDescending { it.date }
                val index = playlist.indexOfFirst { it.uri == playing!!.uri }.coerceAtLeast(0)
                VideoScreen(video = playing!!, playlist = playlist, index = index,
                    onBack = { playing = null },
                    onNavigate = { next -> playing = playlist.getOrNull(next) })
            }
            settingsOpen -> SettingsScreen(onBack = { settingsOpen = false })
            else -> Column(Modifier.fillMaxSize().background(Ink)) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 18.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Premium", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { settingsOpen = true }) { Text("⚙", color = Color.White, fontSize = 23.sp) }
                    IconButton(onClick = { refreshTick++ }) { Icon(Icons.Default.Refresh, "Refresh", tint = Color.White) }
                }
                OutlinedTextField(value = search, onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("Search videos", color = Muted) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                    singleLine = true, shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Panel, focusedBorderColor = Accent,
                        unfocusedContainerColor = Panel, focusedContainerColor = Panel, cursorColor = Accent))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoChip("◷", "Privacy") { }
                    InfoChip("▣", formatSize(videos.sumOf { it.size })) { }
                    InfoChip("▰", "All Folders") { tab = "Folders"; selectedFolder = null }
                }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Videos", "Folders").forEach { item ->
                        FilterChip(selected = tab == item, onClick = { tab = item; selectedFolder = null },
                            label = { Text(item) }, leadingIcon = { Icon(if (item == "Videos") Icons.Default.VideoLibrary else Icons.Default.Folder, null, Modifier.size(16.dp)) })
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.Default.Sort, "Sort", tint = Accent) }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf("Date", "Name", "Size").forEach { option ->
                                DropdownMenuItem(text = { Text("Sort by $option") }, onClick = { sortBy = option; sortMenu = false })
                            }
                        }
                    }
                }
                if (!hasPermission) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Allow video access to scan your phone", color = Color.White)
                            Button(onClick = { permissionLauncher.launch(requestPermission()) }) { Text("Allow access") }
                        }
                    }
                } else if (loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
                } else {
                    val filtered = videos.filter { it.name.contains(search, true) && (selectedFolder == null || it.folder == selectedFolder) }
                        .let { list -> when (sortBy) {
                            "Name" -> list.sortedBy { it.name.lowercase(Locale.getDefault()) }
                            "Size" -> list.sortedByDescending { it.size }
                            else -> list.sortedByDescending { it.date }
                        } }
                    if (tab == "Folders" && selectedFolder == null) {
                        val folders = videos.groupBy { it.folder }.toList().sortedBy { it.first.lowercase(Locale.getDefault()) }
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            items(folders.size) { index ->
                                val (name, items) = folders[index]
                                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).clickable { selectedFolder = name }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Folder, null, tint = Accent, modifier = Modifier.size(30.dp))
                                    Column(Modifier.weight(1f).padding(start = 13.dp)) {
                                        Text(name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text("${items.size} videos", color = Muted, fontSize = 12.sp)
                                    }
                                    Text("›", color = Muted, fontSize = 25.sp)
                                }
                            }
                        }
                    } else {
                        if (selectedFolder != null) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("‹  All folders", color = Accent, modifier = Modifier.clickable { selectedFolder = null })
                                Spacer(Modifier.weight(1f))
                                Text(selectedFolder!!, color = Muted, fontSize = 12.sp)
                            }
                        }
                        if (filtered.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No videos found", color = Muted) }
                        else {
                            Column(Modifier.fillMaxSize()) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${filtered.size} VIDEOS", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Spacer(Modifier.width(14.dp))
                                    Text(formatSize(filtered.sumOf { it.size }), color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
                                    Spacer(Modifier.weight(1f))
                                    Text("☷", color = Color.White, fontSize = 22.sp)
                                    Text("↕", color = Color.White, fontSize = 22.sp, modifier = Modifier.padding(start = 18.dp).clickable { sortMenu = true })
                                }
                                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(filtered.size, key = { filtered[it].uri.toString() }) { i ->
                                        VideoListRow(filtered[i]) { playing = filtered[i] }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InfoChip(symbol: String, label: String, onClick: () -> Unit) {
    Row(Modifier.background(Color.White.copy(alpha = .12f), RoundedCornerShape(24.dp)).clickable { onClick() }.padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(symbol, color = Accent, fontSize = 14.sp)
        Text(label, color = Color.White, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
fun VideoListRow(video: LocalVideo, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumbnail by remember(video.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(video.uri) {
        thumbnail = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(video.uri, Size(320, 200), null)
                else {
                    val r = MediaMetadataRetriever()
                    try { r.setDataSource(context, video.uri); r.getFrameAtTime(1_000_000) } finally { r.release() }
                }
            } catch (_: Exception) { null }
        }
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(112.dp).height(76.dp).background(Color(0xFF006B55), RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
            if (thumbnail != null) Image(thumbnail!!.asImageBitmap(), null, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp))
            Text(formatDuration(video.duration), color = Color.White, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = .75f)).padding(horizontal = 5.dp, vertical = 2.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 5.dp)) {
            Text(video.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 3)
            Text("SRT", color = Accent, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp).border(1.dp, Accent, RoundedCornerShape(2.dp)).padding(horizontal = 3.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("⋮", color = Color.White.copy(alpha = .8f), fontSize = 22.sp)
            Spacer(Modifier.height(18.dp))
            Text(formatSize(video.size), color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ink).padding(20.dp)) {
        Text("‹  Back", color = Accent, modifier = Modifier.clickable { onBack() }.padding(vertical = 12.dp))
        Text("Settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Text("Player", color = Accent, fontWeight = FontWeight.Bold)
        Text("Video orientation: automatic (portrait / landscape)", color = Color.White, modifier = Modifier.padding(vertical = 12.dp))
        Text("Playback skip controls: 3 minutes and 10 minutes", color = Color.White, modifier = Modifier.padding(vertical = 8.dp))
        Divider(color = Panel, modifier = Modifier.padding(vertical = 14.dp))
        Text("Subtitles & privacy", color = Accent, fontWeight = FontWeight.Bold)
        Text("Local subtitle loading and encrypted Private Video are being prepared for a follow-up build. Online subtitle search and AI translation need a configured service.", color = Muted, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
fun VideoTile(video: LocalVideo, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumbnail by remember(video.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(video.uri) {
        thumbnail = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(video.uri, Size(480, 270), null)
                else {
                    val retriever = MediaMetadataRetriever()
                    try { retriever.setDataSource(context, video.uri); retriever.getFrameAtTime(1_000_000) }
                    finally { retriever.release() }
                }
            } catch (_: Exception) { null }
        }
    }
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(13.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(112.dp).background(Color(0xFF292B35), RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp)), contentAlignment = Alignment.Center) {
            if (thumbnail != null) Image(bitmap = thumbnail!!.asImageBitmap(), contentDescription = video.name, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(42.dp))
            Text(formatDuration(video.duration), color = Color.White, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp).background(Color.Black.copy(alpha = .75f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
        }
        Text(video.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2,
            modifier = Modifier.padding(start = 9.dp, end = 9.dp, top = 8.dp, bottom = 2.dp))
        Text("${formatSize(video.size)}  •  ${video.folder}", color = Muted, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun VideoScreen(video: LocalVideo, playlist: List<LocalVideo>, index: Int, onBack: () -> Unit, onNavigate: (Int) -> Unit) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val player = remember(video.uri) {
        ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(video.uri)); prepare(); playWhenReady = true }
    }
    DisposableEffect(player) { onDispose { player.release(); activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
    LaunchedEffect(video.uri) {
        val rotation = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, video.uri)
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val r = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if ((r == 90 || r == 270)) h > w else w > h
            } catch (_: Exception) { false } finally { retriever.release() }
        }
        activity?.requestedOrientation = if (rotation) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().background(Ink).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 32.sp, modifier = Modifier.clickable { onBack() }.padding(horizontal = 8.dp))
            Text(video.name, color = Color.White, maxLines = 1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = true; layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) } },
            modifier = Modifier.fillMaxWidth().weight(1f))
        Row(Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Text("Previous", color = if (index > 0) Color.White else Muted, modifier = Modifier.clickable(enabled = index > 0) { onNavigate(index - 1) }.padding(6.dp))
            Text("↶10s", color = Color.White, modifier = Modifier.clickable { player.seekTo((player.currentPosition - 600_000L).coerceAtLeast(0L)) }.padding(6.dp))
            Text("−3m", color = Color.White, modifier = Modifier.clickable { player.seekTo((player.currentPosition - 180_000L).coerceAtLeast(0L)) }.padding(6.dp))
            Text("+3m", color = Color.White, modifier = Modifier.clickable { player.seekTo((player.currentPosition + 180_000L).coerceAtMost(player.duration.coerceAtLeast(0L))) }.padding(6.dp))
            Text("10↻", color = Color.White, modifier = Modifier.clickable { player.seekTo((player.currentPosition + 600_000L).coerceAtMost(player.duration.coerceAtLeast(0L))) }.padding(6.dp))
            Text("Next", color = if (index < playlist.lastIndex) Color.White else Muted, modifier = Modifier.clickable(enabled = index < playlist.lastIndex) { onNavigate(index + 1) }.padding(6.dp))
        }
        Text("Speed   18:9", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
    }
}

private fun hasVideoPermission(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ||
        (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
}
private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    return String.format(Locale.getDefault(), "%d:%02d", total / 60, total % 60)
}
private fun formatSize(bytes: Long): String =
    if (bytes >= 1024L * 1024 * 1024) String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024))
    else String.format("%.0f MB", bytes / (1024.0 * 1024))
