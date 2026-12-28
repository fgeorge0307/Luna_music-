package com.varun.obsidian.core.video

import com.varun.obsidian.core.sources.StreamHealthProber
import com.varun.obsidian.core.sources.YouTubeInnertubeResolver
import com.varun.obsidian.features.video.VideoViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoStreamResolverTest {

    private fun samplePlayerJson(
        includeAudio: Boolean = true,
        includeMuxed: Boolean = true,
        includeHls: Boolean = true,
    ): String {
        val adaptiveEntries = buildList {
            if (includeAudio) {
                add(
                    """
                    {
                      "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                      "bitrate": 130000,
                      "averageBitrate": 128000,
                      "contentLength": "3840000",
                      "audioSampleRate": "44100",
                      "audioChannels": 2,
                      "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=140&c=IOS"
                    }
                    """.trimIndent()
                )
            }
            add(
                """
                {
                  "mimeType": "video/webm; codecs=\"vp9\"",
                  "width": 1920,
                  "height": 1080,
                  "fps": 30,
                  "bitrate": 2400000,
                  "qualityLabel": "1080p",
                  "contentLength": "42000000",
                  "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=248&c=IOS"
                }
                """.trimIndent()
            )
            add(
                """
                {
                  "mimeType": "video/mp4; codecs=\"avc1.640028\"",
                  "width": 1920,
                  "height": 1080,
                  "fps": 30,
                  "bitrate": 2200000,
                  "qualityLabel": "1080p",
                  "contentLength": "40000000",
                  "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=137&c=IOS"
                }
                """.trimIndent()
            )
            add(
                """
                {
                  "mimeType": "video/mp4; codecs=\"avc1.4d401f\"",
                  "width": 1280,
                  "height": 720,
                  "fps": 30,
                  "bitrate": 1200000,
                  "qualityLabel": "720p",
                  "contentLength": "21000000",
                  "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=136&c=IOS"
                }
                """.trimIndent()
            )
            add(
                """
                {
                  "mimeType": "video/mp4; codecs=\"avc1.4d401e\"",
                  "width": 854,
                  "height": 480,
                  "fps": 30,
                  "bitrate": 650000,
                  "qualityLabel": "480p",
                  "contentLength": "11000000",
                  "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=135&c=IOS"
                }
                """.trimIndent()
            )
        }.joinToString(",")

        val formatsJson = if (includeMuxed) {
            """
            [
              {
                "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                "width": 640,
                "height": 360,
                "fps": 30,
                "bitrate": 450000,
                "qualityLabel": "360p",
                "contentLength": "8000000",
                "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=18&c=IOS"
              }
            ]
            """.trimIndent()
        } else {
            "[]"
        }

        val hlsField = if (includeHls) {
            """ ,"hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/master.m3u8" """
        } else {
            ""
        }

        return """
        {
          "playabilityStatus": { "status": "OK" },
          "videoDetails": {
            "title": "Test Music Video",
            "author": "Test Artist",
            "lengthSeconds": "210"
          },
          "streamingData": {
            "adaptiveFormats": [$adaptiveEntries],
            "formats": $formatsJson
            $hlsField
          }
        }
        """.trimIndent()
    }

    @Test
    fun parsePlayerResponse_defaultAudioOnly_leavesVideoCandidatesEmpty() {
        val result = YouTubeInnertubeResolver.parsePlayerResponse(
            jsonBody = samplePlayerJson(),
            includeVideo = false,
        )
        assertNotNull(result)
        assertTrue(result!!.candidates.isNotEmpty())
        assertTrue(result.videoCandidates.isEmpty())
    }

    @Test
    fun parsePlayerResponse_withIncludeVideo_extractsAdaptiveMuxedAndHlsAndPrefersAvc1() {
        val result = YouTubeInnertubeResolver.parsePlayerResponse(
            jsonBody = samplePlayerJson(),
            includeVideo = true,
        )
        assertNotNull(result)
        val bundle = VideoStreamResolver.bundleFromInnertube("dQw4w9WgXcQ", result!!)

        val track1080 = VideoStreamResolver.selectTrack(bundle, VideoQualityOption.P1080)
        assertNotNull(track1080)
        assertEquals(1080, track1080!!.height)
        assertEquals("avc1", track1080.codec)
        assertTrue(track1080.videoUrl.contains("itag=137"))
        assertTrue(track1080.audioUrl!!.contains("itag=140"))

        val trackAuto = VideoStreamResolver.selectTrack(bundle, VideoQualityOption.AUTO)
        assertNotNull(trackAuto)
        assertEquals(720, trackAuto!!.height)
        assertTrue(trackAuto.videoUrl.contains("itag=136"))

        val track360 = VideoStreamResolver.selectTrack(bundle, VideoQualityOption.P360)
        assertNotNull(track360)
        assertEquals(360, track360!!.height)
        assertNull(track360.audioUrl) // Muxed stream carries its own audio

        val qualities = VideoStreamResolver.availableQualities(bundle)
        assertEquals(
            listOf(
                VideoQualityOption.AUTO,
                VideoQualityOption.P1080,
                VideoQualityOption.P720,
                VideoQualityOption.P480,
                VideoQualityOption.P360,
            ),
            qualities,
        )
    }

    @Test
    fun bundleFromInnertube_withoutAdaptiveAudio_fallsBackToMuxedAndHls() {
        val result = YouTubeInnertubeResolver.parsePlayerResponse(
            jsonBody = samplePlayerJson(includeAudio = false, includeMuxed = true, includeHls = true),
            includeVideo = true,
        )
        assertNotNull(result)
        val bundle = VideoStreamResolver.bundleFromInnertube("dQw4w9WgXcQ", result!!)

        val chosen = VideoStreamResolver.selectTrack(bundle, VideoQualityOption.P1080)
        assertNotNull(chosen)
        assertEquals(360, chosen!!.height)
        assertNull(chosen.audioUrl)
        assertTrue(chosen.videoUrl.contains("itag=18"))
    }

    @Test
    fun selectTrack_hlsOnlyBundle_returnsHlsTrack() {
        val result = YouTubeInnertubeResolver.parsePlayerResponse(
            jsonBody = samplePlayerJson(includeAudio = false, includeMuxed = false, includeHls = true),
            includeVideo = true,
        )
        assertNotNull(result)
        val bundle = VideoStreamResolver.bundleFromInnertube("dQw4w9WgXcQ", result!!)

        val chosen = VideoStreamResolver.selectTrack(bundle, VideoQualityOption.AUTO)
        assertNotNull(chosen)
        assertTrue(chosen!!.isHls)
        assertEquals("Auto (HLS)", chosen.displayQuality)
    }

    @Test
    fun selectTrack_ultrawide800pMatches720BucketAndFallsBackToLowestWhenAllExceedCap() {
        val bundle = ResolvedVideoBundle(
            videoId = "dQw4w9WgXcQ",
            title = "Ultrawide",
            artist = "Artist",
            durationSec = 200,
            tracks = listOf(
                ResolvedVideoTrack(videoUrl = "https://ex/800", audioUrl = "https://ex/a", width = 1920, height = 800),
                ResolvedVideoTrack(videoUrl = "https://ex/480", audioUrl = "https://ex/a", width = 854, height = 480),
            ),
        )
        assertEquals(800, VideoStreamResolver.selectTrack(bundle, VideoQualityOption.P720)!!.height)
        assertEquals(480, VideoStreamResolver.selectTrack(bundle, VideoQualityOption.P360)!!.height)
        assertEquals(
            listOf(VideoQualityOption.AUTO, VideoQualityOption.P720, VideoQualityOption.P480),
            VideoStreamResolver.availableQualities(bundle),
        )
    }

    @Test
    fun verifyVideoCandidatesWithProbe_dropsUnprobedAdaptiveWhenAdaptive403FallsBackToMuxed() {
        val parsed = YouTubeInnertubeResolver.parsePlayerResponse(
            jsonBody = samplePlayerJson(includeAudio = true, includeMuxed = true, includeHls = false),
            includeVideo = true,
        )!!
        val verified = YouTubeInnertubeResolver.verifyVideoCandidatesWithProbe(
            videoId = "dQw4w9WgXcQ",
            clientName = "TEST",
            result = parsed,
            probeFn = { url, _, _, allowVideo ->
                when {
                    !allowVideo -> StreamHealthProber.Verdict.OK
                    url.contains("itag=18") -> StreamHealthProber.Verdict.OK
                    else -> StreamHealthProber.Verdict.REFUSED
                }
            },
        )
        assertNotNull(verified)
        assertTrue(verified!!.videoCandidates.all { !it.isVideoOnly })
        assertTrue(verified.videoCandidates.any { it.url.contains("itag=18") })
    }

    @Test
    fun verifyVideoCandidatesWithProbe_rejectsVideoOnlyClientWhenAudioUnavailable() {
        val parsed = YouTubeInnertubeResolver.parsePlayerResponse(
            jsonBody = samplePlayerJson(includeAudio = false, includeMuxed = false, includeHls = false),
            includeVideo = true,
        )!!
        val verified = YouTubeInnertubeResolver.verifyVideoCandidatesWithProbe(
            videoId = "dQw4w9WgXcQ",
            clientName = "TEST",
            result = parsed,
            probeFn = { _, _, _, _ -> StreamHealthProber.Verdict.OK },
        )
        assertNull(verified)
    }

    @Test
    fun clampStartPosition_resetsToZeroWhenAtOrPastVideoDuration() {
        assertEquals(45_000L, VideoViewModel.clampStartPosition(45_000L, 180))
        assertEquals(0L, VideoViewModel.clampStartPosition(179_000L, 180))
        assertEquals(0L, VideoViewModel.clampStartPosition(240_000L, 180))
        assertFalse(VideoViewModel.clampStartPosition(10_000L, null) == 0L)
    }
}
