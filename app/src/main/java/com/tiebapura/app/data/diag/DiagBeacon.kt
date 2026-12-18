package com.tiebapura.app.data.diag

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.Window
import com.tiebapura.app.data.SettingsStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 诊断日志统一门面（对齐鸿蒙 `common/diag/DiagBeacon.ets`，§18.5.9）。
 *
 * 铁律：
 * - 所有入口首行 `if (!enabled) return` —— 关闭时零开销，且不拼字符串；
 * - 运行期不落盘（只在 `peekJsonl` / 崩溃快照时做同步序列化）；
 * - 崩溃链路不在这里注册未捕获异常处理器：由 `TiebaApp` 统一安装，这里只提供 `error()` / `crashSnapshot()`。
 */
object DiagBeacon {

    private val recorder = DiagRecorder()

    @Volatile
    private var enabledFlag = false

    @Volatile
    private var levelFlag = DiagLevel.Standard

    private var appCtx: Context? = null
    private var inited = false
    private var autoOffAt = 0L
    private var autoOffGen = 0
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** 当前页面标签（由 `scene/enter` 维护），供长帧事件归因 */
    private var lastPage: String = ""
    private var frameSampler: DiagFrameSampler? = null
    private var hostWindow: Window? = null
    private var lastExportTs: String = ""

    val enabled: Boolean
        get() = enabledFlag

    val level: DiagLevel
        get() = levelFlag

    private fun capOf(level: DiagLevel): Int =
        if (level == DiagLevel.Detailed) DIAG_CAP_DETAILED else DIAG_CAP_STANDARD

    /** 应用启动调用一次（`TiebaApp.onCreate`）：只读开关/级别、复位缓冲；已开启则恢复自动关闭与帧采样 */
    fun init(context: Context) {
        if (inited) return
        inited = true
        try {
            val app = context.applicationContext
            appCtx = app
            DiagEnv.init(app)
            levelFlag = if (SettingsStore.diagLevel() == "detail") DiagLevel.Detailed else DiagLevel.Standard
            enabledFlag = SettingsStore.diagEnabled()
            lastExportTs = SettingsStore.diagLastExport()
            recorder.reset(capOf(levelFlag))
            if (enabledFlag) {
                armAutoOff()
                scene("start", "level=${levelFlag.ordinal}")
                syncFrameSampler()
            }
        } catch (_: Throwable) {
            // 初始化失败不影响启动
        }
    }

    /** 30 分钟自动关闭 */
    private fun armAutoOff() {
        autoOffAt = System.currentTimeMillis() + DIAG_AUTO_OFF_MS
        val gen = ++autoOffGen
        mainHandler.postDelayed({
            if (enabledFlag && gen == autoOffGen && System.currentTimeMillis() >= autoOffAt) {
                setEnabled(false, true)
            }
        }, DIAG_AUTO_OFF_MS + 500L)
    }

    /** 开关（持久化 + 立即生效）；`byAutoOff` 区分自动关闭带来的 `stop` 事件标记 */
    fun setEnabled(on: Boolean, byAutoOff: Boolean = false) {
        if (on == enabledFlag) {
            SettingsStore.setDiagEnabled(on)
            return
        }
        if (on) {
            enabledFlag = true
            recorder.reset(capOf(levelFlag))
            armAutoOff()
            scene("start", "level=${levelFlag.ordinal}auto=${if (byAutoOff) 1 else 0}")
        } else {
            scene("stop", if (byAutoOff) "autoOff=1" else null)
            enabledFlag = false
        }
        syncFrameSampler()
        SettingsStore.setDiagEnabled(on)
    }

    /** 级别切换：保留已有数据，只改后续上限 */
    fun setLevel(level: DiagLevel) {
        levelFlag = level
        recorder.setCap(capOf(level))
        frameSampler?.setVerbose(level == DiagLevel.Detailed)
        SettingsStore.setDiagLevel(if (level == DiagLevel.Detailed) "detail" else "standard")
    }

    // ===== 写入入口（全部首行短路）=====

    fun scene(n: String, d: String? = null) {
        if (!enabledFlag) return
        // 维护页面标签（供长帧归因）：从 `enter` 事件的 `page=` 里取
        if (n == "enter" && d != null) {
            val idx = d.indexOf("page=")
            if (idx >= 0) {
                val rest = d.substring(idx + 5)
                val end = rest.indexOf('&')
                lastPage = if (end > 0) rest.substring(0, end) else rest
            }
            // 内存水位（仅详细级别，页面进入时一次）
            if (levelFlag == DiagLevel.Detailed) {
                val pssKb = readPssKb()
                if (pssKb > 0) {
                    recorder.push(DIAG_CAT_MEM, "pss", "kb=$pssKb&page=${esc(lastPage)}")
                }
            }
        }
        recorder.push(DIAG_CAT_SCENE, n, d)
    }

    fun event(cat: String, n: String, d: String? = null) {
        if (!enabledFlag) return
        recorder.push(cat, n, d)
    }

