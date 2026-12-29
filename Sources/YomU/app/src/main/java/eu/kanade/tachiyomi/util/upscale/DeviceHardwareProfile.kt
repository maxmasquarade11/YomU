package eu.kanade.tachiyomi.util.upscale

data class DeviceHardwareProfile(
    val isArm64: Boolean,
    val isLowRamDevice: Boolean,
    val totalRamBytes: Long,
    val cpuCoreCount: Int,
    val maxCpuFreqKhz: Long,
    val sdkInt: Int,
    val socManufacturer: String,
    val socModel: String,
    val hardware: String,
    val board: String,
    val vulkanVersion: Int,
)
