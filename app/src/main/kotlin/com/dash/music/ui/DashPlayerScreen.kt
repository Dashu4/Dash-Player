package com.dash.music.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.dash.music.R
import com.dash.music.audiolab.AudioLabController
import com.dash.music.data.Playlist
import com.dash.music.data.Song
import com.dash.music.updater.UpdateStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashPlayerScreen(
    state: MainUiState,
    onPickOtgFolder: () -> Unit,
    onRemoveOtgFolder: (String) -> Unit,
    onSetScanAllMusic: (Boolean) -> Unit,
    onSetIncludeMp4Audio: (Boolean) -> Unit,
    onPickCustomMusicFolder: () -> Unit,
    onRemoveCustomMusicFolder: (String) -> Unit,
    onGithubTokenChange: (String) -> Unit,
    onCheckUpdate: () -> Unit,
    onRescan: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetLyricsEnabled: (Boolean) -> Unit,
    onSetOnlineLyricsEnabled: (Boolean) -> Unit,
    onToggleLyricsPanel: () -> Unit,
    onToggleQuickAudioFx: () -> Unit,
    audioLabController: AudioLabController,
    onRefreshDac: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddSongToPlaylist: (String, String) -> Unit,
    onRemoveSongFromPlaylist: (String, String) -> Unit,
    onSendDebugReport: () -> Unit,
    onSearchQueryChange: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSearch by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var songToAddToPlaylist by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }

    if (showNowPlaying && state.currentSong != null) {
        NowPlayingScreen(
            state = state,
            onDismiss = { showNowPlaying = false },
            onPlayPause = onPlayPause,
            onNext = onNext,
            onPrevious = onPrevious,
            onSeek = onSeek,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onToggleLyrics = onToggleLyricsPanel,
            onToggleQuickAudioFx = onToggleQuickAudioFx
        )
        return
    }

    val allSongsUnfiltered = remember(state.localSongs, state.otgSongs) {
        state.localSongs + state.otgSongs
    }
    val allSongs = remember(allSongsUnfiltered, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        if (q.isEmpty()) allSongsUnfiltered
        else allSongsUnfiltered.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }

    Scaffold(
        containerColor = DashBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DashBg,
                    titleContentColor = DashText
                ),
                title = {
                    if (showSearch) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Search songs...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = "Dash Player",
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        showSearch = !showSearch
                        if (!showSearch) onSearchQueryChange("")
                    }) {
                        Icon(
                            imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = DashText
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = DashText
                        )
                    }
                }
            )
        },
        bottomBar = {
            Column {
                state.currentSong?.let { current ->
                    MiniPlayerBar(
                        song = current,
                        isPlaying = state.isPlaying,
                        onOpen = { showNowPlaying = true },
                        onPlayPause = onPlayPause,
                        onNext = onNext
                    )
                }
                NavigationBar(containerColor = DashSurface) {
                    val items = listOf(
                        Triple(0, "Songs", Icons.Rounded.MusicNote),
                        Triple(1, "Albums", Icons.Rounded.Album),
                        Triple(2, "Artists", Icons.Rounded.Person),
                        Triple(3, "Playlists", Icons.Rounded.QueueMusic),
                        Triple(4, "Lab", Icons.Rounded.Equalizer)
                    )
                    items.forEach { (idx, label, icon) ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = {
                                selectedTab = idx
                                if (idx != 3) openPlaylistId = null
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = DashAccent,
                                selectedTextColor = DashAccent,
                                indicatorColor = DashAccentSoft,
                                unselectedIconColor = DashTextMuted,
                                unselectedTextColor = DashTextMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.isScanning) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = DashAccent,
                    trackColor = DashSurface
                )
            }

            when (selectedTab) {
                0 -> SongsList(
                    songs = allSongs,
                    currentId = state.currentSong?.id,
                    onSongClick = { song -> onPlaySong(song, allSongs) },
                    onAddToPlaylist = { song -> songToAddToPlaylist = song }
                )

                1 -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.albums, key = { "${it.id}_${it.name}" }) { album ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val tracks = allSongsUnfiltered.filter { it.album == album.name }
                                    if (tracks.isNotEmpty()) onPlaySong(tracks.first(), tracks)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkThumb(album.artworkUri)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(album.name, color = DashText, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${album.artist} • ${album.songCount} songs", color = DashTextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                        }
                    }
                }

                2 -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.artists, key = { it.name }) { artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val tracks = allSongsUnfiltered.filter { it.artist == artist.name }
                                    if (tracks.isNotEmpty()) onPlaySong(tracks.first(), tracks)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DashSurfaceHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = DashAccent)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(artist.name, color = DashText, fontWeight = FontWeight.Medium)
                                Text("${artist.songCount} songs • ${artist.albumCount} albums", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                3 -> PlaylistsTab(
                    playlists = state.playlists,
                    allSongs = allSongsUnfiltered,
                    currentId = state.currentSong?.id,
                    openPlaylistId = openPlaylistId,
                    onOpenPlaylist = { openPlaylistId = it },
                    onCreateClick = { showCreatePlaylistDialog = true },
                    onDeletePlaylist = {
                        onDeletePlaylist(it)
                        if (openPlaylistId == it) openPlaylistId = null
                    },
                    onPlaySong = onPlaySong,
                    onRemoveSong = onRemoveSongFromPlaylist
                )

                4 -> AudioLabScreen(
                    audioLab = state.audioLab,
                    connectedDac = state.connectedDac,
                    controller = audioLabController,
                    onRefreshDac = onRefreshDac
                )
            }
        }
    }

    // Create Playlist Dialog
    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = DashSurface,
            title = { Text("Create Playlist", color = DashText) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        onCreatePlaylist(name)
                    }
                    showCreatePlaylistDialog = false
                }) {
                    Text("Save", color = DashAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = DashTextMuted)
                }
            }
        )
    }

    // Add Song to Playlist Picker Dialog
    songToAddToPlaylist?.let { song ->
        AlertDialog(
            onDismissRequest = { songToAddToPlaylist = null },
            containerColor = DashSurface,
            title = { Text("Add to Playlist", color = DashText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(song.title, color = DashTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state.playlists.isEmpty()) {
                        Text("No playlists yet. Create one below.", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        state.playlists.forEach { playlist ->
                            Surface(
                                color = DashSurfaceHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddSongToPlaylist(playlist.id, song.id)
                                        songToAddToPlaylist = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = DashAccent)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(playlist.name, color = DashText, modifier = Modifier.weight(1f))
                                    Text("${playlist.songIds.size}", color = DashTextMuted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    songToAddToPlaylist = null
                    showCreatePlaylistDialog = true
                }) {
                    Text("+ New Playlist", color = DashAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { songToAddToPlaylist = null }) {
                    Text("Close", color = DashTextMuted)
                }
            }
        )
    }

    // Settings Dialog (now includes USB OTG + Lyrics + Android Auto Info + Send Debug Report!)
    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = DashSurface,
            title = { Text("Settings", color = DashText) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Lyrics section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Lyrics", color = DashText, fontWeight = FontWeight.Medium)
                            Text("Reads local/OTG .lrc files or fetches online.", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(checked = state.lyricsEnabled, onCheckedChange = onSetLyricsEnabled)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Fetch Lyrics Online", color = DashText, fontWeight = FontWeight.Medium)
                            Text("Downloads from LRCLIB and caches offline.", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(checked = state.onlineLyricsEnabled, enabled = state.lyricsEnabled, onCheckedChange = onSetOnlineLyricsEnabled)
                    }

                    HorizontalDivider(color = DashSurfaceHigh)

                    // Music Source: Fetch All vs Custom Folders
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Music Folders", color = DashAccent, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Fetch All Music Files", color = DashText, fontWeight = FontWeight.Medium)
                                Text(
                                    if (state.scanAllMusic) "Scanning entire phone storage"
                                    else "Scanning only selected custom folders",
                                    color = DashTextMuted,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(checked = state.scanAllMusic, onCheckedChange = onSetScanAllMusic)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Include MP4 Video Files (Audio Only)", color = DashText, fontWeight = FontWeight.Medium)
                                Text(
                                    "Plays only the audio stream from .mp4 files.",
                                    color = DashTextMuted,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(checked = state.includeMp4Audio, onCheckedChange = onSetIncludeMp4Audio)
                        }
                        if (!state.scanAllMusic) {
                            Button(
                                onClick = onPickCustomMusicFolder,
                                colors = ButtonDefaults.buttonColors(containerColor = DashAccent, contentColor = DashBg)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Music Folder")
                            }
                            state.customFolders.forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DashSurfaceHigh)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = DashAccent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folder.displayName, color = DashText, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                        Text("${folder.songCount} tracks", color = DashTextMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(onClick = { onRemoveCustomMusicFolder(folder.treeUri) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = DashTextMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = DashSurfaceHigh)

                    // USB OTG section (moved here from bottom bar)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("USB OTG & External Drives", color = DashAccent, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (state.detectedVolumes.isEmpty()) {
                                "Pick a folder on your USB OTG drive or SD card to scan and play."
                            } else {
                                "Detected: ${state.detectedVolumes.joinToString(", ")}"
                            },
                            color = DashTextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPickOtgFolder,
                                colors = ButtonDefaults.buttonColors(containerColor = DashAccent, contentColor = DashBg)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add OTG Folder")
                            }
                            IconButton(onClick = onRescan) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Rescan", tint = DashText)
                            }
                        }
                        state.otgFolders.forEach { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DashSurfaceHigh)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Usb, contentDescription = null, tint = DashAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(folder.displayName, color = DashText, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                    Text("${folder.songCount} tracks", color = DashTextMuted, style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { onRemoveOtgFolder(folder.treeUri) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = DashTextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = DashSurfaceHigh)

                    // Android Auto info
                    Surface(
                        color = DashSurfaceHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Android Auto Ready", color = DashAccent, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Uses standard MediaLibraryService (<uses name=\"media\" />). For sideloaded APKs, turn on Unknown sources in Android Auto Developer settings and check Dash Player in Customize launcher.",
                                color = DashTextMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    // App Update from GitHub Releases
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Updates (GitHub)", color = DashAccent, fontWeight = FontWeight.SemiBold)
                        Button(
                            onClick = onCheckUpdate,
                            enabled = state.updateStatus !is UpdateStatus.Checking && state.updateStatus !is UpdateStatus.Downloading,
                            colors = ButtonDefaults.buttonColors(containerColor = DashAccent, contentColor = DashBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                when (val st = state.updateStatus) {
                                    UpdateStatus.Checking -> "Checking GitHub..."
                                    is UpdateStatus.Downloading -> "Downloading v${st.version} (${st.percent}%)..."
                                    is UpdateStatus.Installing -> "Launching installer..."
                                    else -> "Check & Update from GitHub"
                                }
                            )
                        }
                        when (val st = state.updateStatus) {
                            is UpdateStatus.Downloading -> {
                                LinearProgressIndicator(
                                    progress = { st.percent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = DashAccent,
                                    trackColor = DashSurfaceHigh
                                )
                            }
                            is UpdateStatus.UpToDate -> {
                                Text("You're on the latest version (v${st.currentVersion}).", color = DashAccent, style = MaterialTheme.typography.bodySmall)
                            }
                            is UpdateStatus.Error -> {
                                Text(st.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            else -> {}
                        }
                        OutlinedTextField(
                            value = state.githubToken,
                            onValueChange = onGithubTokenChange,
                            label = { Text("GitHub Token (Optional for Private Repo)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Send Debug Report button
                    OutlinedButton(
                        onClick = onSendDebugReport,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = DashAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send Debug Report", color = DashAccent)
                    }

                    Text(
                        "Dash Player v1.6.0 • com.dash.music • Android 6.0+",
                        color = DashTextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Done", color = DashAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onRescan()
                    showSettings = false
                }) {
                    Text("Rescan Library", color = DashText)
                }
            }
        )
    }
}

@Composable
private fun SongsList(
    songs: List<Song>,
    currentId: String?,
    onSongClick: (Song) -> Unit,
    onAddToPlaylist: ((Song) -> Unit)? = null,
    onRemoveFromPlaylist: ((Song) -> Unit)? = null
) {
    if (songs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No songs found", color = DashTextMuted)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(songs, key = { it.id }) { song ->
            val isActive = song.id == currentId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActive) DashAccentSoft.copy(alpha = 0.4f) else DashBg)
                    .clickable { onSongClick(song) }
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkThumb(song.artworkUri, isOtg = song.isOtg)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = if (isActive) DashAccent else DashText,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (song.isOtg) "${song.artist} • OTG" else song.artist,
                        color = DashTextMuted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatDuration(song.durationMs),
                    color = DashTextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
                if (onAddToPlaylist != null) {
                    IconButton(onClick = { onAddToPlaylist(song) }) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = DashTextMuted
                        )
                    }
                }
                if (onRemoveFromPlaylist != null) {
                    IconButton(onClick = { onRemoveFromPlaylist(song) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Remove from playlist",
                            tint = DashTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTab(
    playlists: List<Playlist>,
    allSongs: List<Song>,
    currentId: String?,
    openPlaylistId: String?,
    onOpenPlaylist: (String?) -> Unit,
    onCreateClick: () -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onRemoveSong: (String, String) -> Unit
) {
    val activePlaylist = playlists.firstOrNull { it.id == openPlaylistId }
    if (activePlaylist != null) {
        val byId = remember(allSongs) { allSongs.associateBy { it.id } }
        val tracks = remember(activePlaylist.songIds, byId) {
            activePlaylist.songIds.mapNotNull { byId[it] }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onOpenPlaylist(null) }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = DashText)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(activePlaylist.name, color = DashText, fontWeight = FontWeight.Bold)
                    Text("${tracks.size} songs", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                if (tracks.isNotEmpty()) {
                    Button(
                        onClick = { onPlaySong(tracks.first(), tracks) },
                        colors = ButtonDefaults.buttonColors(containerColor = DashAccent, contentColor = DashBg)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play")
                    }
                }
            }
            SongsList(
                songs = tracks,
                currentId = currentId,
                onSongClick = { song -> onPlaySong(song, tracks) },
                onRemoveFromPlaylist = { song -> onRemoveSong(activePlaylist.id, song.id) }
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Your Playlists", color = DashText, fontWeight = FontWeight.Bold)
            Button(
                onClick = onCreateClick,
                colors = ButtonDefaults.buttonColors(containerColor = DashAccent, contentColor = DashBg)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Playlist")
            }
        }
        if (playlists.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Tap 'New Playlist' or the + button on any song", color = DashTextMuted)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(playlists, key = { it.id }) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlaylist(playlist.id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DashAccentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = DashAccent)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(playlist.name, color = DashText, fontWeight = FontWeight.Medium)
                            Text("${playlist.songIds.size} songs", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = DashTextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(
    song: Song,
    isPlaying: Boolean,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        color = DashSurfaceHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkThumb(song.artworkUri, isOtg = song.isOtg)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(song.title, color = DashText, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = DashTextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onPlayPause) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = DashAccent
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = DashText
                )
            }
        }
    }
}

@Composable
private fun ArtworkThumb(artworkUri: android.net.Uri?, isOtg: Boolean = false) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(DashSurfaceHigh),
        contentAlignment = Alignment.Center
    ) {
        if (artworkUri != null) {
            AsyncImage(
                model = artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher),
                contentDescription = "Dash Player Icon",
                modifier = Modifier.fillMaxSize()
            )
            if (isOtg) {
                Icon(
                    imageVector = Icons.Rounded.Usb,
                    contentDescription = null,
                    tint = DashText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .size(13.dp)
                )
            }
        }
    }
}
