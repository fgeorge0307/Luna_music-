package com.varun.obsidian.features.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.varun.obsidian.core.data.repository.AudioStreamRepository
import com.varun.obsidian.core.music.MusicService
import com.varun.obsidian.core.music.SearchFilter
import com.varun.obsidian.core.music.SearchResult
import com.varun.obsidian.core.playback.PlaybackController
import com.varun.obsidian.core.video.ResolvedVideoBundle
import com.varun.obsidian.core.video.ResolvedVideoTrack
import com.varun.obsidian.core.video.VideoQualityOption
import com.varun.obsidian.core.video.VideoStreamResolver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class VideoCategory(val label: String, val query: String) {
    TRENDING("Trending", "official music video"),
    LIVE("Live", "live performance music video"),
    POP("Pop", "pop official music video"),
    HIP_HOP("Hip-Hop", "hip hop official music video"),
    RNB("R&B", "r&b official music video"),
    ELECTRONIC("Electronic", "electronic official music video"),
}

data class ActiveVideoItem(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
)

data class NowPlayingVideoCandidate(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
)

data class VideoUiState(
    val selectedCategory: VideoCategory = VideoCategory.TRENDING,
    val searchQuery: String = "",
    val videos: List<SearchResult> = emptyList(),
    val isLoadingFeed: Boolean = true,
    val feedError: String? = null,
    val activeVideo: ActiveVideoItem? = null,
    val resolvedBundle: ResolvedVideoBundle? = null,
    val activeTrack: ResolvedVideoTrack? = null,
    val selectedQuality: VideoQualityOption = VideoQualityOption.AUTO,
    val availableQualities: List<VideoQualityOption> = listOf(VideoQualityOption.AUTO),
    val isResolvingVideo: Boolean = false,
    val videoError: String? = null,
    val seekStartPositionMs: Long = 0L,
    val shouldAutoPlay: Boolean = true,
    val playbackReloadNonce: Long = 0L,
    val isFullscreen: Boolean = false,
)

