/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

package com.russoviller.cryogenic.utils.device

import android.content.Context
import android.os.Build
import android.os.GpuHeadroomParams
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.health.SystemHealthManager
import android.system.Os
import android.system.OsConstants
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

object CryoUsageMonitor {
    private var lastCpuTicks = -1L
    private var lastCpuTime = 0L

    private fun processTicks(): Long? = runCatching {
        val stat = File("/proc/self/stat").readText()
        val fields = stat.substring(stat.lastIndexOf(')') + 2).split(' ')
        fields[11].toLong() + fields[12].toLong()
    }.getOrNull()

    @Synchronized
    fun cpuPercent(): Int? {
        val ticks = processTicks() ?: return null
        val now = SystemClock.elapsedRealtime()
        val previous = lastCpuTicks
        val previousTime = lastCpuTime
        lastCpuTicks = ticks
        lastCpuTime = now
        if (previous < 0 || now <= previousTime) return null
        val clk = runCatching { Os.sysconf(OsConstants._SC_CLK_TCK) }.getOrDefault(100L).coerceAtLeast(1L)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val usedSeconds = (ticks - previous).toDouble() / clk
        val wallSeconds = (now - previousTime) / 1000.0
        return (usedSeconds / (wallSeconds * cores) * 100.0).toInt().coerceIn(0, 100)
    }

    class GpuReading(val percent: Int?, val mhz: Int?, val pending: Boolean = false)

