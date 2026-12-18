package com.tiebapura.app.ui.page

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.repository.HomeThread

/**
 * 进程内首页会话（对齐鸿蒙 `HomeTab`「切 Tab 不销毁、不重拉」）。
 *
 * 背景：`RootTabs` 用 `when (tab)` 切换，切走时 `HomeScreen` 离开组合，`remember` 全部丢失，
 * 回来 `LaunchedEffect(Unit)` 会重新请求第 1 页 —— 用户看到的就是「点回首页自动刷新」。
 *
 * 这里把「列表 / 页码 / 是否还有 / 滚动位置 / 会话去重」提到组件之外：
 * - 回来时直接恢复内容与滚动位置，**不发请求**；
 * - 手动下拉刷新、触底加载照常；
 * - 进程销毁后自然清空（跨进程的秒开由 `HomeCache` 负责，两者职责不同）。
 */
internal object HomeSession {

    // 推荐
    var recItems: List<HomeThread> = emptyList()
    var recPage: Int = 1
    var recHasMore: Boolean = true
    var recIndex: Int = 0
    var recOffset: Int = 0

    // 关注
    var folItems: List<HomeThread> = emptyList()
    var folLoaded: Boolean = false
    var folIndex: Int = 0
    var folOffset: Int = 0

    /** 会话级去重（FIFO 1000）：随会话存活，切 Tab 不重置 */
    val shown: ShownTids = ShownTids()

    fun hasRecommend(): Boolean = recItems.isNotEmpty()

    /** 换号 / 登出 / 登录：整段清空（Buffer 与去重集合一并复位） */
    fun clear() {
        recItems = emptyList()
        recPage = 1
        recHasMore = true
        recIndex = 0
        recOffset = 0
        folItems = emptyList()
        folLoaded = false
        folIndex = 0
        folOffset = 0
        shown.clear()
    }

    /** 首页流偏好（仅推荐关注的吧）变更广播（B10）：HomeScreen 据此清会话并重载推荐流 */
    var prefRev by mutableIntStateOf(0)
        private set

    fun notifyPrefChanged() {
        prefRev++
    }
}

/**
 * 会话级去重（对齐鸿蒙 `shownTids`）：FIFO 封顶 1000，刷新时排除已展示过的帖子，
 * 避免「下拉刷新出来的还是刚才那批」。
 */
internal class ShownTids {
    private val set = HashSet<String>()
    private val queue = ArrayDeque<String>()

    fun contains(tid: String) = set.contains(tid)

    fun remember(list: List<HomeThread>) {
        for (t in list) {
            val key = t.tid.toString()
            if (set.add(key)) queue.addLast(key)
        }
        while (queue.size > 1000) {
            set.remove(queue.removeFirst())
        }
    }

    fun snapshot(): Set<String> = set.toHashSet()

    fun clear() {
        set.clear()
        queue.clear()
    }
}
