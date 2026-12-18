package com.tiebapura.app.data.sync

import com.tiebapura.app.data.model.LocalMemeItem
import com.tiebapura.app.data.repository.CategoryMapping
import com.tiebapura.app.data.repository.FavCategory
import com.tiebapura.app.data.repository.FavoriteStore
import com.tiebapura.app.data.repository.LocalMemeStore
import com.tiebapura.app.data.repository.PinRecord
import com.tiebapura.app.data.repository.ReplyLocalStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * 收藏分类 + 本地表情 WebDAV 同步引擎（对齐鸿蒙 `FavSyncStore.ets`，方案 D1~D13）。
 *
 * 语义定稿：
 * - 双向合并（条目级 LWW），**删除不跨设备传播**（合并 = 本地 ∪ 远端）；
 * - 分类合并：按 id 对齐、同名（name.trim 相等）合并且 **id 取本地已存在者**（远端 mapping 重映射）；
 * - 表情合并：**本地顺序优先**（LocalMemeStore.mergeForSync），远端新增只追加尾部；
 * - 单飞：一轮未结束不重入；连续失败 3 次冷却 30min（手动强制跳过冷却）；
 * - 404 = 远端无数据 → 本地全量上传；远端 JSON 损坏 / version≠1 → 本轮整体拒绝；
 * - 写回走 FavoriteStore 直写 + 引擎不通知（断「写回 → 自触发」空转链）。
 */
object FavSyncStore {

    /** 同步文件 schema 版本（≠1 整体拒绝，与备份导入同口径） */
    private const val SYNC_VERSION = 1

    /** 连续失败 N 次进入冷却 */
    private const val MAX_FAIL_STREAK = 3

    /** 冷却时长：30 分钟，期间自动触发跳过、手动强制放行 */
    private const val COOLDOWN_MS = 30 * 60 * 1000L

    /** 黄豆收藏上限（REPLY_EMOJI_FAVS 约定） */
    private const val EMOJI_FAVS_MAX = 50

    /** 单飞标记 */
    @Volatile
    private var running = false

    /** 连续失败计数（进入冷却后清零） */
    private var failStreak = 0

    /** 冷却截止时刻（0 = 无冷却） */
    private var cooldownUntil = 0L

    /** 同步配置 */
    data class FavSyncConfig(
        val server: String,
        val account: String,
        val password: String,
        val dir: String,
        val accountId: String,
        val deviceId: String,
    )

    /** 上次同步结果（持久化 SYNC_LAST_STATE；msg 为机器码或人话文案供 UI 映射） */
    data class SyncState(val ok: Boolean, val at: Long, val msg: String)

    fun isCoolingDown(): Boolean = System.currentTimeMillis() < cooldownUntil

    fun loadLastState(): SyncState? {
        val raw = SyncConfigStore.getString(SyncConfigStore.KEY_LAST_STATE)
        if (raw.isEmpty()) return null
        return runCatching {
            val o = JSONObject(raw)
            SyncState(o.optBoolean("ok"), o.optLong("at"), o.optString("msg"))
        }.getOrNull()
    }

