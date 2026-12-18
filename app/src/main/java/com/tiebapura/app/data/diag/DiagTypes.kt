package com.tiebapura.app.data.diag

import org.json.JSONObject

/** 采集级别：标准（默认）/ 详细（对齐鸿蒙 `DiagLevel`） */
enum class DiagLevel { Standard, Detailed }

/** 标准容量（条）：约 0.8MB */
const val DIAG_CAP_STANDARD = 4000

/** 详细容量（条）：约 4MB */
const val DIAG_CAP_DETAILED = 20000

/** 单文件体积上限（20MB）：超出截断最旧 */
const val DIAG_MAX_BYTES = 20 * 1024 * 1024

/** 崩溃时随 crash log 追加的最近事件条数 */
const val DIAG_CRASH_SNAPSHOT_KEEP = 200

/** 开启后自动关闭（30 分钟） */
const val DIAG_AUTO_OFF_MS = 30 * 60 * 1000L

/** 单条事件体积估算（字节）：状态行与上限判断 */
const val DIAG_EVENT_EST_BYTES = 200

/** 事件类别（对齐鸿蒙 `DIAG_CAT_*`；`mem` 为 Android 侧 PSS 水位补充） */
const val DIAG_CAT_ENV = "env"
const val DIAG_CAT_SCENE = "scene"
const val DIAG_CAT_FRAME = "frame"
const val DIAG_CAT_REQ = "req"
const val DIAG_CAT_DATA = "data"
const val DIAG_CAT_IMG = "img"
const val DIAG_CAT_ERR = "err"
const val DIAG_CAT_UI = "ui"
const val DIAG_CAT_MEM = "mem"

/** 单条事件：`t` = 启动后相对毫秒（省体积）；`d` = `k=v&k=v` 预格式化字符串 */
data class DiagEvent(
    val t: Long,
    val cat: String,
    val n: String,
    val d: String? = null,
) {
    fun toJson(): String {
        val o = JSONObject()
        o.put("t", t)
        o.put("cat", cat)
        o.put("n", n)
        if (!d.isNullOrEmpty()) o.put("d", d)
        return o.toString()
    }
}
