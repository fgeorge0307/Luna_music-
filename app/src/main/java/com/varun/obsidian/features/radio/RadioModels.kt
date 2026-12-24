package com.varun.obsidian.features.radio

import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.varun.obsidian.core.data.repository.AudioStreamRepository

enum class RadioRegion(
    val id: String,
    val label: String,
    val primaryCountryCodes: List<String>,
    val allCountryCodes: Set<String>,
) {
    UK_EU(
        id = "uk_eu",
        label = "UK / EU",
        primaryCountryCodes = listOf(
            "GB", "IE", "FR", "DE", "ES", "IT", "NL",
            "BE", "SE", "NO", "CH", "AT", "PL", "PT"
        ),
        allCountryCodes = setOf(
            "GB", "IE", "FR", "DE", "ES", "IT", "NL", "BE", "PT", "SE",
            "NO", "DK", "FI", "CH", "AT", "PL", "CZ", "GR", "RO", "HU",
            "SK", "HR", "BG", "RS", "SI", "LT", "LV", "EE", "IS", "LU",
            "MT", "CY", "UA"
        ),
    ),
    AFRICA(
        id = "africa",
        label = "Africa",
        primaryCountryCodes = listOf("NG", "ZA", "KE", "GH", "EG", "MA"),
        allCountryCodes = setOf(
            "NG", "ZA", "KE", "GH", "EG", "MA", "TZ", "UG", "ET", "SN",
            "CI", "CM", "DZ", "TN", "ZW", "RW", "AO", "MZ"
        ),
    ),
    AMERICAS(
        id = "americas",
        label = "Americas",
        primaryCountryCodes = listOf("BR", "MX", "AR", "CO", "JM", "CL"),
        allCountryCodes = setOf(
            "BR", "MX", "AR", "CO", "CL", "PE", "JM", "TT", "DO", "PR",
            "EC", "UY", "CR", "PA", "VE", "BO", "PY", "GT", "CU"
        ),
    ),
    USA_CANADA(
        id = "usa_canada",
        label = "USA / Canada",
        primaryCountryCodes = listOf("US", "CA"),
        allCountryCodes = setOf("US", "CA"),
    ),
    ASIA(
        id = "asia",
        label = "Asia",
        primaryCountryCodes = listOf("IN", "JP", "KR", "PH", "SG", "ID"),
        allCountryCodes = setOf(
            "IN", "JP", "KR", "SG", "PH", "ID", "TH", "MY", "VN", "TW",
            "HK", "PK", "BD", "LK", "AE", "TR", "NP"
        ),
    );
}

enum class RadioGenre(
    val id: String,
    val label: String,
    val apiTag: String,
) {
    POP("pop", "Pop", "pop"),
    JAZZ("jazz", "Jazz", "jazz"),
    LOFI("lofi", "Lo-Fi", "lofi"),
    AFROBEATS("afrobeats", "Afrobeats", "afrobeats"),
    HIP_HOP("hiphop", "Hip-Hop", "hip hop"),
    ROCK("rock", "Rock", "rock"),
    CLASSICAL("classical", "Classical", "classical"),
    CHILL("chill", "Chill", "chillout"),
    NEWS("news", "News", "news"),
}

@Immutable
data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val country: String,
    val countryCode: String,
    val tags: List<String>,
    val faviconUrl: String?,
    val bitrateKbps: Int,
    val codec: String,
    val votes: Int,
) {
    val mediaId: String
        get() = AudioStreamRepository.toRadioMediaId(streamUrl)

    val subtitle: String
        get() = buildList {
            if (country.isNotBlank()) add(country)
            tags.take(2).forEach { add(it) }
            if (bitrateKbps > 0 && codec.isNotBlank()) {
                add("${bitrateKbps}k $codec")
            } else if (codec.isNotBlank()) {
                add(codec)
            }
        }.joinToString(" · ")

    fun toMediaItem(): MediaItem {
        val extras = Bundle().apply {
            putBoolean(EXTRA_IS_RADIO, true)
            putString(EXTRA_RADIO_COUNTRY, country)
            putString(EXTRA_RADIO_CODEC, codec)
            putInt(EXTRA_RADIO_BITRATE, bitrateKbps)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(name)
            .setArtist(buildString {
                append(country.ifBlank { "World Radio" })
                append(" · Live Radio")
            })
            .setAlbumTitle(tags.take(2).joinToString(", ").ifBlank { "Online Radio" })
            .setExtras(extras)
            .apply {
                if (!faviconUrl.isNullOrBlank()) {
                    setArtworkUri(Uri.parse(faviconUrl))
                }
            }
            .build()

        val builder = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(metadata)

        val lowerUrl = streamUrl.substringBefore('?').lowercase()
        if (lowerUrl.endsWith(".m3u8")) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }

    companion object {
        const val EXTRA_IS_RADIO = "extra_is_radio"
        const val EXTRA_RADIO_COUNTRY = "extra_radio_country"
        const val EXTRA_RADIO_CODEC = "extra_radio_codec"
        const val EXTRA_RADIO_BITRATE = "extra_radio_bitrate"
    }
}
