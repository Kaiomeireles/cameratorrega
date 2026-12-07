package br.com.gavision.afericao.app

import android.content.Context
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import br.com.gavision.afericao.diagnostics.Availability
import java.io.File

/** Estado do sistema lido de fontes reais do Android. O que nao existe vira Unavailable, nunca um numero inventado. */
data class SystemStatus(
    val cpuProcessPercent: Availability<Double>,
    val javaHeapMb: Double,
    val nativeHeapMb: Double,
    val thermal: Availability<String>,
    val gpu: Availability<String>,
)

class SystemProbe(private val context: Context) {
    private var lastCpuTicks = -1L
    private var lastWall = 0L
    private val clockTicksPerSecond = 100.0 // sysconf(_SC_CLK_TCK) no Android/Linux

    fun read(): SystemStatus {
        val rt = Runtime.getRuntime()
        return SystemStatus(
            cpu(),
            (rt.totalMemory() - rt.freeMemory()) / MB,
            Debug.getNativeHeapAllocatedSize() / MB,
            thermal(),
            Availability.Unavailable("Android nao expoe utilizacao de GPU a apps"),
        )
    }

    /** CPU do processo em % de UM nucleo (pode passar de 100 com varios nucleos), via /proc/self/stat. */
    private fun cpu(): Availability<Double> {
        val ticks =
            runCatching {
                val f = File("/proc/self/stat").readText().substringAfterLast(") ").split(' ')
                f[UTIME_IDX].toLong() + f[STIME_IDX].toLong()
            }.getOrNull() ?: return Availability.Unavailable("/proc/self/stat ilegivel")
        val now = SystemClock.elapsedRealtime()
        val prev = lastCpuTicks
        val dt = (now - lastWall) / MS
        lastCpuTicks = ticks
        lastWall = now
        if (prev < 0 || dt <= 0) return Availability.Unavailable("coletando")
        return Availability.Available((ticks - prev) / clockTicksPerSecond / dt * PERCENT)
    }

    private fun thermal(): Availability<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Availability.Unavailable("exige Android 10+")
        val pm = context.getSystemService(PowerManager::class.java)
        val label =
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "leve"
                PowerManager.THERMAL_STATUS_MODERATE -> "moderado"
                PowerManager.THERMAL_STATUS_SEVERE -> "severo"
                PowerManager.THERMAL_STATUS_CRITICAL -> "critico"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "emergencia"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "desligando"
                else -> "desconhecido"
            }
        return Availability.Available(label)
    }

    /** Camera USB (UVC) vista pelo sistema, se houver. */
    fun usbCameras(): List<String> {
        val usb = context.getSystemService(UsbManager::class.java)
        return usb.deviceList.values
            .filter { d -> (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == USB_CLASS_VIDEO } }
            .map { "%s (%04x:%04x)".format(it.productName ?: "USB video", it.vendorId, it.productId) }
    }

    @Suppress("unused")
    val pid: Int get() = Process.myPid()

    private companion object {
        const val MB = 1024.0 * 1024.0
        const val MS = 1000.0
        const val PERCENT = 100.0
        const val UTIME_IDX = 11 // campos 14 e 15 de /proc/pid/stat apos remover "pid (comm) "
        const val STIME_IDX = 12
        const val USB_CLASS_VIDEO = 14
    }
}
