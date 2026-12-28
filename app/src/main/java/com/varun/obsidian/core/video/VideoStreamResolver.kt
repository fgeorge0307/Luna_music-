package com.varun.obsidian.core.video

import com.varun.obsidian.core.data.repository.AudioStreamRepository
import com.varun.obsidian.core.network.BasicDownloader
import com.varun.obsidian.core.sources.StreamHealthProber
import com.varun.obsidian.core.sources.YouTubeInnertubeResolver
import com.varun.obsidian.core.utils.ObsidianLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class VideoQualityOption(val label: String, val maxHeight: Int) {
    AUTO("Auto", 900),
    P1080("1080p", 1200),
    P720("720p", 900),
    P480("480p", 679),
    P360("360p", 419),
}

data class ResolvedVideoTrack(
    val videoUrl: String,
    val audioUrl: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 30,
    val qualityLabel: String = "",
    val codec: String = "avc1",
    val headers: Map<String, String> = emptyMap(),
    val isHls: Boolean = false,
) {
    val displayQuality: String
        get() = when {
            isHls && height <= 0 -> "Auto (HLS)"
            qualityLabel.isNotBlank() -> qualityLabel
            height > 0 -> "${height}p"
            else -> "Auto"
        }
}

data class ResolvedVideoBundle(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationSec: Int?,
    val tracks: List<ResolvedVideoTrack>,
    val blockedReason: String? = null,
)

@Singleton
class VideoStreamResolver @Inject constructor() {

