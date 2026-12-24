package com.varun.obsidian.features.radio

import android.content.Context
import com.varun.obsidian.core.network.NetworkModule
import com.varun.obsidian.core.utils.ObsidianLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RadioBrowserRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _favoritesFlow = MutableStateFlow(
        deserializeFavorites(prefs.getString(KEY_FAVORITES, null).orEmpty())
    )
    val favoritesFlow: StateFlow<List<RadioStation>> = _favoritesFlow.asStateFlow()

    fun toggleFavorite(station: RadioStation): Boolean {
        val current = _favoritesFlow.value
        val exists = current.any { it.streamUrl.equals(station.streamUrl, ignoreCase = true) || it.id == station.id }
        val updated = if (exists) {
            current.filterNot { it.streamUrl.equals(station.streamUrl, ignoreCase = true) || it.id == station.id }
        } else {
            listOf(station) + current
        }
        _favoritesFlow.value = updated
        prefs.edit().putString(KEY_FAVORITES, serializeFavorites(updated)).apply()
        return !exists
    }

    private val client by lazy {
        NetworkModule.sharedClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val regionCache = ConcurrentHashMap<RadioRegion, List<RadioStation>>()
    private val genreCache = ConcurrentHashMap<String, List<RadioStation>>()

    suspend fun getStationsForRegion(
        region: RadioRegion,
        forceRefresh: Boolean = false,
    ): List<RadioStation> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            regionCache[region]?.let { cached ->
                if (cached.isNotEmpty()) return@withContext cached
            }
        }

        val perCountryLimit = if (region.primaryCountryCodes.size <= 2) 25 else 10
        val fetched = coroutineScope {
            region.primaryCountryCodes.map { code ->
                async {
                    fetchFromMirrors(
                        "/json/stations/search?countrycode=$code&hidebroken=true&order=clickcount&reverse=true&limit=$perCountryLimit"
                    )
                }
            }.awaitAll().flatten()
        }

        val combined = deduplicateAndSort(
            if (fetched.isNotEmpty()) fetched else fallbackStationsFor(region)
        )
        if (fetched.isNotEmpty()) {
            regionCache[region] = combined
        }
        combined
    }

    suspend fun getStationsByGenre(
        genre: RadioGenre,
        region: RadioRegion? = null,
        forceRefresh: Boolean = false,
    ): List<RadioStation> = withContext(Dispatchers.IO) {
        val cacheKey = "${genre.id}:${region?.id ?: "all"}"
        if (!forceRefresh) {
            genreCache[cacheKey]?.let { cached ->
                if (cached.isNotEmpty()) return@withContext cached
            }
        }

        val encoded = URLEncoder.encode(genre.apiTag, "UTF-8")
        val raw = fetchFromMirrors(
            "/json/stations/search?tag=$encoded&hidebroken=true&order=clickcount&reverse=true&limit=60"
        )
        val selected = selectStationsForRegion(raw, region)
        val combined = deduplicateAndSort(
            selected.ifEmpty { fallbackStationsForGenre(genre, region) }
        )
        if (selected.isNotEmpty()) {
            genreCache[cacheKey] = combined
        }
        combined
    }

    suspend fun searchStations(
        query: String,
        region: RadioRegion? = null,
    ): List<RadioStation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return@withContext if (region != null) getStationsForRegion(region) else emptyList()
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val raw = fetchFromMirrors(
            "/json/stations/search?name=$encoded&hidebroken=true&order=clickcount&reverse=true&limit=50"
        )
        val filtered = if (region != null) {
            val inRegion = raw.filter { it.countryCode.uppercase(Locale.US) in region.allCountryCodes }
            inRegion.ifEmpty { raw }
        } else {
            raw
        }
        if (filtered.isNotEmpty()) {
            deduplicateAndSort(filtered)
        } else {
            val lower = trimmed.lowercase(Locale.US)
            val fallbackPool = if (region != null) fallbackStationsFor(region) else RadioRegion.entries.flatMap(::fallbackStationsFor)
            fallbackPool.filter {
                it.name.lowercase(Locale.US).contains(lower) ||
                    it.country.lowercase(Locale.US).contains(lower) ||
                    it.tags.any { tag -> tag.lowercase(Locale.US).contains(lower) }
            }
        }
    }

    private fun fetchFromMirrors(pathAndQuery: String): List<RadioStation> {
        for (mirror in API_MIRRORS) {
            try {
                val request = Request.Builder()
                    .url("$mirror$pathAndQuery")
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            return parseStationsJson(body)
                        }
                    }
                }
            } catch (e: Exception) {
                ObsidianLog.w(TAG, "Radio Browser mirror $mirror failed: ${e.message}")
            }
        }
        return emptyList()
    }

    companion object {
        private const val TAG = "RadioBrowserRepo"
        private const val USER_AGENT = "LunaMusic/1.0 (Android)"
        private const val PREFS_NAME = "luna_radio_prefs"
        private const val KEY_FAVORITES = "favorite_stations_v1"

        // Free community Radio Browser API mirrors (no API key required).
        private val API_MIRRORS = listOf(
            "https://de1.api.radio-browser.info",
            "https://at1.api.radio-browser.info",
            "https://fi1.api.radio-browser.info",
        )

        internal fun serializeFavorites(stations: List<RadioStation>): String {
            val array = JSONArray()
            stations.forEach { station ->
                val obj = JSONObject().apply {
                    put("id", station.id)
                    put("name", station.name)
                    put("streamUrl", station.streamUrl)
                    put("country", station.country)
                    put("countryCode", station.countryCode)
                    put("tags", JSONArray(station.tags))
                    if (!station.faviconUrl.isNullOrBlank()) put("faviconUrl", station.faviconUrl)
                    put("bitrateKbps", station.bitrateKbps)
                    put("codec", station.codec)
                    put("votes", station.votes)
                }
                array.put(obj)
            }
            return array.toString()
        }

        internal fun deserializeFavorites(json: String): List<RadioStation> {
            val trimmed = json.trim()
            if (!trimmed.startsWith("[")) return emptyList()
            return try {
                val array = JSONArray(trimmed)
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val streamUrl = obj.optString("streamUrl", "").trim()
                        val name = obj.optString("name", "").trim()
                        if (name.isBlank() || !isPlayableHttpsStreamUrl(streamUrl)) continue
                        val tagsArr = obj.optJSONArray("tags")
                        val tags = if (tagsArr != null) {
                            (0 until tagsArr.length()).mapNotNull { idx ->
                                tagsArr.optString(idx, "").trim().takeIf { it.isNotBlank() }
                            }
                        } else emptyList()
                        add(
                            RadioStation(
                                id = obj.optString("id", "").ifBlank { streamUrl },
                                name = name,
                                streamUrl = streamUrl,
                                country = obj.optString("country", "").trim(),
                                countryCode = obj.optString("countryCode", "").trim().uppercase(Locale.US),
                                tags = tags,
                                faviconUrl = obj.optString("faviconUrl", "").trim().takeIf { it.isNotBlank() },
                                bitrateKbps = obj.optInt("bitrateKbps", 0).coerceAtLeast(0),
                                codec = obj.optString("codec", "").trim().uppercase(Locale.US),
                                votes = obj.optInt("votes", 0).coerceAtLeast(0),
                            )
                        )
                    }
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }

        internal fun isPlayableHttpsStreamUrl(url: String): Boolean {
            val clean = url.trim()
            if (!clean.startsWith("https://", ignoreCase = true)) return false
            val path = clean.substringBefore('?').substringBefore('#').lowercase(Locale.US)
            // Skip legacy playlist wrapper files that ExoPlayer does not play directly; keep .m3u8 (HLS).
            if (path.endsWith(".pls") || path.endsWith(".m3u") || path.endsWith(".asx") || path.endsWith(".ram")) {
                return false
            }
            return true
        }

        internal fun parseStationsJson(json: String): List<RadioStation> {
            val trimmed = json.trim()
            if (!trimmed.startsWith("[")) return emptyList()
            return try {
                val array = JSONArray(trimmed)
                val out = ArrayList<RadioStation>(array.length())
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val lastCheckOk = obj.optInt("lastcheckok", 1)
                    if (lastCheckOk == 0) continue

                    val name = obj.optString("name", "").trim()
                    if (name.isBlank()) continue

                    val resolvedUrl = obj.optString("url_resolved", "").trim()
                    val fallbackUrl = obj.optString("url", "").trim()
                    val streamUrl = when {
                        isPlayableHttpsStreamUrl(resolvedUrl) -> resolvedUrl
                        isPlayableHttpsStreamUrl(fallbackUrl) -> fallbackUrl
                        else -> continue
                    }

                    val uuid = obj.optString("stationuuid", "").trim().ifBlank { streamUrl }
                    val country = obj.optString("country", "").trim()
                    val countryCode = obj.optString("countrycode", "").trim().uppercase(Locale.US)
                    val favicon = obj.optString("favicon", "").trim()
                        .takeIf { it.startsWith("https://", ignoreCase = true) }
                    val bitrate = obj.optInt("bitrate", 0).coerceAtLeast(0)
                    val codec = obj.optString("codec", "").trim().uppercase(Locale.US)
                    val votes = obj.optInt("votes", 0).coerceAtLeast(0)
                    val clickCount = obj.optInt("clickcount", 0).coerceAtLeast(0)
                    val tags = obj.optString("tags", "")
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotBlank() && it.length <= 24 }
                        .map { tag -> tag.replaceFirstChar { it.titlecase(Locale.US) } }
                        .distinct()
                        .take(3)

                    out.add(
                        RadioStation(
                            id = uuid,
                            name = name,
                            streamUrl = streamUrl,
                            country = country,
                            countryCode = countryCode,
                            tags = tags,
                            faviconUrl = favicon,
                            bitrateKbps = bitrate,
                            codec = codec,
                            votes = maxOf(votes, clickCount),
                        )
                    )
                }
                out
            } catch (_: Throwable) {
                emptyList()
            }
        }

        internal fun deduplicateAndSort(stations: List<RadioStation>): List<RadioStation> {
            val seenUrls = HashSet<String>()
            val seenNames = HashSet<String>()
            return stations
                .sortedWith(compareByDescending<RadioStation> { it.votes }.thenByDescending { it.bitrateKbps })
                .filter { station ->
                    val urlKey = station.streamUrl.lowercase(Locale.US)
                    val nameKey = "${station.name.lowercase(Locale.US)}|${station.countryCode}"
                    seenUrls.add(urlKey) && seenNames.add(nameKey)
                }
        }

        internal fun selectStationsForRegion(
            stations: List<RadioStation>,
            region: RadioRegion?,
            minRegionalMatches: Int = 3,
        ): List<RadioStation> {
            if (region == null || stations.isEmpty()) return stations
            val inRegion = stations.filter { it.countryCode.uppercase(Locale.US) in region.allCountryCodes }
            return if (inRegion.size >= minRegionalMatches) inRegion else (inRegion + stations).distinctBy { it.streamUrl.lowercase(Locale.US) }
        }

        internal fun fallbackStationsForGenre(genre: RadioGenre, region: RadioRegion?): List<RadioStation> {
            val pool = if (region != null) {
                fallbackStationsFor(region) + RadioRegion.entries.filter { it != region }.flatMap(::fallbackStationsFor)
            } else {
                RadioRegion.entries.flatMap(::fallbackStationsFor)
            }
            val needle = genre.label.lowercase(Locale.US)
            val tagNeedle = genre.apiTag.lowercase(Locale.US)
            val matched = pool.filter { station ->
                station.tags.any { t ->
                    val lt = t.lowercase(Locale.US)
                    lt.contains(needle) || lt.contains(tagNeedle) || needle.contains(lt)
                }
            }
            return matched.ifEmpty { if (region != null) fallbackStationsFor(region) else pool }
        }

        // shortcut: static curated HTTPS fallback list used only when all Radio Browser mirrors fail; refresh URLs if streams change
        internal fun fallbackStationsFor(region: RadioRegion): List<RadioStation> = when (region) {
            RadioRegion.UK_EU -> listOf(
                RadioStation(
                    id = "fallback_fip",
                    name = "FIP",
                    streamUrl = "https://icecast.radiofrance.fr/fip-midfi.mp3",
                    country = "France",
                    countryCode = "FR",
                    tags = listOf("Eclectic", "Jazz"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 5000,
                ),
                RadioStation(
                    id = "fallback_swiss_jazz",
                    name = "Radio Swiss Jazz",
                    streamUrl = "https://stream.srg-ssr.ch/m/rsj/mp3_128",
                    country = "Switzerland",
                    countryCode = "CH",
                    tags = listOf("Jazz", "Soul"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 4500,
                ),
                RadioStation(
                    id = "fallback_swiss_pop",
                    name = "Radio Swiss Pop",
                    streamUrl = "https://stream.srg-ssr.ch/m/rsp/mp3_128",
                    country = "Switzerland",
                    countryCode = "CH",
                    tags = listOf("Pop", "Hits"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 4200,
                ),
                RadioStation(
                    id = "fallback_france_inter",
                    name = "France Inter",
                    streamUrl = "https://icecast.radiofrance.fr/franceinter-midfi.mp3",
                    country = "France",
                    countryCode = "FR",
                    tags = listOf("News", "Culture"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 4000,
                ),
            )
            RadioRegion.AFRICA -> listOf(
                RadioStation(
                    id = "fallback_rfi_afrique",
                    name = "RFI Afrique",
                    streamUrl = "https://rfiafrique64k.ice.infomaniak.ch/rfiafrique-64.mp3",
                    country = "Africa",
                    countryCode = "SN",
                    tags = listOf("Afrobeats", "News"),
                    faviconUrl = null,
                    bitrateKbps = 64,
                    codec = "MP3",
                    votes = 3000,
                ),
                RadioStation(
                    id = "fallback_africa_no1",
                    name = "Africa Radio",
                    streamUrl = "https://african1paris.ice.infomaniak.ch/african1paris-128.mp3",
                    country = "Africa",
                    countryCode = "CI",
                    tags = listOf("Afropop", "Music"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 2800,
                ),
            )
            RadioRegion.AMERICAS -> listOf(
                RadioStation(
                    id = "fallback_bossa_nova",
                    name = "Bossa Nova Brazil",
                    streamUrl = "https://ice1.somafm.com/bossa-128-mp3",
                    country = "Brazil",
                    countryCode = "BR",
                    tags = listOf("Bossa Nova", "Latin"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 3500,
                ),
                RadioStation(
                    id = "fallback_reggae_world",
                    name = "Heavyweight Reggae",
                    streamUrl = "https://ice1.somafm.com/reggae-128-mp3",
                    country = "Jamaica",
                    countryCode = "JM",
                    tags = listOf("Reggae", "Dub"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 3200,
                ),
            )
            RadioRegion.USA_CANADA -> listOf(
                RadioStation(
                    id = "fallback_radio_paradise",
                    name = "Radio Paradise Main Mix",
                    streamUrl = "https://stream.radioparadise.com/aac-320",
                    country = "United States",
                    countryCode = "US",
                    tags = listOf("Eclectic", "Rock"),
                    faviconUrl = null,
                    bitrateKbps = 320,
                    codec = "AAC",
                    votes = 6000,
                ),
                RadioStation(
                    id = "fallback_somafm_groove",
                    name = "SomaFM Groove Salad",
                    streamUrl = "https://ice1.somafm.com/groovesalad-128-mp3",
                    country = "United States",
                    countryCode = "US",
                    tags = listOf("Ambient", "Chill"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 5500,
                ),
                RadioStation(
                    id = "fallback_kexp",
                    name = "KEXP 90.3 FM Seattle",
                    streamUrl = "https://kexp-mp3-128.streamguys1.com/kexp128.mp3",
                    country = "United States",
                    countryCode = "US",
                    tags = listOf("Indie", "Alternative"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 5000,
                ),
            )
            RadioRegion.ASIA -> listOf(
                RadioStation(
                    id = "fallback_jpop_sakura",
                    name = "Asia Dream Radio — Japan",
                    streamUrl = "https://cast1.torontocast.com:2120/;",
                    country = "Japan",
                    countryCode = "JP",
                    tags = listOf("J-Pop", "Anime"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "MP3",
                    votes = 3500,
                ),
                RadioStation(
                    id = "fallback_nhk_world",
                    name = "NHK World Radio Japan",
                    streamUrl = "https://nhkworld.webcdn.stream.ne.jp/www11/nhkworld-tv/domestic/263942/live_wa_s.m3u8",
                    country = "Japan",
                    countryCode = "JP",
                    tags = listOf("News", "Culture"),
                    faviconUrl = null,
                    bitrateKbps = 128,
                    codec = "HLS",
                    votes = 3200,
                ),
            )
        }
    }
}
