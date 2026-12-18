package com.tiebapura.app.ui.page

import com.tiebapura.app.data.repository.FollowForum

/**
 * 进吧页进程内会话（对齐鸿蒙 `ForumsTab`「切 Tab 回来不转圈」）。
 *
 * 与 [HomeSession] 同一思路：切走时页面会卸载，列表与滚动位置存这里，
 * 回来直接恢复，**不进入 loading 态**；刷新交给后台静默做。
 */
internal object ForumsSession {
    var items: List<FollowForum> = emptyList()
    var index: Int = 0
    var offset: Int = 0

    /** 换号 / 登出：整段清空 */
    fun clear() {
        items = emptyList()
        index = 0
        offset = 0
    }
}
