package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.PersonalThreadItem
import com.tiebapura.app.data.model.decodePersonalList
import com.tiebapura.app.data.model.encodePersonalList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 「我的 → 浏览历史」本地记录仓（对齐鸿蒙 `HistoryStore.ets`，M5 B2）。
 *
 * 语义：**按浏览时间倒序，同帖只留最近一次**。
 * - 写入：`visitTime = now`，同 tid 旧记录剔除、新记录置顶，超出 50 条截断最旧；
 * - 读取：同 tid 去重（保留最近一次），按 `visitTime` 倒序；无 `visitTime` 的老记录保持原存储次序排末尾
 *   （**不伪造时间戳**，展示时间回落 `createTime`）；
 * - 写入串行化（`Mutex`：读-改-写原子，快速连续打开多个帖不互相覆盖）；
 * - 按账号隔离：`tieba_personal_history_{uid}`；未登录（uid 为空）静默跳过；
 * - `revision`：Compose state，任何写/删后自增，供进吧足迹区块与「浏览历史」页实时刷新。
 */
object HistoryStore {

    private const val PREF = "tp_history"
    private const val PREFIX = "tieba_personal_history_"
    const val MAX_ITEMS = 50

    private var prefs: SharedPreferences? = null
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 历史变更广播（记录 / 删除某吧足迹后自增） */
    var revision by mutableIntStateOf(0)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    private fun key(uid: String): String = "$PREFIX$uid"

    private fun readRaw(uid: String): List<PersonalThreadItem> =
        decodePersonalList(prefs?.getString(key(uid), null))

    private fun writeRaw(uid: String, list: List<PersonalThreadItem>) {
        prefs?.edit()?.putString(key(uid), encodePersonalList(list))?.apply()
    }

    /**
     * 记录一次浏览（打开帖子时调用，fire-and-forget）。未登录或 tid 为空静默跳过。
     */
    fun record(item: PersonalThreadItem) {
        val uid = AuthManager.userId.trim()
        val tid = item.tid.trim()
        if (uid.isEmpty() || tid.isEmpty()) return
        val stamped = item.copy(tid = tid, accountId = uid, visitTime = System.currentTimeMillis())
        scope.launch {
            runCatching {
                mutex.withLock {
                    val stored = readRaw(uid)
                    val next = ArrayList<PersonalThreadItem>(MAX_ITEMS)
                    next.add(stamped)
                    val seen = HashSet<String>()
                    seen.add(tid)
                    for (old in stored) {
                        val oldTid = old.tid.trim()
                        // 同帖旧记录直接丢弃（最近一次已在队首）；无 tid 的脏记录一并清理
                        if (oldTid.isEmpty() || !seen.add(oldTid)) continue
                        next.add(old)
                        if (next.size >= MAX_ITEMS) break
                    }
                    writeRaw(uid, next)
                }
                withContext(Dispatchers.Main.immediate) { revision++ }
            }
        }
    }

    /**
     * 读取浏览历史（已去重 + 按浏览时间倒序）。`accountId` 为空自动取当前登录账号；
     * 未登录返回空列表。
     */
    suspend fun load(accountId: String = ""): List<PersonalThreadItem> {
        val acc = accountId.trim().ifEmpty { AuthManager.userId.trim() }
        if (acc.isEmpty()) return emptyList()
        return mutex.withLock {
            val stored = readRaw(acc)
            val seen = HashSet<String>()
            val timed = ArrayList<PersonalThreadItem>()
            val legacy = ArrayList<PersonalThreadItem>()
            for (item in stored) {
                val tid = item.tid.trim()
                if (tid.isEmpty() || !seen.add(tid)) continue
                if (item.visitTime > 0) timed.add(item) else legacy.add(item)
            }
            timed.sortByDescending { it.visitTime }
            timed + legacy
        }
    }

    /** 删除某个吧的全部足迹（仅本地浏览记录，不影响关注/收藏）；返回是否有删除 */
    suspend fun removeForum(forumName: String): Boolean {
        val uid = AuthManager.userId.trim()
        val name = forumName.trim()
        if (uid.isEmpty() || name.isEmpty()) return false
        val removed = mutex.withLock {
            val stored = readRaw(uid)
            val filtered = stored.filter { it.forumName != name }
            if (filtered.size == stored.size) {
                false
            } else {
                writeRaw(uid, filtered)
                true
            }
        }
        if (removed) withContext(Dispatchers.Main.immediate) { revision++ }
        return removed
    }

    /** 足迹头像补齐后回写历史缓存（不为空头像项补值；不 bump revision，避免触发刷新回环） */
    suspend fun backfillForumAvatar(forumName: String, avatar: String) {
        val uid = AuthManager.userId.trim()
        if (uid.isEmpty() || forumName.isEmpty() || avatar.isEmpty()) return
        mutex.withLock {
            val stored = readRaw(uid)
            var changed = false
            val updated = stored.map { item ->
                if (item.forumName == forumName && item.forumAvatar.isEmpty()) {
                    changed = true
                    item.copy(forumAvatar = avatar)
                } else {
                    item
                }
            }
            if (changed) writeRaw(uid, updated)
        }
    }
}