    /**
     * 执行一轮同步（分类对象 + 表情对象，结果汇总为一个状态）。
     * force=true（手动）：跳过失败冷却；自动触发受冷却约束。
     * 门禁（已配置 / 仅 WiFi）由 FavSyncManager 判定后才进这里。
     */
    suspend fun syncOnce(force: Boolean, cfg: FavSyncConfig): SyncState {
        if (running) {
            val last = loadLastState()
            return SyncState(true, last?.at ?: 0L, "sync-running")
        }
        if (!force && isCoolingDown()) {
            val last = loadLastState()
            return SyncState(false, last?.at ?: 0L, "cooldown")
        }
        running = true
        val errs = ArrayList<String>()
        try {
            val auth = WebDavClient.basicAuth(cfg.account, cfg.password)
            // 分类对象：按账号隔离（未登录跳过——账号态由调用方 UI 保证，这里只兜底）
            if (cfg.accountId.isNotEmpty()) {
                try {
                    syncFavorites(cfg, auth)
                } catch (e: Exception) {
                    errs.add("收藏分类：${errMsg(e)}")
                }
            }
            // 表情对象：全局档（与账号无关，未登录也可同步）
            try {
                syncMemes(cfg, auth)
            } catch (e: Exception) {
                errs.add("本地表情：${errMsg(e)}")
            }
            val ok = errs.isEmpty()
            if (ok) {
                failStreak = 0
                cooldownUntil = 0L
            } else {
                failStreak++
                if (failStreak >= MAX_FAIL_STREAK) {
                    cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS
                    failStreak = 0
                }
            }
            val state = SyncState(ok, System.currentTimeMillis(), if (ok) "已同步" else errs.joinToString("；"))
            SyncConfigStore.putString(SyncConfigStore.KEY_LAST_STATE, JSONObject()
                .put("ok", state.ok)
                .put("at", state.at)
                .put("msg", state.msg)
                .toString())
            FavSyncManager.bumpTick()
            return state
        } finally {
            running = false
        }
    }

    // ===== 收藏分类对象（按账号文件 favorites/{accountId}.json）=====

    private suspend fun syncFavorites(cfg: FavSyncConfig, auth: String) {
        val local = FavLocalData(
            categories = FavoriteStore.loadCategories(cfg.accountId),
            mappings = FavoriteStore.loadMappings(cfg.accountId),
            pinFolders = FavoriteStore.loadPinnedFolders(cfg.accountId),
            pinThreads = FavoriteStore.loadPinnedThreads(cfg.accountId),
            sortMode = FavoriteStore.loadSortMode(cfg.accountId).value,
            sortTs = FavoriteStore.loadSyncSortTs(cfg.accountId),
            threadOrders = FavoriteStore.loadThreadOrders(cfg.accountId),
            orderTs = FavoriteStore.loadSyncOrderTs(cfg.accountId),
        )
        val url = WebDavClient.fileUrl(cfg.server, cfg.dir, listOf("favorites", "${cfg.accountId}.json"))
        // 拉取远端（304 增量）：带 If-None-Match，远端未变（304）改用本地缓存载荷，省整个文件下载。
        // 404 = 远端无数据 → 全量推送；其它错误上抛（本轮失败）。
        val cachedEtag = SyncConfigStore.getString(SyncConfigStore.KEY_ETAG_FAV)
        var remote: RemoteFavPayload? = null
        try {
            val etagOut = ArrayList<String>()
            val resp = WebDavClient.get(url, auth, cachedEtag.ifEmpty { null }, etagOut)
            if (resp == null) {
                // 304：远端未变 → 本地缓存即远端；缓存丢失（异常场景）→ 去掉条件头全量重拉
                val cachedText = SyncConfigStore.getString(SyncConfigStore.KEY_CACHE_FAV)
                remote = if (cachedText.isEmpty()) {
                    parseFavPayload(WebDavClient.get(url, auth) ?: "")
                } else {
                    parseFavPayload(cachedText)
                }
            } else {
                remote = parseFavPayload(resp)
                // 200：刷新缓存（载荷 + 服务器新 ETag）
                SyncConfigStore.putString(SyncConfigStore.KEY_CACHE_FAV, resp)
                SyncConfigStore.putString(SyncConfigStore.KEY_ETAG_FAV, etagOut.firstOrNull() ?: "")
            }
        } catch (e: WebDavClient.DavError) {
            if (e.kind != "notfound") throw e
            remote = null
        }
        val merged = mergeFavorites(local, remote)
        FavoriteStore.writeBackSynced(
            accountId = cfg.accountId,
            categories = merged.categories,
            mappings = merged.mappings,
            pinFolders = merged.pinFolders,
            pinThreads = merged.pinThreads,
            sortMode = merged.sortMode,
            sortTs = merged.sortTs,
            threadOrders = merged.threadOrders,
            orderTs = merged.orderTs,
        )
        val payload = JSONObject()
            .put("app", "TiebaPura")
            .put("kind", "favorite_sync")
            .put("version", SYNC_VERSION)
            .put("accountId", cfg.accountId)
            .put("deviceId", cfg.deviceId)
            .put("updatedAt", System.currentTimeMillis())
            .put("categories", catsJson(merged.categories))
            .put("mappings", mapsJson(merged.mappings))
            .put("pinFolders", pinsJson(merged.pinFolders))
            .put("pinThreads", pinsJson(merged.pinThreads))
            .put("sortMode", merged.sortMode)
            .put("sortTs", merged.sortTs)
            .put("threadOrders", ordersJson(merged.threadOrders))
            .put("orderTs", tsJson(merged.orderTs))
        // 无变化跳过 PUT：合并结果与远端稳定内容一致（updatedAt/deviceId 等易变字段剔除）→ 零上传
        if (remote != null && remote.stableJson() == stableFavJson(payload)) return
        putWithMkdir(url, payload.toString(), auth, listOf(cfg.dir, "${cfg.dir.trimEnd('/')}/favorites"), cfg.server)
        // PUT 后缓存 = 推送内容；ETag 未知（实测坚果云 PUT 响应无 ETag）→ 清空，下轮 GET 全量刷新
        SyncConfigStore.putString(SyncConfigStore.KEY_CACHE_FAV, payload.toString())
        SyncConfigStore.putString(SyncConfigStore.KEY_ETAG_FAV, "")
    }

