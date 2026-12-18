package com.tiebapura.app.ui.page

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 「我的」页进程级会话（M5 B1）：跨 Tab / 路由切换保留上次拉到的统计，
 * 切回「我的」时按 60s 节流刷新、**刷新期间与失败都不清空旧值**（A+ 口径，对齐鸿蒙 Index）。
 *
 * 账号变化（[AccountSwitcher] 清空 / 或 accountId 不一致）时整段复位，避免上一账号的数字串屏。
 */
object MineSession {

    /** 上次数据归属的账号 uid（空串 = 游客态） */
    var accountId: String = ""

    /** 我的贴子数（-1 = 从未取到） */
    var postCount: Int = -1
    /** 获赞数（-1 = 从未取到） */
    var agreeCount: Int = -1
    /** 关注用户数（-1 = 从未取到） */
    var followUserCount: Int = -1
    /** 关注的吧数（-1 = 从未取到） */
    var followForumCount: Int = -1

    /** 最近一次统计刷新尝试时间（用于 60s 节流；失败会回拨 15s 以便更早重试） */
    var lastStatsFetchAt: Long = 0L

    /** 关注用户数变更广播（关注列表取关后调用 [updateFollowUserCount]，我的页据此即时刷新） */
    var revision: Int by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    fun updateFollowUserCount(count: Int) {
        followUserCount = count
        revision++
    }

    /** 若归属账号不同则复位（进入我的页时调用） */
    fun ensureAccount(uid: String) {
        if (accountId != uid) reset(uid)
    }

    fun reset(uid: String) {
        accountId = uid
        postCount = -1
        agreeCount = -1
        followUserCount = -1
        followForumCount = -1
        lastStatsFetchAt = 0L
    }
}
