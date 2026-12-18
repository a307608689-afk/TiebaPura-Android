package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.sync.FavSyncManager
import org.json.JSONArray
import org.json.JSONObject

/** 内置「未分类」分类 ID */
const val CATEGORY_DEFAULT_ID = "default"

/** 内置「全部」伪分类 ID（纯 UI 档位：= 全量收藏贴，不落库、不可改名/删除/拖拽，不作为移入目标） */
const val CATEGORY_ALL_ID = "__all__"

/** 排序模式（对齐上游 SortMode；默认 3 = 最新添加） */
enum class FavSortMode(val value: Int, val label: String) {
    NAME_ASC(0, "名称正序"),
    NAME_DESC(1, "名称倒序"),
    TIME_ASC(2, "最早添加"),
    TIME_DESC(3, "最新添加"),
    CUSTOM(4, "自定义排序");

    companion object {
        fun from(value: Int): FavSortMode = entries.firstOrNull { it.value == value } ?: TIME_DESC
    }
}

data class FavCategory(
    val id: String,
    val name: String,
    val icon: String = "📁",
    val cover: String = "",
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    /** 同步 LWW 时间戳（仅同步层读；旧数据缺省回落 createdAt） */
    val u: Long = 0L,
)

data class CategoryMapping(
    val tid: String,
    val categoryId: String,
    val forumName: String,
    val addedAt: Long,
    /** 同步 LWW 时间戳（仅同步层读；旧数据缺省回落 addedAt） */
    val u: Long = 0L,
)

data class PinRecord(val id: String, val pinnedAt: Long)

data class CategoryRemovalResult(
    val categories: List<FavCategory>,
    val mappings: List<CategoryMapping>,
)

/** 备份文件 folder 条目（schema：threads[].pid 可空字符串，导入侧容错） */
data class BackupFolder(
    val id: String,
    val name: String,
    val cover: String,
    val createdAt: Long,
    val threads: List<BackupThread>,
)

data class BackupThread(val tid: String, val pid: String, val addedAt: Long)

data class BackupImportSummary(val added: Int, val merged: Int, val skipped: Int)

/**
 * 收藏模块本地存储（SharedPreferences 承载，按 accountId 分键，多账号隔离）。
 *
 * **存储键名严格对齐 `docs/01-spec/收藏分类坚果云同步方案.md`**（M5 接 WebDAV 时直接读写同一套存储，零返工）：
 * - `favorite_custom_folder_{accountId}` / `favorite_custom_mapping_{accountId}`
 * - `favorite_pin_folder_{accountId}` / `favorite_pin_thread_{accountId}`
 * - `favorite_sort_mode_{accountId}` / `favorite_custom_thread_order_{accountId}`
 * - `favorite_collect_ts_{accountId}`（不同步，纯本地痕迹）
 * - 伴随时间戳键 `favorite_sync_sort_ts_{accountId}` / `favorite_sync_order_ts_{accountId}`（仅同步层读；
 *   B0 起与鸿蒙同名，旧键 `sync_sort_ts_` / `sync_order_ts_` 在 [init] 内自动迁移）
 *
 * 对齐鸿蒙 `FavoriteStore.ets` 的方法面与校验口径（含备份增量合并 `importBackup`）。
 */
object FavoriteStore {

    private const val PREF = "favorite_store"
    private const val KEY_PIN_FOLDER = "favorite_pin_folder"
    private const val KEY_PIN_THREAD = "favorite_pin_thread"
    private const val KEY_CATEGORY = "favorite_custom_folder"
    private const val KEY_MAPPING = "favorite_custom_mapping"
    private const val KEY_SORT_MODE = "favorite_sort_mode"
    private const val KEY_COLLECT_TS = "favorite_collect_ts"
    private const val KEY_THREAD_ORDER = "favorite_custom_thread_order"
    private const val KEY_SYNC_ORDER_TS = "favorite_sync_order_ts"
    private const val KEY_SYNC_SORT_TS = "favorite_sync_sort_ts"

    private var prefs: SharedPreferences? = null