    /**
     * 分类对象合并（LWW，D3）：
     * - categories 按 id 对齐；同名（trim 相等）异 id 合并且 **id 取本地**（远端 mapping 重映射）；
     *   新分类追加（远端 id 直接采用）；字段（name/icon/cover/sortOrder）取 u 新者；
     * - mappings 按 (tid, categoryId) 复合键，u 新者胜；指向「合并后不存在分类」的映射丢弃；
     * - pins 按 id 对齐，pinnedAt 新者胜；
     * - sortMode / threadOrders：伴随时间戳新者胜（threadOrders 逐键）；
     * - 删除不传播：合并 = 本地 ∪ 远端（D1 固有语义）。
     */
    private fun mergeFavorites(local: FavLocalData, remote: RemoteFavPayload?): FavLocalData {
        if (remote == null) return local
        val now = System.currentTimeMillis()
        // ===== categories =====
        val merged = local.categories.toMutableList()
        val byId = HashMap<String, FavCategory>()
        val byName = HashMap<String, FavCategory>()
        for (c in merged) {
            byId[c.id] = c
            byName[c.name.trim()] = c
        }
        val remap = HashMap<String, String>()
        var maxSort = 0
        for (c in merged) if (c.sortOrder > maxSort) maxSort = c.sortOrder
        for (rc in remote.categories) {
            if (rc.id.isEmpty() || rc.name.trim().isEmpty()) continue
            val exist = byId[rc.id]
            if (exist != null) {
                // 同 id：字段取 u 新者（含改名/封面/图标/排序）
                if (rc.u > exist.u) {
                    val idx = merged.indexOfFirst { it.id == exist.id }
                    byName.remove(exist.name.trim())
                    merged[idx] = exist.copy(
                        name = rc.name,
                        icon = rc.icon.ifEmpty { exist.icon },
                        cover = rc.cover.ifEmpty { exist.cover },
                        sortOrder = if (rc.sortOrder > 0) rc.sortOrder else exist.sortOrder,
                        u = rc.u,
                    )
                    val nu = merged[idx]
                    byId[nu.id] = nu
                    byName[nu.name.trim()] = nu
                }
                continue
            }
            val sameName = byName[rc.name.trim()]
            if (sameName != null) {
                // 同名异 id：合并到本地分类（id 稳定），远端映射重定向到本地 id（D3 关键）
                remap[rc.id] = sameName.id
                if (rc.u > sameName.u) {
                    val idx = merged.indexOfFirst { it.id == sameName.id }
                    merged[idx] = sameName.copy(
                        icon = rc.icon.ifEmpty { sameName.icon },
                        cover = rc.cover.ifEmpty { sameName.cover },
                        sortOrder = if (rc.sortOrder > 0) rc.sortOrder else sameName.sortOrder,
                        u = rc.u,
                    )
                    val nu = merged[idx]
                    byId[nu.id] = nu
                    byName[nu.name.trim()] = nu
                }
                continue
            }
            // 新分类：远端 id 直接采用（首次到达，无冲突面）
            maxSort += 1
            val nc = FavCategory(
                id = rc.id,
                name = rc.name.trim(),
                icon = rc.icon.ifEmpty { "📁" },
                sortOrder = maxSort,
                createdAt = if (rc.createdAt > 0) rc.createdAt else now,
                cover = rc.cover,
                u = maxOf(rc.u, now),
            )
            merged.add(nc)
            byId[nc.id] = nc
            byName[nc.name.trim()] = nc
        }
        // 排序归一化：按 sortOrder 升序（u 新者优先断平）稳定排序后重写 1..n
        val sorted = merged.sortedWith(compareBy({ it.sortOrder }, { -it.u }))
            .mapIndexed { i, c -> c.copy(sortOrder = i + 1) }
        // ===== mappings =====
        val finalCatIds = sorted.map { it.id }.toSet()
        val mMap = LinkedHashMap<String, CategoryMapping>()
        for (m in local.mappings) {
            if (m.categoryId !in finalCatIds) continue
            mMap["${m.tid}|${m.categoryId}"] = m
        }
        for (rm in remote.mappings) {
            if (rm.tid.isEmpty() || rm.categoryId.isEmpty()) continue
            val cid = remap[rm.categoryId] ?: rm.categoryId
            if (cid !in finalCatIds) continue
            val key = "${rm.tid}|$cid"
            val cur = mMap[key]
            if (cur == null) {
                mMap[key] = rm.copy(categoryId = cid, addedAt = if (rm.addedAt > 0) rm.addedAt else now, u = maxOf(rm.u, now))
            } else if (rm.u > cur.u) {
                mMap[key] = cur.copy(
                    forumName = rm.forumName.ifEmpty { cur.forumName },
                    addedAt = if (rm.addedAt > 0) rm.addedAt else cur.addedAt,
                    u = rm.u,
                )
            }
        }
        // ===== pins（pinnedAt 新者胜）=====
        val pinFolders = mergePins(local.pinFolders, remote.pinFolders)
        val pinThreads = mergePins(local.pinThreads, remote.pinThreads)
        // ===== sortMode / threadOrders（伴随时间戳 LWW）=====
        val sortTs = maxOf(local.sortTs, remote.sortTs)
        val sortMode = if (remote.sortTs > local.sortTs) (if (remote.sortMode in 0..4) remote.sortMode else local.sortMode) else local.sortMode
        val orders = LinkedHashMap<String, List<String>>()
        val orderTs = LinkedHashMap<String, Long>()
        for ((k, v) in local.threadOrders) {
            if (k !in finalCatIds) continue
            orders[k] = v
            orderTs[k] = local.orderTs[k] ?: 0L
        }
        for ((k, v) in remote.threadOrders) {
            if (k !in finalCatIds) continue
            val rt = remote.orderTs[k] ?: 0L
            if (!orders.containsKey(k) || rt > (orderTs[k] ?: 0L)) {
                orders[k] = v
                orderTs[k] = rt
            }
        }
        return FavLocalData(sorted, mMap.values.toList(), pinFolders, pinThreads, sortMode, sortTs, orders, orderTs)
    }

