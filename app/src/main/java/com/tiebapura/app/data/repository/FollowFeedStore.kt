package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.tiebapura.app.data.auth.AuthManager
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

/**
 * 关注动态「待展示池」引擎（对齐鸿蒙 `FollowFeedStore`）。
 *
 * 与推荐流的区别：推荐流是「服务端个性化分页」，关注流是**多吧聚合**——
 * 没有服务端游标，只能自己维护：**每吧游标 + 水位池 + 已消费去重**。
 *
 * 关键参数（与鸿蒙完全一致）
 * ```
 * POOL_CAP 200        待展示池上限
 * POOL_LOW 30         低水位：低于此值触发补货
 * POOL_HIGH 60        单次补货目标
 * BARS_PER_ROUND 5    每轮拉几个吧
 * BAR_RN 8            单吧单页条数
 * MAX_PAGE 10         单吧翻页深度上限（过深多为极旧库存）
 * CONSUMED_CAP 2000   已消费记录条数上限
 * CONSUMED_TTL 7 天   覆盖贴吧热帖复推周期
 * ```
 *
 * 补货策略：轮转拉「最久未拉且未翻尽」的吧；某吧翻到底就**回卷**（页码归 1 + `sort_type` 翻转），
 * 两个方向都翻尽才标记 exhausted；**连续 2 轮零进度即熔断**（视为枯竭，避免空转请求）。
 */
class FollowFeedStore {

    companion object {
        const val POOL_CAP = 200
        const val POOL_LOW = 30
        const val POOL_HIGH = 60
        const val BARS_PER_ROUND = 5
        const val BAR_RN = 8
        const val MAX_PAGE = 10
        const val CONSUMED_CAP = 2000
        const val CONSUMED_TTL_MS = 7L * 24 * 3600 * 1000

        private const val PREF = "follow_feed"
        private const val KEY_CONSUMED = "consumed_v1"
        private const val KEY_CURSORS = "cursors_v1"
    }

    /** 账号作用域：游标池与已消费去重都按账号隔离（M5 B1：换号不串关注池） */
    private fun scope(): String = AuthManager.userId.trim().ifEmpty { "guest" }
    private fun consumedKey(): String = "${KEY_CONSUMED}_${scope()}"
    private fun cursorsKey(): String = "${KEY_CURSORS}_${scope()}"

    private data class BarCursor(
        var page: Int = 1,
        var sortType: Int = 0,
        var rolled: Boolean = false,
        var exhausted: Boolean = false,
    )

    private var prefs: SharedPreferences? = null

    private val cursors = HashMap<String, BarCursor>()
    private val pool = ArrayList<HomeThread>()
    private val poolTids = HashSet<Long>()
    private val consumed = HashMap<Long, Long>()
    private val consumedQueue = ArrayDeque<Long>()

