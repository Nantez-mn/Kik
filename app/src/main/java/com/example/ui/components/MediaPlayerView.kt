package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.ManagedFile
import com.example.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object MediaFormats {
    val AUDIO_EXTENSIONS = setOf(
        "mp3", "wav", "m4a", "aac", "ogg", "opus", "flac", "amr", "wma", "mid", "midi", "3ga"
    )
    val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "3gp", "mov", "m4v", "ts", "flv", "avi"
    )

    fun isAudio(file: ManagedFile): Boolean {
        val ext = file.extension.lowercase(Locale.ROOT)
        return ext in AUDIO_EXTENSIONS || file.mimeType.startsWith("audio/")
    }

    fun isVideo(file: ManagedFile): Boolean {
        val ext = file.extension.lowercase(Locale.ROOT)
        return ext in VIDEO_EXTENSIONS || file.mimeType.startsWith("video/")
    }
}

private data class ExtractedMediaMeta(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArt: Bitmap? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0
)

@Composable
fun InAppMediaPlayer(
    file: ManagedFile,
    isVideo: Boolean,
    playlist: List<ManagedFile>,
    onSelectTrack: (ManagedFile) -> Unit,
    onConvert: () -> Unit,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var isPrepared by remember(file.id) { mutableStateOf(false) }
    var isPlaying by remember(file.id) { mutableStateOf(false) }
    var isLooping by remember(file.id) { mutableStateOf(false) }
    var isMuted by remember(file.id) { mutableStateOf(false) }
    var playbackSpeed by remember(file.id) { mutableFloatStateOf(1.0f) }
    var durationMs by remember(file.id) { mutableIntStateOf(0) }
    var positionMs by remember(file.id) { mutableIntStateOf(0) }
    var isUserSeeking by remember(file.id) { mutableStateOf(false) }
    var seekSliderMs by remember(file.id) { mutableFloatStateOf(0f) }
    var errorMessage by remember(file.id) { mutableStateOf<String?>(null) }

    var videoAspectRatio by remember(file.id) { mutableFloatStateOf(16f / 9f) }
    var videoResolutionLabel by remember(file.id) { mutableStateOf("") }
    var meta by remember(file.id) { mutableStateOf(ExtractedMediaMeta()) }

    val currentIndex = remember(file.id, playlist) {
        playlist.indexOfFirst { it.id == file.id }
    }
    val hasPrev = currentIndex > 0
    val hasNext = currentIndex in 0 until playlist.lastIndex

    // Extract tags / album art / dimensions asynchronously
    LaunchedEffect(file.id) {
        meta = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (file.uriString.startsWith("content://")) {
                    retriever.setDataSource(context, Uri.parse(file.uriString))
                } else {
                    val path = file.uriString.removePrefix("file://")
                    if (File(path).exists()) {
                        retriever.setDataSource(path)
                    } else if (!file.id.startsWith("content://") && File(file.id).exists()) {
                        retriever.setDataSource(file.id)
                    }
                }
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val artBytes = if (!isVideo) retriever.embeddedPicture else null
                val artBmp = artBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                ExtractedMediaMeta(
                    title = title,
                    artist = artist,
                    album = album,
                    albumArt = artBmp,
                    videoWidth = w,
                    videoHeight = h
                )
            } catch (_: Exception) {
                ExtractedMediaMeta()
            } finally {
                runCatching { retriever.release() }
            }
        }
        if (meta.videoWidth > 0 && meta.videoHeight > 0) {
            videoAspectRatio = (meta.videoWidth.toFloat() / meta.videoHeight.toFloat()).coerceIn(0.45f, 2.5f)
            videoResolutionLabel = "${meta.videoWidth}×${meta.videoHeight}"
        }
    }

    val mediaPlayer = remember(file.id) { MediaPlayer() }

    DisposableEffect(file.id) {
        var released = false
        try {
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(if (isVideo) AudioAttributes.CONTENT_TYPE_MOVIE else AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            val diskPath = when {
                !file.uriString.startsWith("content://") -> file.uriString.removePrefix("file://")
                !file.id.startsWith("content://") -> file.id
                else -> null
            }
            if (file.uriString.startsWith("content://")) {
                mediaPlayer.setDataSource(context, Uri.parse(file.uriString))
            } else if (diskPath != null && File(diskPath).exists()) {
                mediaPlayer.setDataSource(diskPath)
            } else {
                mediaPlayer.setDataSource(context, Uri.parse(file.uriString))
            }

            mediaPlayer.setOnPreparedListener { mp ->
                if (released) return@setOnPreparedListener
                durationMs = mp.duration.coerceAtLeast(0)
                isPrepared = true
                runCatching { mp.isLooping = isLooping }
                runCatching {
                    val vol = if (isMuted) 0f else 1f
                    mp.setVolume(vol, vol)
                }
                runCatching {
                    mp.start()
                    isPlaying = true
                }.onFailure { err ->
                    errorMessage = err.message ?: "Playback could not start."
                }
            }

            mediaPlayer.setOnVideoSizeChangedListener { _, width, height ->
                if (width > 0 && height > 0) {
                    videoAspectRatio = (width.toFloat() / height.toFloat()).coerceIn(0.45f, 2.5f)
                    videoResolutionLabel = "${width}×${height}"
                }
            }

            mediaPlayer.setOnCompletionListener {
                if (released) return@setOnCompletionListener
                if (!isLooping) {
                    isPlaying = false
                    positionMs = durationMs
                }
            }

            mediaPlayer.setOnErrorListener { _, what, extra ->
                if (!released) {
                    isPlaying = false
                    isPrepared = false
                    errorMessage = "Unsupported media codec or stream error ($what / $extra). Try converting format or opening externally."
                }
                true
            }

            mediaPlayer.prepareAsync()
        } catch (e: Exception) {
            errorMessage = e.message ?: "Unable to load ${file.name} for playback."
        }

        onDispose {
            released = true
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
            }
            runCatching { mediaPlayer.reset() }
            runCatching { mediaPlayer.release() }
        }
    }

    // Sync loop / volume / playback speed cleanly
    LaunchedEffect(isLooping, isPrepared) {
        if (isPrepared) {
            runCatching { mediaPlayer.isLooping = isLooping }
        }
    }
    LaunchedEffect(isMuted, isPrepared) {
        if (isPrepared) {
            val vol = if (isMuted) 0f else 1f
            runCatching { mediaPlayer.setVolume(vol, vol) }
        }
    }
    LaunchedEffect(playbackSpeed, isPrepared) {
        if (isPrepared) {
            runCatching {
                val params = mediaPlayer.playbackParams ?: PlaybackParams()
                mediaPlayer.playbackParams = params.setSpeed(playbackSpeed)
                if (!isPlaying) {
                    mediaPlayer.pause()
                }
            }
        }
    }

    // Progress polling while playing
    LaunchedEffect(file.id, isPrepared, isPlaying) {
        while (isPrepared && isPlaying) {
            if (!isUserSeeking) {
                val pos = runCatching { mediaPlayer.currentPosition }.getOrDefault(positionMs)
                positionMs = pos.coerceIn(0, durationMs.coerceAtLeast(pos))
            }
            delay(250L)
        }
    }

    fun togglePlayPause() {
        if (!isPrepared) return
        runCatching {
            if (mediaPlayer.isPlaying) {
                mediaPlayer.pause()
                isPlaying = false
            } else {
                if (durationMs > 0 && positionMs >= durationMs - 200) {
                    mediaPlayer.seekTo(0)
                    positionMs = 0
                }
                mediaPlayer.start()
                isPlaying = true
            }
        }
    }

    fun seekBy(deltaMs: Int) {
        if (!isPrepared) return
        val target = (positionMs + deltaMs).coerceIn(0, durationMs.coerceAtLeast(0))
        runCatching {
            mediaPlayer.seekTo(target)
            positionMs = target
        }
    }

    fun cycleSpeed() {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - playbackSpeed) < 0.05f }
        playbackSpeed = speeds[(idx + 1) % speeds.size]
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isVideo) {
            // Theater Video Surface Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0D0A16),
                tonalElevation = 4.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(videoAspectRatio)
                        .background(Color(0xFF0D0A16)),
                    contentAlignment = Alignment.Center
                ) {
                    if (errorMessage == null) {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceView(ctx).apply {
                                    keepScreenOn = true
                                    holder.addCallback(object : SurfaceHolder.Callback {
                                        override fun surfaceCreated(holder: SurfaceHolder) {
                                            runCatching { mediaPlayer.setDisplay(holder) }
                                        }

                                        override fun surfaceChanged(
                                            holder: SurfaceHolder,
                                            format: Int,
                                            width: Int,
                                            height: Int
                                        ) = Unit

                                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                                            runCatching { mediaPlayer.setDisplay(null) }
                                        }
                                    })
                                }
                            },
                            update = { view ->
                                view.keepScreenOn = isPlaying
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("video_player_surface")
                        )
                    }

                    if (!isPrepared && errorMessage == null) {
                        CircularProgressIndicator(color = Color(0xFFCBB2FF))
                    }

                    // Format + Resolution pill overlay
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xAA161124)
                        ) {
                            Text(
                                text = buildString {
                                    append(file.extension.uppercase(Locale.ROOT).ifBlank { "VIDEO" })
                                    if (videoResolutionLabel.isNotBlank()) {
                                        append(" · ")
                                        append(videoResolutionLabel)
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Audio Studio Card with Album Art / Visualizer
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_player_card"),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val art = meta.albumArt
                    if (art != null) {
                        Image(
                            bitmap = art.asImageBitmap(),
                            contentDescription = "Album artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(196.dp)
                                .clip(RoundedCornerShape(22.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(184.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.tertiary
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(78.dp)
                            )
                        }
                    }

                    Text(
                        text = meta.title?.takeIf { it.isNotBlank() } ?: file.name.substringBeforeLast('.'),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val artistLine = listOfNotNull(
                        meta.artist?.takeIf { it.isNotBlank() },
                        meta.album?.takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank {
                        "${file.extension.uppercase(Locale.ROOT)} Audio · ${FileUtils.formatFileSize(file.sizeBytes)}"
                    }
                    Text(
                        text = artistLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!isPrepared && errorMessage == null) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
        }

        // Error card if codec or URI failed
        errorMessage?.let { err ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Playback Issue",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onConvert) {
                            Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Convert")
                        }
                        OutlinedButton(onClick = onOpenExternal) {
                            Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("External App")
                        }
                    }
                }
            }
        }

        // Unified Transport Controls Card (Scrubbing + Play/Pause + Speed + Loop + Playlist)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val maxDur = durationMs.coerceAtLeast(1)
                val currentSlider = if (isUserSeeking) seekSliderMs else positionMs.toFloat().coerceIn(0f, maxDur.toFloat())

                Slider(
                    value = currentSlider,
                    onValueChange = {
                        isUserSeeking = true
                        seekSliderMs = it
                    },
                    onValueChangeFinished = {
                        val dest = seekSliderMs.toInt().coerceIn(0, maxDur)
                        runCatching {
                            mediaPlayer.seekTo(dest)
                            positionMs = dest
                        }
                        isUserSeeking = false
                    },
                    valueRange = 0f..maxDur.toFloat(),
                    enabled = isPrepared,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_seek_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMediaTime(if (isUserSeeking) seekSliderMs.toInt() else positionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (playlist.size > 1 && currentIndex >= 0) {
                        Text(
                            text = "Track ${currentIndex + 1} of ${playlist.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatMediaTime(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Primary transport buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = hasPrev,
                        onClick = { if (hasPrev) onSelectTrack(playlist[currentIndex - 1]) },
                        modifier = Modifier.testTag("media_prev_button")
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous track", modifier = Modifier.size(28.dp))
                    }

                    IconButton(
                        enabled = isPrepared,
                        onClick = { seekBy(-10_000) }
                    ) {
                        Icon(Icons.Rounded.Replay10, "Back 10 seconds", modifier = Modifier.size(28.dp))
                    }

                    Surface(
                        onClick = ::togglePlayPause,
                        enabled = isPrepared,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(62.dp)
                            .testTag("media_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    IconButton(
                        enabled = isPrepared,
                        onClick = { seekBy(10_000) }
                    ) {
                        Icon(Icons.Rounded.Forward10, "Forward 10 seconds", modifier = Modifier.size(28.dp))
                    }

                    IconButton(
                        enabled = hasNext,
                        onClick = { if (hasNext) onSelectTrack(playlist[currentIndex + 1]) },
                        modifier = Modifier.testTag("media_next_button")
                    ) {
                        Icon(Icons.Rounded.SkipNext, "Next track", modifier = Modifier.size(28.dp))
                    }
                }

                // Speed, Loop & Mute row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = ::cycleSpeed,
                        label = {
                            val label = if (playbackSpeed == 1.0f) "1.0x" else "${playbackSpeed}x"
                            Text(label)
                        },
                        leadingIcon = { Icon(Icons.Rounded.Speed, null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = isLooping,
                        onClick = { isLooping = !isLooping },
                        label = { Text(if (isLooping) "Loop On" else "Loop") },
                        leadingIcon = {
                            Icon(
                                if (isLooping) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    FilledTonalIconButton(onClick = { isMuted = !isMuted }) {
                        Icon(
                            if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute"
                        )
                    }
                }
            }
        }
    }
}

private fun formatMediaTime(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val hrs = totalSec / 3600
    val mins = (totalSec % 3600) / 60
    val secs = totalSec % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
