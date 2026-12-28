package com.varun.obsidian.ui.main

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class PendingVideoRequest(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val startPositionMs: Long = 0L,
    val nonce: Long = System.nanoTime(),
)

@HiltViewModel
class AppViewModel @Inject constructor() : ViewModel() {
    private val _isPlayerMaximized = MutableStateFlow(false)
    val isPlayerMaximized: StateFlow<Boolean> = _isPlayerMaximized.asStateFlow()

    private val _currentRoute = MutableStateFlow("home")
    val currentRoute: StateFlow<String> = _currentRoute.asStateFlow()

    private val _isSelectionModeActive = MutableStateFlow(false)
    val isSelectionModeActive: StateFlow<Boolean> = _isSelectionModeActive.asStateFlow()

    private val _isVideoFullscreen = MutableStateFlow(false)
    val isVideoFullscreen: StateFlow<Boolean> = _isVideoFullscreen.asStateFlow()

    private val _pendingVideoRequest = MutableStateFlow<PendingVideoRequest?>(null)
    val pendingVideoRequest: StateFlow<PendingVideoRequest?> = _pendingVideoRequest.asStateFlow()

    fun setPlayerMaximized(maximized: Boolean) {
        _isPlayerMaximized.value = maximized
    }

    fun setRoute(route: String) {
        _currentRoute.value = route
    }

    fun setSelectionModeActive(active: Boolean) {
        _isSelectionModeActive.value = active
    }

    fun setVideoFullscreen(fullscreen: Boolean) {
        _isVideoFullscreen.value = fullscreen
    }

    fun requestVideoPlayback(
        videoId: String,
        title: String,
        artist: String,
        thumbnailUrl: String = "",
        startPositionMs: Long = 0L,
    ) {
        _pendingVideoRequest.value = PendingVideoRequest(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbnailUrl,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
        )
    }

    fun consumePendingVideoRequest(nonce: Long) {
        if (_pendingVideoRequest.value?.nonce == nonce) {
            _pendingVideoRequest.value = null
        }
    }

    private val _searchTabResetTrigger = MutableStateFlow(0L)
    val searchTabResetTrigger: StateFlow<Long> = _searchTabResetTrigger.asStateFlow()

    fun triggerSearchTabReset() {
        _searchTabResetTrigger.value = System.currentTimeMillis()
    }
}
