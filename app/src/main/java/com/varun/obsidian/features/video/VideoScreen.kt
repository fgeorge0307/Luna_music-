package com.varun.obsidian.features.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import com.varun.obsidian.core.music.SearchResult
import com.varun.obsidian.core.network.NetworkModule
import com.varun.obsidian.core.sources.StreamHealthProber
import com.varun.obsidian.core.sources.YouTubeInnertubeResolver
import com.varun.obsidian.core.utils.animatedStatusBarsPadding
import com.varun.obsidian.core.utils.landscapeSafeHorizontalPadding
import com.varun.obsidian.core.video.ResolvedVideoTrack
import com.varun.obsidian.core.video.VideoQualityOption
import com.varun.obsidian.features.artist.releaseVideoPlayerSafely
import com.varun.obsidian.features.artist.restoreAndClearVideoTextureView
import com.varun.obsidian.theme.ObsidianPalette
import com.varun.obsidian.theme.SectionHeadingFontFamily
import com.varun.obsidian.ui.main.PendingVideoRequest
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

@Composable
fun VideoScreen(
    pendingRequest: PendingVideoRequest? = null,
    onConsumePendingRequest: (Long) -> Unit = {},
    onFullscreenChanged: (Boolean) -> Unit = {},
    viewModel: VideoViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlayingCandidate.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val rootView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(pendingRequest?.nonce) {
        val req = pendingRequest ?: return@LaunchedEffect
        viewModel.openVideo(
            videoId = req.videoId,
            title = req.title,
            artist = req.artist,
            thumbnailUrl = req.thumbnailUrl,
            startPositionMs = req.startPositionMs,
        )
        onConsumePendingRequest(req.nonce)
    }

    LaunchedEffect(uiState.isFullscreen) {
        onFullscreenChanged(uiState.isFullscreen)
    }

    // Manage orientation + system bars only while fullscreen is active; re-assert on focus/resume and restore on exit.
    DisposableEffect(uiState.isFullscreen, activity, lifecycleOwner) {
        val window = activity?.window
        val decorView = window?.decorView
        val controller = if (window != null) WindowCompat.getInsetsController(window, decorView ?: rootView) else null

        fun hideBars() {
            controller?.apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }

        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus && uiState.isFullscreen) hideBars()
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && uiState.isFullscreen) hideBars()
        }

        if (uiState.isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            hideBars()
            runCatching { decorView?.viewTreeObserver?.addOnWindowFocusChangeListener(focusListener) }
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        }
        onDispose {
            if (uiState.isFullscreen) {
                runCatching {
                    val observer = decorView?.viewTreeObserver
                    if (observer?.isAlive == true) observer.removeOnWindowFocusChangeListener(focusListener)
                }
                lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller?.show(WindowInsetsCompat.Type.systemBars())
                onFullscreenChanged(false)
            }
        }
    }

    BackHandler(enabled = uiState.isFullscreen) {
        viewModel.setFullscreen(false)
    }

    // Keep one persistent ActiveVideoPlayerSection instance across portrait <-> fullscreen transitions
    // so ExoPlayer and TextureView survive without rebuffering or losing timestamp/play state.
    val latestState by rememberUpdatedState(uiState)
    val playerSurface = remember {
        movableContentOf<Modifier> { playerModifier ->
            val state = latestState
            val active = state.activeVideo ?: return@movableContentOf
            ActiveVideoPlayerSection(
                activeVideo = active,
                track = state.activeTrack,
                isResolving = state.isResolvingVideo,
                errorMessage = state.videoError,
                startPositionMs = state.seekStartPositionMs,
                shouldAutoPlay = state.shouldAutoPlay,
                reloadNonce = state.playbackReloadNonce,
                selectedQuality = state.selectedQuality,
                availableQualities = state.availableQualities,
                isFullscreen = state.isFullscreen,
                onPositionChanged = viewModel::updateTrackedPosition,
                onPlayStarted = viewModel::onVideoPlayStarted,
                onPlayerDetached = viewModel::onPlayerDetached,
                onSelectQuality = viewModel::selectQuality,
                onToggleFullscreen = { viewModel.setFullscreen(!state.isFullscreen) },
                onContinueAsAudio = viewModel::continueAsAudio,
                onRetry = viewModel::retryActiveVideo,
                onPlaybackError = viewModel::onVideoPlaybackError,
                onClose = viewModel::closeVideo,
                modifier = playerModifier,
            )
        }
    }

    if (uiState.isFullscreen && uiState.activeVideo != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            playerSurface(Modifier.fillMaxSize())
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianPalette.ground)
            .animatedStatusBarsPadding()
            .landscapeSafeHorizontalPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Videos",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = SectionHeadingFontFamily,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                    ),
                    color = ObsidianPalette.ink,
                )
                Text(
                    text = "Audio remains default · Watch on demand",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianPalette.inkMuted,
                )
            }
            IconButton(onClick = { viewModel.refreshFeed() }) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh videos",
                    tint = ObsidianPalette.ink,
                )
            }
        }

        // Inline active video player (isolated ExoPlayer, zero interference with audio service)
        uiState.activeVideo?.let { active ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                playerSurface(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(18.dp))
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = active.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ObsidianPalette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (active.artist.isNotBlank()) {
                            Text(
                                text = active.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = ObsidianPalette.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ObsidianPalette.surfaceHigh)
                            .clickable(role = Role.Button) { viewModel.continueAsAudio() }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = "Continue as Audio",
                            tint = ObsidianPalette.ink,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Audio",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ObsidianPalette.ink,
                        )
                    }
                }
            }
        }

        // Quick banner to watch currently playing YouTube track as video
        if (nowPlaying != null && uiState.activeVideo?.videoId != nowPlaying?.videoId) {
            NowPlayingVideoBanner(
                candidate = nowPlaying!!,
                onWatchClick = { viewModel.watchCurrentTrack() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        // Search bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianPalette.surface)
                .border(0.75.dp, ObsidianPalette.ink.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = ObsidianPalette.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.searchQuery.isEmpty()) {
                        Text(
                            text = "Search music videos...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ObsidianPalette.inkMuted,
                        )
                    }
                    BasicTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = ObsidianPalette.ink),
                        cursorBrush = SolidColor(ObsidianPalette.ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.submitSearch()
                            }
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.clearSearch() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = ObsidianPalette.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Category pills (clean spacing so pills never touch/clip list items below)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(VideoCategory.entries) { category ->
                val selected = uiState.searchQuery.isBlank() && uiState.selectedCategory == category
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) ObsidianPalette.ink else ObsidianPalette.surface
                        )
                        .border(
                            0.75.dp,
                            if (selected) ObsidianPalette.ink else ObsidianPalette.ink.copy(alpha = 0.14f),
                            CircleShape,
                        )
                        .clickable(role = Role.Button) { viewModel.selectCategory(category) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = category.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) ObsidianPalette.ground else ObsidianPalette.ink,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Video list
        when {
            uiState.isLoadingFeed && uiState.videos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = ObsidianPalette.ink, strokeWidth = 2.5.dp)
                }
            }
            uiState.feedError != null && uiState.videos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = uiState.feedError!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ObsidianPalette.inkMuted,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ObsidianPalette.surfaceHigh)
                                .clickable(role = Role.Button) { viewModel.refreshFeed() }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelLarge,
                                color = ObsidianPalette.ink,
                            )
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clipToBounds(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 124.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.videos, key = { it.videoId }) { video ->
                        val isActive = uiState.activeVideo?.videoId == video.videoId
                        VideoFeedRow(
                            video = video,
                            isActive = isActive,
                            onWatchVideo = {
                                viewModel.openVideo(
                                    videoId = video.videoId,
                                    title = video.title,
                                    artist = video.uploader,
                                    thumbnailUrl = video.thumbnailUrl,
                                )
                            },
                            onPlayAudio = { viewModel.playResultAsAudio(video) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingVideoBanner(
    candidate: NowPlayingVideoCandidate,
    onWatchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianPalette.surface)
            .border(0.75.dp, ObsidianPalette.ink.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onWatchClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = candidate.artworkUri ?: "https://i.ytimg.com/vi/${candidate.videoId}/hqdefault.jpg",
            contentDescription = candidate.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianPalette.surfaceHigh),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "WATCH CURRENT TRACK",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                ),
                color = ObsidianPalette.inkMuted,
            )
            Text(
                text = candidate.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ObsidianPalette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (candidate.artist.isNotBlank()) {
                Text(
                    text = candidate.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianPalette.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(ObsidianPalette.ink)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Watch Video",
                tint = ObsidianPalette.ground,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Watch",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = ObsidianPalette.ground,
            )
        }
    }
}

