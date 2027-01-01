package com.cs87998799.sarahplayer

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Size
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val Ink = Color(0xFF101116)
private val Panel = Color(0xFF1B1D25)
private val Accent = Color(0xFF8B5CF6)
private val Muted = Color(0xFF9A9CAB)

data class LocalVideo(val uri: Uri, val name: String, val folder: String, val duration: Long, val size: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16,17,22)
        window.navigationBarColor = android.graphics.Color.rgb(16,17,22)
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

    fun requestPermission(): Array<String> = if (Build.VERSION.SDK_INT >= 34) {
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    } else if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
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
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE
            )
            val sort = MediaStore.Video.Media.DATE_ADDED + " DESC"
            context.contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val folderCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    result.add(LocalVideo(
                        ContentUris.withAppendedId(collection, id),
                        cursor.getString(nameCol) ?: "Video",
                        cursor.getString(folderCol) ?: "Other",
                        cursor.getLong(durationCol),
                        cursor.getLong(sizeCol)
                    ))
                }
            }
            result
        }
        loading = false
    }

    LaunchedEffect(hasPermission, refreshTick) {
        if (hasPermission) refreshVideos()
        else permissionLauncher.launch(requestPermission())
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Accent, background = Ink, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        if (playing != null) {
            VideoScreen(video = playing!!, onBack = { playing = null })
        } else {
            Column(Modifier.fillMaxSize().background(Ink)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 18.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("SARAH", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("Video Player", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(Icons.Default.Refresh, "Refresh", tint = Color.White)
                    }
                }
                OutlinedTextField(
                    value = search, onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("Search videos", color = Muted) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Panel, focusedBorderColor = Accent,
                        unfocusedContainerColor = Panel, focusedContainerColor = Panel,
                        cursorColor = Accent
                    )
                )
                Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf("Videos", "Folders").forEach { item ->
                        FilterChip(selected = tab == item, onClick = { tab = item; selectedFolder = null },
                            label = { Text(item) }, leadingIcon = {
                                Icon(if (item == "Videos") Icons.Default.VideoLibrary else Icons.Default.Folder, null, Modifier.size(16.dp))
                            })
                    }
                    Spacer(Modifier.weight(1f))
                    Text("${videos.size} videos", color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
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
                    val filtered = videos.filter {
                        it.name.contains(search, true) &&
                            (selectedFolder == null || it.folder == selectedFolder)
                    }
                    if (tab == "Folders" && selectedFolder == null) {
                        val folders = videos.groupBy { it.folder }.toList().sortedBy { it.first.lowercase(Locale.getDefault()) }
                        androidx.compose.foundation.lazy.LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            items(folders.size) { index ->
                                val (name, items) = folders[index]
                                Row(
                                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp))
                                        .clickable { selectedFolder = name }.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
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
                        if (filtered.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No videos found", color = Muted)
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(filtered, key = { it.uri.toString() }) { video ->
                                    VideoTile(video) { playing = video }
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
fun VideoTile(video: LocalVideo, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumbnail by remember(video.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(video.uri) {
        thumbnail = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(video.uri, Size(480, 270), null)
                else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, video.uri)
                        retriever.getFrameAtTime(1_000_000)
                    } finally { retriever.release() }
                }
            } catch (_: Exception) { null }
        }
    }
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(13.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(112.dp).background(Color(0xFF292B35), RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp)), contentAlignment = Alignment.Center) {
            if (thumbnail != null) {
                Image(bitmap = thumbnail!!.asImageBitmap(), contentDescription = video.name, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(42.dp))
            }
            Text(formatDuration(video.duration), color = Color.White, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp).background(Color.Black.copy(alpha = .75f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
        }
        Text(video.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 2, modifier = Modifier.padding(start = 9.dp, end = 9.dp, top = 8.dp, bottom = 2.dp))
        Text("${formatSize(video.size)}  •  ${video.folder}", color = Muted, fontSize = 10.sp,
            maxLines = 1, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun VideoScreen(video: LocalVideo, onBack: () -> Unit) {
    val context = LocalContext.current
    val player = remember(video.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(video.uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().background(Ink).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 32.sp, modifier = Modifier.clickable { onBack() }.padding(horizontal = 8.dp))
            Text(video.name, color = Color.White, maxLines = 1, fontWeight = FontWeight.SemiBold)
        }
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = true
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
        Text("Sarah Video Player", color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(12.dp))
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
private fun formatSize(bytes: Long): String = if (bytes >= 1024L * 1024 * 1024) String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024)) else String.format("%.0f MB", bytes / (1024.0 * 1024))
