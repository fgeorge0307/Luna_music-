package com.varun.obsidian.features.player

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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.varun.obsidian.core.network.NetworkModule
import com.varun.obsidian.core.sources.StreamHealthProber
import com.varun.obsidian.core.sources.YouTubeInnertubeResolver
import com.varun.obsidian.core.video.ResolvedVideoBundle
import com.varun.obsidian.core.video.ResolvedVideoTrack
import com.varun.obsidian.core.video.VideoQualityOption
import com.varun.obsidian.features.artist.releaseVideoPlayerSafely
import com.varun.obsidian.features.artist.restoreAndClearVideoTextureView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

enum class PlayerMediaMode {
    SONG,
    VIDEO,
}

data class AudioHandoffDecision(
    val seekPositionMs: Long?,
    val shouldResume: Boolean,
)

internal object InlineVideoPolicy {
    private const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L

    fun shouldRestartOnPrevious(currentPositionMs: Long): Boolean =
        currentPositionMs > PREVIOUS_RESTART_THRESHOLD_MS

    fun shouldLoopOnEnded(repeatMode: Int): Boolean =
        repeatMode == Player.REPEAT_MODE_ONE

    fun computeAudioHandoff(
        resumeAudioRequested: Boolean,
        videoWantsPlayback: Boolean,
        isResolvingVideo: Boolean,
        isSameYouTubeTrack: Boolean,
        hasResolvedTrack: Boolean,
        videoPositionMs: Long,
        pendingStartMs: Long,
    ): AudioHandoffDecision {
        val shouldResume = resumeAudioRequested && (videoWantsPlayback || isResolvingVideo)
        val seekPos = if (isSameYouTubeTrack) {
            (if (hasResolvedTrack) videoPositionMs else pendingStartMs).coerceAtLeast(0L)
        } else {
            // Switched to a non-YouTube track (e.g., local/radio): resume it without applying the old video's timestamp.
            null
        }
        return AudioHandoffDecision(seekPositionMs = seekPos, shouldResume = shouldResume)
    }
}

/**
 * Single consolidated state holder for inline Song/Video mode inside PlayerScreen.
 * Prevents stale captures inside movableContentOf and keeps PlayerScreen state cohesive.
 */
@Stable
internal class InlineVideoSessionState {
    var mode by mutableStateOf(PlayerMediaMode.SONG)
    var bundle by mutableStateOf<ResolvedVideoBundle?>(null)
    var track by mutableStateOf<ResolvedVideoTrack?>(null)
    var quality by mutableStateOf(VideoQualityOption.AUTO)
    var availableQualities by mutableStateOf(listOf(VideoQualityOption.AUTO))
    var isResolving by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var isFullscreen by mutableStateOf(false)
    var retryNonce by mutableIntStateOf(0)
    var autoRetried by mutableStateOf(false)
    var pendingStartMs by mutableLongStateOf(0L)
    var pendingAutoPlay by mutableStateOf(true)
    var loadedVideoId by mutableStateOf<String?>(null)
    var currentVideoId by mutableStateOf<String?>(null)
    var currentTitle by mutableStateOf("")
    var currentThumbnailUrl by mutableStateOf<String?>(null)

    fun resetToSong() {
        isFullscreen = false
        mode = PlayerMediaMode.SONG
        isResolving = false
        errorMessage = null
        track = null
        bundle = null
        loadedVideoId = null
        autoRetried = false
        pendingStartMs = 0L
        pendingAutoPlay = true
    }
}

/**
 * Isolated ExoPlayer owner for inline Song/Video switching inside PlayerScreen.
 * Created lazily only when Video mode is entered and released immediately on exit to Song mode
 * so default audio playback, CrossfadeEngine, and ObsidianPlaybackService stay completely untouched.
 */
