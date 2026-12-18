package com.tiebapura.app.ui.page

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.repository.NotifyMessage

const val NOTIFY_IDLE = 0
const val NOTIFY_LOADING = 1
const val NOTIFY_ERROR = 2

/** 单个子 Tab（回复 / 提到我的）的缓存与展示态（对齐鸿蒙 `NotifyTabState`） */
class NotifyTabCache {
    var list by mutableStateOf<List<NotifyMessage>>(emptyList())
    /** 下一次要请求的页码（1 基；`pn=max(1,page)`） */
    var page by mutableIntStateOf(1)
    var hasMore by mutableStateOf(true)
    var loadState by mutableIntStateOf(NOTIFY_IDLE)
    var errorMsg by mutableStateOf("")
    var everLoaded by mutableStateOf(false)
}

/**
 * 消息中心模块级缓存（对齐鸿蒙 `messagesCache`，M5 B4）：
 * Tab 页被 RootTabs 卸载/重建后仍保留两个子 Tab 的列表/页码/加载态，进页先出旧内容再按 60s TTL 静默刷新；
 * 账号变化（[com.tiebapura.app.data.auth.AccountSwitcher] 清空 / uid 不同）整体复位。
 *
 * 对象本身永不被替换（只原位清字段），页面可直接捕获 `reply/at` 引用而不会读到过期对象。
 */
object MessagesSession {

    const val TTL_MS = 60_000L

    var accountKey: String = ""
    var loadedAt by mutableLongStateOf(0L)
    val reply = NotifyTabCache()
    val at = NotifyTabCache()

    private fun clearTab(c: NotifyTabCache) {
        c.list = emptyList()
        c.page = 1
        c.hasMore = true
        c.loadState = NOTIFY_IDLE
        c.errorMsg = ""
        c.everLoaded = false
    }

    /** 让缓存归属当前账号；换了账号则复位（返回 true 表示原本就是当前账号的缓存） */
    fun adopt(uid: String): Boolean {
        if (accountKey == uid) return true
        accountKey = uid
        clearTab(reply)
        clearTab(at)
        loadedAt = 0L
        return false
    }

    fun clear() {
        accountKey = ""
        loadedAt = 0L
        clearTab(reply)
        clearTab(at)
    }
}
