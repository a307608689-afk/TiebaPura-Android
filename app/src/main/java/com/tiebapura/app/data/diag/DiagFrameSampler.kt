package com.tiebapura.app.data.diag

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import kotlin.math.roundToInt

/**
 * 诊断日志帧采样（对齐鸿蒙 `DiagFrameSampler.ets`，Android 版）：
 * 用 `Window.addOnFrameMetricsAvailableListener`（API 24+）读取每帧 `TOTAL_DURATION`：
 * - 基准帧时长按设备刷新率算（`base = 1000 / refreshRate`），不写死 16.7ms；
 * - 长帧阈值 = base × 2（60Hz → 33.3ms，120Hz → 16.7ms）；
 * - 标准级别：只记长帧（每秒最多 5 条，防连续掉帧刷爆缓冲）；
 * - 详细级别：额外记每秒聚合（帧数 / 长帧数 / 最大帧耗时）；
 * - 关闭时 `stop`，回调不留后台开销。
 *
 * 依赖方向：本类不 import DiagBeacon，由 DiagBeacon 注入 sink 与场景标签。
 */
class DiagFrameSampler(
    private val onLong: (ms: Int, scene: String, run: Int) -> Unit,
    private val onStat: (frames: Int, longCount: Int, maxMs: Int) -> Unit,
    private val sceneOf: () -> String,
) {

    companion object {
        private const val LONG_FRAME_BUDGET_PER_SEC = 5
    }

    private var window: Window? = null
    private var handler: Handler? = null
    private var listener: Window.OnFrameMetricsAvailableListener? = null
    private var baseMs: Double = 1000.0 / 60.0
    private var longMs: Double = baseMs * 2
    private var run: Int = 0
    private var secStart: Long = 0
    private var secFrames: Int = 0
    private var secLong: Int = 0
    private var secMaxMs: Double = 0.0
    private var longBudget: Int = LONG_FRAME_BUDGET_PER_SEC
    private var verbose: Boolean = false

    fun setVerbose(on: Boolean) {
        verbose = on
    }

    /** 绑定 Window 并开始采样（已启动则忽略） */
    fun start(win: Window) {
        if (window != null) return
        runCatching {
            if (Build.VERSION.SDK_INT < 24) return
            val wm = win.context.getSystemService(android.content.Context.WINDOW_SERVICE) as? android.view.WindowManager
            @Suppress("DEPRECATION")
            val hz = runCatching { wm?.defaultDisplay?.refreshRate ?: 60f }.getOrDefault(60f)
            val safeHz = if (hz > 0f) hz else 60f
            baseMs = 1000.0 / safeHz
            longMs = baseMs * 2
            val h = Handler(Looper.getMainLooper())
            val l = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                onFrame(metrics)
            }
            win.addOnFrameMetricsAvailableListener(l, h)
            window = win
            handler = h
            listener = l
            run = 0
            secStart = 0
            secFrames = 0
            secLong = 0
            secMaxMs = 0.0
            longBudget = LONG_FRAME_BUDGET_PER_SEC
        }
    }

    fun stop(win: Window? = null) {
        val w = window ?: return
        if (win != null && win !== w) return
        window = null
        val l = listener
        listener = null
        val h = handler
        handler = null
        run = 0
        if (l != null) {
            runCatching { w.removeOnFrameMetricsAvailableListener(l) }
        }
    }

    private fun onFrame(metrics: FrameMetrics) {
        val ns = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        val ms = ns / 1_000_000.0
        secFrames++
        if (ms > secMaxMs) secMaxMs = ms
        if (ms > longMs) {
            run++
            secLong++
            if (longBudget > 0) {
                longBudget--
                runCatching { onLong(ms.roundToInt().coerceAtLeast(0), sceneOf(), run) }
            }
        } else {
            run = 0
        }
        val now = SystemClock.uptimeMillis()
        if (secStart == 0L) {
            secStart = now
            return
        }
        if (now - secStart >= 1000L) {
            if (verbose && secFrames > 0) {
                runCatching { onStat(secFrames, secLong, secMaxMs.roundToInt()) }
            }
            secStart = now
            secFrames = 0
            secLong = 0
            secMaxMs = 0.0
            longBudget = LONG_FRAME_BUDGET_PER_SEC
        }
    }
}
