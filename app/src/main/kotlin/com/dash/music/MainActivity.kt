package com.dash.music

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.dash.music.ui.DashPlayerScreen
import com.dash.music.ui.DashPlayerTheme
import com.dash.music.ui.PlayerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: PlayerViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshLibrary()
    }

    private val otgFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.addOtgFolder(uri)
        }
    }

    private val customMusicFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.addCustomMusicFolder(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestAudioPermissions()
        handleIncomingAudioIntent(intent)

        setContent {
            DashPlayerTheme {
                val state by viewModel.state.collectAsState()
                DashPlayerScreen(
                    state = state,
                    onPickOtgFolder = { otgFolderLauncher.launch(null) },
                    onRemoveOtgFolder = viewModel::removeOtgFolder,
                    onSetScanAllMusic = viewModel::setScanAllMusic,
                    onSetIncludeMp4Audio = viewModel::setIncludeMp4Audio,
                    onPickCustomMusicFolder = { customMusicFolderLauncher.launch(null) },
                    onRemoveCustomMusicFolder = viewModel::removeCustomMusicFolder,
                    onGithubTokenChange = viewModel::setGithubToken,
                    onCheckUpdate = viewModel::checkAndUpdateApp,
                    onRescan = viewModel::refreshLibrary,
                    onPlaySong = viewModel::playSong,
                    onPlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::skipNext,
                    onPrevious = viewModel::skipPrevious,
                    onSeek = viewModel::seekTo,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeat,
                    onSetLyricsEnabled = viewModel::setLyricsEnabled,
                    onSetOnlineLyricsEnabled = viewModel::setOnlineLyricsEnabled,
                    onToggleLyricsPanel = viewModel::toggleLyricsPanel,
                    onToggleQuickAudioFx = viewModel::toggleQuickAudioFx,
                    audioLabController = viewModel.audioLabController,
                    onRefreshDac = viewModel::refreshDac,
                    onCreatePlaylist = viewModel::createPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onAddSongToPlaylist = viewModel::addSongToPlaylist,
                    onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist,
                    onSendDebugReport = viewModel::sendDebugReport,
                    onSearchQueryChange = viewModel::setSearchQuery
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingAudioIntent(intent)
    }

    private fun handleIncomingAudioIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                viewModel.playExternalUri(uri)
            }
        }
    }

    private fun requestAudioPermissions() {
        val permissions = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
        permissionLauncher.launch(permissions)
    }
}