    private val busyPaths = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/kgsl/kgsl-3d0/devfreq/gpu_load",
        "/sys/class/kgsl/kgsl-3d0/gpubusy",
        "/sys/kernel/gpu/gpu_busy",
        "/sys/class/misc/mali0/device/utilization",
        "/sys/devices/platform/mali.0/utilization",
        "/sys/devices/platform/gpusysfs/gpu_busy",
        "/sys/module/ged/parameters/gpu_loading",
        "/sys/kernel/ged/hal/gpu_utilization",
        "/proc/gpufreq/gpufreq_var_dump"
    )

    private val freqPairs = listOf(
        "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq" to "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
        "/sys/class/kgsl/kgsl-3d0/gpuclk" to "/sys/class/kgsl/kgsl-3d0/max_gpuclk",
        "/sys/kernel/gpu/gpu_clock" to "/sys/kernel/gpu/gpu_max_clock",
        "/sys/class/misc/mali0/device/clock" to "/sys/class/misc/mali0/device/max_clock"
    )

    private val deniedPaths = HashSet<String>()

    private fun readText(path: String): String? {
        if (path in deniedPaths) return null
        return try {
            File(path).readText().trim().ifEmpty { null }
        } catch (e: Exception) {
            deniedPaths.add(path)
            null
        }
    }

    private fun numbers(text: String) = Regex("\\d+").findAll(text).map { it.value.toLong() }.toList()

    private fun parseBusy(path: String, text: String): Int? {
        val values = numbers(text)
        if (values.isEmpty()) return null
        return when {
            path.endsWith("gpubusy") && values.size >= 2 -> {
                if (values[1] <= 0L) 0 else (values[0] * 100 / values[1]).toInt()
            }
            path.endsWith("gpufreq_var_dump") -> Regex("gpu_loading\\s*=\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull()
            else -> values[0].toInt()
        }
    }

    private fun devfreqGpuDirs(): List<File> = runCatching {
        File("/sys/class/devfreq").listFiles()?.filter { dir ->
            val name = dir.name.lowercase()
            name.contains("kgsl") || name.contains("gpu") || name.contains("mali") || name.contains("g3d") || name.contains("pvr")
        }.orEmpty()
    }.getOrDefault(emptyList())

    private fun hz(value: Long): Int = when {
        value > 10_000_000L -> (value / 1_000_000L).toInt()
        value > 10_000L -> (value / 1_000L).toInt()
        else -> value.toInt()
    }

    private fun nativeGpuPercent(): Int? = runCatching {
        org.lwjgl.glfw.CallbackBridge.getGpuBusyPercent()
    }.getOrNull()

    /** quantas telas estão mostrando o uso agora (o menu e o medidor flutuante podem estar abertos juntos) */
    private var gpuUsers = 0
    fun startGpu(context: Context) {
        if (!inGame) { WindowGpuTimer.start(context); return }
        if (gpuUsers++ == 0) runCatching { org.lwjgl.glfw.CallbackBridge.setGpuTimerEnabled(true) }
    }
    fun stopGpu() {
        if (!inGame) { WindowGpuTimer.stop(); return }
        if (gpuUsers > 0 && --gpuUsers == 0) runCatching { org.lwjgl.glfw.CallbackBridge.setGpuTimerEnabled(false) }
    }

    /** O jogo roda num processo só dele; fora dele quem usa a GPU é a tela do próprio Launcher. */
    private val inGame: Boolean by lazy {
        val name = if (Build.VERSION.SDK_INT >= 28) android.app.Application.getProcessName()
            else runCatching { File("/proc/self/cmdline").readText().trim('\u0000', ' ') }.getOrDefault("")
        name.substringAfter(':', "").startsWith("game")
    }

    /**
     * De onde vem o número, da fonte mais completa para a mais indireta:
     * 1. o uso do sistema em /sys, quando o aparelho deixa ler (a maioria não deixa mais);
     * 2. o tempo que a GPU gastou desenhando: o jogo mede no renderizador (gpu_timer.c), o Launcher mede na janela dele;
     * 3. a folga da GPU informada pelo Android 16 ou mais novo;
     * 4. a frequência da GPU em relação à máxima.
     */
    @Synchronized
    fun gpuReading(context: Context? = null): GpuReading {
        sysfsBusy()?.let { return GpuReading(it, null) }
        val drawn = if (inGame) nativeGpuPercent() else WindowGpuTimer.percent()
        if (drawn != null && drawn >= 0) return GpuReading(drawn.coerceIn(0, 100), null)
        context?.let { headroomPercent(it) }?.let { return GpuReading(it, null) }
        val clock = sysfsClock()
        if (clock.percent == null && clock.mhz == null && drawn == -1) return GpuReading(null, null, pending = true)
        return clock
    }

    private var headroomManager: SystemHealthManager? = null
    private var headroomOff = Build.VERSION.SDK_INT < 36
    private var headroomAt = 0L
    private var headroomLast: Int? = null

    /** Quanto da GPU está ocupada pela folga que o Android informa (100 = nenhuma folga). */
    private fun headroomPercent(context: Context): Int? {
        if (headroomOff || Build.VERSION.SDK_INT < 36) return null
        return try {
            val manager = headroomManager ?: (context.applicationContext.getSystemService(Context.SYSTEM_HEALTH_SERVICE) as SystemHealthManager).also { headroomManager = it }
            val now = SystemClock.elapsedRealtime()
            //pedir antes do intervalo mínimo devolve o valor velho
            if (headroomAt != 0L && now - headroomAt < manager.gpuHeadroomMinIntervalMillis) return headroomLast
            headroomAt = now
            val params = GpuHeadroomParams.Builder()
                .setCalculationType(GpuHeadroomParams.GPU_HEADROOM_CALCULATION_TYPE_AVERAGE)
                .setCalculationWindowMillis(1000)
                .build()
            val free = manager.getGpuHeadroom(params)
            if (!free.isNaN()) headroomLast = (100f - free).toInt().coerceIn(0, 100)
            headroomLast
        } catch (e: Throwable) {
            //o aparelho não informa a folga da GPU: não adianta perguntar de novo
            headroomOff = true
            null
        }
    }

    private fun sysfsBusy(): Int? {
        busyPaths.forEach { path ->
            val text = readText(path) ?: return@forEach
            parseBusy(path, text)?.let { return it.coerceIn(0, 100) }
        }
        devfreqGpuDirs().forEach { dir ->
            readText(File(dir, "load").path)?.let { text ->
                numbers(text).firstOrNull()?.let { return it.toInt().coerceIn(0, 100) }
            }
        }
        return null
    }

    private fun sysfsClock(): GpuReading {
        freqPairs.forEach { (curPath, maxPath) ->
            val cur = readText(curPath)?.let { numbers(it).firstOrNull() } ?: return@forEach
            val max = readText(maxPath)?.let { numbers(it).firstOrNull() }
            return GpuReading(max?.takeIf { it > 0 }?.let { (cur * 100 / it).toInt().coerceIn(0, 100) }, hz(cur))
        }
        devfreqGpuDirs().forEach { dir ->
            val cur = readText(File(dir, "cur_freq").path)?.let { numbers(it).firstOrNull() } ?: return@forEach
            val max = readText(File(dir, "max_freq").path)?.let { numbers(it).firstOrNull() }
            return GpuReading(max?.takeIf { it > 0 }?.let { (cur * 100 / it).toInt().coerceIn(0, 100) }, hz(cur))
        }
        return GpuReading(null, null)
    }
}

