package com.tiebapura.app.data.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.net.TiebaSession
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.ui.page.FavoriteSession
import com.tiebapura.app.ui.page.ForumsSession
import com.tiebapura.app.ui.page.HomeSession
import com.tiebapura.app.ui.page.MessagesSession
import com.tiebapura.app.ui.page.MineSession
import com.tiebapura.app.ui.page.ThreadDetailSession
import com.tiebapura.app.ui.page.ThreadListSession

/**
 * 切号编排（对齐鸿蒙 `AccountSwitcher`）：AuthManager 只管凭据，本类负责「切完之后整个世界要做什么」。
 *
 * 1. 写接口凭证缓存失效（`TiebaSession.invalidateAll`：cuid / tbs / web tbs，否则会拿上一账号的 STOKEN 发写请求）；
 * 2. 帖子详情缓存整段清（内存 + 磁盘：内容公开但点赞/收藏态会跨号串屏）；
 * 3. 进程内各会话清空（首页 / 进吧 / 吧主页 / 收藏 / 详情 / 我的）；
 * 4. `epoch` 自增广播（Compose state）——RootTabs 用它 key 重建各 Tab 页，各页订阅它实时刷新。
 *
 * 注意：不在这里动路由栈 —— 切号成功由调用方（AccountManager）负责关路由；
 * 登录页完成后不动页面栈（登录页自己 back）。
 */
object AccountSwitcher {

    /** 账号变化广播（登录 / 登出 / 切号 / 移除账号都会自增） */
    var epoch by mutableIntStateOf(0)
        private set

    /** 串行保护：切换过程中的连点全部忽略 */
    private var switching = false

    fun isSwitching(): Boolean = switching

    /** 切换到指定账号（成功后调用方负责关路由回主界面；各页凭 epoch 重建） */
    fun switchTo(uid: String): Boolean {
        if (switching) return false
        switching = true
        try {
            if (!AuthManager.switchTo(uid)) return false
            applyAccountChanged()
            return true
        } finally {
            switching = false
        }
    }

    /** 登录页完成「新增账号 / 重新授权」、退出登录、移除当前账号后调用 */
    fun notifyAccountChanged() {
        applyAccountChanged()
    }

    private fun applyAccountChanged() {
        TiebaSession.invalidateAll()
        runCatching { ThreadDetailRepository.shared.clearAllCaches() }
        runCatching { HomeSession.clear() }
        runCatching { ForumsSession.clear() }
        runCatching { ThreadListSession.clear() }
        runCatching { FavoriteSession.reset("") }
        runCatching { ThreadDetailSession.clear() }
        runCatching { MineSession.reset("") }
        runCatching { MessagesSession.clear() }
        epoch++
    }
}
