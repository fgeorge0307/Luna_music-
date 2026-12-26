package com.varun.obsidian.features.radio

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.varun.obsidian.core.utils.ArtworkUtils
import com.varun.obsidian.core.utils.animatedStatusBarsPadding
import com.varun.obsidian.core.utils.landscapeSafeHorizontalPadding
import com.varun.obsidian.theme.ObsidianPalette
import com.varun.obsidian.theme.SectionHeadingFontFamily
import java.util.Locale

@Composable
fun RadioScreen(
    viewModel: RadioViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackController.playbackState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activeMediaId = playbackState.nowPlaying.mediaId
    val isPlaying = playbackState.isPlaying
    val liveRadioTitle = playbackState.liveRadioTitle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianPalette.ground)
            .animatedStatusBarsPadding()
            .landscapeSafeHorizontalPadding()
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
                    text = "World Radio",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = SectionHeadingFontFamily,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                    ),
                    color = ObsidianPalette.ink,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Free live stations worldwide",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = ObsidianPalette.inkSecondary,
                )
            }

            if (!uiState.showFavoritesOnly) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh stations",
                        tint = ObsidianPalette.ink.copy(alpha = 0.85f),
                    )
                }
            }
        }

        // Search input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .height(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianPalette.surface)
                .border(1.dp, ObsidianPalette.ink.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = ObsidianPalette.inkSecondary,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (uiState.searchQuery.isEmpty()) {
                    Text(
                        text = if (uiState.showFavoritesOnly) "Search saved stations" else "Search stations, genres, or cities",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ObsidianPalette.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = ObsidianPalette.ink),
                    cursorBrush = SolidColor(ObsidianPalette.ink),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (uiState.searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = ObsidianPalette.inkSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { viewModel.onSearchQueryChange("") },
                )
            }
        }

        // Primary region tabs: Saved + UK/EU, Africa, Americas, USA/Canada, Asia
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "favorites") {
                val selected = uiState.showFavoritesOnly
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) ObsidianPalette.ink else ObsidianPalette.surface)
                        .border(
                            width = 1.dp,
                            color = if (selected) ObsidianPalette.ink else ObsidianPalette.ink.copy(alpha = 0.10f),
                            shape = CircleShape,
                        )
                        .clickable { viewModel.selectFavorites() }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = if (selected) Color(0xFFE11D48) else Color(0xFFF43F5E),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (uiState.favoriteCount > 0) "Saved (${uiState.favoriteCount})" else "Saved",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) ObsidianPalette.ground else ObsidianPalette.ink,
                    )
                }
            }

            items(RadioRegion.entries, key = { it.id }, contentType = { "region_tab" }) { region ->
                val selected = !uiState.showFavoritesOnly && region == uiState.selectedRegion
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) ObsidianPalette.ink else ObsidianPalette.surface)
                        .border(
                            width = 1.dp,
                            color = if (selected) ObsidianPalette.ink else ObsidianPalette.ink.copy(alpha = 0.10f),
                            shape = CircleShape,
                        )
                        .clickable { viewModel.selectRegion(region) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = region.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) ObsidianPalette.ground else ObsidianPalette.ink,
                    )
                }
            }
        }

        // Genre filter chips (Pop, Jazz, Lo-Fi, Afrobeats, Hip-Hop, Rock, Classical, Chill, News)
        if (!uiState.showFavoritesOnly && uiState.searchQuery.isBlank()) {
            LazyRow(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "genre_all") {
                    GenreChip(
                        label = "All Genres",
                        selected = uiState.selectedGenre == null,
                        onClick = { viewModel.selectGenre(null) },
                    )
                }
                items(RadioGenre.entries, key = { "genre_${it.id}" }, contentType = { "genre_chip" }) { genre ->
                    GenreChip(
                        label = genre.label,
                        selected = uiState.selectedGenre == genre,
                        onClick = { viewModel.selectGenre(genre) },
                    )
                }
            }
        }

        // Country sub-filters within the selected region
        if (!uiState.showFavoritesOnly && uiState.searchQuery.isBlank() && uiState.availableCountries.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "country_all") {
                    CountryChip(
                        label = "All",
                        selected = uiState.selectedCountry == null,
                        onClick = { viewModel.selectCountry(null) },
                    )
                }
                items(uiState.availableCountries, key = { "country_$it" }, contentType = { "country_chip" }) { country ->
                    CountryChip(
                        label = country,
                        selected = uiState.selectedCountry.equals(country, ignoreCase = true),
                        onClick = { viewModel.selectCountry(country) },
                    )
                }
            }
        }

        // Content
        when {
            uiState.isLoading && uiState.stations.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = ObsidianPalette.ink,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            uiState.stations.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (uiState.showFavoritesOnly) Icons.Rounded.FavoriteBorder else Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = ObsidianPalette.inkMuted,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = uiState.errorMessage ?: "No stations found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ObsidianPalette.inkSecondary,
                        )
                        if (!uiState.showFavoritesOnly) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(ObsidianPalette.ink)
                                    .clickable { viewModel.refresh() }
                                    .padding(horizontal = 20.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = "Retry",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ObsidianPalette.ground,
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.stations, key = { it.id }, contentType = { "radio_station" }) { station ->
                        val isCurrent = activeMediaId == station.mediaId
                        val isFavorite = station.streamUrl.lowercase(Locale.US) in uiState.favoriteStreamUrls
                        RadioStationRow(
                            station = station,
                            context = context,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isFavorite = isFavorite,
                            liveTrackTitle = if (isCurrent) liveRadioTitle else null,
                            onClick = { viewModel.playStation(station) },
                            onToggleFavorite = { viewModel.toggleFavorite(station) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color(0xFF2D1F4E) else ObsidianPalette.surface)
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFFA78BFA).copy(alpha = 0.75f) else ObsidianPalette.ink.copy(alpha = 0.08f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) Color(0xFFEDE9FE) else ObsidianPalette.inkSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun CountryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color(0xFF253252) else ObsidianPalette.surface)
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFF5B8DEF).copy(alpha = 0.7f) else ObsidianPalette.ink.copy(alpha = 0.08f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) Color(0xFFDBEAFE) else ObsidianPalette.inkSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun RadioStationRow(
    station: RadioStation,
    context: android.content.Context,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    liveTrackTitle: String?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) ObsidianPalette.surfaceElevated else ObsidianPalette.surface)
            .border(
                width = 1.dp,
                color = if (isCurrent) Color(0xFF5B8DEF).copy(alpha = 0.55f) else ObsidianPalette.ink.copy(alpha = 0.06f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Station artwork or clean icon fallback
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1A2540), Color(0xFF2B1E4A))
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Radio,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp),
            )
            if (!station.faviconUrl.isNullOrBlank()) {
                AsyncImage(
                    model = androidx.compose.runtime.remember(station.faviconUrl) {
                        ArtworkUtils.buildFastThumbnailModel(context, station.faviconUrl, 150)
                    },
                    contentDescription = station.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = ObsidianPalette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isCurrent) {
                    val pulse = rememberInfiniteTransition(label = "live_pulse")
                    val pulseAlpha by pulse.animateFloat(
                        initialValue = 0.35f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "live_pulse_alpha"
                    )
                    val liveColor = if (ObsidianPalette.isDark) Color(0xFFF87171) else Color(0xFFB91C1C)
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444).copy(alpha = 0.22f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .graphicsLayer { alpha = pulseAlpha }
                                .background(liveColor, CircleShape)
                        )
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                            ),
                            color = liveColor,
                        )
                    }
                }
            }
            if (!liveTrackTitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = if (ObsidianPalette.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = liveTrackTitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = if (ObsidianPalette.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = station.subtitle.ifBlank { "Live Online Radio" },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = ObsidianPalette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isFavorite) "Remove ${station.name} from saved" else "Save ${station.name}",
                tint = if (isFavorite) Color(0xFFF43F5E) else ObsidianPalette.inkMuted,
                modifier = Modifier.size(19.dp),
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isCurrent) ObsidianPalette.ink else ObsidianPalette.ink.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause ${station.name}" else "Play ${station.name}",
                tint = if (isCurrent) ObsidianPalette.ground else ObsidianPalette.ink,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