    private var bars: List<String> = emptyList()
    private var rrIndex = 0
    private var refilling = false
    private var zeroRounds = 0

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        loadConsumed()
        loadCursors()
    }

    fun setBars(names: List<String>) {
        val distinct = names.filter { it.isNotEmpty() }.distinct()
        if (distinct != bars) {
            bars = distinct
            rrIndex = 0
            zeroRounds = 0
        }
    }

    fun poolSize(): Int = pool.size
    fun poolLow(): Boolean = pool.size < POOL_LOW
    fun hasConsumed(tid: Long): Boolean = consumed.containsKey(tid)
    fun exhausted(): Boolean = bars.isNotEmpty() && bars.all { cursors[it]?.exhausted == true } && pool.isEmpty()

    fun markConsumed(list: List<HomeThread>) {
        val now = System.currentTimeMillis()
        for (t in list) {
            if (consumed.put(t.tid, now) == null) consumedQueue.addLast(t.tid)
        }
        trimConsumed(now)
        saveConsumed()
    }

    /** 从池头取 n 条（取出即计入「已消费」，保证下次不会再推） */
    fun take(n: Int): List<HomeThread> {
        if (pool.isEmpty()) return emptyList()
        val out = ArrayList<HomeThread>(minOf(n, pool.size))
        while (pool.isNotEmpty() && out.size < n) {
            val t = pool.removeAt(0)
            poolTids.remove(t.tid)
            out.add(t)
        }
        markConsumed(out)
        return out
    }

    /**
     * 补货到 [minTarget]（默认 POOL_HIGH=60）。
     * [fetch] 由宿主注入：`(吧名, 页码, sortType) -> 该页帖子`。
     */
    suspend fun refill(
        minTarget: Int = POOL_HIGH,
        fetch: suspend (bar: String, page: Int, sortType: Int) -> List<HomeThread>,
    ) {
        if (refilling || bars.isEmpty()) return
        refilling = true
        try {
            var rounds = 0
            while (pool.size < minTarget && rounds < 8 && zeroRounds < 2) {
                rounds++
                val batch = nextBars()
                if (batch.isEmpty()) break

                val results = coroutineScope {
                    batch.map { bar -> async { fetchBar(bar, fetch) } }.awaitAll()
                }

                var added = 0
                for (list in results) {
                    for (t in list) {
                        if (t.tid <= 0) continue
                        if (consumed.containsKey(t.tid)) continue
                        if (!poolTids.add(t.tid)) continue
                        pool.add(t)
                        added++
                    }
                }
                if (pool.size > POOL_CAP) {
                    while (pool.size > POOL_CAP) {
                        val drop = pool.removeAt(pool.size - 1)
                        poolTids.remove(drop.tid)
                    }
                }
                zeroRounds = if (added == 0) zeroRounds + 1 else 0
            }
            saveCursors()
        } finally {
            refilling = false
        }
    }

    // ---------------------------------------------------------------- 内部

    /** 轮转取 BARS_PER_ROUND 个「未翻尽」的吧 */
    private fun nextBars(): List<String> {
        val alive = bars.filter { cursors[it]?.exhausted != true }
        if (alive.isEmpty()) return emptyList()
        val out = ArrayList<String>(BARS_PER_ROUND)
        var guard = 0
        while (out.size < BARS_PER_ROUND && guard < alive.size * 2) {
            val bar = alive[rrIndex % alive.size]
            rrIndex++
            guard++
            if (!out.contains(bar)) out.add(bar)
        }
        return out
    }

    private suspend fun fetchBar(
        bar: String,
        fetch: suspend (String, Int, Int) -> List<HomeThread>,
    ): List<HomeThread> {
        val cursor = cursors.getOrPut(bar) { BarCursor() }
        if (cursor.exhausted) return emptyList()

        val list = runCatching { fetch(bar, cursor.page, cursor.sortType) }.getOrNull().orEmpty()

        if (list.isEmpty()) {
            advanceCursor(cursor, empty = true)
            return emptyList()
        }
        advanceCursor(cursor, empty = false)
        return list.take(BAR_RN)
    }

    /** 翻页推进 + 翻尽回卷（页码归 1、sort 翻转；两个方向都翻尽才 exhausted） */
    private fun advanceCursor(cursor: BarCursor, empty: Boolean) {
        if (!empty) {
            cursor.page++
        }
        if (cursor.page > MAX_PAGE || (empty && cursor.page > MAX_PAGE)) {
            // 回卷
            if (cursor.rolled) {
                cursor.exhausted = true
            } else {
                cursor.rolled = true
                cursor.page = 1
                cursor.sortType = 1 - cursor.sortType
            }
        }
    }

    private fun trimConsumed(now: Long) {
        // 条数上限
        while (consumedQueue.size > CONSUMED_CAP) {
            val old = consumedQueue.removeFirst()
            consumed.remove(old)
        }
        // TTL：从队头清理过期（队列按写入时间有序）
        while (consumedQueue.isNotEmpty()) {
            val head = consumedQueue.first()
            val ts = consumed[head] ?: break
            if (now - ts <= CONSUMED_TTL_MS) break
            consumedQueue.removeFirst()
            consumed.remove(head)
        }
    }

    private fun loadConsumed() {
        val raw = prefs?.getString(consumedKey(), null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            val now = System.currentTimeMillis()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val tid = o.optLong("t", 0)
                val ts = o.optLong("s", 0)
                if (tid <= 0 || now - ts > CONSUMED_TTL_MS) continue
                if (consumed.put(tid, ts) == null) consumedQueue.addLast(tid)
            }
            trimConsumed(now)
        }
    }

    private fun saveConsumed() {
        val p = prefs ?: return
        runCatching {
            val arr = JSONArray()
            for (tid in consumedQueue) {
                val ts = consumed[tid] ?: continue
                arr.put(JSONObject().put("t", tid).put("s", ts))
            }
            p.edit().putString(consumedKey(), arr.toString()).apply()
        }
    }

    private fun loadCursors() {
        val raw = prefs?.getString(cursorsKey(), null) ?: return
        runCatching {
            val obj = JSONObject(raw)
            obj.keys().forEach { bar ->
                val o = obj.optJSONObject(bar) ?: return@forEach
                cursors[bar] = BarCursor(
                    page = o.optInt("p", 1).coerceIn(1, MAX_PAGE),
                    sortType = o.optInt("s", 0).coerceIn(0, 1),
                    rolled = o.optBoolean("r", false),
                    exhausted = o.optBoolean("e", false),
                )
            }
        }
    }

    private fun saveCursors() {
        val p = prefs ?: return
        runCatching {
            val obj = JSONObject()
            cursors.forEach { (bar, c) ->
                obj.put(
                    bar,
                    JSONObject()
                        .put("p", c.page)
                        .put("s", c.sortType)
                        .put("r", c.rolled)
                        .put("e", c.exhausted),
                )
            }
            p.edit().putString(cursorsKey(), obj.toString()).apply()
        }
    }
}