@OptIn(UnstableApi::class)
@Stable
internal class InlineVideoPlaybackController(
    private val context: Context,
) {
    private var exoPlayer: ExoPlayer? = null
    private var attachedTextureView: TextureView? = null
    private val exoDelegateRef = AtomicReference<TextureView.SurfaceTextureListener?>(null)
    private var lastTransformWidth = -1
    private var lastTransformHeight = -1
    private var lastTransformAspect = -1f

    private val _positionFlow = MutableStateFlow(0L)
    val positionFlow: StateFlow<Long> = _positionFlow.asStateFlow()

    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var playWhenReady by mutableStateOf(false)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var videoAspectRatio by mutableFloatStateOf(16f / 9f)
        private set

    val wantsPlayback: Boolean
        get() = isPlaying || (isBuffering && playWhenReady)

    var onPlaybackError: ((String?) -> Unit)? = null
    var onTrackEnded: (() -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            this@InlineVideoPlaybackController.playWhenReady = playWhenReady
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            isBuffering = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_READY) {
                val dur = exoPlayer?.duration ?: 0L
                if (dur > 0L) durationMs = dur
            } else if (playbackState == Player.STATE_ENDED) {
                isPlaying = false
                onTrackEnded?.invoke()
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                videoAspectRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                    videoSize.height.toFloat()
                attachedTextureView?.let(::applyFitTransformIfNeeded)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            isBuffering = false
            isPlaying = false
            onPlaybackError?.invoke(error.localizedMessage ?: "Video playback error")
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        exoPlayer?.let { return it }
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_500, 30_000, 1_000, 2_000)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        return ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                player.addListener(playerListener)
                exoPlayer = player
                attachedTextureView?.let { attachToPlayer(player, it) }
            }
    }

    fun prepare(track: ResolvedVideoTrack, startPositionMs: Long, autoPlay: Boolean) {
        val player = ensurePlayer()
        val safeStart = startPositionMs.coerceAtLeast(0L)
        isBuffering = true
        playWhenReady = autoPlay
        _positionFlow.value = safeStart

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

        player.setMediaSource(mediaSource, safeStart)
        player.prepare()
        player.playWhenReady = autoPlay
    }

    fun stopAndReset(seedPositionMs: Long = 0L) {
        exoPlayer?.let { player ->
            player.stop()
            player.clearMediaItems()
        }
        isPlaying = false
        isBuffering = false
        playWhenReady = false
        durationMs = 0L
        _positionFlow.value = seedPositionMs.coerceAtLeast(0L)
    }

    fun playFromStart() {
        val player = exoPlayer ?: return
        _positionFlow.value = 0L
        player.seekTo(0L)
        player.playWhenReady = true
        player.play()
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying || (isBuffering && player.playWhenReady)) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
                _positionFlow.value = 0L
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L).let { pos ->
            if (durationMs > 0L) pos.coerceAtMost(durationMs) else pos
        }
        _positionFlow.value = clamped
        exoPlayer?.seekTo(clamped)
    }

    fun currentPositionMs(): Long {
        val player = exoPlayer ?: return _positionFlow.value
        val pos = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(_positionFlow.value)
        _positionFlow.value = pos
        return pos
    }

    fun pollPosition() {
        val player = exoPlayer ?: return
        val pos = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(_positionFlow.value)
        val dur = runCatching { player.duration.coerceAtLeast(0L) }.getOrDefault(0L)
        _positionFlow.value = pos
        if (dur > 0L) durationMs = dur
    }

    fun attachTextureView(view: TextureView) {
        if (attachedTextureView === view && exoPlayer != null) {
            applyFitTransformIfNeeded(view)
            return
        }
        attachedTextureView?.let { old ->
            exoPlayer?.let { player ->
                restoreAndClearVideoTextureView(player, old, exoDelegateRef.getAndSet(null))
            }
        }
        attachedTextureView = view
        lastTransformWidth = -1
        lastTransformHeight = -1
        exoPlayer?.let { attachToPlayer(it, view) }
    }

    fun detachTextureView(view: TextureView) {
        exoPlayer?.let { player ->
            restoreAndClearVideoTextureView(player, view, exoDelegateRef.getAndSet(null))
        }
        if (attachedTextureView === view) {
            attachedTextureView = null
            lastTransformWidth = -1
            lastTransformHeight = -1
        }
    }

    private fun attachToPlayer(player: ExoPlayer, view: TextureView) {
        player.setVideoTextureView(view)
        val delegate = view.surfaceTextureListener
        exoDelegateRef.set(delegate)
        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                delegate?.onSurfaceTextureAvailable(surface, width, height)
                applyFitTransformIfNeeded(view)
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                delegate?.onSurfaceTextureSizeChanged(surface, width, height)
                applyFitTransformIfNeeded(view)
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                return delegate?.onSurfaceTextureDestroyed(surface) ?: true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                delegate?.onSurfaceTextureUpdated(surface)
            }
        }
        applyFitTransformIfNeeded(view)
    }

    private fun applyFitTransformIfNeeded(view: TextureView) {
        val w = view.width
        val h = view.height
        val aspect = videoAspectRatio
        if (w <= 0 || h <= 0 || aspect <= 0f) return
        if (w == lastTransformWidth && h == lastTransformHeight && aspect == lastTransformAspect) return
        lastTransformWidth = w
        lastTransformHeight = h
        lastTransformAspect = aspect
        view.applyInlineVideoFitTransform(aspect)
    }

    fun release() {
        val player = exoPlayer
        exoPlayer = null
        if (player != null) {
            player.removeListener(playerListener)
            releaseVideoPlayerSafely(player, attachedTextureView, exoDelegateRef.getAndSet(null))
        }
        attachedTextureView = null
        lastTransformWidth = -1
        lastTransformHeight = -1
        lastTransformAspect = -1f
        isPlaying = false
        isBuffering = false
        playWhenReady = false
        durationMs = 0L
        videoAspectRatio = 16f / 9f
        _positionFlow.value = 0L
    }
}

