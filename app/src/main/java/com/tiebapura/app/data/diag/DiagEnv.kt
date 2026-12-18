package com.tiebapura.app.data.diag

import android.content.Context
import android.os.Build
import com.tiebapura.app.ui.theme.FormFactor
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 诊断日志环境信息（对齐鸿蒙 `DiagEnv.ets`）：文件首行一次性输出；
 * 屏宽/高/密度用资源 DisplayMetrics 换算 dp；窗口宽高由页面通过 `updateWindow` 回填；
 * 形态判定复用 `FormFactor.of`（与全站同一套判定，不重复实现）。
 */
object DiagEnv {

    private var winW: Int = 0
    private var winH: Int = 0
    private val bootTs: Long = System.currentTimeMillis()
    private var screenW: Int = 0
    private var screenH: Int = 0
    private var density: Float = 0f
    private var appVer: String = ""
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun updateWindow(w: Float, h: Float) {
        if (w > 0f && h > 0f) {
            winW = w.roundToInt()
            winH = h.roundToInt()
        }
    }

    fun getWindowW(): Int = winW
    fun getWindowH(): Int = winH

    private fun ensureScreen(ctx: Context) {
        if (screenW > 0) return
        runCatching {
            val dm = ctx.resources.displayMetrics
            val d = if (dm.density > 0f) dm.density else 1f
            density = Math.round(d * 100f) / 100f
            screenW = (dm.widthPixels / d).roundToInt()
            screenH = (dm.heightPixels / d).roundToInt()
        }
    }

    private fun ensureAppVer(ctx: Context) {
        if (appVer.isNotEmpty()) return
        appVer = runCatching {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "unknown"
        }.getOrDefault("unknown")
    }

    /** 文件首行：环境 + dropped/level 元信息（单行合法 JSON） */
    fun headLine(dropped: Int, level: DiagLevel): String {
        val ctx = appContext
        if (ctx == null) {
            return JSONObject().put("dropped", dropped).put("level", level.ordinal).toString()
        }
        ensureScreen(ctx)
        ensureAppVer(ctx)
        val ff = runCatching { FormFactor.of(ctx, ctx.resources.configuration, null, false) }.getOrNull()
        val o = JSONObject()
        o.put("model", Build.MODEL ?: "")
        o.put("productModel", Build.DEVICE ?: "")
        o.put("api", Build.VERSION.SDK_INT)
        o.put("app", appVer)
        o.put("w", screenW)
        o.put("h", screenH)
        o.put("density", density.toDouble())
        o.put("winW", winW)
        o.put("winH", winH)
        o.put("landscape", winW > winH)
        o.put("wideBar", ff?.isWideBarDevice ?: false)
        o.put("wideForm", ff?.isWideFormDevice ?: false)
        o.put("largeFold", ff?.isLargeFoldDevice ?: false)
        o.put("bootTs", bootTs)
        o.put("dropped", dropped)
        o.put("level", level.ordinal)
        return o.toString()
    }
}
