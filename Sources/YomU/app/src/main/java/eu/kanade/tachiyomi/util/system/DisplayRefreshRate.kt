package eu.kanade.tachiyomi.util.system

import android.app.Activity
import android.os.Build
import kotlin.math.abs

data class DisplayModeSpec(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float,
)

fun selectDisplayModeId(
    targetHz: Int,
    currentWidth: Int,
    currentHeight: Int,
    modes: List<DisplayModeSpec>,
): Int {
    if (targetHz <= 0 || modes.isEmpty()) return 0

    val sameRes = modes.filter {
        it.physicalWidth == currentWidth && it.physicalHeight == currentHeight
    }
    if (sameRes.isEmpty()) return 0
    val pool = sameRes
    val target = targetHz.toFloat()

    val exactOrNear = pool
        .filter { abs(it.refreshRate - target) <= 3f }
        .minByOrNull { abs(it.refreshRate - target) }
    if (exactOrNear != null) return exactOrNear.modeId

    val notExceeding = pool
        .filter { it.refreshRate <= target + 3f }
        .maxByOrNull { it.refreshRate }
    if (notExceeding != null) return notExceeding.modeId

    return pool.minBy { abs(it.refreshRate - target) }.modeId
}

fun Activity.applyPreferredRefreshRate(targetHz: Int) {
    val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        display
    } else {
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay
    } ?: return

    val currentMode = activeDisplay.mode ?: return
    val supportedModes = activeDisplay.supportedModes ?: return
    val specs = supportedModes.map {
        DisplayModeSpec(
            modeId = it.modeId,
            physicalWidth = it.physicalWidth,
            physicalHeight = it.physicalHeight,
            refreshRate = it.refreshRate,
        )
    }

    val modeId = selectDisplayModeId(
        targetHz = targetHz,
        currentWidth = currentMode.physicalWidth,
        currentHeight = currentMode.physicalHeight,
        modes = specs,
    )
    val desiredRate = if (targetHz <= 0) {
        0f
    } else {
        supportedModes.firstOrNull { it.modeId == modeId }?.refreshRate ?: targetHz.toFloat()
    }

    val attrs = window.attributes
    if (attrs.preferredDisplayModeId != modeId || attrs.preferredRefreshRate != desiredRate) {
        attrs.preferredDisplayModeId = modeId
        attrs.preferredRefreshRate = desiredRate
        window.attributes = attrs
    }
}
