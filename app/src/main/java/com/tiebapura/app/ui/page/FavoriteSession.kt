package com.tiebapura.app.ui.page

import com.tiebapura.app.data.repository.CategoryMapping
import com.tiebapura.app.data.repository.FavCategory
import com.tiebapura.app.data.repository.FavSortMode
import com.tiebapura.app.data.repository.FavoriteThread
import com.tiebapura.app.data.repository.PinRecord
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** 收藏数据变更广播：详情页收藏/归类后通知收藏页从缓存回流（收藏页常驻在路由下层） */
object FavoriteRefresh {
    var rev by mutableIntStateOf(0)
        private set

    fun notifyChanged() {
        rev++
    }
}

/**
 * 收藏页进程级会话（对齐 HomeSession / ThreadListSession 模式）：
 * Tab 离开即卸载组合，这里保留跨 Tab 切换的页内状态与滚动位置（对齐上游 BUG-10 修复）。
 */
object FavoriteSession {

    var accountId: String = ""

    /** 0 = 吧分类（Forums），1 = 自定义分类（Custom） */
    var categoryTab: Int = 0
    var selectedForum: String = ""
    var selectedCategoryId: String = ""

    /** 已加载数据快照（null = 本账号尚未加载过） */
    var threads: List<FavoriteThread>? = null
    var categories: List<FavCategory> = emptyList()
    var mappings: List<CategoryMapping> = emptyList()
    var pinnedFolders: List<PinRecord> = emptyList()
    var pinnedThreads: List<PinRecord> = emptyList()
    var sortMode: FavSortMode = FavSortMode.TIME_DESC
    var collectTimes: Map<String, Long> = emptyMap()
    var threadOrders: Map<String, List<String>> = emptyMap()

    /** 根列表与吧内子页的滚动位置（切 Tab 恢复） */
    var folderScrollIndex: Int = 0
    var folderScrollOffset: Int = 0
    var categoryScrollIndex: Int = 0
    var categoryScrollOffset: Int = 0
    var forumScrollIndex: Int = 0
    var forumScrollOffset: Int = 0
    var categoryThreadScrollIndex: Int = 0
    var categoryThreadScrollOffset: Int = 0

    /** 换号/登出：清空会话（回根视图 + 清缓存） */
    fun reset(accountId: String) {
        this.accountId = accountId
        categoryTab = 0
        selectedForum = ""
        selectedCategoryId = ""
        threads = null
        categories = emptyList()
        mappings = emptyList()
        pinnedFolders = emptyList()
        pinnedThreads = emptyList()
        sortMode = FavSortMode.TIME_DESC
        collectTimes = emptyMap()
        threadOrders = emptyMap()
        folderScrollIndex = 0
        folderScrollOffset = 0
        categoryScrollIndex = 0
        categoryScrollOffset = 0
        forumScrollIndex = 0
        forumScrollOffset = 0
        categoryThreadScrollIndex = 0
        categoryThreadScrollOffset = 0
    }
}