/**
 * YouTube Music-style Song / Video pill switch anchored in the center of the PlayerScreen top bar.
 */
@Composable
internal fun SongVideoTogglePill(
    mode: PlayerMediaMode,
    isLoadingVideo: Boolean,
    isInteractiveProvider: () -> Boolean,
    onSelectMode: (PlayerMediaMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.36f))
                .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeSegment(
                label = "Song",
                selected = mode == PlayerMediaMode.SONG,
                isLoading = false,
                onClick = { if (isInteractiveProvider()) onSelectMode(PlayerMediaMode.SONG) },
            )
            ModeSegment(
                label = "Video",
                selected = mode == PlayerMediaMode.VIDEO,
                isLoading = isLoadingVideo && mode == PlayerMediaMode.VIDEO,
                onClick = { if (isInteractiveProvider()) onSelectMode(PlayerMediaMode.VIDEO) },
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "mode_segment_bg",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
        animationSpec = tween(durationMillis = 180),
        label = "mode_segment_text",
    )

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(CircleShape)
            .background(bgColor)
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.3.sp,
            ),
            color = textColor,
        )
        if (isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 1.5.dp,
                modifier = Modifier.size(10.dp),
            )
        }
    }
}

/**
 * Inline video surface rendered inside the PlayerScreen artwork slot (or fullscreen overlay).
 * Reads state from [session] so moving between inline <-> fullscreen via movableContentOf never captures stale closures.
 */
