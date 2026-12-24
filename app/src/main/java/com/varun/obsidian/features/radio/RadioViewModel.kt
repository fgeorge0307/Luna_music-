package com.varun.obsidian.features.radio

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.varun.obsidian.core.playback.PlaybackController
import com.varun.obsidian.core.playback.QueueSourceType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@Immutable
data class RadioUiState(
    val selectedRegion: RadioRegion = RadioRegion.UK_EU,
    val showFavoritesOnly: Boolean = false,
    val selectedCountry: String? = null,
    val availableCountries: List<String> = emptyList(),
    val favoriteStreamUrls: Set<String> = emptySet(),
    val favoriteCount: Int = 0,
    val searchQuery: String = "",
    val stations: List<RadioStation> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

@HiltViewModel
class RadioViewModel @Inject constructor(
    private val repository: RadioBrowserRepository,
    val playbackController: PlaybackController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RadioUiState())
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    private var rawRegionStations: List<RadioStation> = emptyList()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            repository.favoritesFlow.collect { favorites ->
                val favUrls = favorites.map { it.streamUrl.lowercase(Locale.US) }.toSet()
                _uiState.update { state ->
                    if (state.showFavoritesOnly) {
                        val visible = filterStationsByQuery(favorites, state.searchQuery)
                        state.copy(
                            favoriteStreamUrls = favUrls,
                            favoriteCount = favorites.size,
                            stations = visible,
                            isLoading = false,
                            errorMessage = if (visible.isEmpty()) {
                                if (favorites.isEmpty()) "Tap the heart on any station to save it here."
                                else "No saved stations match \"${state.searchQuery}\"."
                            } else null,
                        )
                    } else {
                        state.copy(
                            favoriteStreamUrls = favUrls,
                            favoriteCount = favorites.size,
                        )
                    }
                }
            }
        }
        loadRegion(RadioRegion.UK_EU)
    }

    fun selectFavorites() {
        loadJob?.cancel()
        val favorites = repository.favoritesFlow.value
        val query = _uiState.value.searchQuery
        val visible = filterStationsByQuery(favorites, query)
        _uiState.update {
            it.copy(
                showFavoritesOnly = true,
                selectedCountry = null,
                availableCountries = emptyList(),
                stations = visible,
                isLoading = false,
                errorMessage = if (visible.isEmpty()) {
                    if (favorites.isEmpty()) "Tap the heart on any station to save it here."
                    else "No saved stations match \"$query\"."
                } else null,
            )
        }
    }

    fun selectRegion(region: RadioRegion) {
        val current = _uiState.value
        if (!current.showFavoritesOnly &&
            current.selectedRegion == region &&
            current.searchQuery.isBlank() &&
            rawRegionStations.isNotEmpty()
        ) {
            return
        }
        _uiState.update {
            it.copy(
                showFavoritesOnly = false,
                selectedRegion = region,
                selectedCountry = null,
            )
        }
        if (current.searchQuery.isNotBlank()) {
            search(current.searchQuery, region)
        } else {
            loadRegion(region)
        }
    }

    fun selectCountry(country: String?) {
        if (_uiState.value.showFavoritesOnly) return
        val normalized = country?.takeIf { it.isNotBlank() }
        val filtered = filterByCountry(rawRegionStations, normalized)
        _uiState.update {
            it.copy(
                selectedCountry = normalized,
                stations = filtered,
                errorMessage = if (filtered.isEmpty()) "No stations available for $normalized." else null,
            )
        }
    }

    fun toggleFavorite(station: RadioStation) {
        repository.toggleFavorite(station)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query, selectedCountry = null) }
        val state = _uiState.value
        if (state.showFavoritesOnly) {
            val favorites = repository.favoritesFlow.value
            val visible = filterStationsByQuery(favorites, query)
            _uiState.update {
                it.copy(
                    stations = visible,
                    errorMessage = if (visible.isEmpty()) {
                        if (favorites.isEmpty()) "Tap the heart on any station to save it here."
                        else "No saved stations match \"$query\"."
                    } else null,
                )
            }
            return
        }
        if (query.isBlank()) {
            loadRegion(state.selectedRegion)
        } else {
            search(query, state.selectedRegion)
        }
    }

    fun refresh() {
        val state = _uiState.value
        if (state.showFavoritesOnly) return
        if (state.searchQuery.isNotBlank()) {
            search(state.searchQuery, state.selectedRegion, debounceMs = 0L)
        } else {
            loadRegion(state.selectedRegion, forceRefresh = true)
        }
    }

    fun playStation(station: RadioStation) {
        val currentPlayback = playbackController.playbackState.value
        if (currentPlayback.nowPlaying.mediaId == station.mediaId) {
            playbackController.togglePlayPause()
            return
        }
        val list = _uiState.value.stations.ifEmpty { listOf(station) }
        val startIndex = list.indexOfFirst { it.id == station.id }.coerceAtLeast(0)
        val mediaItems = list.map { it.toMediaItem() }
        val sourceKey = if (_uiState.value.showFavoritesOnly) "radio_favorites" else "radio_${_uiState.value.selectedRegion.id}"
        playbackController.playPlaylist(
            mediaItems = mediaItems,
            startIndex = startIndex,
            sourceType = QueueSourceType.FOLDER,
            sourceId = sourceKey,
        )
    }

    private fun loadRegion(region: RadioRegion, forceRefresh: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val stations = repository.getStationsForRegion(region, forceRefresh = forceRefresh)
                rawRegionStations = stations
                val countries = extractCountries(stations)
                val activeCountry = _uiState.value.selectedCountry?.takeIf { it in countries }
                val visible = filterByCountry(stations, activeCountry)
                _uiState.update {
                    it.copy(
                        selectedCountry = activeCountry,
                        availableCountries = countries,
                        stations = visible,
                        isLoading = false,
                        errorMessage = if (visible.isEmpty()) "No live stations available right now." else null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Unable to load radio stations.",
                    )
                }
            }
        }
    }

    private fun search(query: String, region: RadioRegion, debounceMs: Long = 350L) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(isLoading = true, errorMessage = null, availableCountries = emptyList()) }
            try {
                val stations = repository.searchStations(query, region)
                _uiState.update {
                    it.copy(
                        stations = stations,
                        isLoading = false,
                        errorMessage = if (stations.isEmpty()) "No stations found for \"$query\"." else null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Search failed. Check your connection.",
                    )
                }
            }
        }
    }

    companion object {
        internal fun extractCountries(stations: List<RadioStation>): List<String> =
            stations.mapNotNull { it.country.trim().takeIf { c -> c.isNotBlank() } }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .map { it.key }

        internal fun filterByCountry(stations: List<RadioStation>, country: String?): List<RadioStation> =
            if (country.isNullOrBlank()) stations
            else stations.filter { it.country.equals(country, ignoreCase = true) }

        internal fun filterStationsByQuery(stations: List<RadioStation>, query: String): List<RadioStation> {
            val lower = query.trim().lowercase(Locale.US)
            if (lower.isEmpty()) return stations
            return stations.filter {
                it.name.lowercase(Locale.US).contains(lower) ||
                    it.country.lowercase(Locale.US).contains(lower) ||
                    it.tags.any { tag -> tag.lowercase(Locale.US).contains(lower) }
            }
        }
    }
}