    private data class CacheEntry(
        val bundle: ResolvedVideoBundle,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun resolve(
        videoId: String,
        forceRefresh: Boolean = false,
    ): ResolvedVideoBundle? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (!AudioStreamRepository.isValidYouTubeVideoId(cleanId)) return@withContext null

        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cache[cleanId]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.bundle }
        }

        val innertube = YouTubeInnertubeResolver.resolve(
            videoId = cleanId,
            preferMusicContainer = true,
            includeVideo = true,
        )
        if (innertube != null && innertube.videoCandidates.isNotEmpty()) {
            val bundle = bundleFromInnertube(cleanId, innertube)
            if (bundle.tracks.isNotEmpty()) {
                putCache(cleanId, bundle, now)
                return@withContext bundle
            }
        }

        if (!innertube?.blockedReason.isNullOrBlank() &&
            innertube?.blockedStatus == YouTubeInnertubeResolver.STATUS_SESSION_EXPIRED
        ) {
            return@withContext ResolvedVideoBundle(
                videoId = cleanId,
                title = innertube.title,
                artist = innertube.artist,
                durationSec = innertube.durationSec,
                tracks = emptyList(),
                blockedReason = innertube.blockedReason,
            )
        }

        val fallback = resolveViaNewPipe(cleanId)
        if (fallback != null && fallback.tracks.isNotEmpty()) {
            putCache(cleanId, fallback, now)
            return@withContext fallback
        }

        if (!innertube?.blockedReason.isNullOrBlank()) {
            return@withContext ResolvedVideoBundle(
                videoId = cleanId,
                title = innertube.title,
                artist = innertube.artist,
                durationSec = innertube.durationSec,
                tracks = emptyList(),
                blockedReason = innertube.blockedReason,
            )
        }
        null
    }

    fun invalidate(videoId: String) {
        cache.remove(videoId.trim())
    }

    private fun putCache(videoId: String, bundle: ResolvedVideoBundle, nowMs: Long) {
        if (cache.size >= MAX_CACHE_ENTRIES) {
            cache.entries.removeIf { it.value.expiresAtMs <= nowMs }
            if (cache.size >= MAX_CACHE_ENTRIES) cache.clear()
        }
        cache[videoId] = CacheEntry(bundle = bundle, expiresAtMs = nowMs + CACHE_TTL_MS)
    }

    private fun resolveViaNewPipe(videoId: String): ResolvedVideoBundle? {
        return try {
            BasicDownloader.ensureInitialized()
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()

            val bestAudio = extractor.audioStreams
                .filter { !it.content.isNullOrBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                .sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> {
                        it.codec.orEmpty().contains("mp4a", ignoreCase = true)
                    }.thenByDescending { it.averageBitrate.takeIf { avg -> avg > 0 } ?: it.bitrate }
                )
                .firstOrNull { stream ->
                    val url = stream.content ?: return@firstOrNull false
                    StreamHealthProber.probe(url, allowVideoMime = false) == StreamHealthProber.Verdict.OK
                }
            val audioUrl = bestAudio?.content

            val tracks = mutableListOf<ResolvedVideoTrack>()
            if (!audioUrl.isNullOrBlank()) {
                val videoOnly = runCatching { extractor.videoOnlyStreams }.getOrDefault(emptyList())
                    .filter { !it.content.isNullOrBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> { parseHeight(it.resolution) }
                            .thenByDescending { codecRank(it.codec.orEmpty()) }
                    )
                for (stream in videoOnly) {
                    val url = stream.content ?: continue
                    val height = parseHeight(stream.resolution)
                    tracks += ResolvedVideoTrack(
                        videoUrl = url,
                        audioUrl = audioUrl,
                        width = stream.width,
                        height = height,
                        fps = stream.fps.takeIf { it > 0 } ?: 30,
                        qualityLabel = stream.resolution.orEmpty().ifBlank { if (height > 0) "${height}p" else "" },
                        codec = stream.codec.orEmpty().substringBefore('.').lowercase(Locale.ROOT).ifBlank { "avc1" },
                        headers = YouTubeInnertubeResolver.clientHeadersForStreamUrl(url),
                        isHls = false,
                    )
                }
            }

            val muxed = runCatching { extractor.videoStreams }.getOrDefault(emptyList())
                .filter { it.isVideoOnly == false && !it.content.isNullOrBlank() }
                .sortedByDescending { parseHeight(it.resolution) }
            for (stream in muxed) {
                val url = stream.content ?: continue
                val height = parseHeight(stream.resolution)
                tracks += ResolvedVideoTrack(
                    videoUrl = url,
                    audioUrl = null,
                    width = stream.width,
                    height = height,
                    fps = stream.fps.takeIf { it > 0 } ?: 30,
                    qualityLabel = stream.resolution.orEmpty().ifBlank { if (height > 0) "${height}p" else "" },
                    codec = stream.codec.orEmpty().substringBefore('.').lowercase(Locale.ROOT).ifBlank { "avc1" },
                    headers = YouTubeInnertubeResolver.clientHeadersForStreamUrl(url),
                    isHls = false,
                )
            }

            val hlsUrl = runCatching { extractor.hlsUrl }.getOrNull()?.takeIf { it.isNotBlank() }
            if (hlsUrl != null) {
                tracks += ResolvedVideoTrack(
                    videoUrl = hlsUrl,
                    audioUrl = null,
                    qualityLabel = "Auto",
                    codec = "hls",
                    headers = YouTubeInnertubeResolver.clientHeadersForStreamUrl(hlsUrl),
                    isHls = true,
                )
            }

            if (tracks.isEmpty()) return null
            ResolvedVideoBundle(
                videoId = videoId,
                title = extractor.name.orEmpty(),
                artist = extractor.uploaderName.orEmpty(),
                durationSec = runCatching { extractor.length.toInt() }.getOrNull()?.takeIf { it > 0 },
                tracks = deduplicateByHeight(tracks),
            )
        } catch (e: Exception) {
            ObsidianLog.w(TAG, "NewPipe video fallback failed for $videoId: ${e.message}")
            null
        }
    }

    companion object {
        private const val TAG = "VideoStreamResolver"
        private const val CACHE_TTL_MS = 5L * 60L * 1000L
        private const val MAX_CACHE_ENTRIES = 24

        internal fun bundleFromInnertube(
            videoId: String,
            result: YouTubeInnertubeResolver.ExtractionResult,
        ): ResolvedVideoBundle {
            // Never pair an adaptive video-only track with a muxed video+audio fallback URL.
            val muxedVideoUrls = result.videoCandidates
                .filter { !it.isVideoOnly && !it.isHls }
                .mapTo(HashSet()) { it.url }
            val bestProgressiveAudio = result.candidates.firstOrNull { !it.isHls && it.url !in muxedVideoUrls }
            val rawTracks = mutableListOf<ResolvedVideoTrack>()

            for (video in result.videoCandidates) {
                when {
                    video.isHls -> {
                        rawTracks += ResolvedVideoTrack(
                            videoUrl = video.url,
                            audioUrl = null,
                            width = video.width,
                            height = video.height,
                            fps = video.fps,
                            qualityLabel = video.qualityLabel.ifBlank { "Auto" },
                            codec = "hls",
                            headers = video.headers,
                            isHls = true,
                        )
                    }
                    video.isVideoOnly -> {
                        // Adaptive video requires a matching progressive audio stream to merge.
                        val pairedAudio = bestProgressiveAudio ?: continue
                        rawTracks += ResolvedVideoTrack(
                            videoUrl = video.url,
                            audioUrl = pairedAudio.url,
                            width = video.width,
                            height = video.height,
                            fps = video.fps,
                            qualityLabel = video.qualityLabel,
                            codec = video.codec,
                            headers = video.headers.ifEmpty { pairedAudio.headers },
                            isHls = false,
                        )
                    }
                    else -> {
                        rawTracks += ResolvedVideoTrack(
                            videoUrl = video.url,
                            audioUrl = null,
                            width = video.width,
                            height = video.height,
                            fps = video.fps,
                            qualityLabel = video.qualityLabel,
                            codec = video.codec,
                            headers = video.headers,
                            isHls = false,
                        )
                    }
                }
            }

            return ResolvedVideoBundle(
                videoId = videoId,
                title = result.title,
                artist = result.artist,
                durationSec = result.durationSec,
                tracks = deduplicateByHeight(rawTracks),
                blockedReason = result.blockedReason,
            )
        }

        private val RESOLUTION_HEIGHT_REGEX = Regex("""(\d{3,4})p""")

        private val preferredTrackOrder = compareByDescending<ResolvedVideoTrack> { it.height }
            .thenByDescending { codecRank(it.codec) }
            .thenByDescending { it.audioUrl != null }
            .thenByDescending { it.fps }

        fun selectTrack(
            bundle: ResolvedVideoBundle,
            quality: VideoQualityOption,
        ): ResolvedVideoTrack? {
            if (bundle.tracks.isEmpty()) return null
            val sized = bundle.tracks.filter { !it.isHls && it.height > 0 }
            if (sized.isEmpty()) {
                return bundle.tracks.firstOrNull { it.isHls } ?: bundle.tracks.firstOrNull()
            }

            // Prefer the best track within the bucket cap (e.g., 720p/Auto covers 800p ultrawide).
            val atOrBelow = sized
                .filter { it.height <= quality.maxHeight }
                .sortedWith(preferredTrackOrder)
            if (atOrBelow.isNotEmpty()) return atOrBelow.first()

            // If all available resolutions exceed the requested cap, pick the lowest available.
            return sized.sortedWith(
                compareBy<ResolvedVideoTrack> { it.height }
                    .thenByDescending { codecRank(it.codec) }
            ).first()
        }

        fun availableQualities(bundle: ResolvedVideoBundle): List<VideoQualityOption> {
            val heights = bundle.tracks.filter { !it.isHls && it.height > 0 }.map { it.height }.toSet()
            return buildList {
                add(VideoQualityOption.AUTO)
                if (heights.any { it in 901..1200 }) add(VideoQualityOption.P1080)
                if (heights.any { it in 680..900 }) add(VideoQualityOption.P720)
                if (heights.any { it in 420..679 }) add(VideoQualityOption.P480)
                if (heights.any { it in 1..419 }) add(VideoQualityOption.P360)
            }
        }

        private fun deduplicateByHeight(tracks: List<ResolvedVideoTrack>): List<ResolvedVideoTrack> {
            val hlsTracks = tracks.filter { it.isHls }
            val byHeight = LinkedHashMap<Int, ResolvedVideoTrack>()
            tracks
                .filter { !it.isHls }
                .sortedWith(preferredTrackOrder)
                .forEach { track ->
                    val key = if (track.height > 0) track.height else -1
                    byHeight.putIfAbsent(key, track)
                }
            return byHeight.values.toList() + hlsTracks.take(1)
        }

        private fun codecRank(codec: String): Int = when {
            codec.startsWith("avc", ignoreCase = true) || codec.contains("h264", ignoreCase = true) -> 3
            codec.startsWith("vp9", ignoreCase = true) || codec.startsWith("vp09", ignoreCase = true) -> 2
            codec.startsWith("av01", ignoreCase = true) -> 1
            else -> 0
        }

        private fun parseHeight(resolution: String?): Int {
            if (resolution.isNullOrBlank()) return 0
            return RESOLUTION_HEIGHT_REGEX.find(resolution)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        }
    }
}
