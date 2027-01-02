package com.ytmusic.rust.data

import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.compositionLocalOf

data class PerformanceProfile(
    val reducedEffects: Boolean = false,
    val disableAnimations: Boolean = false,
    val lowRamHardware: Boolean = false,
    val systemAnimatorScale: Float = 1.0f,
    val lyricTickIntervalMs: Long = 0L,
    val allowAnimatedCovers: Boolean = true,
    val allowKaraokeGlow: Boolean = true
)

val LocalPerformanceProfile = compositionLocalOf { PerformanceProfile() }

object DevicePerformance {

    fun isLowRamHardware(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRamFlag = am?.isLowRamDevice == true
        val totalRamBytes = runCatching {
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem
        }.getOrDefault(0L)
        val lowRamMem = totalRamBytes in 1L..3_500_000_000L
        val fewCores = Runtime.getRuntime().availableProcessors() <= 4
        return isLowRamFlag || lowRamMem || fewCores
    }

    fun readSystemAnimatorScale(context: Context): Float {
        return runCatching {
            val anim = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
            val trans = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1.0f
            )
            minOf(anim, trans).coerceAtLeast(0f)
        }.getOrDefault(1.0f)
    }

    fun resolveProfile(context: Context, mode: PerformanceMode): PerformanceProfile {
        val lowRam = isLowRamHardware(context)
        val sysScale = readSystemAnimatorScale(context)
        return when (mode) {
            PerformanceMode.FULL -> PerformanceProfile(
                reducedEffects = false,
                disableAnimations = false,
                lowRamHardware = lowRam,
                systemAnimatorScale = sysScale,
                lyricTickIntervalMs = 0L,
                allowAnimatedCovers = true,
                allowKaraokeGlow = true
            )
            PerformanceMode.LOW_END -> PerformanceProfile(
                reducedEffects = true,
                disableAnimations = true,
                lowRamHardware = lowRam,
                systemAnimatorScale = sysScale,
                lyricTickIntervalMs = 34L,
                allowAnimatedCovers = false,
                allowKaraokeGlow = false
            )
            PerformanceMode.AUTO -> {
                val sysAnimDisabled = sysScale <= 0.05f
                val sysAnimReduced = sysScale <= 0.50f
                val reduced = lowRam || sysAnimReduced
                PerformanceProfile(
                    reducedEffects = reduced,
                    disableAnimations = sysAnimDisabled || (lowRam && sysAnimReduced),
                    lowRamHardware = lowRam,
                    systemAnimatorScale = sysScale,
                    lyricTickIntervalMs = if (reduced) 34L else 0L,
                    allowAnimatedCovers = !reduced,
                    allowKaraokeGlow = !reduced
                )
            }
        }
    }
}