    /** 置顶记录合并：按 id 对齐，pinnedAt 新者胜（新增 = 并集） */
    private fun mergePins(localPins: List<PinRecord>, remotePins: List<PinRecord>): List<PinRecord> {
        val list = localPins.toMutableList()
        for (rp in remotePins) {
            if (rp.id.isEmpty()) continue
            val idx = list.indexOfFirst { it.id == rp.id }
            if (idx < 0) {
                list.add(rp)
            } else if (rp.pinnedAt > list[idx].pinnedAt) {
                list[idx] = rp
            }
        }
        return list
    }

    // ===== 本地表情对象（全局文件 memes.json）=====

    private suspend fun syncMemes(cfg: FavSyncConfig, auth: String) {
        val url = WebDavClient.fileUrl(cfg.server, cfg.dir, listOf("memes.json"))
        val cachedEtag = SyncConfigStore.getString(SyncConfigStore.KEY_ETAG_MEME)
        var remote: RemoteMemePayload? = null
        try {
            val etagOut = ArrayList<String>()
            val resp = WebDavClient.get(url, auth, cachedEtag.ifEmpty { null }, etagOut)
            if (resp == null) {
                val cachedText = SyncConfigStore.getString(SyncConfigStore.KEY_CACHE_MEME)
                remote = if (cachedText.isEmpty()) {
                    parseMemePayload(WebDavClient.get(url, auth) ?: "")
                } else {
                    parseMemePayload(cachedText)
                }
            } else {
                remote = parseMemePayload(resp)
                SyncConfigStore.putString(SyncConfigStore.KEY_CACHE_MEME, resp)
                SyncConfigStore.putString(SyncConfigStore.KEY_ETAG_MEME, etagOut.firstOrNull() ?: "")
            }
        } catch (e: WebDavClient.DavError) {
            if (e.kind != "notfound") throw e
            remote = null
        }
        // 表情合并：本地顺序优先（D12，mergeForSync 内部已落盘 save）
        val mergedMemes = if (remote != null) {
            LocalMemeStore.mergeForSync(remote.localMemes)
        } else {
            LocalMemeStore.load()
        }
        // 黄豆收藏 CSV 合并：本地顺序在前、远端新增追加、去重、上限 50（保序与 D12 同语义）
        val favs = ReplyLocalStore.favoriteEmojiNames().toMutableList()
        if (remote != null) {
            val seen = favs.toMutableSet()
            for (name in remote.emojiFavs) {
                if (name.isNotEmpty() && seen.add(name)) favs.add(name)
            }
        }
        val mergedFavs = favs.take(EMOJI_FAVS_MAX)
        ReplyLocalStore.writeFavoriteEmojiNamesForSync(mergedFavs)
        val payload = JSONObject()
            .put("app", "TiebaPura")
            .put("kind", "meme_sync")
            .put("version", SYNC_VERSION)
            .put("updatedAt", System.currentTimeMillis())
            .put("localMemes", memesJson(mergedMemes))
            .put("emojiFavs", mergedFavs.joinToString("|"))
        if (remote != null && remote.stableJson() == stableMemeJson(payload)) return
        putWithMkdir(url, payload.toString(), auth, listOf(cfg.dir), cfg.server)
        SyncConfigStore.putString(SyncConfigStore.KEY_CACHE_MEME, payload.toString())
        SyncConfigStore.putString(SyncConfigStore.KEY_ETAG_MEME, "")
    }