@HiltViewModel
class VideoViewModel @Inject constructor(
    private val musicService: MusicService,
    private val playbackController: PlaybackController,
    private val videoStreamResolver: VideoStreamResolver,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VideoUiState())
    val uiState: StateFlow<VideoUiState> = _uiState.asStateFlow()

    val nowPlayingCandidate: StateFlow<NowPlayingVideoCandidate?> = playbackController.playbackState
        .map { state ->
            val mediaId = state.nowPlaying.mediaId
            if (!mediaId.isNullOrBlank() && AudioStreamRepository.isValidYouTubeVideoId(mediaId)) {
                NowPlayingVideoCandidate(
                    videoId = mediaId,
                    title = state.nowPlaying.title.orEmpty().ifBlank { "Now Playing" },
                    artist = state.nowPlaying.artist.orEmpty(),
                    artworkUri = state.nowPlaying.artworkUri,
                )
            } else {
                null
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var feedJob: Job? = null
    private var resolveJob: Job? = null
    private var hasAutoRetriedActiveVideo = false
    @Volatile
    private var trackedPositionMs: Long = 0L

    init {
        loadCategory(VideoCategory.TRENDING)
    }

    fun selectCategory(category: VideoCategory) {
        _uiState.update { it.copy(selectedCategory = category, searchQuery = "") }
        loadCategory(category)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        feedJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            loadCategory(_uiState.value.selectedCategory)
            return
        }
        feedJob = viewModelScope.launch {
            delay(320L)
            fetchVideoFeed(trimmed)
        }
    }

    fun submitSearch() {
        val trimmed = _uiState.value.searchQuery.trim()
        if (trimmed.isEmpty()) {
            loadCategory(_uiState.value.selectedCategory)
        } else {
            feedJob?.cancel()
            feedJob = viewModelScope.launch { fetchVideoFeed(trimmed) }
        }
    }

    fun clearSearch() {
        _uiState.update { it.copy(searchQuery = "") }
        loadCategory(_uiState.value.selectedCategory)
    }

    fun refreshFeed() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isNotEmpty()) {
            feedJob?.cancel()
            feedJob = viewModelScope.launch { fetchVideoFeed(q) }
        } else {
            loadCategory(_uiState.value.selectedCategory)
        }
    }

    private fun loadCategory(category: VideoCategory) {
        feedJob?.cancel()
        feedJob = viewModelScope.launch { fetchVideoFeed(category.query) }
    }

    private suspend fun fetchVideoFeed(query: String) {
        _uiState.update { it.copy(isLoadingFeed = true, feedError = null) }
        try {
            val response = musicService.searchYouTubeMusic(
                query = query,
                continuationToken = null,
                filterParams = SearchFilter.VIDEOS.params,
            )
            val playableVideos = response.results
                .filter { AudioStreamRepository.isValidYouTubeVideoId(it.videoId) }
                .distinctBy { it.videoId }
            _uiState.update {
                it.copy(
                    videos = playableVideos,
                    isLoadingFeed = false,
                    feedError = if (playableVideos.isEmpty()) "No videos found for \"$query\"." else null,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            _uiState.update {
                it.copy(
                    isLoadingFeed = false,
                    feedError = error.message?.takeIf { msg -> msg.isNotBlank() }
                        ?: "Unable to load videos. Check your connection and try again.",
                )
            }
        }
    }

    fun openVideo(
        videoId: String,
        title: String,
        artist: String,
        thumbnailUrl: String = "",
        startPositionMs: Long = 0L,
        forceRefresh: Boolean = false,
    ) {
        val cleanId = videoId.trim()
        if (!AudioStreamRepository.isValidYouTubeVideoId(cleanId)) return

        // Audio remains default elsewhere; pause the audio service cleanly while video owns playback.
        playbackController.pause()

        if (!forceRefresh) {
            hasAutoRetriedActiveVideo = false
        }

        val initialPos = startPositionMs.coerceAtLeast(0L)
        trackedPositionMs = initialPos

        val item = ActiveVideoItem(
            videoId = cleanId,
            title = title.ifBlank { "Video" },
            artist = artist,
            thumbnailUrl = thumbnailUrl,
        )
        _uiState.update {
            it.copy(
                activeVideo = item,
                resolvedBundle = if (forceRefresh) null else it.resolvedBundle?.takeIf { b -> b.videoId == cleanId },
                activeTrack = null,
                isResolvingVideo = true,
                videoError = null,
                seekStartPositionMs = initialPos,
                shouldAutoPlay = true,
            )
        }

        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            val bundle = videoStreamResolver.resolve(cleanId, forceRefresh = forceRefresh)
            if (bundle == null || bundle.tracks.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingVideo = false,
                        activeTrack = null,
                        videoError = bundle?.blockedReason
                            ?: "Could not load video stream. You can retry or continue in audio mode.",
                    )
                }
                return@launch
            }

            // If audio handoff position exceeds or sits at the video's end, start cleanly from 0:00.
            val clampedStart = clampStartPosition(initialPos, bundle.durationSec)
            trackedPositionMs = clampedStart

            val selectedQuality = _uiState.value.selectedQuality
            val track = VideoStreamResolver.selectTrack(bundle, selectedQuality)
            val qualities = VideoStreamResolver.availableQualities(bundle)
            val updatedItem = item.copy(
                title = item.title.takeIf { it != "Video" } ?: bundle.title.ifBlank { "Video" },
                artist = item.artist.ifBlank { bundle.artist },
            )
            _uiState.update {
                it.copy(
                    activeVideo = updatedItem,
                    resolvedBundle = bundle,
                    activeTrack = track,
                    availableQualities = qualities,
                    isResolvingVideo = false,
                    seekStartPositionMs = clampedStart,
                    shouldAutoPlay = true,
                    videoError = if (track == null) "No playable video format available." else null,
                    playbackReloadNonce = it.playbackReloadNonce + 1L,
                )
            }
        }
    }

    fun watchCurrentTrack() {
        val candidate = nowPlayingCandidate.value ?: return
        val posMs = playbackController.currentPosition.value.coerceAtLeast(0L)
        openVideo(
            videoId = candidate.videoId,
            title = candidate.title,
            artist = candidate.artist,
            thumbnailUrl = candidate.artworkUri.orEmpty(),
            startPositionMs = posMs,
        )
    }

    fun updateTrackedPosition(positionMs: Long) {
        trackedPositionMs = positionMs.coerceAtLeast(0L)
    }

    fun onVideoPlayStarted() {
        // Ensure background music pauses whenever the user manually resumes video playback.
        playbackController.pause()
    }

    fun onPlayerDetached(positionMs: Long) {
        val saved = positionMs.coerceAtLeast(0L)
        trackedPositionMs = saved
        _uiState.update {
            if (it.activeVideo == null) it
            else it.copy(seekStartPositionMs = saved, shouldAutoPlay = false)
        }
    }

    fun selectQuality(option: VideoQualityOption, isCurrentlyPlaying: Boolean) {
        val state = _uiState.value
        val bundle = state.resolvedBundle ?: return
        val track = VideoStreamResolver.selectTrack(bundle, option) ?: return
        if (option == state.selectedQuality && track == state.activeTrack) return

        val resumePos = trackedPositionMs.coerceAtLeast(0L)
        if (track == state.activeTrack) {
            _uiState.update { it.copy(selectedQuality = option) }
            return
        }
        _uiState.update {
            it.copy(
                selectedQuality = option,
                activeTrack = track,
                seekStartPositionMs = resumePos,
                shouldAutoPlay = isCurrentlyPlaying,
                playbackReloadNonce = it.playbackReloadNonce + 1L,
                videoError = null,
            )
        }
    }

    fun onVideoPlaybackError(message: String?) {
        val active = _uiState.value.activeVideo ?: return
        val resumePos = trackedPositionMs.coerceAtLeast(0L)
        if (!hasAutoRetriedActiveVideo) {
            hasAutoRetriedActiveVideo = true
            videoStreamResolver.invalidate(active.videoId)
            openVideo(
                videoId = active.videoId,
                title = active.title,
                artist = active.artist,
                thumbnailUrl = active.thumbnailUrl,
                startPositionMs = resumePos,
                forceRefresh = true,
            )
            return
        }
        _uiState.update {
            it.copy(
                isResolvingVideo = false,
                videoError = message?.takeIf { m -> m.isNotBlank() }
                    ?: "Video playback failed. Tap Retry or switch to Audio.",
            )
        }
    }

    fun retryActiveVideo() {
        val active = _uiState.value.activeVideo ?: return
        val resumePos = trackedPositionMs.coerceAtLeast(0L)
        hasAutoRetriedActiveVideo = false
        videoStreamResolver.invalidate(active.videoId)
        openVideo(
            videoId = active.videoId,
            title = active.title,
            artist = active.artist,
            thumbnailUrl = active.thumbnailUrl,
            startPositionMs = resumePos,
            forceRefresh = true,
        )
    }

    fun setFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreen = fullscreen) }
    }

    fun closeVideo() {
        resolveJob?.cancel()
        trackedPositionMs = 0L
        _uiState.update {
            it.copy(
                activeVideo = null,
                activeTrack = null,
                resolvedBundle = null,
                isResolvingVideo = false,
                videoError = null,
                seekStartPositionMs = 0L,
                shouldAutoPlay = false,
                isFullscreen = false,
            )
        }
    }

    fun continueAsAudio() {
        val active = _uiState.value.activeVideo ?: return
        val targetPos = trackedPositionMs.coerceAtLeast(0L)
        closeVideo()

        val currentMediaId = playbackController.playbackState.value.nowPlaying.mediaId
        if (currentMediaId == active.videoId) {
            if (targetPos > 0L) playbackController.seekTo(targetPos)
            playbackController.resumePlayback()
            return
        }

        val item = musicService.buildMediaItem(
            SearchResult(
                videoId = active.videoId,
                title = active.title,
                uploader = active.artist,
                thumbnailUrl = active.thumbnailUrl.ifBlank {
                    "https://i.ytimg.com/vi/${active.videoId}/hqdefault.jpg"
                },
                type = "song",
            )
        )
        playbackController.playTrack(item, startPositionMs = targetPos)
    }

    fun playResultAsAudio(result: SearchResult) {
        closeVideo()
        val item = musicService.buildMediaItem(result.copy(type = "song"))
        playbackController.playTrack(item)
    }

    companion object {
        internal fun clampStartPosition(startPositionMs: Long, durationSec: Int?): Long {
            val safe = startPositionMs.coerceAtLeast(0L)
            val durMs = durationSec?.takeIf { it > 0 }?.times(1000L) ?: return safe
            return if (safe >= durMs - 2_000L) 0L else safe
        }
    }
}
