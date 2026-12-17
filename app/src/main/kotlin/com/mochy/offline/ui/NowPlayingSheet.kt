package com.mochy.offline.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.mochy.offline.R
import com.mochy.offline.lyrics.LyricsParser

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
    onToggleLyrics: () -> Unit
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

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MochyBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close player",
                        tint = MochyText
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (song.isOtg || state.connectedDac != null) {
                        Icon(
                            imageVector = Icons.Rounded.Usb,
                            contentDescription = null,
                            tint = MochyTeal,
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
                        color = if (state.connectedDac != null || song.isOtg) MochyTeal else MochyTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Lyrics Option Button
                FilledTonalIconButton(
                    onClick = onToggleLyrics,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (state.showLyricsPanel && state.lyricsEnabled) {
                            MochyAccentSoft
                        } else {
                            MochySurfaceHigh
                        },
                        contentColor = if (state.showLyricsPanel && state.lyricsEnabled) {
                            MochyAccent
                        } else {
                            MochyTextMuted
                        }
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Toggle Lyrics"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main area: Lyrics OR Cassette Visualizer (tap to open Album Art inside)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (state.showLyricsPanel && state.lyricsEnabled) {
                    val lyrics = state.currentLyrics
                    if (lyrics == null || lyrics.lines.isEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = MochyTextMuted,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No lyrics found for this track",
                                color = MochyTextMuted,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (state.onlineLyricsEnabled) {
                                    "Checked local/OTG .lrc files and LRCLIB online"
                                } else {
                                    "Place a matching .lrc file or enable Fetch Lyrics Online in Settings"
                                },
                                color = MochyTextMuted.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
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
                                .background(MochySurface)
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                Text(
                                    text = lyrics.source,
                                    color = MochyTeal,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            itemsIndexed(lyrics.lines) { idx, line ->
                                val isActive = lyrics.isSynced && idx == activeIndex
                                Text(
                                    text = line.text,
                                    color = if (isActive) MochyAccent else MochyTextMuted,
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
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Small File Type & Bitrate Badge + Tap Hint
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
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
                                text = if (showArtInsideVisualizer) "Tap for Visualizer" else "Tap for Album Art",
                                color = DashTextMuted,
                                fontSize = 11.sp
                            )
                        }

                        // Visualizer Box (Cassette + Mirrored Spectrum Bars, tap to open Album Art inside)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xFF060608))
                                .border(1.dp, DashSurfaceHigh, RoundedCornerShape(24.dp))
                                .clickable { showArtInsideVisualizer = !showArtInsideVisualizer },
                            contentAlignment = Alignment.Center
                        ) {
                            CassetteAndSpectrumVisualizer(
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
                                            .size(210.dp)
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
                                                modifier = Modifier.size(120.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Track Info
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MochyText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${song.artist} • ${song.album}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MochyTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Seek Bar
            Slider(
                value = progress,
                onValueChange = { frac -> onSeek((frac * duration).toLong()) },
                colors = SliderDefaults.colors(
                    thumbColor = MochyAccent,
                    activeTrackColor = MochyAccent,
                    inactiveTrackColor = MochySurfaceHigh
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatDuration(state.positionMs), color = MochyTextMuted, fontSize = 12.sp)
                Text(formatDuration(duration), color = MochyTextMuted, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) MochyAccent else MochyTextMuted
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = MochyText,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Surface(
                    onClick = onPlayPause,
                    shape = CircleShape,
                    color = MochyAccent,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = MochyBg,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = MochyText,
                        modifier = Modifier.size(36.dp)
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
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MochyAccent else MochyTextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CassetteAndSpectrumVisualizer(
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
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Cassette Deck Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .weight(0.56f)
        ) {
            val w = size.width
            val h = size.height
            // Outer shell
            drawRoundRect(
                color = Color(0xFF141418).copy(alpha = alpha),
                topLeft = Offset(0f, 0f),
                size = Size(w, h),
                cornerRadius = CornerRadius(14.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF2D2D36).copy(alpha = alpha),
                topLeft = Offset(0f, 0f),
                size = Size(w, h),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(2.dp.toPx())
            )
            // Inner label strip
            drawRoundRect(
                color = Color(0xFF1E1E24).copy(alpha = alpha),
                topLeft = Offset(w * 0.08f, h * 0.12f),
                size = Size(w * 0.84f, h * 0.56f),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            drawRoundRect(
                color = DashAccentSoft.copy(alpha = alpha),
                topLeft = Offset(w * 0.08f, h * 0.12f),
                size = Size(w * 0.84f, h * 0.14f),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            // Tape window
            drawRoundRect(
                color = Color(0xFF070709).copy(alpha = alpha),
                topLeft = Offset(w * 0.22f, h * 0.34f),
                size = Size(w * 0.56f, h * 0.28f),
                cornerRadius = CornerRadius(8.dp.toPx())
            )

            // Left & Right spinning reels
            val reelRadius = (h * 0.115f).coerceAtLeast(12.dp.toPx())
            val centers = listOf(
                Offset(w * 0.34f, h * 0.48f),
                Offset(w * 0.66f, h * 0.48f)
            )
            centers.forEach { center ->
                drawCircle(
                    color = DashAccent.copy(alpha = alpha),
                    radius = reelRadius,
                    center = center,
                    style = Stroke(2.dp.toPx())
                )
                drawCircle(
                    color = Color(0xFF08080A).copy(alpha = alpha),
                    radius = reelRadius * 0.35f,
                    center = center
                )
                rotate(degrees = activeAngle, pivot = center) {
                    val spoke = reelRadius * 0.72f
                    val inner = reelRadius * 0.38f
                    drawLine(DashAccent.copy(alpha = alpha), Offset(center.x - spoke, center.y), Offset(center.x - inner, center.y), 2.dp.toPx())
                    drawLine(DashAccent.copy(alpha = alpha), Offset(center.x + inner, center.y), Offset(center.x + spoke, center.y), 2.dp.toPx())
                    drawLine(DashAccent.copy(alpha = alpha), Offset(center.x, center.y - spoke), Offset(center.x, center.y - inner), 2.dp.toPx())
                    drawLine(DashAccent.copy(alpha = alpha), Offset(center.x, center.y + inner), Offset(center.x, center.y + spoke), 2.dp.toPx())
                }
            }

            // Bottom capstan pins
            drawCircle(DashAccent.copy(alpha = 0.7f * alpha), 3.dp.toPx(), Offset(w * 0.35f, h * 0.84f))
            drawCircle(DashAccent.copy(alpha = 0.7f * alpha), 3.dp.toPx(), Offset(w * 0.65f, h * 0.84f))
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Symmetrical Mirrored Vertical Spectrum Bars
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.36f)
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