@Composable
private fun VideoFeedRow(
    video: SearchResult,
    isActive: Boolean,
    onWatchVideo: () -> Unit,
    onPlayAudio: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) ObsidianPalette.surfaceHigh else ObsidianPalette.surface)
            .border(
                0.75.dp,
                if (isActive) ObsidianPalette.ink.copy(alpha = 0.35f) else ObsidianPalette.ink.copy(alpha = 0.08f),
                RoundedCornerShape(14.dp),
            )
            .clickable(role = Role.Button, onClick = onWatchVideo)
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(124.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black),
        ) {
            AsyncImage(
                model = video.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${video.videoId}/hqdefault.jpg" },
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (video.durationSeconds > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = formatVideoTime(video.durationSeconds * 1000L),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ObsidianPalette.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = video.uploader.ifBlank { "YouTube" },
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianPalette.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onPlayAudio,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Headphones,
                contentDescription = "Play audio only",
                tint = ObsidianPalette.inkMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ActiveVideoPlayerSection(
    activeVideo: ActiveVideoItem,
    track: ResolvedVideoTrack?,
    isResolving: Boolean,
    errorMessage: String?,
    startPositionMs: Long,
    shouldAutoPlay: Boolean,
    reloadNonce: Long,
    selectedQuality: VideoQualityOption,
    availableQualities: List<VideoQualityOption>,
    isFullscreen: Boolean,
    onPositionChanged: (Long) -> Unit,
    onPlayStarted: () -> Unit,
    onPlayerDetached: (Long) -> Unit,
    onSelectQuality: (VideoQualityOption, Boolean) -> Unit,
    onToggleFullscreen: () -> Unit,
    onContinueAsAudio: () -> Unit,
    onRetry: () -> Unit,
    onPlaybackError: (String?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }
    val latestOnError by rememberUpdatedState(onPlaybackError)
    val latestOnPosition by rememberUpdatedState(onPositionChanged)
    val latestOnDetached by rememberUpdatedState(onPlayerDetached)

    var showControls by remember { mutableStateOf(true) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(startPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }

    val exoPlayer = remember(context) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_500, 30_000, 1_000, 2_000)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    var textureView by remember { mutableStateOf<TextureView?>(null) }
    val exoDelegateRef = remember { AtomicReference<TextureView.SurfaceTextureListener?>(null) }

    // Keep screen awake while video is actively playing.
    DisposableEffect(isPlaying, activity) {
        if (isPlaying) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Pause cleanly on lifecycle background.
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Release isolated ExoPlayer + surface cleanly when leaving VideoScreen or closing player.
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspectRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat()
                    textureView?.applyFitAspectTransform(videoAspectRatio)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                latestOnError(error.localizedMessage ?: "Video playback error")
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val lastPos = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(positionMs)
            latestOnDetached(lastPos)
            exoPlayer.removeListener(listener)
            releaseVideoPlayerSafely(exoPlayer, textureView, exoDelegateRef.getAndSet(null))
            textureView = null
        }
    }

    // Prepare media source whenever resolved track or reloadNonce changes.
    LaunchedEffect(track, reloadNonce) {
        if (track == null) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            return@LaunchedEffect
        }
        isBuffering = true
        val effectiveHeaders = StreamHealthProber.mergeHeadersForProbe(
            track.videoUrl,
            track.headers.ifEmpty { YouTubeInnertubeResolver.clientHeadersForStreamUrl(track.videoUrl) },
        )
        val dataSourceFactory = OkHttpDataSource.Factory(NetworkModule.sharedClient)
            .setDefaultRequestProperties(effectiveHeaders)

        val mediaSource = when {
            track.isHls -> HlsMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(track.videoUrl))
            !track.audioUrl.isNullOrBlank() -> {
                val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(track.videoUrl))
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(track.audioUrl))
                MergingMediaSource(true, videoSource, audioSource)
            }
            else -> ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(track.videoUrl))
        }

        exoPlayer.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = shouldAutoPlay
    }

    // Poll playback position while active.
    LaunchedEffect(exoPlayer, track) {
        while (track != null) {
            if (!isScrubbing) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                positionMs = pos
                if (dur > 0L) durationMs = dur
                latestOnPosition(pos)
            }
            delay(250L)
        }
    }

    // Auto-hide controls after 3.2s of active playback.
    LaunchedEffect(showControls, isPlaying, showQualityMenu) {
        if (showControls && isPlaying && !showQualityMenu) {
            delay(3200L)
            showControls = false
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                showControls = !showControls
            },
    ) {
        if (track != null) {
            AndroidView(
                factory = { viewContext ->
                    FrameLayout(viewContext).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        val tv = TextureView(viewContext).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            exoPlayer.setVideoTextureView(this)
                            val delegate = surfaceTextureListener
                            exoDelegateRef.set(delegate)
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                    delegate?.onSurfaceTextureAvailable(surface, width, height)
                                    applyFitAspectTransform(videoAspectRatio)
                                }

                                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                                    delegate?.onSurfaceTextureSizeChanged(surface, width, height)
                                    applyFitAspectTransform(videoAspectRatio)
                                }

                                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                    return delegate?.onSurfaceTextureDestroyed(surface) ?: true
                                }

                                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                    delegate?.onSurfaceTextureUpdated(surface)
                                }
                            }
                        }
                        textureView = tv
                        addView(tv)
                    }
                },
                update = { frame ->
                    (frame.getChildAt(0) as? TextureView)?.applyFitAspectTransform(videoAspectRatio)
                },
                onRelease = { frame ->
                    val tv = frame.getChildAt(0) as? TextureView
                    restoreAndClearVideoTextureView(exoPlayer, tv, exoDelegateRef.getAndSet(null))
                    if (textureView === tv) textureView = null
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AsyncImage(
                model = activeVideo.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${activeVideo.videoId}/hqdefault.jpg" },
                contentDescription = activeVideo.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Loading indicator
        if (isResolving || (isBuffering && errorMessage == null)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            }
        }

        // Error overlay (keeps close/exit-fullscreen affordance visible when fullscreen)
        if (errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.80f))
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isFullscreen) {
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit fullscreen",
                                tint = Color.White,
                            )
                        }
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close video",
                            tint = Color.White,
                        )
                    }
                }
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(role = Role.Button, onClick = onRetry)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.Black,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .clickable(role = Role.Button, onClick = onContinueAsAudio)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Switch to Audio",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Controls overlay
        AnimatedVisibility(
            visible = showControls && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.6f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f),
                            )
                        )
                    ),
            ) {
                // Top bar: title (in fullscreen), quality picker, audio switch, close
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (isFullscreen) {
                        Text(
                            text = activeVideo.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp, end = 8.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .clickable(role = Role.Button) { showQualityMenu = true }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HighQuality,
                                    contentDescription = "Quality",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = track?.displayQuality ?: selectedQuality.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                            }
                            DropdownMenu(
                                expanded = showQualityMenu,
                                onDismissRequest = { showQualityMenu = false },
                            ) {
                                availableQualities.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (option == selectedQuality) "${option.label} ✓" else option.label,
                                                fontWeight = if (option == selectedQuality) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            showQualityMenu = false
                                            onSelectQuality(option, isPlaying)
                                        },
                                    )
                                }
                            }
                        }

                        if (isFullscreen) {
                            IconButton(onClick = onContinueAsAudio) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "Continue as Audio",
                                    tint = Color.White,
                                )
                            }
                        }

                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close video",
                                tint = Color.White,
                            )
                        }
                    }
                }

                // Center playback controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    IconButton(
                        onClick = {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            positionMs = target
                            onPositionChanged(target)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .clickable(role = Role.Button) {
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    onPlayStarted()
                                    if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                        exoPlayer.seekTo(0L)
                                        positionMs = 0L
                                        onPositionChanged(0L)
                                    }
                                    exoPlayer.play()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }

                    IconButton(
                        onClick = {
                            val maxPos = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                            val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(maxPos)
                            exoPlayer.seekTo(target)
                            positionMs = target
                            onPositionChanged(target)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                // Bottom sleek scrub bar + fullscreen toggle
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    val displayedFraction = if (isScrubbing) {
                        scrubFraction
                    } else if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    SleekVideoScrubBar(
                        fraction = displayedFraction,
                        enabled = durationMs > 0L,
                        onScrubStart = { f ->
                            isScrubbing = true
                            scrubFraction = f
                        },
                        onScrubMove = { f ->
                            scrubFraction = f
                        },
                        onScrubEnd = { f ->
                            val target = (f * durationMs).toLong().coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            positionMs = target
                            onPositionChanged(target)
                            isScrubbing = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val displayPos = if (isScrubbing) (scrubFraction * durationMs).toLong() else positionMs
                        Text(
                            text = "${formatVideoTime(displayPos)} / ${formatVideoTime(durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SleekVideoScrubBar(
    fraction: Float,
    enabled: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnStart by rememberUpdatedState(onScrubStart)
    val latestOnMove by rememberUpdatedState(onScrubMove)
    val latestOnEnd by rememberUpdatedState(onScrubEnd)
    var dragFraction by remember { mutableFloatStateOf(fraction) }

    Box(
        modifier = modifier
            .height(32.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    latestOnEnd(f)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestOnStart(dragFraction)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestOnMove(dragFraction)
                    },
                    onDragEnd = {
                        latestOnEnd(dragFraction)
                    },
                    onDragCancel = {
                        latestOnEnd(dragFraction)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
        ) {
            val trackHeight = 3.5.dp.toPx()
            val centerY = size.height / 2f
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            val clamped = fraction.coerceIn(0f, 1f)
            val thumbRadius = 6.dp.toPx()
            val activeWidth = (size.width * clamped).coerceIn(0f, size.width)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = Size(size.width, trackHeight),
                cornerRadius = corner,
            )
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(activeWidth, trackHeight),
                    cornerRadius = corner,
                )
            }
            if (enabled) {
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius,
                    center = Offset(activeWidth.coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius)), centerY),
                )
            }
        }
    }
}

private fun TextureView.applyFitAspectTransform(videoAspect: Float) {
    if (width <= 0 || height <= 0 || videoAspect <= 0f) return
    val viewWidth = width.toFloat()
    val viewHeight = height.toFloat()
    val viewAspect = viewWidth / viewHeight
    val scaleX: Float
    val scaleY: Float
    if (videoAspect > viewAspect) {
        scaleX = 1f
        scaleY = viewAspect / videoAspect
    } else {
        scaleX = videoAspect / viewAspect
        scaleY = 1f
    }
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    setTransform(matrix)
}

private fun formatVideoTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
