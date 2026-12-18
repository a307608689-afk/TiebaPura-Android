package com.tiebapura.app.data.diag

/**
 * 诊断日志环形缓冲（对齐鸿蒙 `DiagRecorder.ets`）：
 * - 固定长度数组 + 写指针，push O(1)（不用 shift/slice）；
 * - 满了覆盖最旧并累计 dropped（导出时写进 env 首行，便于判断是否被截断）；
 * - 运行期**不落盘**，只在导出 / 崩溃快照时序列化；
 * - 所有入口 `@Synchronized`：网络回调（IO 线程）/ 帧回调（主线程）/ 页面事件会并发写入。
 */
class DiagRecorder {

    private var buf: Array<DiagEvent?> = arrayOfNulls(DIAG_CAP_STANDARD)
    private var cap: Int = DIAG_CAP_STANDARD
    private var head: Int = 0
    private var count: Int = 0
    private var droppedCount: Int = 0
    private var t0: Long = System.currentTimeMillis()

    @Synchronized
    fun reset(cap: Int) {
        this.cap = cap.coerceAtLeast(1)
        buf = arrayOfNulls(this.cap)
        head = 0
        count = 0
        droppedCount = 0
        t0 = System.currentTimeMillis()
    }

    /** 调整容量（切换级别）：保留已有数据，只改后续上限；新容量小于当前条数时保留最近 cap 条 */
    @Synchronized
    fun setCap(cap: Int) {
        val next = cap.coerceAtLeast(1)
        if (next == this.cap) return
        val all = snapshotLocked()
        val keep = minOf(all.size, next)
        val tail = all.subList(all.size - keep, all.size)
        this.cap = next
        buf = arrayOfNulls(this.cap)
        for (i in 0 until keep) buf[i] = tail[i]
        count = keep
        head = keep % this.cap
    }

    @Synchronized
    fun push(cat: String, n: String, d: String? = null) {
        val ev = DiagEvent(System.currentTimeMillis() - t0, cat, n, d?.takeIf { it.isNotEmpty() })
        if (count < cap) {
            buf[count] = ev
            count++
            head = count % cap
        } else {
            buf[head] = ev
            head = (head + 1) % cap
            droppedCount++
        }
    }

    @Synchronized
    fun snapshot(): List<DiagEvent> = snapshotLocked()

    private fun snapshotLocked(): List<DiagEvent> {
        val out = ArrayList<DiagEvent>(count)
        if (count < cap) {
            for (i in 0 until count) buf[i]?.let { out.add(it) }
            return out
        }
        for (i in 0 until count) buf[(head + i) % cap]?.let { out.add(it) }
        return out
    }

    /** 最近 keep 条（崩溃快照用） */
    @Synchronized
    fun tail(keep: Int): List<DiagEvent> {
        val all = snapshotLocked()
        return if (all.size <= keep) all else all.subList(all.size - keep, all.size).toList()
    }

    @Synchronized
    fun size(): Int = count

    /** 体积估算（字节） */
    @Synchronized
    fun byteSize(): Long = count.toLong() * DIAG_EVENT_EST_BYTES

    @Synchronized
    fun dropped(): Int = droppedCount

    @Synchronized
    fun clear() {
        reset(cap)
    }

    /** 序列化为 JSONL：首行环境，后续每行一条事件 */
    @Synchronized
    fun toJsonl(headEnv: String): String {
        val sb = StringBuilder()
        sb.append(headEnv).append('\n')
        for (ev in snapshotLocked()) sb.append(ev.toJson()).append('\n')
        return sb.toString()
    }

    /** 只序列化事件（崩溃快照追加到 crash log 用，不带 env） */
    fun eventsToJsonl(events: List<DiagEvent>): String {
        if (events.isEmpty()) return ""
        val sb = StringBuilder()
        for (ev in events) sb.append(ev.toJson()).append('\n')
        return sb.toString()
    }
}
