package com.luminastream.app.data.network

import android.app.ActivityManager
import android.content.Context

data class DeviceHardwareTier(
    val totalRamMb: Long,
    val isLowRamDevice: Boolean,
    val cpuCores: Int,
    val recommendLiteMode: Boolean
)

object DevicePerformanceProfile {
    fun inspect(context: Context): DeviceHardwareTier {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1024L)
        val isLowRam = am?.isLowRamDevice == true || totalRamMb <= 3072L
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        return DeviceHardwareTier(
            totalRamMb = totalRamMb,
            isLowRamDevice = isLowRam,
            cpuCores = cores,
            recommendLiteMode = isLowRam || cores <= 4
        )
    }
}