    // ===== 远端载荷解析 =====

    private class RemoteFavPayload(
        val categories: List<FavCategory>,
        val mappings: List<CategoryMapping>,
        val pinFolders: List<PinRecord>,
        val pinThreads: List<PinRecord>,
        val sortMode: Int,
        val sortTs: Long,
        val threadOrders: Map<String, List<String>>,
        val orderTs: Map<String, Long>,
    ) {
        /** 分类稳定内容指纹（跳过 PUT 判定）：剔除 updatedAt/deviceId/sortTs/orderTs 等易变字段；
         *  mappings/pins 排序后比较，消除双端插入序差异导致的误判 */
        fun stableJson(): String = buildString {
            append("cats:")
            categories.forEach { append("${it.id}\u0002${it.name}\u0002${it.icon}\u0002${it.cover}\u0002${it.sortOrder}\u0002${it.u}\u0001") }
            append("maps:")
            mappings.sortedBy { "${it.tid}|${it.categoryId}" }
                .forEach { append("${it.tid}\u0002${it.categoryId}\u0002${it.forumName}\u0002${it.addedAt}\u0002${it.u}\u0001") }
            append("pinF:")
            pinFolders.sortedBy { it.id }.forEach { append("${it.id}\u0002${it.pinnedAt}\u0001") }
            append("pinT:")
            pinThreads.sortedBy { it.id }.forEach { append("${it.id}\u0002${it.pinnedAt}\u0001") }
            append("sort:").append(sortMode)
            append("orders:")
            threadOrders.toSortedMap().forEach { (k, v) -> append(k).append('\u0002').append(v.joinToString("\u0003")).append('\u0001') }
        }
    }

