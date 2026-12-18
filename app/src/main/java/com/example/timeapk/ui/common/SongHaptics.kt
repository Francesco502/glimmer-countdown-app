package com.example.timeapk.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Immutable
class SongHaptics(private val haptic: HapticFeedback) {
    fun tick() {
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    fun wheelTick() {
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    fun toggle(checked: Boolean) {
        haptic.performHapticFeedback(
            if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
        )
    }

    fun confirm() {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    fun reject() {
        haptic.performHapticFeedback(HapticFeedbackType.Reject)
    }

    fun dragStart() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun dragStep() {
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    fun dragDrop() {
        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
    }

    fun sealStamp() {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    }
}

@Composable
fun rememberSongHaptics(): SongHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { SongHaptics(haptic) }
}
