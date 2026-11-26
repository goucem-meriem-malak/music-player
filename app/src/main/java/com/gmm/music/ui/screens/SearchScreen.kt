package com.gmm.music.ui.screens

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gmm.music.R
import com.gmm.music.data.Album
import com.gmm.music.data.Artist
import com.gmm.music.data.Track
import com.gmm.music.data.library.downloadYouTubeToMp3
import com.gmm.music.ui.*
import com.gmm.music.ui.components.*
import com.gmm.music.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults

private data class SearchResult(val songs: List<Track>, val albums: List<Album>, val artists: List<Artist>) {
    val isEmpty get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

private val YOUTUBE_URL_REGEX = Regex(
    """^(https?://)?(www\.|m\.|music\.)?(youtube\.com/(watch\?v=|shorts/|live/)|youtu\.be/)[\w-]{11}([?&].*)?$""",
    RegexOption.IGNORE_CASE
)

private fun String.isYoutubeUrl(): Boolean =
    YOUTUBE_URL_REGEX.matches(trim())

private fun Modifier.shimmerEffect(active: Boolean): Modifier = composed {
    if (!active) return@composed this
    val transition = rememberInfiniteTransition(label = "yt_shimmer")
    val shift by transition.animateFloat(
        initialValue = -600f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "yt_shimmer_shift"
    )
    this.background(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.14f),
                Color.Transparent
            ),
            start = Offset(shift, 0f),
            end = Offset(shift + 400f, 300f)
        )
    )
}

@RequiresApi(Build.VERSION_CODES.P)
@Composable
fun SearchScreen() {
    val c = LocalContainer.current
    val ui = LocalUi.current
    val p = LocalPalette.current
    val bottom = LocalBottomPadding.current
    val context = LocalContext.current
    val tracks by c.library.tracks.collectAsStateWithLifecycle()
    val albums by c.library.albums.collectAsStateWithLifecycle()
    val artists by c.library.artists.collectAsStateWithLifecycle()
    val nowKey by rememberNowPlayingKey()
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf(SearchResult(emptyList(), emptyList(), emptyList())) }
    var downloadStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var isDownloading by rememberSaveable { mutableStateOf(false) }
    var downloadProgress by rememberSaveable { mutableIntStateOf(0) }
    var downloadCompleted by rememberSaveable { mutableStateOf(false) }

    val downloadScope = rememberCoroutineScope()

    val isYoutubeLink = remember(query) { query.isYoutubeUrl() }

    LaunchedEffect(query) {
        val raw = query.trim()

        if (raw.isYoutubeUrl()) {
            downloadStatus = "Ready to download"
            isDownloading = false
            downloadProgress = 0
            downloadCompleted = false
        } else {
            downloadStatus = null
            isDownloading = false
            downloadProgress = 0
            downloadCompleted = false
        }
    }

    LaunchedEffect(query, tracks, albums, artists) {
        val raw = query.trim()
        if (raw.isEmpty() || raw.isYoutubeUrl()) {
            result = SearchResult(emptyList(), emptyList(), emptyList())
            return@LaunchedEffect
        }
        val q = raw.lowercase()
        delay(120) // debounce typing
        result = withContext(Dispatchers.Default) {
            SearchResult(
                songs = tracks.filter { it.searchText.contains(q) }.take(100),
                albums = albums.filter { it.name.lowercase().contains(q) || it.artist.lowercase().contains(q) }.take(30),
                artists = artists.filter { it.name.lowercase().contains(q) }.take(30),
            )
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenTitle(stringResource(R.string.nav_search))
        GlassTextField(query, { query = it }, stringResource(R.string.search_hint), Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(8.dp))
        LibraryGate {
            when {
                query.isBlank() -> EmptyState(Icons.Rounded.Search, stringResource(R.string.search_idle_title), stringResource(R.string.search_idle_message))
                isYoutubeLink -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .shimmerEffect(isDownloading)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyState(
                            Icons.Rounded.Download,
                            when {
                                isDownloading -> "Downloading MP3..."
                                downloadCompleted -> "Download complete!"
                                downloadStatus?.startsWith("Error:") == true -> "Download failed"
                                else -> "YouTube link detected"
                            },
                            when {
                                isDownloading ->
                                    "Downloading your audio. Please wait..."

                                downloadCompleted ->
                                    "Your music has been added to your library."

                                downloadStatus?.startsWith("Error:") == true ->
                                    downloadStatus ?: "Something went wrong."

                                else ->
                                    "Ready to download this video as MP3."
                            }
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        if (isDownloading) {
                            Text(
                                text = "$downloadProgress%",
                                style = MusicType.title,
                                color = p.text
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                if (!isDownloading) {
                                    downloadScope.launch {
                                        isDownloading = true
                                        downloadCompleted = false
                                        downloadProgress = 0
                                        downloadStatus = "Downloading MP3..."

                                        downloadYouTubeToMp3(
                                            url = query.trim(),
                                            context = context,
                                            onProgress = { progress ->
                                                downloadProgress = progress.coerceIn(0, 100)
                                            },
                                            onComplete = { success, error ->
                                                isDownloading = false
                                                downloadCompleted = success

                                                downloadStatus = if (success) {
                                                    "Downloaded to library!"
                                                } else {
                                                    "Error: ${error ?: "Download failed"}"
                                                }
                                            }
                                        )
                                    }
                                }
                            },
                            enabled = !isDownloading
                        ) {
                            Text(
                                when {
                                    isDownloading -> "Downloading..."
                                    downloadCompleted -> "Download again"
                                    downloadStatus?.startsWith("Error:") == true -> "Retry"
                                    else -> "Download MP3"
                                }
                            )
                        }
                    }
                }
                result.isEmpty -> EmptyState(Icons.Rounded.SearchOff, stringResource(R.string.search_none_title), stringResource(R.string.search_none_message))
                else -> LazyColumn(contentPadding = PaddingValues(bottom = bottom)) {
                    if (result.artists.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.tab_artists)) }
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(result.artists, key = { it.key }) { a ->
                                    Column(Modifier.width(92.dp).clip(RoundedCornerShape(16.dp)).clickable { ui.openArtist(a.key) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                        Artwork(a.tracks.first().art, Modifier.size(80.dp), sizePx = 192, shape = CircleShape)
                                        Spacer(Modifier.height(6.dp))
                                        Text(a.name, style = MusicType.caption, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    if (result.albums.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.tab_albums)) }
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(result.albums, key = { it.key }) { a -> AlbumTile(a, { ui.openAlbum(a.key) }, Modifier.width(128.dp)) }
                            }
                        }
                    }
                    if (result.songs.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.tab_songs)) }
                        itemsIndexed(result.songs, key = { _, t -> t.key }) { i, t -> TrackRow(t, nowKey == t.key, onClick = { c.player.play(result.songs, i) }) }
                    }
                }
            }
        }
    }
}
