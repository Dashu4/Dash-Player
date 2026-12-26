package com.dash.music.ui

import android.content.res.Configuration
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.dash.music.R
import com.dash.music.data.Song
import com.dash.music.lyrics.LyricsParser

@Composable
fun NowPlayingScreen(
    state: MainUiState,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleQuickAudioFx: () -> Unit
) {
    val song = state.currentSong ?: return
    val duration = state.durationMs.coerceAtLeast(song.durationMs).coerceAtLeast(1L)
    val progress = (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    var showArtInsideVisualizer by remember(song.id) { mutableStateOf(false) }

    val bitrate = state.liveBitrateKbps.takeIf { it > 0 } ?: song.bitrateKbps
    val typeBadge = buildString {
        append(song.fileType.ifBlank { "AUDIO" })
        if (bitrate > 0) append(" • $bitrate kbps")
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = DashBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isLandscape) 20.dp else 24.dp, vertical = if (isLandscape) 10.dp else 16.dp)
        ) {
            // Top Bar (shared in both Portrait & Landscape)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close player",
                        tint = DashText
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (song.isOtg || state.connectedDac != null) {
                        Icon(
                            imageVector = Icons.Rounded.Usb,
                            contentDescription = null,
                            tint = DashAccentBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    val subtitle = when {
                        song.isOtg && state.connectedDac != null -> "OTG • DAC"
                        song.isOtg -> "Playing from OTG"
                        state.connectedDac != null -> "DAC: ${state.connectedDac.name}"
                        else -> "Now Playing"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.connectedDac != null || song.isOtg) DashAccentBright else DashTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(
                        onClick = onToggleQuickAudioFx,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (state.audioLab.enabled) DashAccentSoft else DashSurfaceHigh,
                            contentColor = if (state.audioLab.enabled) DashAccent else DashTextMuted
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = "Toggle Audio FX / Bass Boost"
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onToggleLyrics,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (state.showLyricsPanel && state.lyricsEnabled) {
                                DashAccentSoft
                            } else {
                                DashSurfaceHigh
                            },
                            contentColor = if (state.showLyricsPanel && state.lyricsEnabled) {
                                DashAccent
                            } else {
                                DashTextMuted
                            }
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "Toggle Lyrics"
                        )
                    }
                }
            }

            if (isLandscape) {
                // Landscape: Left = EITHER Cassette Visualizer OR Lyrics; Right = Track Info + Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                    ) {
                        VisualizerOrLyricsPane(
                            state = state,
                            song = song,
                            typeBadge = typeBadge,
                            showArtInsideVisualizer = showArtInsideVisualizer,
                            onToggleArtInside = { showArtInsideVisualizer = !showArtInsideVisualizer }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        TrackTitleAndControls(
                            song = song,
                            state = state,
                            progress = progress,
                            duration = duration,
                            onSeek = onSeek,
                            onToggleShuffle = onToggleShuffle,
                            onPrevious = onPrevious,
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                            onCycleRepeat = onCycleRepeat
                        )
                    }
                }
            } else {
                // Portrait: Top = EITHER Cassette Visualizer OR Lyrics; Bottom = Track Info + Controls
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    VisualizerOrLyricsPane(
                        state = state,
                        song = song,
                        typeBadge = typeBadge,
                        showArtInsideVisualizer = showArtInsideVisualizer,
                        onToggleArtInside = { showArtInsideVisualizer = !showArtInsideVisualizer }
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                TrackTitleAndControls(
                    song = song,
                    state = state,
                    progress = progress,
                    duration = duration,
                    onSeek = onSeek,
                    onToggleShuffle = onToggleShuffle,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onCycleRepeat = onCycleRepeat
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun VisualizerOrLyricsPane(
    state: MainUiState,
    song: Song,
    typeBadge: String,
    showArtInsideVisualizer: Boolean,
    onToggleArtInside: () -> Unit
) {
    if (state.showLyricsPanel && state.lyricsEnabled) {
        val lyrics = state.currentLyrics
        if (lyrics == null || lyrics.lines.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(DashSurface),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = DashTextMuted,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No lyrics found for this track",
                        color = DashTextMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (state.onlineLyricsEnabled) {
                            "Checked local/OTG .lrc files and LRCLIB online"
                        } else {
                            "Place a matching .lrc file or enable Fetch Lyrics Online in Settings"
                        },
                        color = DashTextMuted.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            val activeIndex = remember(lyrics, state.positionMs) {
                LyricsParser.findActiveLineIndex(lyrics, state.positionMs)
            }
            val listState = rememberLazyListState()
            LaunchedEffect(activeIndex) {
                if (activeIndex >= 0) {
                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(DashSurface)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = lyrics.source,
                        color = DashAccentBright,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                itemsIndexed(lyrics.lines) { idx, line ->
                    val isActive = lyrics.isSynced && idx == activeIndex
                    Text(
                        text = line.text,
                        color = if (isActive) DashAccent else DashTextMuted,
                        fontSize = if (isActive) 20.sp else 16.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        lineHeight = 26.sp
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Small File Type & Bitrate Badge + Tap Hint
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = typeBadge,
                    color = DashAccent,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DashSurfaceHigh)
                        .border(1.dp, DashAccentSoft, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Text(
                    text = if (showArtInsideVisualizer) "Tap for Cassette" else "Tap to Expand Art",
                    color = DashTextMuted,
                    fontSize = 11.sp
                )
            }

            // Cassette Sticker Visualizer Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF060608))
                    .border(1.dp, DashSurfaceHigh, RoundedCornerShape(24.dp))
                    .clickable(onClick = onToggleArtInside),
                contentAlignment = Alignment.Center
            ) {
                CassetteWithStickerAndSpectrum(
                    artworkUri = song.artworkUri,
                    isPlaying = state.isPlaying,
                    bars = state.visualizerBars,
                    dimmed = showArtInsideVisualizer
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = showArtInsideVisualizer,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(220))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.88f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(DashSurface)
                                .border(2.dp, DashAccent, RoundedCornerShape(22.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (song.artworkUri != null) {
                                AsyncImage(
                                    model = song.artworkUri,
                                    contentDescription = song.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher),
                                    contentDescription = "Dash Player Icon",
                                    modifier = Modifier.size(110.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackTitleAndControls(
    song: Song,
    state: MainUiState,
    progress: Float,
    duration: Long,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = song.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = DashText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${song.artist} • ${song.album}",
            style = MaterialTheme.typography.bodyMedium,
            color = DashTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(12.dp))

        Slider(
            value = progress,
            onValueChange = { frac -> onSeek((frac * duration).toLong()) },
            colors = SliderDefaults.colors(
                thumbColor = DashAccent,
                activeTrackColor = DashAccent,
                inactiveTrackColor = DashSurfaceHigh
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatDuration(state.positionMs), color = DashTextMuted, fontSize = 12.sp)
            Text(formatDuration(duration), color = DashTextMuted, fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (state.shuffleEnabled) DashAccent else DashTextMuted
                )
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = DashText,
                    modifier = Modifier.size(34.dp)
                )
            }
            Surface(
                onClick = onPlayPause,
                shape = CircleShape,
                color = DashAccent,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = DashBg,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = DashText,
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
                val icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                    Icons.Rounded.RepeatOne
                } else {
                    Icons.Rounded.Repeat
                }
                Icon(
                    imageVector = icon,
                    contentDescription = "Repeat",
                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) DashAccent else DashTextMuted
                )
            }
        }
    }
}

@Composable
private fun CassetteWithStickerAndSpectrum(
    artworkUri: Uri?,
    isPlaying: Boolean,
    bars: List<Float>,
    dimmed: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cassetteReel")
    val reelAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reelRotation"
    )
    val activeAngle = if (isPlaying) reelAngle else 0f
    val alpha = if (dimmed) 0.15f else 1f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Retro Cassette with Integrated Album Art Sticker
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .weight(0.62f),
            contentAlignment = Alignment.Center
        ) {
            val shellW = maxWidth
            val shellH = maxHeight

            // 1. Cassette Outer Shell
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(alpha)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF141418))
                    .border(2.dp, Color(0xFF2D2D36), RoundedCornerShape(14.dp))
            ) {
                // 2. Integrated Album Art Sticker (fills the label area behind the tape window)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = shellH * 0.10f)
                        .fillMaxWidth(0.86f)
                        .height(shellH * 0.58f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1B1B20))
                        .border(1.dp, DashAccentSoft, RoundedCornerShape(8.dp))
                ) {
                    if (artworkUri != null) {
                        AsyncImage(
                            model = artworkUri,
                            contentDescription = "Cassette Album Sticker",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle dark scrim so cassette header & tape window pop cleanly
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f))
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher),
                                contentDescription = "Dash Player Sticker",
                                modifier = Modifier
                                    .size(52.dp)
                                    .alpha(0.45f)
                            )
                        }
                    }

                    // Retro Sticker Header Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0A0A0E).copy(alpha = 0.82f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DASH PLAYER • SIDE A",
                            color = DashAccent,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "90 MIN",
                            color = DashTextMuted,
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // 3. Transparent Tape Window + Spinning Reels + Bottom Bridge drawn over sticker
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // Tape window over sticker
                    drawRoundRect(
                        color = Color(0xFF060608).copy(alpha = 0.90f),
                        topLeft = Offset(w * 0.22f, h * 0.31f),
                        size = Size(w * 0.56f, h * 0.27f),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFF3A3A46),
                        topLeft = Offset(w * 0.22f, h * 0.31f),
                        size = Size(w * 0.56f, h * 0.27f),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                        style = Stroke(1.5.dp.toPx())
                    )

                    val reelRadius = (h * 0.11f).coerceAtLeast(11.dp.toPx())
                    val centers = listOf(
                        Offset(w * 0.34f, h * 0.445f),
                        Offset(w * 0.66f, h * 0.445f)
                    )
                    centers.forEach { center ->
                        drawCircle(
                            color = DashAccent,
                            radius = reelRadius,
                            center = center,
                            style = Stroke(2.dp.toPx())
                        )
                        drawCircle(
                            color = Color(0xFF08080A),
                            radius = reelRadius * 0.35f,
                            center = center
                        )
                        rotate(degrees = activeAngle, pivot = center) {
                            val spoke = reelRadius * 0.72f
                            val inner = reelRadius * 0.38f
                            drawLine(DashAccent, Offset(center.x - spoke, center.y), Offset(center.x - inner, center.y), 2.dp.toPx())
                            drawLine(DashAccent, Offset(center.x + inner, center.y), Offset(center.x + spoke, center.y), 2.dp.toPx())
                            drawLine(DashAccent, Offset(center.x, center.y - spoke), Offset(center.x, center.y - inner), 2.dp.toPx())
                            drawLine(DashAccent, Offset(center.x, center.y + inner), Offset(center.x, center.y + spoke), 2.dp.toPx())
                        }
                    }

                    // Bottom capstan pins
                    drawCircle(DashAccent.copy(alpha = 0.75f), 3.dp.toPx(), Offset(w * 0.35f, h * 0.84f))
                    drawCircle(DashAccent.copy(alpha = 0.75f), 3.dp.toPx(), Offset(w * 0.65f, h * 0.84f))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Symmetrical Mirrored Vertical Spectrum Bars
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.32f)
        ) {
            val count = bars.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.56f).coerceAtLeast(3.dp.toPx())
            val midY = size.height / 2f

            bars.forEachIndexed { i, level ->
                val clamped = level.coerceIn(0.06f, 1.0f)
                val barH = clamped * size.height * 0.90f
                val x = i * slotW + (slotW - barW) / 2f
                val barColor = if (i % 3 == 0) DashAccent.copy(alpha = alpha) else DashText.copy(alpha = alpha)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, midY - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f)
                )
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
