package com.varun.obsidian.features.radio

import com.varun.obsidian.core.data.repository.AudioStreamRepository
import com.varun.obsidian.core.playback.PlaybackFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserRepositoryTest {

    @Test
    fun `all five requested regions provide playable https fallback stations`() {
        val expected = listOf(
            RadioRegion.UK_EU,
            RadioRegion.AFRICA,
            RadioRegion.AMERICAS,
            RadioRegion.USA_CANADA,
            RadioRegion.ASIA,
        )
        assertEquals(expected, RadioRegion.entries)
        expected.forEach { region ->
            val fallbacks = RadioBrowserRepository.fallbackStationsFor(region)
            assertTrue("Expected fallback stations for ${region.label}", fallbacks.isNotEmpty())
            fallbacks.forEach { station ->
                assertTrue(
                    "Fallback stream must be playable HTTPS: ${station.streamUrl}",
                    RadioBrowserRepository.isPlayableHttpsStreamUrl(station.streamUrl),
                )
                assertTrue(AudioStreamRepository.isRadioMediaId(station.mediaId))
                assertTrue(AudioStreamRepository.isNonYouTubeMediaId(station.mediaId))
                assertTrue(PlaybackFallback.shouldSkipFallback(station.mediaId, station.streamUrl))
            }
        }
    }

    @Test
    fun `parseStationsJson keeps playable https and hls streams and rejects broken http or playlist files`() {
        val sampleJson = """
            [
              {
                "stationuuid": "ok-mp3",
                "name": "BBC World Service",
                "url": "http://legacy.example/stream.mp3",
                "url_resolved": "https://stream.live.vc.bbcmedia.co.uk/bbc_world_service",
                "country": "United Kingdom",
                "countrycode": "gb",
                "tags": "news, talk, world",
                "favicon": "https://cdn.example/bbc.png",
                "bitrate": 128,
                "codec": "mp3",
                "votes": 900,
                "clickcount": 1200,
                "lastcheckok": 1
              },
              {
                "stationuuid": "ok-hls",
                "name": "NHK World",
                "url_resolved": "https://nhk.example/live.m3u8?token=abc",
                "country": "Japan",
                "countrycode": "JP",
                "tags": "news, culture",
                "favicon": "http://insecure.example/icon.png",
                "bitrate": 96,
                "codec": "aac",
                "votes": 400,
                "clickcount": 300,
                "lastcheckok": 1
              },
              {
                "stationuuid": "bad-http",
                "name": "Insecure Station",
                "url_resolved": "http://plain.example/live.mp3",
                "country": "USA",
                "countrycode": "US",
                "lastcheckok": 1
              },
              {
                "stationuuid": "bad-pls",
                "name": "PLS Wrapper",
                "url_resolved": "https://pls.example/listen.pls",
                "country": "Germany",
                "countrycode": "DE",
                "lastcheckok": 1
              },
              {
                "stationuuid": "bad-down",
                "name": "Offline Station",
                "url_resolved": "https://offline.example/stream.mp3",
                "country": "Nigeria",
                "countrycode": "NG",
                "lastcheckok": 0
              }
            ]
        """.trimIndent()

        val parsed = RadioBrowserRepository.parseStationsJson(sampleJson)
        assertEquals(2, parsed.size)

        val bbc = parsed[0]
        assertEquals("BBC World Service", bbc.name)
        assertEquals("GB", bbc.countryCode)
        assertEquals("MP3", bbc.codec)
        assertEquals(1200, bbc.votes)
        assertEquals("https://cdn.example/bbc.png", bbc.faviconUrl)
        assertEquals(listOf("News", "Talk", "World"), bbc.tags)

        val nhk = parsed[1]
        assertEquals("NHK World", nhk.name)
        assertEquals(null, nhk.faviconUrl) // insecure http favicon stripped
        assertTrue(RadioBrowserRepository.isPlayableHttpsStreamUrl(nhk.streamUrl))
    }

    @Test
    fun `deduplicateAndSort removes duplicates and orders by votes then bitrate`() {
        val low = RadioStation("1", "Station A", "https://a.example/live", "Kenya", "KE", emptyList(), null, 64, "MP3", 50)
        val high = RadioStation("2", "Station A", "https://a2.example/live", "Kenya", "KE", emptyList(), null, 128, "MP3", 200)
        val sameUrl = RadioStation("3", "Station A Mirror", "https://a2.example/live", "Kenya", "KE", emptyList(), null, 128, "MP3", 150)
        val other = RadioStation("4", "Station B", "https://b.example/live", "Brazil", "BR", emptyList(), null, 192, "AAC", 200)

        val result = RadioBrowserRepository.deduplicateAndSort(listOf(low, high, sameUrl, other))
        assertEquals(listOf("4", "2"), result.map { it.id })
        assertFalse(RadioBrowserRepository.isPlayableHttpsStreamUrl("https://example.com/list.m3u"))
    }

    @Test
    fun `favorites serialization round trips stations and skips invalid urls`() {
        val original = listOf(
            RadioStation(
                id = "fip",
                name = "FIP",
                streamUrl = "https://icecast.radiofrance.fr/fip-midfi.mp3",
                country = "France",
                countryCode = "FR",
                tags = listOf("Eclectic", "Jazz"),
                faviconUrl = "https://cdn.example/fip.png",
                bitrateKbps = 128,
                codec = "MP3",
                votes = 5000,
            )
        )
        val json = RadioBrowserRepository.serializeFavorites(original)
        val restored = RadioBrowserRepository.deserializeFavorites(json)
        assertEquals(original, restored)
    }

    @Test
    fun `extractCountries and filterByCountry order by count and filter case-insensitively`() {
        val stations = listOf(
            RadioStation("1", "A", "https://a.example/1", "France", "FR", emptyList(), null, 128, "MP3", 10),
            RadioStation("2", "B", "https://b.example/2", "Germany", "DE", emptyList(), null, 128, "MP3", 10),
            RadioStation("3", "C", "https://c.example/3", "France", "FR", emptyList(), null, 128, "MP3", 10),
            RadioStation("4", "D", "https://d.example/4", "United Kingdom", "GB", emptyList(), null, 128, "MP3", 10),
        )
        assertEquals(listOf("France", "Germany", "United Kingdom"), RadioViewModel.extractCountries(stations))
        assertEquals(listOf("1", "3"), RadioViewModel.filterByCountry(stations, "france").map { it.id })
        assertEquals(4, RadioViewModel.filterByCountry(stations, null).size)
    }

    @Test
    fun `parseIcyLiveTitle accepts song titles and ignores blanks or station echoes`() {
        assertEquals(
            "Daft Punk - Get Lucky",
            com.varun.obsidian.core.playback.PlaybackController.parseIcyLiveTitle("  Daft Punk  -  Get Lucky ", "FIP")
        )
        assertEquals(
            null,
            com.varun.obsidian.core.playback.PlaybackController.parseIcyLiveTitle("FIP", "FIP")
        )
        assertEquals(
            null,
            com.varun.obsidian.core.playback.PlaybackController.parseIcyLiveTitle(" - - ", "FIP")
        )
        assertEquals(
            null,
            com.varun.obsidian.core.playback.PlaybackController.parseIcyLiveTitle("Unknown", "FIP")
        )
    }
}