@Composable
internal fun InlinePlayerVideoSurface(
    controller: InlineVideoPlaybackController,
    session: InlineVideoSessionState,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onToggleFullscreen: () -> Unit,
    onRetry: () -> Unit,
    onSwitchToSong: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findPlayerActivity() }
    val rootView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val track = session.track
    val title = session.currentTitle
    val thumbnailUrl = session.currentThumbnailUrl
    val isResolving = session.isResolving
    val errorMessage = session.errorMessage
    val selectedQuality = session.quality
    val availableQualities = session.availableQualities
    val isFullscreen = session.isFullscreen

    var showOverlayControls by remember { mutableStateOf(true) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val isPlaying = controller.isPlaying
    val isBuffering = controller.isBuffering

    // Keep screen awake while inline video is playing.
    DisposableEffect(isPlaying, activity) {
        if (isPlaying) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Orientation + immersive system bars in fullscreen mode, restored cleanly on exit.
    DisposableEffect(isFullscreen, activity, lifecycleOwner) {
        val window = activity?.window
        val decorView = window?.decorView
        val insetsController = if (window != null) WindowCompat.getInsetsController(window, decorView ?: rootView) else null

        fun hideBars() {
            insetsController?.apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }

        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus && session.isFullscreen) hideBars()
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && session.isFullscreen) hideBars()
        }

        if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            hideBars()
            runCatching { decorView?.viewTreeObserver?.addOnWindowFocusChangeListener(focusListener) }
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        }
        onDispose {
            if (isFullscreen) {
                runCatching {
                    val observer = decorView?.viewTreeObserver
                    if (observer?.isAlive == true) observer.removeOnWindowFocusChangeListener(focusListener)
                }
                lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                insetsController?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(enabled = isFullscreen) {
        onToggleFullscreen()
    }

    // Auto-hide controls after 3s of active playback; pauses while scrubbing or menu is open.
    LaunchedEffect(showOverlayControls, isPlaying, showQualityMenu, isScrubbing, interactionTick) {
        if (showOverlayControls && isPlaying && !showQualityMenu && !isScrubbing) {
            delay(3000L)
            showOverlayControls = false
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (track != null) {
            // Size TextureView to the exact fitted video aspect ratio so HWUI never smears edge pixels into letterbox bars.
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                val aspect = controller.videoAspectRatio.coerceIn(0.4f, 3.0f)
                val containerAspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else aspect
                val videoModifier = if (aspect >= containerAspect) {
                    Modifier
                        .fillMaxWidth()
                        .height((maxWidth.value / aspect).dp)
                } else {
                    Modifier
                        .height(maxHeight)
                        .defaultMinSize(minWidth = (maxHeight.value * aspect).dp)
                        .fillMaxWidth(((maxHeight.value * aspect) / maxWidth.value.coerceAtLeast(1f)).coerceIn(0.1f, 1f))
                }
                AndroidView(
                    factory = { viewContext ->
                        FrameLayout(viewContext).apply {
                            isClickable = false
                            isFocusable = false
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            val tv = TextureView(viewContext).apply {
                                isClickable = false
                                isFocusable = false
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            }
                            controller.attachTextureView(tv)
                            addView(tv)
                        }
                    },
                    update = { frame ->
                        (frame.getChildAt(0) as? TextureView)?.let { tv ->
                            controller.attachTextureView(tv)
                        }
                    },
                    onRelease = { frame ->
                        (frame.getChildAt(0) as? TextureView)?.let { tv ->
                            controller.detachTextureView(tv)
                        }
                    },
                    modifier = videoModifier,
                )
            }
        } else if (!thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Dedicated tap receiver above AndroidView so tapping the video frame reliably toggles controls.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures {
                        showOverlayControls = !showOverlayControls
                        interactionTick++
                    }
                },
        )

        if (isResolving || (isBuffering && errorMessage == null)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            }
        }

        if (errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(16.dp),
            ) {
                if (isFullscreen) {
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = "Exit fullscreen",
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
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(role = Role.Button, onClick = onRetry)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.Black,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .clickable(role = Role.Button, onClick = onSwitchToSong)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Back to Song",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Overlay controls (compact quality + fullscreen in inline card; full transport bar in fullscreen)
        AnimatedVisibility(
            visible = showOverlayControls && errorMessage == null,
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
                                Color.Black.copy(alpha = if (isFullscreen) 0.55f else 0.42f),
                                Color.Transparent,
                                Color.Black.copy(alpha = if (isFullscreen) 0.72f else 0.48f),
                            )
                        )
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (isFullscreen) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.52f))
                                    .clickable(role = Role.Button) {
                                        interactionTick++
                                        showQualityMenu = true
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HighQuality,
                                    contentDescription = "Video quality",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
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
                                            interactionTick++
                                            onSelectQuality(option)
                                        },
                                    )
                                }
                            }
                        }

                        if (isFullscreen) {
                            IconButton(onClick = onSwitchToSong) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "Switch to Song",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }

                if (isFullscreen) {
                    // Center transport controls in fullscreen
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        IconButton(
                            onClick = {
                                interactionTick++
                                controller.seekTo(controller.currentPositionMs() - 10_000L)
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Rewind 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                                .clickable(role = Role.Button) {
                                    interactionTick++
                                    controller.togglePlayPause()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                interactionTick++
                                controller.seekTo(controller.currentPositionMs() + 10_000L)
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Forward 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }

                    // Scoped position collection so inline portrait mode never recomposes at 4 Hz.
                    FullscreenBottomScrubSection(
                        controller = controller,
                        isScrubbing = isScrubbing,
                        onScrubbingChanged = { scrubbing ->
                            isScrubbing = scrubbing
                            interactionTick++
                        },
                        onExitFullscreen = onToggleFullscreen,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                } else {
                    // Compact fullscreen button in bottom-right of inline artwork frame (transport is handled by PlayerScreen below!)
                    IconButton(
                        onClick = {
                            interactionTick++
                            onToggleFullscreen()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Fullscreen video",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenBottomScrubSection(
    controller: InlineVideoPlaybackController,
    isScrubbing: Boolean,
    onScrubbingChanged: (Boolean) -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val positionMs by controller.positionFlow.collectAsStateWithLifecycle()
    val durationMs = controller.durationMs
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    Column(modifier = modifier) {
        val displayedFraction = if (isScrubbing) {
            scrubFraction
        } else if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        InlineFullscreenScrubBar(
            fraction = displayedFraction,
            enabled = durationMs > 0L,
            onScrubStart = { f ->
                scrubFraction = f
                onScrubbingChanged(true)
            },
            onScrubMove = { f -> scrubFraction = f },
            onScrubEnd = { f ->
                controller.seekTo((f * durationMs).toLong())
                onScrubbingChanged(false)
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
                text = "${formatInlineVideoTime(displayPos)} / ${formatInlineVideoTime(durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.9f),
            )
            IconButton(
                onClick = onExitFullscreen,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FullscreenExit,
                    contentDescription = "Exit fullscreen",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun InlineFullscreenScrubBar(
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
                    onDragEnd = { latestOnEnd(dragFraction) },
                    onDragCancel = { latestOnEnd(dragFraction) },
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
                    center = Offset(
                        activeWidth.coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius)),
                        centerY,
                    ),
                )
            }
        }
    }
}

private fun TextureView.applyInlineVideoFitTransform(videoAspect: Float) {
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

private fun formatInlineVideoTime(ms: Long): String {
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

private tailrec fun Context.findPlayerActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPlayerActivity()
    else -> null
}