    fun error(msg: String, stack: String) {
        if (!enabledFlag) return
        val brief = if (stack.length > 600) stack.substring(0, 600) else stack
        recorder.push(DIAG_CAT_ERR, "js", "msg=${esc(msg)}&stack=${esc(brief)}")
    }

    /** 窗口尺寸回填（页面 onSizeChanged 调用；关闭时零成本） */
    fun updateWindow(w: Float, h: Float) {
        if (!enabledFlag) return
        DiagEnv.updateWindow(w, h)
    }

    /** `k=v` 值里的分隔符转义（避免破坏解析） */
    fun esc(v: String): String =
        v.replace("&", " ").replace("=", ":").replace("\n", " ")

    private fun readPssKb(): Int = runCatching {
        val ctx = appCtx ?: return@runCatching 0
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching 0
        val infos = am.getProcessMemoryInfo(intArrayOf(Process.myPid())) ?: return@runCatching 0
        infos.firstOrNull()?.totalPss ?: 0
    }.getOrDefault(0)

    // ===== 帧采样 =====

    private fun sceneTag(): String {
        val page = if (lastPage.isNotEmpty()) lastPage else "unknown"
        return "$page/idle"
    }

    /** 绑定 Activity 窗口：开启诊断时启动帧采样，关闭时立即注销回调 */
    fun attachWindow(win: Window) {
        hostWindow = win
        if (enabledFlag) syncFrameSampler()
    }

    fun detachWindow(win: Window) {
        if (hostWindow === win) {
            frameSampler?.stop(win)
            hostWindow = null
        }
    }

    private fun syncFrameSampler() {
        if (enabledFlag) {
            val s = frameSampler ?: DiagFrameSampler(
                onLong = { ms, scene, run ->
                    recorder.push(DIAG_CAT_FRAME, "long", "ms=$ms&scene=${esc(scene)}&run=$run")
                },
                onStat = { frames, longCount, maxMs ->
                    recorder.push(DIAG_CAT_FRAME, "stat", "frames=$frames&long=$longCount&max=$maxMs")
                },
                sceneOf = { sceneTag() },
            ).also { frameSampler = it }
            s.setVerbose(levelFlag == DiagLevel.Detailed)
            val w = hostWindow
            if (w != null) s.start(w)
        } else {
            frameSampler?.stop()
        }
    }

    // ===== 读取 =====

    /** 当前缓冲条数 */
    fun size(): Int = recorder.size()

    /** 当前缓冲字节数（估算） */
    fun byteSize(): Long = recorder.byteSize()

    fun dropped(): Int = recorder.dropped()

    fun lastExport(): String = lastExportTs

    /** 清除全部缓冲（不关开关） */
    fun clear() {
        recorder.reset(capOf(levelFlag))
    }

    // ===== 崩溃快照（供 TiebaApp 同步调用） =====

    /** 最近 N 条事件的 JSONL 文本（不含 env）；关闭时返回空串 */
    fun crashSnapshot(): String {
        if (!enabledFlag) return ""
        return runCatching {
            recorder.eventsToJsonl(recorder.tail(DIAG_CRASH_SNAPSHOT_KEEP))
        }.getOrDefault("")
    }

    // ===== 导出 =====

    /**
     * 生成 JSONL 文本但**不清空缓冲**（供 UI 先走 SAF Picker，写盘成功后再 `consume()`）；
     * 空缓冲返回空串（避免生成「只有 env 行」的伪日志）。
     */
    fun peekJsonl(): String {
        val events = recorder.size()
        if (events == 0) return ""
        // 记录本次导出本身（文件里至少有这一条，也能看出导出时的缓冲规模）
        recorder.push(DIAG_CAT_SCENE, "export", "size=$events&level=${levelFlag.ordinal}")
        val head = DiagEnv.headLine(recorder.dropped(), levelFlag)
        var content = recorder.toJsonl(head)
        if (content.toByteArray(Charsets.UTF_8).size > DIAG_MAX_BYTES) {
            val all = recorder.snapshot()
            val keep = maxOf(100, all.size / 2)
            val tail = if (all.size > keep) all.subList(all.size - keep, all.size) else all
            content = head + "\n" + recorder.eventsToJsonl(tail)
        }
        return content
    }

    /** 写盘成功后调用：清空缓冲 + 记录导出时间 + 清崩溃待提示标记 */
    fun consume() {
        val ts = stamp()
        lastExportTs = ts
        runCatching { SettingsStore.setDiagLastExport(ts) }
        recorder.reset(capOf(levelFlag))
        clearCrashPending()
    }

    /** 上次异常退出待提示文案（格式化时间；无则空串） */
    suspend fun readCrashPending(): String {
        val raw = runCatching { SettingsStore.diagCrashPending() }.getOrDefault("")
        if (raw.isEmpty()) return ""
        val ms = raw.toLongOrNull() ?: return raw
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))
        }.getOrDefault(raw)
    }

    fun clearCrashPending() {
        runCatching { SettingsStore.setDiagCrashPending("") }
    }

    /** 导出文件名（供 Picker 预填）：`diag_YYYYMMDD_HHmmss.jsonl` */
    fun suggestFileName(): String = "diag_${stamp()}.jsonl"

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
}
