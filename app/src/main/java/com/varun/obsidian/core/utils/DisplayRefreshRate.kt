package com.varun.obsidian.core.utils

import android.app.Activity
import android.os.Build
import android.view.Display

/**
 * Requests the display's highest smooth refresh-rate mode (up to 165 Hz) matching the
 * current physical resolution so OEMs do not cap the app to 60/90 Hz.
 */
object DisplayRefreshRate {
    const val MAX_TARGET_REFRESH_RATE_HZ = 165f
    private const val RATE_TOLERANCE_HZ = 0.6f

    internal data class ModeSpec(
        val modeId: Int,
        val width: Int,
        val height: Int,
        val refreshRate: Float,
    )

    internal fun selectBestMode(
        modes: List<ModeSpec>,
        currentWidth: Int,
        currentHeight: Int,
        maxRefreshRateHz: Float = MAX_TARGET_REFRESH_RATE_HZ,
    ): ModeSpec? {
        if (modes.isEmpty()) return null
        val sameResolution = modes.filter { it.width == currentWidth && it.height == currentHeight }
        val candidates = sameResolution.ifEmpty { modes }
        val withinCap = candidates.filter { it.refreshRate <= maxRefreshRateHz + RATE_TOLERANCE_HZ }
        return (withinCap.ifEmpty { candidates })
            .maxWithOrNull(compareBy<ModeSpec> { it.refreshRate }.thenBy { it.modeId })
    }

    fun applyHighRefreshRate(activity: Activity, maxRefreshRateHz: Float = MAX_TARGET_REFRESH_RATE_HZ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val display: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display ?: @Suppress("DEPRECATION") activity.windowManager.defaultDisplay
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return

            val currentMode = display.mode
            val supported = display.supportedModes.map {
                ModeSpec(
                    modeId = it.modeId,
                    width = it.physicalWidth,
                    height = it.physicalHeight,
                    refreshRate = it.refreshRate,
                )
            }
            val best = selectBestMode(
                modes = supported,
                currentWidth = currentMode.physicalWidth,
                currentHeight = currentMode.physicalHeight,
                maxRefreshRateHz = maxRefreshRateHz,
            ) ?: return

            val attrs = activity.window.attributes
            var changed = false
            if (attrs.preferredDisplayModeId != best.modeId) {
                attrs.preferredDisplayModeId = best.modeId
                changed = true
            }
            if (attrs.preferredRefreshRate != best.refreshRate) {
                attrs.preferredRefreshRate = best.refreshRate
                changed = true
            }
            if (changed) {
                activity.window.attributes = attrs
            }
        }
    }
}