    private class RemoteMemePayload(
        val localMemes: List<LocalMemeItem>,
        val emojiFavs: List<String>,
    ) {
        /** 表情稳定内容指纹：localMemes 保序（顺序即语义），emojiFavs 按拆分后数组比较 */
        fun stableJson(): String = buildString {
            localMemes.forEach { append("${it.url}\u0002${it.thumb}\u0002${it.width}\u0002${it.height}\u0002${it.addedAt}\u0001") }
            append("favs:")
            emojiFavs.forEach { append(it).append('\u0001') }
        }
    }

    /** 解析 + 校验远端分类载荷（kind/version）；不合法抛错（本轮整体拒绝，防坏数据覆盖本地） */
    private fun parseFavPayload(text: String): RemoteFavPayload {
        val o = runCatching { JSONObject(text) }.getOrElse { throw Exception("云端文件不是本应用的同步数据") }
        if (o.optString("kind") != "favorite_sync") throw Exception("云端文件不是本应用的同步数据")
        val version = o.optInt("version", -1)
        if (version != SYNC_VERSION) throw Exception("云端同步文件版本不支持（$version）")
        val cats = ArrayList<FavCategory>()
        val catArr = o.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val c = catArr.optJSONObject(i) ?: continue
                cats.add(
                    FavCategory(
                        id = c.optString("id"),
                        name = c.optString("name"),
                        icon = c.optString("icon", ""),
                        cover = c.optString("cover", ""),
                        sortOrder = c.optInt("sortOrder", 0),
                        createdAt = c.optLong("createdAt", 0L),
                        u = c.optLong("u", 0L).takeIf { it > 0 } ?: c.optLong("createdAt", 0L),
                    ),
                )
            }
        }
        val maps = ArrayList<CategoryMapping>()
        val mapArr = o.optJSONArray("mappings")
        if (mapArr != null) {
            for (i in 0 until mapArr.length()) {
                val m = mapArr.optJSONObject(i) ?: continue
                maps.add(
                    CategoryMapping(
                        tid = m.optString("tid"),
                        categoryId = m.optString("categoryId"),
                        forumName = m.optString("forumName", ""),
                        addedAt = m.optLong("addedAt", 0L),
                        u = m.optLong("u", 0L).takeIf { it > 0 } ?: m.optLong("addedAt", 0L),
                    ),
                )
            }
        }
        fun parsePins(key: String): List<PinRecord> {
            val arr = o.optJSONArray(key) ?: return emptyList()
            val out = ArrayList<PinRecord>()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                out.add(PinRecord(p.optString("id"), p.optLong("pinnedAt", 0L)))
            }
            return out
        }
        return RemoteFavPayload(
            categories = cats,
            mappings = maps,
            pinFolders = parsePins("pinFolders"),
            pinThreads = parsePins("pinThreads"),
            sortMode = o.optInt("sortMode", 0),
            sortTs = o.optLong("sortTs", 0L),
            threadOrders = parseOrders(o, "threadOrders"),
            orderTs = parseTs(o, "orderTs"),
        )
    }

    /** 解析 + 校验远端表情载荷（kind/version），同上 */
    private fun parseMemePayload(text: String): RemoteMemePayload {
        val o = runCatching { JSONObject(text) }.getOrElse { throw Exception("云端文件不是本应用的同步数据") }
        if (o.optString("kind") != "meme_sync") throw Exception("云端文件不是本应用的同步数据")
        val version = o.optInt("version", -1)
        if (version != SYNC_VERSION) throw Exception("云端同步文件版本不支持（$version）")
        val memes = ArrayList<LocalMemeItem>()
        val arr = o.optJSONArray("localMemes")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val url = m.optString("url", "")
                if (url.isEmpty()) continue
                memes.add(
                    LocalMemeItem(
                        url = url,
                        thumb = m.optString("thumb", url),
                        width = m.optInt("width", 0),
                        height = m.optInt("height", 0),
                        addedAt = m.optLong("addedAt", 0L),
                    ),
                )
            }
        }
        val favs = o.optString("emojiFavs", "").split('|').filter { it.isNotEmpty() }
        return RemoteMemePayload(memes, favs)
    }

    private fun parseOrders(o: JSONObject, key: String): Map<String, List<String>> {
        val obj = o.optJSONObject(key) ?: return emptyMap()
        val out = LinkedHashMap<String, List<String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = obj.optJSONArray(k) ?: continue
            val tids = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val t = arr.optString(i, "")
                if (t.isNotEmpty()) tids.add(t)
            }
            out[k] = tids
        }
        return out
    }

    private fun parseTs(o: JSONObject, key: String): Map<String, Long> {
        val obj = o.optJSONObject(key) ?: return emptyMap()
        val out = LinkedHashMap<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optLong(k, 0L)
        }
        return out
    }

    // ===== JSON 组装 =====

    private fun catsJson(list: List<FavCategory>): JSONArray {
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
        return arr
    }

    private fun mapsJson(list: List<CategoryMapping>): JSONArray {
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
        return arr
    }

    private fun pinsJson(list: List<PinRecord>): JSONArray {
        val arr = JSONArray()
        for (p in list) arr.put(JSONObject().put("id", p.id).put("pinnedAt", p.pinnedAt))
        return arr
    }

    private fun memesJson(list: List<LocalMemeItem>): JSONArray {
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject()
                    .put("url", m.url)
                    .put("thumb", m.thumb)
                    .put("width", m.width)
                    .put("height", m.height)
                    .put("addedAt", m.addedAt),
            )
        }
        return arr
    }

    private fun ordersJson(map: Map<String, List<String>>): JSONObject {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, JSONArray(v))
        return o
    }

    private fun tsJson(map: Map<String, Long>): JSONObject {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, v)
        return o
    }

    /** 表情稳定内容指纹（PUT 前比对用） */
    private fun stableMemeJson(payload: JSONObject): String {
        val arr = payload.optJSONArray("localMemes")
        val sb = StringBuilder()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                sb.append(m.optString("url")).append('\u0002')
                    .append(m.optString("thumb")).append('\u0002')
                    .append(m.optInt("width")).append('\u0002')
                    .append(m.optInt("height")).append('\u0002')
                    .append(m.optLong("addedAt")).append('\u0001')
            }
        }
        sb.append("favs:")
        payload.optString("emojiFavs", "").split('|').filter { it.isNotEmpty() }
            .forEach { sb.append(it).append('\u0001') }
        return sb.toString()
    }

    /** 分类稳定内容指纹（PUT 前比对用）：与 RemoteFavPayload.stableJson 同口径 */
    private fun stableFavJson(payload: JSONObject): String {
        val cats = ArrayList<FavCategory>()
        val catArr = payload.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val c = catArr.optJSONObject(i) ?: continue
                cats.add(
                    FavCategory(
                        id = c.optString("id"),
                        name = c.optString("name"),
                        icon = c.optString("icon", ""),
                        cover = c.optString("cover", ""),
                        sortOrder = c.optInt("sortOrder", 0),
                        createdAt = c.optLong("createdAt", 0L),
                        u = c.optLong("u", 0L),
                    ),
                )
            }
        }
        val maps = ArrayList<CategoryMapping>()
        val mapArr = payload.optJSONArray("mappings")
        if (mapArr != null) {
            for (i in 0 until mapArr.length()) {
                val m = mapArr.optJSONObject(i) ?: continue
                maps.add(
                    CategoryMapping(
                        tid = m.optString("tid"),
                        categoryId = m.optString("categoryId"),
                        forumName = m.optString("forumName", ""),
                        addedAt = m.optLong("addedAt", 0L),
                        u = m.optLong("u", 0L),
                    ),
                )
            }
        }
        fun pins(key: String): List<PinRecord> {
            val arr = payload.optJSONArray(key) ?: return emptyList()
            val out = ArrayList<PinRecord>()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                out.add(PinRecord(p.optString("id"), p.optLong("pinnedAt", 0L)))
            }
            return out
        }
        val sb = StringBuilder()
        sb.append("cats:")
        cats.forEach { sb.append("${it.id}\u0002${it.name}\u0002${it.icon}\u0002${it.cover}\u0002${it.sortOrder}\u0002${it.u}\u0001") }
        sb.append("maps:")
        maps.sortedBy { "${it.tid}|${it.categoryId}" }
            .forEach { sb.append("${it.tid}\u0002${it.categoryId}\u0002${it.forumName}\u0002${it.addedAt}\u0002${it.u}\u0001") }
        sb.append("pinF:")
        pins("pinFolders").sortedBy { it.id }.forEach { sb.append("${it.id}\u0002${it.pinnedAt}\u0001") }
        sb.append("pinT:")
        pins("pinThreads").sortedBy { it.id }.forEach { sb.append("${it.id}\u0002${it.pinnedAt}\u0001") }
        sb.append("sort:").append(payload.optInt("sortMode", 0))
        sb.append("orders:")
        parseOrders(payload, "threadOrders").toSortedMap().forEach { (k, v) ->
            sb.append(k).append('\u0002').append(v.joinToString("\u0003")).append('\u0001')
        }
        return sb.toString()
    }

    // ===== 通用 =====

    /**
     * PUT（409 = 父目录缺失 → 逐层 MKCOL 后重试一次）。
     * dirs 为需确保存在的目录链（先根后子）；MKCOL 幂等（405 已存在按成功）。
     */
    private suspend fun putWithMkdir(url: String, body: String, auth: String, dirs: List<String>, server: String) {
        try {
            WebDavClient.put(url, body, auth)
            return
        } catch (e: WebDavClient.DavError) {
            if (e.status != 409) throw e
        }
        for (d in dirs) {
            WebDavClient.mkcol(WebDavClient.dirUrl(server, d), auth)
        }
        WebDavClient.put(url, body, auth)
    }

    /** 错误文案映射（DavError.kind → 人话；其余取 message） */
    private fun errMsg(e: Exception): String {
        if (e is WebDavClient.DavError) {
            return when (e.kind) {
                "auth" -> "应用密码错误"
                "network" -> "网络异常"
                "notfound" -> "远端数据异常"
                else -> "服务异常（HTTP ${e.status}）"
            }
        }
        return e.message ?: "未知错误"
    }

    /** 本地收藏分类数据快照（读 + 合并 + 写回的最小集合） */
    private data class FavLocalData(
        val categories: List<FavCategory>,
        val mappings: List<CategoryMapping>,
        val pinFolders: List<PinRecord>,
        val pinThreads: List<PinRecord>,
        val sortMode: Int,
        val sortTs: Long,
        val threadOrders: Map<String, List<String>>,
        val orderTs: Map<String, Long>,
    )
}