/**
 * Tempo de GPU gasto pela janela do Launcher (Android 12 ou mais novo): o sistema entrega a duração de cada quadro, e a soma
 * do último segundo vira a porcentagem. Vale fora do jogo.
 */
private object WindowGpuTimer {
    private class Frame(val at: Long, val ns: Long)
    private val frames = ArrayDeque<Frame>()
    private var users = 0
    private var since = 0L
    private var window: Window? = null
    private var measured = false
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        if (Build.VERSION.SDK_INT >= 31) {
            val ns = metrics.getMetric(FrameMetrics.GPU_DURATION)
            synchronized(frames) {
                if (ns > 0L) { measured = true; frames.addLast(Frame(SystemClock.elapsedRealtimeNanos(), ns)) }
            }
        }
    }
    private val handler by lazy { Handler(HandlerThread("cryo-gpu-frames").apply { start() }.looper) }

    /** na thread da tela */
    fun start(context: Context) {
        if (Build.VERSION.SDK_INT < 31) return
        val target = with(com.russoviller.cryogenic.ui.components.CryoInterface2) { context.activityOrNull() }?.window ?: return
        if (users++ > 0) return
        window = target
        synchronized(frames) { frames.clear(); since = SystemClock.elapsedRealtimeNanos() }
        runCatching { target.addOnFrameMetricsAvailableListener(listener, handler) }.onFailure { window = null }
    }

    fun stop() {
        if (Build.VERSION.SDK_INT < 31 || users == 0) return
        if (--users > 0) return
        window?.let { w -> runCatching { w.removeOnFrameMetricsAvailableListener(listener) } }
        window = null
    }

    /** null = este aparelho não informa; -1 = ainda juntando o primeiro segundo */
    fun percent(): Int? {
        if (window == null) return null
        synchronized(frames) {
            val now = SystemClock.elapsedRealtimeNanos()
            if (now - since < 900_000_000L) return -1
            while (frames.isNotEmpty() && now - frames.first().at > 1_000_000_000L) frames.removeFirst()
            if (!measured) return null
            return (frames.sumOf { it.ns } / 10_000_000L).toInt().coerceIn(0, 100)
        }
    }
}

@Composable
fun rememberGpuReading(enabled: Boolean): State<CryoUsageMonitor.GpuReading?> {
    val context = LocalContext.current
    return produceState<CryoUsageMonitor.GpuReading?>(null, enabled) {
        if (!enabled) {
            value = null
            return@produceState
        }
        CryoUsageMonitor.startGpu(context)
        try {
            while (true) {
                value = withContext(Dispatchers.IO) { CryoUsageMonitor.gpuReading(context) }
                delay(1000)
            }
        } finally {
            CryoUsageMonitor.stopGpu()
        }
    }
}

/**
 * Temperatura do aparelho em °C, pelo sensor da bateria: é o único que o Android deixa os apps lerem (os do processador só com root).
 * null = o aparelho não informa.
 */
fun deviceTemperature(context: android.content.Context): Float? {
    val now = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
    val tenths = now?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    return if (tenths in 1..900) tenths / 10f else null
}

@Composable
fun rememberTemperature(enabled: Boolean): State<Float?> {
    val context = LocalContext.current
    return produceState<Float?>(null, enabled) {
        if (!enabled) {
            value = null
            return@produceState
        }
        while (true) {
            value = withContext(Dispatchers.IO) { runCatching { deviceTemperature(context) }.getOrNull() }
            delay(2000)
        }
    }
}

@Composable
fun rememberUsagePercent(enabled: Boolean, reader: () -> Int?): State<Int?> =
    produceState<Int?>(null, enabled) {
        if (!enabled) {
            value = null
            return@produceState
        }
        while (true) {
            value = withContext(Dispatchers.IO) { reader() }
            delay(1000)
        }
    }
