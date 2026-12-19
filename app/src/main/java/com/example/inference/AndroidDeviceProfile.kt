package com.example.inference

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/** Snapshot of device facts needed to interpret runtime benchmark results. */
data class AndroidDeviceProfile(
    val manufacturer: String,
    val model: String,
    val socModel: String,
    val hardware: String,
    val androidApi: Int,
    val supportedAbis: List<String>,
    val totalMemoryBytes: Long,
    val availableMemoryBytes: Long,
    val lowMemory: Boolean
) {
    companion object {
        fun capture(context: Context): AndroidDeviceProfile {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)
            return AndroidDeviceProfile(
                manufacturer = Build.MANUFACTURER.orEmpty(),
                model = Build.MODEL.orEmpty(),
                socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL.orEmpty() else "Unknown",
                hardware = Build.HARDWARE.orEmpty(),
                androidApi = Build.VERSION.SDK_INT,
                supportedAbis = Build.SUPPORTED_ABIS.toList(),
                totalMemoryBytes = memoryInfo.totalMem,
                availableMemoryBytes = memoryInfo.availMem,
                lowMemory = memoryInfo.lowMemory
            )
        }
    }
}