    /** 写操作版本号（Compose state）：同步引擎写回后收藏页据此重读元数据 */
    var revision by mutableIntStateOf(0)
        private set

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun bumpRevision() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            revision++
        } else {
            mainHandler.post { revision++ }
        }
    }

    /** 数据变更通知（B9 同步防抖；未启用时 FavSyncManager 内部短路） */
    private fun notifySync() {
        runCatching { FavSyncManager.notifyDataChanged() }
    }

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs = sp
        migrateLegacySyncKeys(sp)
    }

    /** 旧版伴随时间戳键 `sync_sort_ts_{uid}` / `sync_order_ts_{uid}` → 鸿蒙同名键（幂等） */
    private fun migrateLegacySyncKeys(sp: SharedPreferences) {
        val all = sp.all
        val e = sp.edit()
        var dirty = false
        for ((k, v) in all) {
            if (v !is String) continue
            if (k.startsWith("sync_sort_ts_")) {
                val nu = "favorite_sync_sort_ts_" + k.removePrefix("sync_sort_ts_")
                if (!all.containsKey(nu)) e.putString(nu, v)
                e.remove(k)
                dirty = true
            } else if (k.startsWith("sync_order_ts_")) {
                val nu = "favorite_sync_order_ts_" + k.removePrefix("sync_order_ts_")
                if (!all.containsKey(nu)) e.putString(nu, v)
                e.remove(k)
                dirty = true
            }
        }
        if (dirty) e.apply()
    }

    private fun p(): SharedPreferences? = prefs

    private fun put(accountId: String, prefix: String, value: String) {
        if (accountId.isEmpty()) return
        p()?.edit()?.putString("${prefix}_$accountId", value)?.apply()
    }

    private fun get(accountId: String, prefix: String): String? {
        if (accountId.isEmpty()) return null
        return p()?.getString("${prefix}_$accountId", null)
    }

    // ===== 置顶 =====

    private fun loadPins(accountId: String, key: String): List<PinRecord> {
        val raw = get(accountId, key) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<PinRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isEmpty()) continue
                out.add(PinRecord(id, o.optLong("pinnedAt", 0L)))
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun savePins(accountId: String, key: String, list: List<PinRecord>) {
        if (accountId.isEmpty()) return
        val arr = JSONArray()
        for (pin in list) {
            arr.put(JSONObject().put("id", pin.id).put("pinnedAt", pin.pinnedAt))
        }
        put(accountId, key, arr.toString())
    }

    fun loadPinnedFolders(accountId: String): List<PinRecord> = loadPins(accountId, KEY_PIN_FOLDER)

    fun loadPinnedThreads(accountId: String): List<PinRecord> = loadPins(accountId, KEY_PIN_THREAD)

    fun savePinnedFolders(accountId: String, list: List<PinRecord>) = savePins(accountId, KEY_PIN_FOLDER, list)

    fun savePinnedThreads(accountId: String, list: List<PinRecord>) = savePins(accountId, KEY_PIN_THREAD, list)

    private fun togglePin(accountId: String, key: String, id: String, pinned: Boolean): List<PinRecord> {
        val list = loadPins(accountId, key).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (pinned) {
            val rec = PinRecord(id, System.currentTimeMillis())
            if (idx < 0) list.add(rec) else list[idx] = rec
        } else if (idx >= 0) {
            list.removeAt(idx)
        }
        return list
    }

    /** 置顶/取消置顶收纳夹，返回更新后的列表 */
    fun setFolderPinned(accountId: String, forumName: String, pinned: Boolean): List<PinRecord> {
        val list = togglePin(accountId, KEY_PIN_FOLDER, forumName, pinned)
        savePinnedFolders(accountId, list)
        notifySync()
        return list
    }

    /** 置顶/取消置顶帖子，返回更新后的列表 */
    fun setThreadPinned(accountId: String, tid: String, pinned: Boolean): List<PinRecord> {
        val list = togglePin(accountId, KEY_PIN_THREAD, tid, pinned)
        savePinnedThreads(accountId, list)
        notifySync()
        return list
    }

    // ===== 自定义分类 =====

    /** 读取自定义分类列表（不含内置 default，由 UI 组装）；兼容旧数据缺 cover 字段 */
    fun loadCategories(accountId: String): List<FavCategory> {
        val raw = get(accountId, KEY_CATEGORY) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FavCategory>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isEmpty()) continue
                out.add(
                    FavCategory(
                        id = id,
                        name = o.optString("name"),
                        icon = o.optString("icon", "📁").ifEmpty { "📁" },
                        cover = if (o.has("cover") && !o.isNull("cover")) o.optString("cover", "") else "",
                        sortOrder = o.optInt("sortOrder", i + 1),
                        createdAt = o.optLong("createdAt", 0L),
                        u = o.optLong("u", 0L).takeIf { it > 0 } ?: o.optLong("createdAt", 0L),
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun saveCategories(accountId: String, list: List<FavCategory>) {
        if (accountId.isEmpty()) return
        val arr = JSONArray()
        for (c in list) {
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("icon", c.icon)
                    .put("cover", c.cover)
                    .put("sortOrder", c.sortOrder)
                    .put("createdAt", c.createdAt)
                    .put("u", c.u),
            )
        }
        put(accountId, KEY_CATEGORY, arr.toString())
    }

    private fun newCategoryId(existing: Set<String>): String {
        var id: String
        do {
            id = "cat_${System.currentTimeMillis()}_${(0..999).random()}"
        } while (existing.contains(id))
        return id
    }

    /** 新增分类，返回更新后的自定义列表 */
    fun addCategory(accountId: String, name: String, icon: String = "📁"): List<FavCategory> {
        val list = loadCategories(accountId).toMutableList()
        val now = System.currentTimeMillis()
        list.add(
            FavCategory(
                id = newCategoryId(list.map { it.id }.toSet()),
                name = name.trim(),
                icon = icon.ifEmpty { "📁" },
                cover = "",
                sortOrder = list.size + 1,
                createdAt = now,
                u = now,
            ),
        )
        saveCategories(accountId, list)
        notifySync()
        return list
    }

    fun renameCategory(accountId: String, id: String, name: String): List<FavCategory> {
        val list = loadCategories(accountId).map {
            if (it.id == id) it.copy(name = name.trim(), u = System.currentTimeMillis()) else it
        }
        saveCategories(accountId, list)
        notifySync()
        return list
    }

    /** 拖拽排序持久化（ordered 为 UI 完整顺序，重写 sortOrder 1..n；全部条目 u 刷新=本端排序意图覆盖远端） */
    fun reorderCategories(accountId: String, ordered: List<FavCategory>): List<FavCategory> {
        val now = System.currentTimeMillis()
        val next = ordered.mapIndexed { i, c -> c.copy(sortOrder = i + 1, u = now) }
        saveCategories(accountId, next)
        notifySync()
        return next
    }

    /** 更新分类封面（cover 为空串表示移除） */
    fun updateCategoryCover(accountId: String, id: String, cover: String): List<FavCategory> {
        val list = loadCategories(accountId).map {
            if (it.id == id) it.copy(cover = cover, u = System.currentTimeMillis()) else it
        }
        saveCategories(accountId, list)
        notifySync()
        return list
    }

    /** 删除分类（级联删除其下映射） */
    fun removeCategory(accountId: String, id: String): CategoryRemovalResult {
        val categories = loadCategories(accountId).filter { it.id != id }
        saveCategories(accountId, categories)
        val mappings = loadMappings(accountId).filter { it.categoryId != id }
        saveMappings(accountId, mappings)
        notifySync()
        return CategoryRemovalResult(categories, mappings)
    }

    // ===== 帖↔分类映射 =====

    fun loadMappings(accountId: String): List<CategoryMapping> {
        val raw = get(accountId, KEY_MAPPING) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<CategoryMapping>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val tid = o.optString("tid")
                val categoryId = o.optString("categoryId")
                if (tid.isEmpty() || categoryId.isEmpty()) continue
                out.add(
                    CategoryMapping(
                        tid = tid,
                        categoryId = categoryId,
                        forumName = o.optString("forumName", ""),
                        addedAt = o.optLong("addedAt", 0L),
                        u = o.optLong("u", 0L).takeIf { it > 0 } ?: o.optLong("addedAt", 0L),
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun saveMappings(accountId: String, list: List<CategoryMapping>) {
        if (accountId.isEmpty()) return
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject()
                    .put("tid", m.tid)
                    .put("categoryId", m.categoryId)
                    .put("forumName", m.forumName)
                    .put("addedAt", m.addedAt)
                    .put("u", m.u),
            )
        }
        put(accountId, KEY_MAPPING, arr.toString())
    }

    /** 将帖子移入/移出分类（categoryId='default' 即移出到未分类） */
    fun setThreadCategory(accountId: String, tid: String, forumName: String, categoryId: String): List<CategoryMapping> =
        setThreadCategories(
            accountId, tid, forumName,
            if (categoryId == CATEGORY_DEFAULT_ID) emptyList() else listOf(categoryId),
        )

    /**
     * 幂等设置帖子所属分类集合（一帖可同时在多个自定义分类）。
     * categoryIds 为空或含 default → 移出全部自定义分类（未分类）。
     * 替换式语义：最终映射 = 仅含 categoryIds 中的分类。
     */
    fun setThreadCategories(
        accountId: String,
        tid: String,
        forumName: String,
        categoryIds: List<String>,
    ): List<CategoryMapping> {
        val next = loadMappings(accountId).filter { it.tid != tid }.toMutableList()
        val seen = HashSet<String>()
        val now = System.currentTimeMillis()
        for (id in categoryIds) {
            if (id.isEmpty() || id == CATEGORY_DEFAULT_ID || id == CATEGORY_ALL_ID || seen.contains(id)) continue
            seen.add(id)
            next.add(CategoryMapping(tid = tid, categoryId = id, forumName = forumName, addedAt = now, u = now))
        }
        saveMappings(accountId, next)
        notifySync()
        return next
    }

    /** 批量移除帖子映射（删除收藏时级联清理） */
    fun removeMappingsByTids(accountId: String, tids: List<String>): List<CategoryMapping> {
        val set = tids.toHashSet()
        val next = loadMappings(accountId).filter { !set.contains(it.tid) }
        saveMappings(accountId, next)
        notifySync()
        return next
    }

    // ===== 排序偏好 / 收藏时间 / 分类内帖子顺序 =====

    /** 读取排序偏好（默认 3 = 最新添加） */
    fun loadSortMode(accountId: String): FavSortMode {
        if (accountId.isEmpty()) return FavSortMode.TIME_DESC
        val raw = get(accountId, KEY_SORT_MODE) ?: return FavSortMode.TIME_DESC
        val n = raw.toIntOrNull() ?: return FavSortMode.TIME_DESC
        return if (n in 0..4) FavSortMode.from(n) else FavSortMode.TIME_DESC
    }

    fun saveSortMode(accountId: String, mode: FavSortMode) {
        put(accountId, KEY_SORT_MODE, mode.value.toString())
        // 同步伴随时间戳（仅坚果云同步 sortMode LWW 比较，UI 不读）
        put(accountId, KEY_SYNC_SORT_TS, System.currentTimeMillis().toString())
        notifySync()
    }

    /** 读取收藏时间映射 {tid: ms}（本地增量记录，threadstore 无 collect_time） */
    fun loadCollectTimes(accountId: String): Map<String, Long> {
        val raw = get(accountId, KEY_COLLECT_TS) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val out = HashMap<String, Long>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = o.optLong(k, 0L)
                if (k.isNotEmpty() && v > 0) out[k] = v
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun saveCollectTimes(accountId: String, map: Map<String, Long>) {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, v)
        put(accountId, KEY_COLLECT_TS, o.toString())
    }

    /** 收藏动作成功挂钩：记录/刷新该帖收藏时间（ms） */
    fun recordCollectTime(accountId: String, tid: String) {
        if (accountId.isEmpty() || tid.isEmpty()) return
        val map = loadCollectTimes(accountId).toMutableMap()
        map[tid] = System.currentTimeMillis()
        saveCollectTimes(accountId, map)
    }

    /** 取消收藏：移除该帖收藏时间记录 */
    fun removeCollectTime(accountId: String, tid: String) {
        if (accountId.isEmpty() || tid.isEmpty()) return
        val map = loadCollectTimes(accountId).toMutableMap()
        if (map.remove(tid) != null) saveCollectTimes(accountId, map)
    }

    /** 读取分类内帖子自定义顺序映射 {categoryId: [tid...]} */
    fun loadThreadOrders(accountId: String): Map<String, List<String>> {
        val raw = get(accountId, KEY_THREAD_ORDER) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val out = HashMap<String, List<String>>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = o.optJSONArray(k) ?: continue
                val tids = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) {
                    val t = arr.optString(i, "")
                    if (t.isNotEmpty()) tids.add(t)
                }
                out[k] = tids
            }
            out
        }.getOrDefault(emptyMap())
    }

    /** 持久化分类内帖子自定义顺序（tids 为完整顺序） */
    fun saveThreadOrder(accountId: String, categoryId: String, tids: List<String>) {
        if (accountId.isEmpty() || categoryId.isEmpty()) return
        val map = loadThreadOrders(accountId).toMutableMap()
        map[categoryId] = tids
        val o = JSONObject()
        for ((k, v) in map) o.put(k, JSONArray(v))
        put(accountId, KEY_THREAD_ORDER, o.toString())
        // 同步伴随时间戳（仅同步层逐键 LWW 比较，UI 不读）
        val tsMap = loadSyncOrderTs(accountId).toMutableMap()
        tsMap[categoryId] = System.currentTimeMillis()
        val ts = JSONObject()
        for ((k, v) in tsMap) ts.put(k, v)
        put(accountId, KEY_SYNC_ORDER_TS, ts.toString())
        notifySync()
    }

    /** 同步伴随：读取分类内帖子顺序的逐键变更时间戳 */
    fun loadSyncOrderTs(accountId: String): Map<String, Long> {
        val raw = get(accountId, KEY_SYNC_ORDER_TS) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val out = HashMap<String, Long>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = o.optLong(k, 0L)
            }
            out
        }.getOrDefault(emptyMap())
    }

    /** 同步伴随：读取排序偏好变更时间戳（ms，无记录 → 0） */
    fun loadSyncSortTs(accountId: String): Long =
        get(accountId, KEY_SYNC_SORT_TS)?.toLongOrNull() ?: 0L

    // ===== 备份导出 / 导入（对齐上游 FavoriteStore.ets） =====

    /**
     * 构建导出 folders（自定义分类 + 分类内帖子映射）。
     * 「未分类」不导出；cover 写空串；pidOf 由调用方注入（查不到返回空串）。
     */
    fun buildBackupFolders(accountId: String, pidOf: (String) -> String): List<BackupFolder> {
        val categories = loadCategories(accountId)
        val mappings = loadMappings(accountId)
        return categories.map { c ->
            val threads = mappings.filter { it.categoryId == c.id }.map { m ->
                BackupThread(tid = m.tid, pid = pidOf(m.tid), addedAt = m.addedAt)
            }
            BackupFolder(id = c.id, name = c.name, cover = "", createdAt = c.createdAt, threads = threads)
        }
    }

    /**
     * 增量合并导入（对齐上游 §6 口径）：
     * - 同名分类（name trim 相等）→ 合并：threads 幂等并入该分类映射
     * - 新分类 → 新增（id 重新生成防冲突，icon 默认 📁，createdAt 取备份值）
     * - 无效记录：tid 缺失/非 string → 跳过；pid 存在但非 string → 跳过（pid 缺失/空串放行）
     * - folder.name 非法 → 整体跳过，其 threads 条数计入 skipped（无 threads 计 1）
     * forumNameOf：从当前收藏缓存查吧名，查不到用现有映射同 tid 的值，再空则 ''
     */
    fun importBackup(
        accountId: String,
        folders: List<Map<String, Any?>>,
        forumNameOf: (String) -> String,
    ): BackupImportSummary {
        var added = 0
        var merged = 0
        var skipped = 0
        if (accountId.isEmpty()) return BackupImportSummary(0, 0, 0)
        val categories = loadCategories(accountId).toMutableList()
        val mappings = loadMappings(accountId).toMutableList()
        val existingIds = categories.map { it.id }.toMutableSet()
        val catByName = HashMap<String, FavCategory>()
        for (c in categories) catByName[c.name] = c
        val forumOfTid = HashMap<String, String>()
        for (m in mappings) if (!forumOfTid.containsKey(m.tid)) forumOfTid[m.tid] = m.forumName
        var sortOrder = categories.size + 1
        for (folder in folders) {
            val rawName = folder["name"]
            val name = (rawName as? String)?.trim().orEmpty()
            if (name.isEmpty()) {
                val rawThreads = folder["threads"]
                skipped += if (rawThreads is List<*>) rawThreads.size else 1
                continue
            }
            val existing = catByName[name]
            val categoryId: String
            if (existing != null) {
                categoryId = existing.id
                merged++
            } else {
                val newId = newCategoryId(existingIds)
                existingIds.add(newId)
                categoryId = newId
                val rawCreated = folder["createdAt"]
                val createdAt = if (rawCreated is Number && rawCreated.toLong() > 0) rawCreated.toLong() else System.currentTimeMillis()
                val created = FavCategory(
                    id = newId,
                    name = name,
                    icon = "📁",
                    cover = "",
                    sortOrder = sortOrder,
                    createdAt = createdAt,
                    u = createdAt,
                )
                categories.add(created)
                catByName[name] = created
                sortOrder++
                added++
            }
            val rawThreads = folder["threads"]
            if (rawThreads is List<*>) {
                for (raw in rawThreads) {
                    val t = raw as? Map<*, *>
                    val rawTid = t?.get("tid")
                    val tid = (rawTid as? String)?.trim().orEmpty()
                    if (t == null || rawTid !is String || tid.isEmpty()) {
                        skipped++
                        continue
                    }
                    if (t.containsKey("pid")) {
                        val rawPid = t["pid"]
                        if (rawPid != null && rawPid !is String) {
                            skipped++
                            continue
                        }
                    }
                    // 幂等：该分类已含此帖则跳过（不重复写入，也不计入跳过）
                    if (mappings.any { it.tid == tid && it.categoryId == categoryId }) continue
                    var forumName = forumNameOf(tid)
                    if (forumName.isEmpty()) forumName = forumOfTid[tid] ?: ""
                    val rawAdded = t["addedAt"]
                    val addedAt = if (rawAdded is Number && rawAdded.toLong() > 0) rawAdded.toLong() else System.currentTimeMillis()
                    mappings.add(CategoryMapping(tid = tid, categoryId = categoryId, forumName = forumName, addedAt = addedAt, u = addedAt))
                }
            }
        }
        saveCategories(accountId, categories)
        saveMappings(accountId, mappings)
        notifySync()
        return BackupImportSummary(added, merged, skipped)
    }

    /**
     * 同步引擎写回（合并结果直接落库，不经公共写方法 → 不触发同步观察，断「写回→自触发」空转链）；
     * UI 经 [revision]（收藏页 LaunchedEffect）刷新元数据。
     */
    fun writeBackSynced(
        accountId: String,
        categories: List<FavCategory>,
        mappings: List<CategoryMapping>,
        pinFolders: List<PinRecord>,
        pinThreads: List<PinRecord>,
        sortMode: Int,
        sortTs: Long,
        threadOrders: Map<String, List<String>>,
        orderTs: Map<String, Long>,
    ) {
        if (accountId.isEmpty()) return
        saveCategories(accountId, categories)
        saveMappings(accountId, mappings)
        savePins(accountId, KEY_PIN_FOLDER, pinFolders)
        savePins(accountId, KEY_PIN_THREAD, pinThreads)
        put(accountId, KEY_SORT_MODE, sortMode.toString())
        put(accountId, KEY_SYNC_SORT_TS, sortTs.toString())
        val to = JSONObject()
        for ((k, v) in threadOrders) to.put(k, JSONArray(v))
        put(accountId, KEY_THREAD_ORDER, to.toString())
        val ots = JSONObject()
        for ((k, v) in orderTs) ots.put(k, v)
        put(accountId, KEY_SYNC_ORDER_TS, ots.toString())
        bumpRevision()
    }
}
